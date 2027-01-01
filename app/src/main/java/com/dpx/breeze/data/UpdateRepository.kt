package com.dpx.breeze.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.io.File
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class AppUpdateType {
    NONE,
    OPTIONAL,
    FORCED
}

enum class UpdateDownloadPhase {
    IDLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    NEEDS_PERMISSION,
    FAILED
}

@Immutable
data class AppUpdateState(
    val updateType: AppUpdateType = AppUpdateType.NONE,
    val currentVersion: String = com.dpx.breeze.BuildConfig.VERSION_NAME,
    val latestVersion: String? = null,
    val minVersion: String? = null,
    val downloadUrl: String? = null,
    val releaseNotes: String? = null,
    val assetSize: Long = 0L,
    val assetDigest: String? = null,
    val isChecking: Boolean = false,
    val checked: Boolean = false,
    val lastCheckFailed: Boolean = false,
    val isSoftDismissed: Boolean = false,
    val downloadPhase: UpdateDownloadPhase = UpdateDownloadPhase.IDLE,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val verificationFailed: Boolean = false,
    val downloadedApkPath: String? = null
) {
    val isForced: Boolean get() = updateType == AppUpdateType.FORCED
    val isOptionalAvailable: Boolean get() = updateType == AppUpdateType.OPTIONAL
    val shouldShowOptionalSheet: Boolean get() = isOptionalAvailable && !isSoftDismissed
}

@Singleton
class UpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val AUTO_CHECK_THROTTLE_MS = 15 * 60_000L
    }

    @Suppress("DEPRECATION")
    private val signingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.currentSigner() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        signingInfo?.apkContentsSigners?.singleOrNull()
    } else {
        signatures?.singleOrNull()
    }

    val enabled = OfficialUpdates.allows(context.packageName, com.dpx.breeze.BuildConfig.DEBUG) {
        context.packageManager.getPackageInfo(context.packageName, signingFlags).currentSigner()?.toByteArray()
    }

    private val updateCheckClient = okHttpClient.newBuilder()
        .cookieJar(okhttp3.CookieJar.NO_COOKIES)
        .followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private val apkDownloadClient = okHttpClient.newBuilder()
        .cookieJar(okhttp3.CookieJar.NO_COOKIES)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.MINUTES)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    private val checkMutex = Mutex()
    private val _state = MutableStateFlow(
        AppUpdateState(currentVersion = resolveInstalledVersionName())
    )
    val state = _state.asStateFlow()

    @Volatile
    private var lastCheckElapsedMs: Long = 0L

    private fun resolveInstalledVersionName(): String = runCatching {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.PackageInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        pkgInfo.versionName?.trim()?.takeIf { it.isNotEmpty() } ?: com.dpx.breeze.BuildConfig.VERSION_NAME
    }.getOrDefault(com.dpx.breeze.BuildConfig.VERSION_NAME)

    suspend fun checkForUpdates(force: Boolean = false) {
        if (!enabled) return
        if (_state.value.downloadPhase == UpdateDownloadPhase.DOWNLOADING) return
        val installedVersion = resolveInstalledVersionName()
        val nowMs = System.currentTimeMillis()
        if (!force && lastCheckElapsedMs > 0L && (nowMs - lastCheckElapsedMs) < AUTO_CHECK_THROTTLE_MS) {
            return
        }

        checkMutex.withLock {
            val recheckNow = System.currentTimeMillis()
            if (!force && lastCheckElapsedMs > 0L && (recheckNow - lastCheckElapsedMs) < AUTO_CHECK_THROTTLE_MS) {
                return@withLock
            }
            lastCheckElapsedMs = recheckNow

            _state.update {
                it.copy(
                    currentVersion = installedVersion,
                    isChecking = true,
                    lastCheckFailed = false,
                    isSoftDismissed = if (force) false else it.isSoftDismissed
                )
            }

            withContext(Dispatchers.IO) {
                for (attempt in 0 until 3) {
                    try {
                        val req = Request.Builder()
                            .url(GitHubRelease.LATEST)
                            .header("User-Agent", "Breeze-Android/$installedVersion")
                            .header("Accept", "application/vnd.github+json")
                            .build()
                        updateCheckClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) {
                                if (resp.code in 400..499) {
                                    if (resp.code == 404 || resp.code == 410) {
                                        _state.value = AppUpdateState(currentVersion = installedVersion, checked = true, lastCheckFailed = true)
                                    } else {
                                        _state.update { it.copy(isChecking = false, checked = true, lastCheckFailed = true) }
                                    }
                                    return@withContext
                                }
                                error("HTTP ${resp.code}")
                            }
                            val release = GitHubRelease.parse(JSONObject(resp.body?.string().orEmpty()), installedVersion)
                            _state.update { prev ->
                                val same = release != null && release.url == prev.downloadUrl &&
                                    release.digest == prev.assetDigest && release.size == prev.assetSize
                                prev.copy(
                                    updateType = if (release == null) AppUpdateType.NONE else AppUpdateType.OPTIONAL,
                                    currentVersion = installedVersion,
                                    latestVersion = release?.version ?: installedVersion,
                                    downloadUrl = release?.url,
                                    assetSize = release?.size ?: 0L,
                                    assetDigest = release?.digest,
                                    releaseNotes = release?.notes,
                                    isChecking = false, checked = true, lastCheckFailed = false,
                                    isSoftDismissed = same && !force && prev.isSoftDismissed,
                                    downloadedApkPath = if (same) prev.downloadedApkPath else null,
                                    downloadPhase = if (same) prev.downloadPhase else UpdateDownloadPhase.IDLE,
                                    downloadProgress = if (same) prev.downloadProgress else 0f,
                                    downloadedBytes = if (same) prev.downloadedBytes else 0L,
                                    totalBytes = if (same) prev.totalBytes else 0L,
                                    verificationFailed = same && prev.verificationFailed
                                )
                            }
                            return@withContext
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        if (attempt < 2) {
                            delay((attempt + 1) * 1800L)
                        }
                    }
                }

                _state.update {
                    it.copy(
                        currentVersion = installedVersion,
                        isChecking = false,
                        checked = true,
                        lastCheckFailed = true
                    )
                }
            }
        }
    }

    fun dismissOptionalUpdate() {
        _state.update { it.copy(isSoftDismissed = true) }
    }

    fun reopenOptionalUpdate() {
        _state.update { it.copy(isSoftDismissed = false) }
    }

    fun resetDownloadState() {
        _state.update {
            it.copy(
                downloadPhase = UpdateDownloadPhase.IDLE,
                downloadProgress = 0f,
                downloadedBytes = 0L,
                totalBytes = 0L,
                verificationFailed = false
            )
        }
    }

    suspend fun startUpdate(url: String?) {
        if (!enabled) return
        val current = _state.value
        if (current.downloadPhase == UpdateDownloadPhase.DOWNLOADING || current.isChecking) return
        if (current.downloadPhase == UpdateDownloadPhase.FAILED) {
            checkForUpdates(force = true)
            if (_state.value.lastCheckFailed || current.latestVersion != _state.value.latestVersion) return
        }
        checkMutex.withLock { download(url) }
    }

    private suspend fun download(url: String?) {
        val release = _state.value
        val target = release.downloadUrl ?: return
        if (target != url || !release.isOptionalAvailable) return

        // Reuse already downloaded APK for this exact update if valid
        val existingPath = _state.value.downloadedApkPath
        if (!existingPath.isNullOrBlank()) {
            val existingFile = File(existingPath)
            if (existingFile.exists() && existingFile.length() == release.assetSize &&
                _state.value.downloadPhase == UpdateDownloadPhase.READY_TO_INSTALL
            ) {
                triggerApkInstall(existingFile)
                return
            }
        }

        if (_state.value.downloadPhase == UpdateDownloadPhase.DOWNLOADING) return

        _state.update {
            it.copy(
                downloadPhase = UpdateDownloadPhase.DOWNLOADING,
                downloadProgress = 0f,
                downloadedBytes = 0L,
                totalBytes = 0L,
                verificationFailed = false
            )
        }

        withContext(Dispatchers.IO) {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val tempFile = File(updatesDir, "breeze_update.apk.part")
            val finalFile = File(updatesDir, "breeze_update.apk")
            if (tempFile.exists()) tempFile.delete()

            try {
                val req = Request.Builder()
                    .url(target)
                    .header("User-Agent", "Breeze-Updater")
                    .build()

                apkDownloadClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: error("Empty response")
                    val total = release.assetSize
                    require(body.contentLength() < 0 || body.contentLength() == total)
                    val hash = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    var lastEmitMs = 0L
                    val buffer = ByteArray(16 * 1024)

                    body.byteStream().use { input ->
                        tempFile.outputStream().buffered().use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                require(downloaded + read <= total)
                                hash.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 80L || (total > 0L && downloaded >= total)) {
                                    lastEmitMs = now
                                    val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                    _state.update {
                                        it.copy(
                                            downloadProgress = frac,
                                            downloadedBytes = downloaded,
                                            totalBytes = total
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    GitHubRelease.verifyContent(total, downloaded, release.assetDigest, hash.digest())
                    if (finalFile.exists()) finalFile.delete()
                    if (!tempFile.renameTo(finalFile)) {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
                    }
                }

                verifyPackage(finalFile, requireNotNull(release.latestVersion))
                _state.update {
                    it.copy(
                        downloadPhase = UpdateDownloadPhase.READY_TO_INSTALL,
                        downloadProgress = 1f,
                        downloadedApkPath = finalFile.absolutePath,
                        verificationFailed = false
                    )
                }

                withContext(Dispatchers.Main) {
                    triggerApkInstall(finalFile)
                }
            } catch (failure: Exception) {
                if (tempFile.exists()) tempFile.delete()
                finalFile.delete()
                _state.update {
                    it.copy(
                        downloadPhase = UpdateDownloadPhase.FAILED,
                        downloadedApkPath = null,
                        verificationFailed = failure is IllegalArgumentException || failure is SecurityException
                    )
                }
                if (failure is CancellationException) throw failure
            }
        }
    }

    fun retryPendingApkInstall() {
        if (!enabled) return
        val path = _state.value.downloadedApkPath ?: return
        val file = File(path)
        if (file.isFile && file.length() == _state.value.assetSize) {
            triggerApkInstall(file)
        } else {
            resetDownloadState()
        }
    }

    private fun triggerApkInstall(apkFile: File) {
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            _state.update { it.copy(downloadPhase = UpdateDownloadPhase.NEEDS_PERMISSION) }
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }.onFailure { resetDownloadState() }
            return
        }

        // Returning from permission settings must not relaunch a cancelled installer on every resume.
        _state.update { it.copy(downloadPhase = UpdateDownloadPhase.READY_TO_INSTALL) }
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(installIntent) }.onFailure {
            _state.update { it.copy(downloadPhase = UpdateDownloadPhase.FAILED, downloadedApkPath = null) }
        }
    }

    // The installer enforces signing again. Reject the wrong app or build before prompting.
    @Suppress("DEPRECATION")
    private fun verifyPackage(file: File, version: String) {
        val pm = context.packageManager
        val flags = signingFlags
        val installed = pm.getPackageInfo(context.packageName, flags)
        val next = requireNotNull(pm.getPackageArchiveInfo(file.absolutePath, flags))
        require(next.packageName == context.packageName && next.versionName == version)
        val signer = requireNotNull(installed.currentSigner())
        require(next.currentSigner() == signer)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            require(next.longVersionCode > installed.longVersionCode)
        } else {
            require(next.versionCode > installed.versionCode)
        }
    }
}
