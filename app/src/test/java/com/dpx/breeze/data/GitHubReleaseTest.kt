package com.dpx.breeze.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GitHubReleaseTest {
    private val name = "Breeze-arm64-v8a.apk"
    private val base = "https://github.com/hunterdp11/Breeze_2.0/releases/download/v2.0.10/"
    private fun release(vararg names: String) = JSONObject()
        .put("tag_name", "v2.0.10").put("draft", false).put("prerelease", false)
        .put("body", " Notes ").put("assets", JSONArray().apply {
            names.forEach {
                put(JSONObject().put("name", it).put("browser_download_url", base + it)
                    .put("state", "uploaded").put("size", 8000000).put("digest", "sha256:" + "a".repeat(64)))
            }
        })

    @Test fun selectsArm64AndComparesNumerically() {
        val apk = GitHubRelease.parse(release("app.apk", name, "source.zip"), "2.0.9")!!
        assertEquals(base + name, apk.url)
        assertEquals("2.0.10", apk.version)
        assertEquals("Notes", apk.notes)
        assertEquals("a".repeat(64), apk.digest)
    }

    @Test fun acceptsSingleGenericApkWithoutDigest() {
        val json = release("Breeze.apk")
        json.getJSONArray("assets").getJSONObject(0).remove("digest")
        assertEquals(base + "Breeze.apk", GitHubRelease.parse(json, "2.0.1")!!.url)
    }

    @Test fun skipsUnpublishedAndOlderBuilds() {
        for (key in listOf("draft", "prerelease")) {
            assertNull(GitHubRelease.parse(release(name).put(key, true), "2.0.1"))
        }
        for (installed in listOf("2.0.10", "2.1.0", "3.0.0")) {
            assertNull(GitHubRelease.parse(release(name), installed))
        }
    }

    @Test fun rejectsMissingAmbiguousOrIncompatibleAssets() {
        for (json in listOf(release(), release("app-debug.apk", "unsigned.apk", "app-x86_64.apk",
            "app-armeabi-v7a.apk"), release(name, "other-arm64.apk"), release("one.apk", "two.apk"))) {
            assertThrows(IllegalArgumentException::class.java) { GitHubRelease.parse(json, "2.0.0") }
        }
    }

    @Test fun rejectsForeignOrMalformedFiles() {
        for ((key, value) in mapOf("browser_download_url" to "https://example.org/$name",
            "size" to 0, "digest" to "sha256:123", "state" to "starter")) {
            val json = release(name)
            json.getJSONArray("assets").getJSONObject(0).put(key, value)
            assertThrows(IllegalArgumentException::class.java) { GitHubRelease.parse(json, "2.0.0") }
        }
    }

    @Test fun rejectsTruncatedOrCorruptedDownloads() {
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest("abc".toByteArray())
        val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        GitHubRelease.verifyContent(3, 3, expected, hash)
        GitHubRelease.verifyContent(3, 3, null, hash)
        assertThrows(IllegalArgumentException::class.java) { GitHubRelease.verifyContent(3, 2, null, hash) }
        assertThrows(IllegalArgumentException::class.java) { GitHubRelease.verifyContent(3, 3, expected, ByteArray(32)) }
    }

    @Test fun refusesIncorrectTagAndIncompatibleBuilds() {
        for (json in listOf(release("Breeze-riscv64.apk"), release(name).put("tag_name", "v2.0.11"),
            release(name).put("tag_name", "v2.0.10-rc1"))) {
            assertThrows(IllegalArgumentException::class.java) { GitHubRelease.parse(json, "2.0.0") }
        }
    }
}
