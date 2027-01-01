package app.breeze.browser.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

const val BREEZE_GITHUB_OWNER = "thegoatvishy-art"
const val BREEZE_GITHUB_REPO = "Breeze-browse-app"
const val BREEZE_RELEASES_API_URL =
    "https://api.github.com/repos/$BREEZE_GITHUB_OWNER/$BREEZE_GITHUB_REPO/releases/latest"
const val BREEZE_REPO_HTML_URL =
    "https://github.com/$BREEZE_GITHUB_OWNER/$BREEZE_GITHUB_REPO"
const val BREEZE_BUY_ME_COFFEE_URL = "https://buymeacoffee.com/thegoatvishy"
const val BREEZE_UPI_ID = "thegoatvishy@ybl"
const val BREEZE_TELEGRAM_URL = "https://t.me/Breeze_browser"
const val BREEZE_GITHUB_PROFILE_URL = "https://github.com/$BREEZE_GITHUB_OWNER"
const val BREEZE_PRODUCTION_PACKAGE_ID = "app.breeze.browser"

@Immutable
data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val tag: String,
    val releaseName: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val apkAssetName: String? = null,
    val apkSizeBytes: Long = 0L,
    val apkSha256: String? = null
)

sealed interface AppUpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : AppUpdateCheckResult
    data class UpToDate(val currentVersion: String) : AppUpdateCheckResult
    data class Unavailable(val message: String, val isRateLimited: Boolean = false) : AppUpdateCheckResult
}

data class UpdateDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null

    val percent: Int?
        get() = fraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val info: AppUpdateInfo,
        val progress: UpdateDownloadProgress
    ) : UpdateDownloadState
    data class Verifying(val info: AppUpdateInfo) : UpdateDownloadState
    data class ReadyToInstall(val info: AppUpdateInfo, val apkFile: File) : UpdateDownloadState
    data class NeedsInstallPermission(val info: AppUpdateInfo, val apkFile: File) : UpdateDownloadState
    data class Failed(
        val info: AppUpdateInfo,
        val message: String,
        val canRetry: Boolean = true
    ) : UpdateDownloadState
}

@Immutable
data class AppUpdateUiState(
    val isCheckingAuto: Boolean = false,
    val isCheckingManual: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val dismissedVersion: String? = null,
    val isSheetVisible: Boolean = false,
    val manualStatusMessage: String? = null,
    val manualCheckError: Boolean = false,
    val downloadState: UpdateDownloadState = UpdateDownloadState.Idle
) {
    val isAnyCheckInProgress: Boolean get() = isCheckingAuto || isCheckingManual
    val hasActiveDownloadOrInstall: Boolean
        get() = downloadState !is UpdateDownloadState.Idle
    val visibleUpdatePillVersion: String?
        get() = availableUpdate
            ?.takeIf { !AppUpdater.isSameVersion(it.latestVersion, dismissedVersion) }
            ?.latestVersion
}

/**
 * Pure update service responsible for GitHub release fetching, semantic version comparison,
 * streaming APK download (parallel HTTP Range with single-stream fallback), SHA-256 & signing
 * certificate verification, and Android FileProvider package installer launching.
 */
object AppUpdater {

    const val EXPECTED_PRODUCTION_CERT_SHA256 =
        "DB:2C:88:56:20:8D:29:6F:B8:2A:0B:E3:A4:DC:34:34:AA:0E:2C:29:C9:8A:05:B0:88:CB:0D:3D:26:ED:C8:36"

    private const val MAX_API_RESPONSE_CHARS = 1024 * 1024
    private const val MAX_REDIRECTS = 6
    private const val MIN_VALID_APK_BYTES = 10_000L
    private const val UPDATES_DIR_NAME = "updates"

    private val TRUSTED_UPDATE_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    private val SEMVER_REGEX = Regex("""^[vV]?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.\-]+))?(?:\+[0-9A-Za-z.\-]+)?$""")
    private val SHA256_HEX_REGEX = Regex("""[0-9a-fA-F]{64}""")
    private val BODY_SHA256_REGEX = Regex("""(?i)sha-?256[^\n0-9a-f]*([0-9a-f]{64})""")

    internal fun isTrustedUpdateUrl(rawUrl: String): Boolean {
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            scheme == "https" && host in TRUSTED_UPDATE_HOSTS
        } catch (_: Exception) {
            false
        }
    }

    internal fun isTrustedOrLocalTestUrl(rawUrl: String, allowLocalHttpForTests: Boolean): Boolean {
        if (isTrustedUpdateUrl(rawUrl)) return true
        if (!allowLocalHttpForTests) return false
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            scheme == "http" && (host == "127.0.0.1" || host == "localhost")
        } catch (_: Exception) {
            false
        }
    }

    private fun openVerifiedConnection(
        initialUrl: String,
        method: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        rangeHeader: String? = null,
        acceptHeader: String? = null,
        allowLocalHttpForTests: Boolean = false
    ): Pair<HttpURLConnection, String> {
        var currentUrl = initialUrl.trim()
        for (hop in 0..MAX_REDIRECTS) {
            if (!isTrustedOrLocalTestUrl(currentUrl, allowLocalHttpForTests)) {
                throw SecurityException("Untrusted update URL rejected")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                useCaches = false
                setRequestProperty("User-Agent", "BreezeBrowser-Android")
                setRequestProperty("Cache-Control", "no-cache")
                if (acceptHeader != null) setRequestProperty("Accept", acceptHeader)
                if (rangeHeader != null) setRequestProperty("Range", rangeHeader)
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")?.trim()
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw IllegalStateException("Redirect $code missing Location header")
                }
                val nextUrl = URI(currentUrl).resolve(loc).toString()
                val fromScheme = runCatching { URI(currentUrl).scheme?.lowercase(Locale.ROOT) }.getOrNull()
                val toScheme = runCatching { URI(nextUrl).scheme?.lowercase(Locale.ROOT) }.getOrNull()
                if (fromScheme == "https" && toScheme != "https") {
                    throw SecurityException("Rejected HTTPS-to-$toScheme update redirect downgrade")
                }
                currentUrl = nextUrl
                continue
            }
            return conn to currentUrl
        }
        throw IllegalStateException("Too many update redirects")
    }

    fun currentVersionName(context: Context): String = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
    } catch (_: Exception) {
        "1.0.0"
    }

    fun currentVersionCode(context: Context): Long = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    } catch (_: Exception) {
        0L
    }

    suspend fun checkLatestRelease(
        context: Context,
        apiUrl: String = BREEZE_RELEASES_API_URL,
        allowLocalHttpForTests: Boolean = false
    ): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        val localVersion = currentVersionName(context)
        var conn: HttpURLConnection? = null
        try {
            val (openedConn, _) = openVerifiedConnection(
                initialUrl = apiUrl,
                method = "GET",
                connectTimeoutMs = 8_000,
                readTimeoutMs = 8_000,
                acceptHeader = "application/vnd.github+json",
                allowLocalHttpForTests = allowLocalHttpForTests
            )
            conn = openedConn
            val code = conn.responseCode
            if (code == 404) {
                return@withContext AppUpdateCheckResult.Unavailable(
                    "No published release found yet (current: v${normalizeVersion(localVersion)})."
                )
            }
            if (code == 403 || code == 429) {
                val remaining = conn.getHeaderField("X-RateLimit-Remaining")
                val rateLimited = code == 429 || remaining == "0"
                return@withContext AppUpdateCheckResult.Unavailable(
                    message = if (rateLimited) {
                        "GitHub rate limit reached. Please try again in a few minutes."
                    } else {
                        "Update check denied by GitHub (HTTP $code)."
                    },
                    isRateLimited = rateLimited
                )
            }
            if (code !in 200..299) {
                return@withContext AppUpdateCheckResult.Unavailable(
                    "Update check failed (HTTP $code). Please retry."
                )
            }
            val body = conn.inputStream.bufferedReader().use {
                BoundedStreamReader.readText(it, MAX_API_RESPONSE_CHARS, truncateIfExceeded = false)
            } ?: return@withContext AppUpdateCheckResult.Unavailable("Update response was unexpectedly large.")
            parseReleaseJson(body, localVersion, allowLocalHttpForTests = allowLocalHttpForTests)
        } catch (_: UnknownHostException) {
            AppUpdateCheckResult.Unavailable("No internet connection. Couldn't check for updates.")
        } catch (_: SocketTimeoutException) {
            AppUpdateCheckResult.Unavailable("GitHub request timed out. Please try again.")
        } catch (_: SecurityException) {
            AppUpdateCheckResult.Unavailable("Blocked an untrusted update server response.")
        } catch (_: Exception) {
            AppUpdateCheckResult.Unavailable("Couldn't reach GitHub right now. Check your connection.")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /**
     * Parses a GitHub `/releases/latest` JSON payload into a typed [AppUpdateCheckResult].
     * Strictly ignores drafts and prereleases, validates HTTPS GitHub asset URLs, extracts
     * release title/notes/size/SHA-256 digest, and compares versions semantically.
     */
    internal fun parseReleaseJson(
        body: String,
        localVersion: String,
        allowLocalHttpForTests: Boolean = false
    ): AppUpdateCheckResult {
        val json = try {
            JSONObject(body)
        } catch (_: Exception) {
            return AppUpdateCheckResult.Unavailable("Received invalid release metadata from GitHub.")
        }

        if (json.optBoolean("draft", false)) {
            return AppUpdateCheckResult.Unavailable("No published stable release found yet.")
        }
        if (json.optBoolean("prerelease", false)) {
            return AppUpdateCheckResult.UpToDate(normalizeVersion(localVersion))
        }

        val tag = json.optString("tag_name").trim()
        if (tag.isBlank() || SEMVER_REGEX.matchEntire(tag) == null) {
            return AppUpdateCheckResult.Unavailable("Latest release has an invalid version tag.")
        }
        val cleanRemote = normalizeVersion(tag)
        val cleanLocal = normalizeVersion(localVersion)

        // Never consider a prerelease or equal/older version an update over the installed app.
        if (!isNewerVersion(tag, localVersion)) {
            return AppUpdateCheckResult.UpToDate(cleanLocal)
        }

        val releaseName = json.optString("name").trim().ifBlank { "Breeze Browser $tag" }
        val rawHtmlUrl = json.optString("html_url").trim()
        val htmlUrl = if (rawHtmlUrl.isNotBlank() && isTrustedOrLocalTestUrl(rawHtmlUrl, allowLocalHttpForTests)) {
            rawHtmlUrl
        } else {
            BREEZE_REPO_HTML_URL
        }
        val notes = json.optString("body").trim().ifBlank { "Performance improvements and bug fixes." }
        val selectedAsset = selectBestApkAsset(json, notes, allowLocalHttpForTests)

        return AppUpdateCheckResult.Available(
            AppUpdateInfo(
                currentVersion = cleanLocal,
                latestVersion = cleanRemote,
                tag = tag,
                releaseName = releaseName,
                releaseNotes = notes,
                releaseUrl = htmlUrl,
                apkDownloadUrl = selectedAsset?.downloadUrl,
                apkAssetName = selectedAsset?.name,
                apkSizeBytes = selectedAsset?.sizeBytes ?: 0L,
                apkSha256 = selectedAsset?.sha256Hex
            )
        )
    }

    internal data class SelectedApkAsset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long,
        val sha256Hex: String?
    )

    internal fun selectBestApkAsset(
        releaseJson: JSONObject,
        releaseBody: String,
        allowLocalHttpForTests: Boolean = false
    ): SelectedApkAsset? {
        val assets = releaseJson.optJSONArray("assets") ?: return null
        val candidates = ArrayList<SelectedApkAsset>()
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val state = asset.optString("state").trim().lowercase(Locale.ROOT)
            if (state.isNotEmpty() && state != "uploaded") continue
            val name = asset.optString("name").trim()
            val lower = name.lowercase(Locale.ROOT)
            if (!lower.endsWith(".apk")) continue
            val url = asset.optString("browser_download_url").trim()
            if (url.isBlank() || !isTrustedOrLocalTestUrl(url, allowLocalHttpForTests)) continue
            val size = asset.optLong("size", 0L).coerceAtLeast(0L)
            val digest = parseSha256Digest(asset.optString("digest"))
                ?: BODY_SHA256_REGEX.find(releaseBody)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
            candidates.add(SelectedApkAsset(name = name, downloadUrl = url, sizeBytes = size, sha256Hex = digest))
        }
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { it.name.contains("arm64-v8a", ignoreCase = true) }
            ?: candidates.firstOrNull { it.name.contains("arm64", ignoreCase = true) }
            ?: candidates.first()
    }

    internal fun parseSha256Digest(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().removePrefix("sha256:").removePrefix("SHA256:").trim()
        return if (SHA256_HEX_REGEX.matches(cleaned)) cleaned.lowercase(Locale.ROOT) else null
    }

    fun normalizeVersion(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    internal fun isSameVersion(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        val ma = SEMVER_REGEX.matchEntire(a.trim())
        val mb = SEMVER_REGEX.matchEntire(b.trim())
        if (ma != null && mb != null) {
            return ma.groupValues[1].toInt() == mb.groupValues[1].toInt() &&
                ma.groupValues[2].toInt() == mb.groupValues[2].toInt() &&
                ma.groupValues[3].toInt() == mb.groupValues[3].toInt() &&
                ma.groupValues[4] == mb.groupValues[4]
        }
        return normalizeVersion(a).equals(normalizeVersion(b), ignoreCase = true)
    }

    /**
     * Strict semantic version comparison: compares integer MAJOR, MINOR, PATCH numerically
     * (never alphabetically) and rejects pre-release tags when checking for stable updates.
     */
    fun isNewerVersion(remote: String, local: String): Boolean {
        val rm = SEMVER_REGEX.matchEntire(remote.trim()) ?: return false
        val lm = SEMVER_REGEX.matchEntire(local.trim()) ?: return false
        val rPre = rm.groupValues[4]
        if (rPre.isNotEmpty()) return false // Never auto-update to prereleases.

        val rMaj = rm.groupValues[1].toIntOrNull() ?: return false
        val rMin = rm.groupValues[2].toIntOrNull() ?: return false
        val rPat = rm.groupValues[3].toIntOrNull() ?: return false

        val lMaj = lm.groupValues[1].toIntOrNull() ?: return false
        val lMin = lm.groupValues[2].toIntOrNull() ?: return false
        val lPat = lm.groupValues[3].toIntOrNull() ?: return false
        val lPre = lm.groupValues[4]

        if (rMaj != lMaj) return rMaj > lMaj
        if (rMin != lMin) return rMin > lMin
        if (rPat != lPat) return rPat > lPat
        // Same numeric version: stable remote is newer than a local prerelease.
        return lPre.isNotEmpty()
    }

    fun updatesDir(context: Context): File {
        return File(context.cacheDir, UPDATES_DIR_NAME).apply { if (!exists()) mkdirs() }
    }

    fun cleanupStaleFiles(context: Context, keepFile: File? = null) {
        val dir = File(context.cacheDir, UPDATES_DIR_NAME)
        if (!dir.isDirectory) return
        val keepCanon = runCatching { keepFile?.canonicalPath }.getOrNull()
        val installedVer = normalizeVersion(currentVersionName(context))
        dir.listFiles()?.forEach { file ->
            val isKept = keepCanon != null && runCatching { file.canonicalPath == keepCanon }.getOrDefault(false)
            if (isKept) return@forEach
            if (file.name.endsWith(".part") || file.name.endsWith(".tmp")) {
                runCatching { file.delete() }
            } else if (file.name.endsWith(".apk")) {
                val match = Regex("""breeze-update-([0-9A-Za-z.\-]+)\.apk""").matchEntire(file.name)
                val fileVer = match?.groupValues?.getOrNull(1)
                if (fileVer == null || !isNewerVersion(fileVer, installedVer)) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    /**
     * Streams the release APK to a temporary `.part` file inside `cacheDir/updates/` using
     * parallel HTTP Range requests when supported (strictly requiring HTTP 206) and falling
     * back cleanly to single-stream download otherwise. Never loads the whole APK into memory.
     */
    suspend fun downloadUpdateApkParallel(
        context: Context,
        apkUrl: String,
        targetVersion: String = "latest",
        expectedSizeBytes: Long = 0L,
        parallelParts: Int = 4,
        allowLocalHttpForTests: Boolean = false,
        onProgress: (UpdateDownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = updatesDir(context)
        val safeVer = targetVersion.replace(Regex("[^0-9A-Za-z._-]"), "_").ifBlank { "latest" }
        val finalFile = File(dir, "breeze-update-$safeVer.apk")
        val partFile = File(dir, "breeze-update-$safeVer.apk.part")

        // Clean unrelated stale temp files before downloading.
        dir.listFiles()?.forEach { file ->
            if (file.absolutePath != finalFile.absolutePath && file.absolutePath != partFile.absolutePath) {
                runCatching { file.delete() }
            }
        }
        runCatching { partFile.delete() }

        try {
            val probe = probeRemoteFile(apkUrl, allowLocalHttpForTests)
            val totalBytes = when {
                probe.contentLength > 0L -> probe.contentLength
                expectedSizeBytes > 0L -> expectedSizeBytes
                else -> -1L
            }
            val supportsRanges = probe.acceptRanges && totalBytes > 512 * 1024L && probe.statusOk
            val resolvedUrl = probe.finalUrl

            val downloadedCounter = AtomicLong(0L)
            val startTimeMs = System.currentTimeMillis()
            var lastEmitMs = 0L

            fun reportProgress(force: Boolean = false) {
                val now = System.currentTimeMillis()
                if (!force && now - lastEmitMs < 120L) return
                lastEmitMs = now
                val done = downloadedCounter.get()
                val elapsedSec = ((now - startTimeMs).coerceAtLeast(1L)) / 1000.0
                val speed = (done / elapsedSec).toLong()
                onProgress(
                    UpdateDownloadProgress(
                        downloadedBytes = done,
                        totalBytes = totalBytes.coerceAtLeast(0L),
                        speedBytesPerSec = speed
                    )
                )
            }

            reportProgress(force = true)

            var parallelSucceeded = false
            if (supportsRanges) {
                try {
                    val parts = parallelParts.coerceIn(2, 6)
                    RandomAccessFile(partFile, "rw").use { it.setLength(totalBytes) }
                    val chunkSize = totalBytes / parts
                    coroutineScope {
                        val jobs = (0 until parts).map { idx ->
                            val start = idx * chunkSize
                            val end = if (idx == parts - 1) totalBytes - 1 else (start + chunkSize - 1)
                            async(Dispatchers.IO) {
                                downloadRangeIntoFile(
                                    url = resolvedUrl,
                                    file = partFile,
                                    startByte = start,
                                    endByte = end,
                                    allowLocalHttpForTests = allowLocalHttpForTests,
                                    onBytes = { delta ->
                                        downloadedCounter.addAndGet(delta)
                                        reportProgress(false)
                                    }
                                )
                            }
                        }
                        jobs.awaitAll()
                    }
                    parallelSucceeded = partFile.length() == totalBytes
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    // Fall back safely to single-stream download when parallel Range fails.
                    runCatching { partFile.delete() }
                    downloadedCounter.set(0L)
                }
            }

            if (!parallelSucceeded) {
                downloadSingleStream(
                    url = resolvedUrl,
                    file = partFile,
                    allowLocalHttpForTests = allowLocalHttpForTests,
                    onBytes = { delta ->
                        downloadedCounter.addAndGet(delta)
                        reportProgress(false)
                    }
                )
            }

            currentCoroutineContext().ensureActive()
            reportProgress(force = true)

            val actualLen = partFile.length()
            if (!partFile.exists() || actualLen < MIN_VALID_APK_BYTES) {
                runCatching { partFile.delete() }
                return@withContext Result.failure(IllegalStateException("Downloaded update file is incomplete."))
            }
            if (expectedSizeBytes > 0L && actualLen != expectedSizeBytes) {
                runCatching { partFile.delete() }
                return@withContext Result.failure(
                    IllegalStateException("Downloaded file size did not match the release.")
                )
            }

            runCatching { finalFile.delete() }
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            Result.success(finalFile)
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (_: UnknownHostException) {
            runCatching { partFile.delete() }
            Result.failure(IllegalStateException("No internet connection. Download paused — tap Retry."))
        } catch (_: SocketTimeoutException) {
            runCatching { partFile.delete() }
            Result.failure(IllegalStateException("Connection timed out while downloading update."))
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            Result.failure(e)
        }
    }

    private data class RemoteProbe(
        val finalUrl: String,
        val contentLength: Long,
        val acceptRanges: Boolean,
        val statusOk: Boolean
    )

    private fun probeRemoteFile(url: String, allowLocalHttpForTests: Boolean): RemoteProbe {
        var conn: HttpURLConnection? = null
        return try {
            val (openedConn, finalUrl) = openVerifiedConnection(
                initialUrl = url,
                method = "HEAD",
                connectTimeoutMs = 10_000,
                readTimeoutMs = 10_000,
                allowLocalHttpForTests = allowLocalHttpForTests
            )
            conn = openedConn
            val code = conn.responseCode
            val len = conn.contentLengthLong
            val ranges = conn.getHeaderField("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
            if (code in 200..299 && len > 0L) {
                RemoteProbe(finalUrl, len, ranges, true)
            } else {
                RemoteProbe(finalUrl, -1L, false, false)
            }
        } catch (_: Exception) {
            RemoteProbe(url, -1L, false, false)
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private suspend fun downloadRangeIntoFile(
        url: String,
        file: File,
        startByte: Long,
        endByte: Long,
        allowLocalHttpForTests: Boolean,
        onBytes: (Long) -> Unit
    ) {
        var conn: HttpURLConnection? = null
        try {
            val (openedConn, _) = openVerifiedConnection(
                initialUrl = url,
                method = "GET",
                connectTimeoutMs = 12_000,
                readTimeoutMs = 20_000,
                rangeHeader = "bytes=$startByte-$endByte",
                allowLocalHttpForTests = allowLocalHttpForTests
            )
            conn = openedConn
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_PARTIAL) {
                throw IllegalStateException("Server did not honor HTTP 206 partial range (got HTTP $code)")
            }
            val expectedChunk = (endByte - startByte) + 1L
            var chunkWritten = 0L
            conn.inputStream.use { input ->
                RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(startByte)
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        currentCoroutineContext().ensureActive()
                        raf.write(buffer, 0, read)
                        chunkWritten += read.toLong()
                        onBytes(read.toLong())
                    }
                }
            }
            if (chunkWritten != expectedChunk) {
                throw IllegalStateException("Incomplete range segment received ($chunkWritten/$expectedChunk)")
            }
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private suspend fun downloadSingleStream(
        url: String,
        file: File,
        allowLocalHttpForTests: Boolean,
        onBytes: (Long) -> Unit
    ) {
        var conn: HttpURLConnection? = null
        try {
            val (openedConn, _) = openVerifiedConnection(
                initialUrl = url,
                method = "GET",
                connectTimeoutMs = 12_000,
                readTimeoutMs = 25_000,
                allowLocalHttpForTests = allowLocalHttpForTests
            )
            conn = openedConn
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code downloading update")
            }
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        currentCoroutineContext().ensureActive()
                        out.write(buffer, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(32 * 1024)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun formatCertSha256Colon(certBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    internal fun verifyApkIntegrity(
        context: Context,
        apkFile: File,
        expectedSha256Hex: String?,
        expectedSizeBytes: Long
    ): Result<Unit> {
        val dir = updatesDir(context)
        val insideUpdatesDir = runCatching {
            val root = dir.canonicalPath
            val prefix = if (root.endsWith(File.separator)) root else root + File.separator
            apkFile.isFile && apkFile.canonicalPath.startsWith(prefix)
        }.getOrDefault(false)
        if (!insideUpdatesDir) {
            return Result.failure(SecurityException("Update file location is invalid."))
        }
        val length = apkFile.length()
        if (length < MIN_VALID_APK_BYTES) {
            return Result.failure(IllegalStateException("Downloaded APK is incomplete or corrupted."))
        }
        if (expectedSizeBytes > 0L && length != expectedSizeBytes) {
            return Result.failure(IllegalStateException("Downloaded APK size mismatch."))
        }
        if (!expectedSha256Hex.isNullOrBlank()) {
            val actualSha = computeSha256Hex(apkFile)
            if (!actualSha.equals(expectedSha256Hex.trim(), ignoreCase = true)) {
                return Result.failure(SecurityException("APK checksum verification failed. Please retry."))
            }
        }

        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo = runCatching { pm.getPackageArchiveInfo(apkFile.absolutePath, flags) }.getOrNull()
            ?: return Result.failure(IllegalStateException("Downloaded file is not a valid Android package."))

        val archiveCerts = extractCertFingerprints(archiveInfo)
        val isDebug = CrashDiagnosticsLogger.isDebugBuild(context)
        val packageCheck = resolveApkPackageAcceptance(
            archivePackageName = archiveInfo.packageName,
            installedPackageName = context.packageName,
            archiveCerts = archiveCerts,
            isDebugBuild = isDebug
        )
        if (packageCheck.isFailure) {
            return packageCheck
        }

        val installedVersionCode = currentVersionCode(context)
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        if (installedVersionCode > 0L && archiveVersionCode <= installedVersionCode) {
            return Result.failure(IllegalStateException("Downloaded update is not newer than the installed app."))
        }

        if (archiveCerts.isEmpty()) {
            return Result.failure(SecurityException("Unable to read signing certificate from downloaded APK."))
        }
        if (!isDebug) {
            val installedInfo = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
            val installedCerts = installedInfo?.let(::extractCertFingerprints).orEmpty()
            if (installedCerts.isNotEmpty() && installedCerts.none { it in archiveCerts }) {
                return Result.failure(SecurityException("Update signing certificate conflicts with the installed app."))
            }
        }
        return Result.success(Unit)
    }

    internal fun resolveApkPackageAcceptance(
        archivePackageName: String?,
        installedPackageName: String,
        archiveCerts: Set<String>,
        isDebugBuild: Boolean
    ): Result<Unit> {
        val cleanArchivePkg = archivePackageName.orEmpty().trim()
        if (cleanArchivePkg.isEmpty()) {
            return Result.failure(IllegalStateException("Downloaded file is not a valid Android package."))
        }
        if (!isDebugBuild) {
            if (cleanArchivePkg != installedPackageName) {
                return Result.failure(SecurityException("Downloaded APK package name does not match Breeze Browser."))
            }
            if (EXPECTED_PRODUCTION_CERT_SHA256 !in archiveCerts) {
                return Result.failure(SecurityException("Update signature does not match the official Breeze Browser key."))
            }
            return Result.success(Unit)
        }
        // Debug builds append ".debug" while GitHub Releases ships the official APK under "app.breeze.browser".
        // Allow same package or official production package ONLY if signed with the trusted Breeze release key.
        if (cleanArchivePkg == installedPackageName) {
            return Result.success(Unit)
        }
        if (cleanArchivePkg == BREEZE_PRODUCTION_PACKAGE_ID) {
            if (EXPECTED_PRODUCTION_CERT_SHA256 !in archiveCerts) {
                return Result.failure(SecurityException("Update signature does not match the official Breeze Browser key."))
            }
            return Result.success(Unit)
        }
        return Result.failure(SecurityException("Downloaded APK package name does not match Breeze Browser."))
    }

    private fun extractCertFingerprints(pkgInfo: android.content.pm.PackageInfo): Set<String> {
        return runCatching {
            val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo ?: return emptySet()
                if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
                else signingInfo.signingCertificateHistory
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.signatures
            } ?: return emptySet()
            sigs.map { formatCertSha256Colon(it.toByteArray()) }.toSet()
        }.getOrDefault(emptySet())
    }

    sealed interface LaunchInstallerResult {
        data object Launched : LaunchInstallerResult
        data object NeedsPermission : LaunchInstallerResult
        data class Failed(val message: String) : LaunchInstallerResult
    }

    fun launchApkInstallerDetailed(context: Context, apkFile: File): LaunchInstallerResult {
        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME)
        val insideUpdatesDir = runCatching {
            val root = updatesDir.canonicalPath
            val prefix = if (root.endsWith(File.separator)) root else root + File.separator
            apkFile.isFile && apkFile.canonicalPath.startsWith(prefix)
        }.getOrDefault(false)
        if (!insideUpdatesDir) {
            return LaunchInstallerResult.Failed("Update file path is invalid.")
        }

        val pmFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo = runCatching {
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, pmFlags)
        }.getOrNull()
        if (archiveInfo != null) {
            val pkgCheck = resolveApkPackageAcceptance(
                archivePackageName = archiveInfo.packageName,
                installedPackageName = context.packageName,
                archiveCerts = extractCertFingerprints(archiveInfo),
                isDebugBuild = CrashDiagnosticsLogger.isDebugBuild(context)
            )
            if (pkgCheck.isFailure) {
                runCatching { apkFile.delete() }
                return LaunchInstallerResult.Failed(
                    pkgCheck.exceptionOrNull()?.message ?: "Update package does not match Breeze Browser."
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            return LaunchInstallerResult.NeedsPermission
        }

        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            LaunchInstallerResult.Launched
        } catch (_: ActivityNotFoundException) {
            LaunchInstallerResult.Failed("No Android package installer available on this device.")
        } catch (err: Exception) {
            CrashDiagnosticsLogger.logError("Updater", "Failed launching package installer", err)
            LaunchInstallerResult.Failed("Couldn't open the Android installer. Please retry.")
        }
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(permIntent) }
        }
    }

    /**
     * Backward-compatible convenience wrapper returning true only when the system installer opened.
     */
    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return when (launchApkInstallerDetailed(context, apkFile)) {
            LaunchInstallerResult.Launched -> true
            LaunchInstallerResult.NeedsPermission -> {
                openInstallUnknownAppsSettings(context)
                false
            }
            is LaunchInstallerResult.Failed -> false
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val mb = bytesPerSec / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(Locale.US, "%.2f MB/s", mb)
        else String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
        else String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}

/**
 * Application-scoped update coordinator surviving Activity recreation, rotation, and navigation
 * between Browser, Settings, and About screens. Uses isolated preferences strictly for update
 * cache timestamps and per-version "Update Later" dismissal — never touches user data or settings.
 */
object AppUpdateManager {
    private const val PREFS_NAME = "breeze_updater_prefs"
    private const val KEY_DISMISSED_VERSION = "dismissed_update_version"
    private const val KEY_LAST_CHECK_MS = "last_auto_check_ms"
    private const val AUTO_CHECK_COOLDOWN_MS = 30L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkMutex = Mutex()
    @Volatile
    private var downloadJob: Job? = null
    @Volatile
    private var lastAutoPresentedVersion: String? = null

    private val _state = MutableStateFlow(AppUpdateUiState())
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    fun hydratePreferences(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dismissed = prefs.getString(KEY_DISMISSED_VERSION, null)?.takeIf { it.isNotBlank() }
        _state.update { it.copy(dismissedVersion = dismissed) }
    }

    fun cleanupOldFilesAsync(context: Context) {
        val app = context.applicationContext
        val activeFile = when (val ds = _state.value.downloadState) {
            is UpdateDownloadState.ReadyToInstall -> ds.apkFile
            is UpdateDownloadState.NeedsInstallPermission -> ds.apkFile
            else -> null
        }
        if (_state.value.downloadState is UpdateDownloadState.Downloading ||
            _state.value.downloadState is UpdateDownloadState.Verifying
        ) {
            return
        }
        scope.launch {
            AppUpdater.cleanupStaleFiles(app, keepFile = activeFile)
        }
    }

    fun checkForUpdates(context: Context, isManual: Boolean) {
        val app = context.applicationContext
        hydratePreferences(app)

        if (!isManual) {
            if (_state.value.hasActiveDownloadOrInstall) return
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            val existing = _state.value.availableUpdate
            val withinCooldown = lastCheck > 0L && (System.currentTimeMillis() - lastCheck) in 0L..AUTO_CHECK_COOLDOWN_MS
            if (withinCooldown && existing != null) {
                maybeAutoPresentSheet(existing)
                return
            }
            if (withinCooldown && existing == null) {
                return
            }
        }

        scope.launch {
            if (!checkMutex.tryLock()) return@launch
            try {
                _state.update {
                    if (isManual) {
                        it.copy(isCheckingManual = true, manualStatusMessage = null, manualCheckError = false)
                    } else {
                        it.copy(isCheckingAuto = true)
                    }
                }

                val result = AppUpdater.checkLatestRelease(app)
                val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val dismissed = prefs.getString(KEY_DISMISSED_VERSION, null)?.takeIf { it.isNotBlank() }

                when (result) {
                    is AppUpdateCheckResult.Available -> {
                        prefs.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()
                        val info = result.info
                        _state.update { cur ->
                            val shouldAutoShow = !cur.hasActiveDownloadOrInstall &&
                                !AppUpdater.isSameVersion(info.latestVersion, dismissed) &&
                                !AppUpdater.isSameVersion(info.latestVersion, lastAutoPresentedVersion)
                            val showSheet = if (isManual) {
                                true
                            } else {
                                cur.isSheetVisible || shouldAutoShow
                            }
                            if (showSheet && !isManual) {
                                lastAutoPresentedVersion = info.latestVersion
                            }
                            cur.copy(
                                isCheckingAuto = false,
                                isCheckingManual = false,
                                availableUpdate = info,
                                dismissedVersion = dismissed,
                                isSheetVisible = showSheet,
                                manualStatusMessage = if (isManual) "New version available: v${info.latestVersion}" else cur.manualStatusMessage,
                                manualCheckError = false
                            )
                        }
                    }
                    is AppUpdateCheckResult.UpToDate -> {
                        prefs.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()
                        _state.update {
                            it.copy(
                                isCheckingAuto = false,
                                isCheckingManual = false,
                                availableUpdate = null,
                                isSheetVisible = false,
                                manualStatusMessage = if (isManual) "You're using the latest version (v${result.currentVersion})." else null,
                                manualCheckError = false
                            )
                        }
                    }
                    is AppUpdateCheckResult.Unavailable -> {
                        _state.update {
                            it.copy(
                                isCheckingAuto = false,
                                isCheckingManual = false,
                                manualStatusMessage = if (isManual) result.message else it.manualStatusMessage,
                                manualCheckError = if (isManual) true else it.manualCheckError
                            )
                        }
                    }
                }
            } finally {
                checkMutex.unlock()
            }
        }
    }

    private fun maybeAutoPresentSheet(info: AppUpdateInfo) {
        _state.update { cur ->
            val canShow = !cur.hasActiveDownloadOrInstall &&
                !AppUpdater.isSameVersion(info.latestVersion, cur.dismissedVersion) &&
                !AppUpdater.isSameVersion(info.latestVersion, lastAutoPresentedVersion)
            if (canShow) {
                lastAutoPresentedVersion = info.latestVersion
                cur.copy(isSheetVisible = true)
            } else {
                cur
            }
        }
    }

    fun openUpdateSheet() {
        if (_state.value.availableUpdate != null) {
            _state.update { it.copy(isSheetVisible = true) }
        }
    }

    fun dismissUpdateSheetLater(context: Context) {
        val version = _state.value.availableUpdate?.latestVersion
        if (!version.isNullOrBlank()) {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_DISMISSED_VERSION, version)
                .apply()
            lastAutoPresentedVersion = version
        }
        _state.update {
            it.copy(
                isSheetVisible = false,
                dismissedVersion = version ?: it.dismissedVersion
            )
        }
    }

    fun closeUpdateSheetOnly() {
        _state.update { it.copy(isSheetVisible = false) }
    }

    fun startDownload(context: Context, info: AppUpdateInfo) {
        val apkUrl = info.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            _state.update { it.copy(isSheetVisible = false) }
            return
        }
        // Prevent duplicate simultaneous downloads for the same release.
        if (downloadJob?.isActive == true) {
            _state.update { it.copy(isSheetVisible = false) }
            return
        }

        val app = context.applicationContext
        _state.update {
            it.copy(
                isSheetVisible = false,
                downloadState = UpdateDownloadState.Downloading(
                    info = info,
                    progress = UpdateDownloadProgress(0L, info.apkSizeBytes, 0L)
                )
            )
        }

        downloadJob = scope.launch {
            try {
                val downloadResult = AppUpdater.downloadUpdateApkParallel(
                    context = app,
                    apkUrl = apkUrl,
                    targetVersion = info.latestVersion,
                    expectedSizeBytes = info.apkSizeBytes,
                    onProgress = { progress ->
                        _state.update { cur ->
                            if (cur.downloadState is UpdateDownloadState.Downloading) {
                                cur.copy(downloadState = UpdateDownloadState.Downloading(info, progress))
                            } else {
                                cur
                            }
                        }
                    }
                )
                currentCoroutineContext().ensureActive()

                val apkFile = downloadResult.getOrElse { err ->
                    _state.update {
                        it.copy(
                            downloadState = UpdateDownloadState.Failed(
                                info = info,
                                message = err.message ?: "Download failed. Please retry.",
                                canRetry = true
                            )
                        )
                    }
                    return@launch
                }

                _state.update { it.copy(downloadState = UpdateDownloadState.Verifying(info)) }
                val verifyResult = AppUpdater.verifyApkIntegrity(
                    context = app,
                    apkFile = apkFile,
                    expectedSha256Hex = info.apkSha256,
                    expectedSizeBytes = info.apkSizeBytes
                )
                if (verifyResult.isFailure) {
                    runCatching { apkFile.delete() }
                    val msg = verifyResult.exceptionOrNull()?.message ?: "Update verification failed."
                    _state.update {
                        it.copy(
                            downloadState = UpdateDownloadState.Failed(
                                info = info,
                                message = msg,
                                canRetry = true
                            )
                        )
                    }
                    return@launch
                }

                withContext(Dispatchers.Main) {
                    when (val launched = AppUpdater.launchApkInstallerDetailed(app, apkFile)) {
                        AppUpdater.LaunchInstallerResult.Launched -> {
                            _state.update {
                                it.copy(downloadState = UpdateDownloadState.ReadyToInstall(info, apkFile))
                            }
                        }
                        AppUpdater.LaunchInstallerResult.NeedsPermission -> {
                            _state.update {
                                it.copy(downloadState = UpdateDownloadState.NeedsInstallPermission(info, apkFile))
                            }
                        }
                        is AppUpdater.LaunchInstallerResult.Failed -> {
                            _state.update {
                                it.copy(downloadState = UpdateDownloadState.Failed(info, launched.message, canRetry = false))
                            }
                        }
                    }
                }
            } catch (_: CancellationException) {
                _state.update { it.copy(downloadState = UpdateDownloadState.Idle) }
            } catch (err: Exception) {
                CrashDiagnosticsLogger.logError("Updater", "Unexpected update download error", err)
                _state.update {
                    it.copy(
                        downloadState = UpdateDownloadState.Failed(
                            info = info,
                            message = err.message ?: "Update download failed.",
                            canRetry = true
                        )
                    )
                }
            } finally {
                downloadJob = null
            }
        }
    }

    fun installDownloadedApk(context: Context) {
        val ds = _state.value.downloadState
        val (info, apkFile) = when (ds) {
            is UpdateDownloadState.ReadyToInstall -> ds.info to ds.apkFile
            is UpdateDownloadState.NeedsInstallPermission -> ds.info to ds.apkFile
            else -> return
        }
        val app = context.applicationContext
        if (!apkFile.exists()) {
            _state.update {
                it.copy(downloadState = UpdateDownloadState.Failed(info, "Downloaded APK is missing. Please retry."))
            }
            return
        }
        when (val launched = AppUpdater.launchApkInstallerDetailed(app, apkFile)) {
            AppUpdater.LaunchInstallerResult.Launched -> {
                _state.update { it.copy(downloadState = UpdateDownloadState.ReadyToInstall(info, apkFile)) }
            }
            AppUpdater.LaunchInstallerResult.NeedsPermission -> {
                _state.update { it.copy(downloadState = UpdateDownloadState.NeedsInstallPermission(info, apkFile)) }
                AppUpdater.openInstallUnknownAppsSettings(app)
            }
            is AppUpdater.LaunchInstallerResult.Failed -> {
                _state.update { it.copy(downloadState = UpdateDownloadState.Failed(info, launched.message, canRetry = false)) }
            }
        }
    }

    fun cancelOrClearDownload(context: Context) {
        downloadJob?.cancel()
        downloadJob = null
        val app = context.applicationContext
        scope.launch {
            AppUpdater.cleanupStaleFiles(app, keepFile = null)
        }
        _state.update { it.copy(downloadState = UpdateDownloadState.Idle) }
    }

    internal fun resetForTests() {
        downloadJob?.cancel()
        downloadJob = null
        lastAutoPresentedVersion = null
        _state.value = AppUpdateUiState()
    }
}
