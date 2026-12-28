package app.breeze.browser.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

const val BREEZE_RELEASES_API_URL =
    "https://api.github.com/repos/thegoatvishy-art/Breeze_browser/releases/latest"
const val BREEZE_REPO_HTML_URL =
    "https://github.com/thegoatvishy-art/Breeze_browser"
const val BREEZE_BUY_ME_COFFEE_URL = "https://buymeacoffee.com/thegoatvishy"
const val BREEZE_UPI_ID = "thegoatvishy@ybl"
const val BREEZE_TELEGRAM_URL = "https://t.me/Breeze_browser"
const val BREEZE_GITHUB_PROFILE_URL = "https://github.com/thegoatvishy-art"

@Immutable
data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val tag: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?
)

sealed interface AppUpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : AppUpdateCheckResult
    data class UpToDate(val currentVersion: String) : AppUpdateCheckResult
    data class Unavailable(val message: String) : AppUpdateCheckResult
}

data class UpdateDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long
)

object AppUpdater {

    private const val MAX_API_RESPONSE_CHARS = 1024 * 1024
    private const val MAX_REDIRECTS = 6
    private val TRUSTED_UPDATE_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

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

    private fun openVerifiedConnection(
        initialUrl: String,
        method: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        rangeHeader: String? = null,
        acceptHeader: String? = null
    ): Pair<HttpURLConnection, String> {
        var currentUrl = initialUrl.trim()
        for (hop in 0..MAX_REDIRECTS) {
            if (!isTrustedUpdateUrl(currentUrl)) {
                throw SecurityException("Untrusted update URL rejected")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("User-Agent", "BreezeBrowser-Android")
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
                currentUrl = URI(currentUrl).resolve(loc).toString()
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

    suspend fun checkLatestRelease(context: Context): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        val localVersion = currentVersionName(context)
        var conn: HttpURLConnection? = null
        try {
            val (openedConn, _) = openVerifiedConnection(
                initialUrl = BREEZE_RELEASES_API_URL,
                method = "GET",
                connectTimeoutMs = 6000,
                readTimeoutMs = 6000,
                acceptHeader = "application/vnd.github+json"
            )
            conn = openedConn
            val code = conn.responseCode
            if (code == 404) {
                return@withContext AppUpdateCheckResult.Unavailable(
                    "No published releases found yet (current: v$localVersion)."
                )
            }
            if (code !in 200..299) {
                return@withContext AppUpdateCheckResult.Unavailable(
                    "Update check unavailable (HTTP $code)."
                )
            }
            val body = conn.inputStream.bufferedReader().use {
                BoundedStreamReader.readText(it, MAX_API_RESPONSE_CHARS, truncateIfExceeded = false)
            } ?: return@withContext AppUpdateCheckResult.Unavailable("Update response was unexpectedly large.")
            val json = JSONObject(body)
            val tag = json.optString("tag_name").trim()
            val htmlUrl = json.optString("html_url").ifBlank { BREEZE_REPO_HTML_URL }
            val notes = json.optString("body").trim()
            val apkUrl = pickBestApkAssetUrl(json)

            val cleanRemote = tag.removePrefix("v").removePrefix("V")
            val cleanLocal = localVersion.removePrefix("v").removePrefix("V")
            if (tag.isNotBlank() && isNewerVersion(cleanRemote, cleanLocal)) {
                AppUpdateCheckResult.Available(
                    AppUpdateInfo(
                        currentVersion = cleanLocal,
                        latestVersion = cleanRemote,
                        tag = tag,
                        releaseNotes = notes.ifBlank { "Performance improvements and bug fixes." },
                        releaseUrl = htmlUrl,
                        apkDownloadUrl = apkUrl
                    )
                )
            } else {
                AppUpdateCheckResult.UpToDate(localVersion)
            }
        } catch (_: Exception) {
            AppUpdateCheckResult.Unavailable("Couldn't reach GitHub right now. Check your connection.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun pickBestApkAssetUrl(releaseJson: JSONObject): String? {
        val assets = releaseJson.optJSONArray("assets") ?: return null
        var fallbackApk: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").lowercase()
            val url = asset.optString("browser_download_url")
            if (!name.endsWith(".apk") || url.isBlank() || !isTrustedUpdateUrl(url)) continue
            if (name.contains("arm64")) return url
            if (fallbackApk == null) fallbackApk = url
        }
        return fallbackApk
    }

    /**
     * Downloads the release APK using parallel HTTP Range requests for faster updates.
     * Gracefully falls back to single-stream download if the server doesn't advertise byte ranges.
     */
    suspend fun downloadUpdateApkParallel(
        context: Context,
        apkUrl: String,
        parallelParts: Int = 6,
        onProgress: (UpdateDownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean stale APKs before starting a new download
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk") || file.name.endsWith(".part")) {
                runCatching { file.delete() }
            }
        }
        val outFile = File(updatesDir, "breeze-update.apk")

        try {
            val probe = probeRemoteFile(apkUrl)
            val totalBytes = probe.contentLength
            val supportsRanges = probe.acceptRanges && totalBytes > 512 * 1024L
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

            if (supportsRanges) {
                val parts = parallelParts.coerceIn(2, 8)
                RandomAccessFile(outFile, "rw").use { it.setLength(totalBytes) }
                val chunkSize = totalBytes / parts
                coroutineScope {
                    val jobs = (0 until parts).map { idx ->
                        val start = idx * chunkSize
                        val end = if (idx == parts - 1) totalBytes - 1 else (start + chunkSize - 1)
                        async(Dispatchers.IO) {
                            downloadRangeIntoFile(
                                url = resolvedUrl,
                                file = outFile,
                                startByte = start,
                                endByte = end,
                                onBytes = { delta ->
                                    downloadedCounter.addAndGet(delta)
                                    reportProgress(false)
                                }
                            )
                        }
                    }
                    jobs.awaitAll()
                }
            } else {
                downloadSingleStream(
                    url = resolvedUrl,
                    file = outFile,
                    onBytes = { delta ->
                        downloadedCounter.addAndGet(delta)
                        reportProgress(false)
                    }
                )
            }

            reportProgress(force = true)
            if (!outFile.exists() || outFile.length() < 10_000L) {
                return@withContext Result.failure(IllegalStateException("Downloaded update file is incomplete."))
            }
            Result.success(outFile)
        } catch (e: Exception) {
            runCatching { outFile.delete() }
            Result.failure(e)
        }
    }

    private data class RemoteProbe(val finalUrl: String, val contentLength: Long, val acceptRanges: Boolean)

    private fun probeRemoteFile(url: String): RemoteProbe {
        var conn: HttpURLConnection? = null
        return try {
            val (openedConn, finalUrl) = openVerifiedConnection(
                initialUrl = url,
                method = "HEAD",
                connectTimeoutMs = 10_000,
                readTimeoutMs = 10_000
            )
            conn = openedConn
            val code = conn.responseCode
            val len = conn.contentLengthLong
            val ranges = conn.getHeaderField("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
            if (code in 200..299 && len > 0L) {
                RemoteProbe(finalUrl, len, ranges)
            } else {
                RemoteProbe(finalUrl, -1L, false)
            }
        } catch (_: Exception) {
            RemoteProbe(url, -1L, false)
        } finally {
            conn?.disconnect()
        }
    }

    private fun downloadRangeIntoFile(
        url: String,
        file: File,
        startByte: Long,
        endByte: Long,
        onBytes: (Long) -> Unit
    ) {
        var conn: HttpURLConnection? = null
        try {
            val (openedConn, _) = openVerifiedConnection(
                initialUrl = url,
                method = "GET",
                connectTimeoutMs = 12_000,
                readTimeoutMs = 20_000,
                rangeHeader = "bytes=$startByte-$endByte"
            )
            conn = openedConn
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_PARTIAL) {
                throw IllegalStateException("Server did not honor HTTP 206 partial range (got HTTP $code)")
            }
            conn.inputStream.use { input ->
                RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(startByte)
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        raf.write(buffer, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        } finally {
            conn?.disconnect()
        }
    }

    private fun downloadSingleStream(
        url: String,
        file: File,
        onBytes: (Long) -> Unit
    ) {
        var conn: HttpURLConnection? = null
        try {
            val (openedConn, _) = openVerifiedConnection(
                initialUrl = url,
                method = "GET",
                connectTimeoutMs = 12_000,
                readTimeoutMs = 25_000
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
                        out.write(buffer, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Launches Android's native package installer for the downloaded APK.
     * Returns false (and opens Unknown Sources settings) if install permission isn't granted yet.
     */
    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        val updatesDir = File(context.cacheDir, "updates")
        val insideUpdatesDir = runCatching {
            val root = updatesDir.canonicalPath
            val prefix = if (root.endsWith(File.separator)) root else root + File.separator
            apkFile.isFile && apkFile.canonicalPath.startsWith(prefix)
        }.getOrDefault(false)
        if (!insideUpdatesDir) {
            return false
        }
        val archiveInfo = runCatching {
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
        }.getOrNull()
        if (archiveInfo != null && archiveInfo.packageName != context.packageName) {
            runCatching { apkFile.delete() }
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(permIntent) }
            return false
        }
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
        return true
    }

    fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val lParts = local.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val mb = bytesPerSec / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format("%.2f MB/s", mb)
        else String.format("%.0f KB/s", bytesPerSec / 1024.0)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format("%.1f MB", mb)
        else String.format("%.0f KB", bytes / 1024.0)
    }
}

@Composable
fun UpdateAvailableDialog(
    info: AppUpdateInfo,
    isDownloading: Boolean,
    progress: UpdateDownloadProgress?,
    errorMessage: String?,
    onUpdateLater: () -> Unit,
    onUpdateNow: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isDownloading) onUpdateLater() },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Update available",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "Breeze Browser",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Current version",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "v${info.currentVersion}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Text(
                            text = "→",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "New version",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "v${info.latestVersion}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "New Changes",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        Text(
                            text = info.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }

                if (isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val total = progress?.totalBytes ?: 0L
                        val done = progress?.downloadedBytes ?: 0L
                        val fraction = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                        if (fraction != null) {
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (total > 0L) {
                                    "${AppUpdater.formatBytes(done)} / ${AppUpdater.formatBytes(total)}"
                                } else {
                                    AppUpdater.formatBytes(done)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = AppUpdater.formatSpeed(progress?.speedBytesPerSec ?: 0L),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onUpdateLater,
                enabled = !isDownloading,
                shape = CircleShape
            ) {
                Text("Update Later")
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateNow,
                enabled = !isDownloading,
                shape = CircleShape
            ) {
                Text(if (isDownloading) "Downloading…" else "Update")
            }
        }
    )
}
