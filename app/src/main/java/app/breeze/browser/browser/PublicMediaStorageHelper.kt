package app.breeze.browser.browser

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class PublishedDownloadResult(
    val uri: Uri,
    val filePath: String,
    val displayLocation: String,
    val displayName: String,
    val sizeBytes: Long
)

/**
 * Publishes finished downloads and screenshots into the device's shared public storage
 * (`Download/` and `Pictures/Screenshots/`) so they appear immediately in File Manager,
 * Gallery, and Video Player apps.
 *
 * - On Android 10+ (API 29+): uses MediaStore (zero runtime permissions required).
 * - On Android 8–9 (API 26–28): uses public directories + MediaScannerConnection,
 *   requiring `WRITE_EXTERNAL_STORAGE` (maxSdkVersion="28").
 */
object PublicMediaStorageHelper {
    const val DEFAULT_PUBLIC_DOWNLOADS_PATH = "/storage/emulated/0/Download"
    private const val LEGACY_DEFAULT_SUBFOLDER_PATH = "/storage/emulated/0/Download/Breeze"
    private const val COPY_BUFFER_BYTES = 64 * 1024

    /**
     * Returns true only on Android 8–9 (API 26–28) when `WRITE_EXTERNAL_STORAGE` is not yet granted.
     * On Android 10+ (API 29+), MediaStore writes directly to public folders without any permission.
     */
    fun needsLegacyWritePermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) != PackageManager.PERMISSION_GRANTED
    }

    /**
     * Resolves the MediaStore `RELATIVE_PATH` under `Download/` for a requested download path.
     * The default path (and legacy `Download/Breeze` default) maps straight to the main `Download/`
     * folder so files are immediately visible at the top level of the phone's Downloads folder.
     */
    fun resolveDownloadRelativePath(requestedPath: String): String {
        val trimmed = requestedPath.trim().trimEnd('/')
        if (trimmed.isBlank() ||
            trimmed.equals(DEFAULT_PUBLIC_DOWNLOADS_PATH, ignoreCase = true) ||
            trimmed.equals(LEGACY_DEFAULT_SUBFOLDER_PATH, ignoreCase = true)
        ) {
            return Environment.DIRECTORY_DOWNLOADS
        }

        val prefix = "$DEFAULT_PUBLIC_DOWNLOADS_PATH/"
        return if (trimmed.startsWith(prefix, ignoreCase = true)) {
            val rawSegments = trimmed.substring(prefix.length).split('/')
            if (rawSegments.any { it.trim() == ".." }) {
                return Environment.DIRECTORY_DOWNLOADS
            }
            val sub = rawSegments
                .map { it.trim().replace(Regex("""[\\:*?"<>|]"""), "_") }
                .filter { it.isNotBlank() && it != "." }
                .joinToString("/")
            if (sub.isNotBlank()) "${Environment.DIRECTORY_DOWNLOADS}/$sub" else Environment.DIRECTORY_DOWNLOADS
        } else {
            Environment.DIRECTORY_DOWNLOADS
        }
    }

    /**
     * Human-readable folder label matching [resolveDownloadRelativePath].
     */
    fun formatDownloadDisplayLocation(relativePath: String): String {
        val cleaned = relativePath.trim().trim('/')
        return if (cleaned.equals(Environment.DIRECTORY_DOWNLOADS, ignoreCase = true) || cleaned.isBlank()) {
            "Downloads"
        } else {
            cleaned.replaceFirst(Regex("^Download", RegexOption.IGNORE_CASE), "Downloads")
        }
    }

    /**
     * Copies a completed staged download file into the phone's main public `Downloads` folder
     * (or chosen `Download/...` subfolder), triggers visibility in File Manager & Gallery,
     * and deletes the private staging file once the public copy succeeds.
     */
    suspend fun publishDownloadToPublicDownloads(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        requestedPath: String = DEFAULT_PUBLIC_DOWNLOADS_PATH
    ): Result<PublishedDownloadResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.isFile) { "Staged download file does not exist" }
            val safeName = MultiPartDownloader.sanitizeFileName(displayName.ifBlank { sourceFile.name })
            val resolvedMime = mimeType
                .takeIf { it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true) }
                ?: MultiPartDownloader.mimeTypeForExtension(sourceFile.extension.ifBlank { safeName.substringAfterLast('.', "") })
            val relativePath = resolveDownloadRelativePath(requestedPath)
            val displayLocation = formatDownloadDisplayLocation(relativePath)
            val expectedBytes = sourceFile.length()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val candidates = listOf(relativePath, Environment.DIRECTORY_DOWNLOADS).distinct()
                var lastError: Throwable? = null
                for (targetRelPath in candidates) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, resolvedMime.ifBlank { "application/octet-stream" })
                        put(MediaStore.Downloads.RELATIVE_PATH, targetRelPath)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = try {
                        resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    } catch (err: Throwable) {
                        lastError = err
                        continue
                    } ?: continue

                    try {
                        resolver.openOutputStream(uri, "w")?.use { output ->
                            FileInputStream(sourceFile).use { input ->
                                val buffer = ByteArray(COPY_BUFFER_BYTES)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                }
                                output.flush()
                            }
                        } ?: throw IllegalStateException("Could not open Downloads output stream")

                        val clearPending = ContentValues().apply {
                            put(MediaStore.Downloads.IS_PENDING, 0)
                        }
                        resolver.update(uri, clearPending, null, null)

                        // Delete internal staging copy only after public MediaStore commit succeeds.
                        runCatching { sourceFile.delete() }

                        return@runCatching PublishedDownloadResult(
                            uri = uri,
                            filePath = uri.toString(),
                            displayLocation = formatDownloadDisplayLocation(targetRelPath),
                            displayName = safeName,
                            sizeBytes = expectedBytes
                        )
                    } catch (err: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }
                        lastError = err
                    }
                }
                throw lastError ?: IllegalStateException("Could not save file to public Downloads folder")
            } else {
                if (needsLegacyWritePermission(context)) {
                    throw SecurityException("Storage permission is required to save downloads to Downloads folder")
                }
                @Suppress("DEPRECATION")
                val rootDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val sub = relativePath
                    .removePrefix(Environment.DIRECTORY_DOWNLOADS)
                    .trim('/')
                val targetDir = if (sub.isNotBlank()) File(rootDownloads, sub) else rootDownloads
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    throw IllegalStateException("Could not access public Downloads folder")
                }
                val destFile = resolveUniquePublicFile(targetDir, safeName)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(destFile, false).use { output ->
                        val buffer = ByteArray(COPY_BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                        runCatching { output.fd.sync() }
                    }
                }
                if (destFile.length() != expectedBytes) {
                    runCatching { destFile.delete() }
                    throw IllegalStateException("Failed to verify copied download in Downloads folder")
                }
                runCatching {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(destFile.absolutePath),
                        arrayOf(resolvedMime),
                        null
                    )
                }
                runCatching { sourceFile.delete() }
                PublishedDownloadResult(
                    uri = Uri.fromFile(destFile),
                    filePath = destFile.absolutePath,
                    displayLocation = displayLocation,
                    displayName = destFile.name,
                    sizeBytes = destFile.length()
                )
            }
        }
    }

    /**
     * Builds an [Intent.ACTION_VIEW] that works for both `content://` MediaStore URIs and
     * app/public filesystem paths (via FileProvider when needed).
     */
    fun buildOpenDownloadIntent(
        context: Context,
        filePath: String,
        mimeType: String,
        fileExt: String
    ): Intent? {
        val trimmed = filePath.trim()
        if (trimmed.isBlank()) return null
        val uri = when {
            trimmed.startsWith("content://") -> Uri.parse(trimmed)
            trimmed.startsWith("/") -> {
                val localFile = File(trimmed)
                if (!localFile.isFile) return null
                runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
                }.getOrElse {
                    return null
                }
            }
            else -> return null
        }
        val resolvedMime = mimeType
            .takeIf { it.isNotBlank() && !it.equals("application/octet-stream", ignoreCase = true) }
            ?: MultiPartDownloader.mimeTypeForExtension(fileExt.ifBlank { trimmed.substringAfterLast('.', "") })
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, resolvedMime.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun resolveUniquePublicFile(dir: File, desiredName: String): File {
        val safeName = MultiPartDownloader.sanitizeFileName(desiredName)
        var candidate = File(dir, safeName)
        if (!candidate.exists()) return candidate
        val base = safeName.substringBeforeLast('.', safeName)
        val ext = safeName.substringAfterLast('.', "").let { if (it == safeName) "" else ".$it" }
        var idx = 1
        while (idx < 1000) {
            candidate = File(dir, "$base ($idx)$ext")
            if (!candidate.exists()) return candidate
            idx++
        }
        return File(dir, "${base}_${System.currentTimeMillis()}$ext")
    }
}
