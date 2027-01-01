package com.dpx.breeze.data

import org.json.JSONObject

internal data class ReleaseApk(
    val version: String,
    val url: String,
    val notes: String?,
    val size: Long,
    val digest: String?
)

internal object GitHubRelease {
    private const val REPO = "hunterdp11/Breeze_2.0"
    const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private val versionPattern = Regex("[vV]?(0|[1-9][0-9]*)[.](0|[1-9][0-9]*)[.](0|[1-9][0-9]*)")
    private val filename = Regex("[A-Za-z0-9][A-Za-z0-9._+-]*[.]apk", RegexOption.IGNORE_CASE)
    private val excluded = Regex("(^|[._+-])(debug|unsigned|test|androidtest|x86|x64|arm32|armeabi|v7a|riscv64|mips|mips64|amd64)([._+-]|$)", RegexOption.IGNORE_CASE)
    private val arm64 = Regex("(^|[._+-])(arm64|aarch64)([._+-]|$)", RegexOption.IGNORE_CASE)

    private fun parts(value: String): List<Int> {
        val match = requireNotNull(versionPattern.matchEntire(value))
        return match.groupValues.drop(1).map(String::toInt)
    }

    fun newer(candidate: String, installed: String): Boolean {
        val next = parts(candidate)
        val current = parts(installed)
        for (i in next.indices) if (next[i] != current[i]) return next[i] > current[i]
        return false
    }

    fun verifyContent(expectedSize: Long, received: Long, expectedDigest: String?, sha256: ByteArray) {
        require(received == expectedSize)
        if (expectedDigest != null) {
            val actual = sha256.joinToString("") { "%02x".format(it) }
            require(actual.equals(expectedDigest, ignoreCase = true))
        }
    }

    fun parse(json: JSONObject, installed: String): ReleaseApk? {
        if (json.getBoolean("draft") || json.getBoolean("prerelease")) return null
        val tag = json.getString("tag_name")
        if (!newer(tag, installed)) return null
        val assets = json.getJSONArray("assets")
        val candidates = (0 until assets.length()).mapNotNull { i ->
            val asset = assets.getJSONObject(i)
            val name = asset.getString("name")
            if (!filename.matches(name) || excluded.containsMatchIn(name) ||
                asset.optString("state") != "uploaded") return@mapNotNull null
            val link = asset.getString("browser_download_url")
            if (link != "https://github.com/$REPO/releases/download/$tag/$name") return@mapNotNull null
            name to asset
        }
        val preferred = candidates.filter { arm64.containsMatchIn(it.first) }
        val apk = requireNotNull(preferred.ifEmpty { candidates }.singleOrNull()) {
            "Expected one compatible APK on the latest release"
        }.second
        val digest = if (apk.isNull("digest")) null else apk.getString("digest").also {
            require(it.matches(Regex("sha256:[a-fA-F0-9]{64}")))
        }.substringAfter(':')
        val notes = if (json.isNull("body")) null else json.getString("body").trim().take(4000).ifEmpty { null }
        return ReleaseApk(tag.trimStart('v','V'), apk.getString("browser_download_url"), notes,
            apk.getLong("size").also { require(it in 256_000L..268_435_456L) }, digest)
    }
}
