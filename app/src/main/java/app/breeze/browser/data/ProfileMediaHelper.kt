package app.breeze.browser.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Persists user-selected profile display pictures (DPs) and home wallpapers into app-private
 * storage using downsampled JPEGs, keeping memory usage and APK/storage footprint tiny.
 */
object ProfileMediaHelper {

    private fun profilesDir(context: Context): File =
        File(context.filesDir, "profiles").apply { if (!exists()) mkdirs() }

    suspend fun saveProfileDp(context: Context, profileId: String, sourceUri: Uri): String? =
        saveScaledJpeg(
            context = context,
            sourceUri = sourceUri,
            targetFile = File(profilesDir(context), "dp_${sanitize(profileId)}_${System.currentTimeMillis()}.jpg"),
            maxDimension = 512,
            quality = 88,
            prefixToDelete = "dp_${sanitize(profileId)}_"
        )

    suspend fun saveProfileWallpaper(context: Context, profileId: String, sourceUri: Uri): String? =
        saveScaledJpeg(
            context = context,
            sourceUri = sourceUri,
            targetFile = File(profilesDir(context), "bg_${sanitize(profileId)}_${System.currentTimeMillis()}.jpg"),
            maxDimension = 1440,
            quality = 82,
            prefixToDelete = "bg_${sanitize(profileId)}_"
        )

    fun deleteFileQuietly(path: String) {
        if (path.isBlank()) return
        try {
            File(path).takeIf { it.exists() }?.delete()
        } catch (_: Exception) {}
    }

    fun deleteAllMediaForProfile(context: Context, profileId: String) {
        val dir = profilesDir(context)
        val safe = sanitize(profileId)
        try {
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith("dp_${safe}_") || f.name.startsWith("bg_${safe}_")) {
                    f.delete()
                }
            }
        } catch (_: Exception) {}
    }

    suspend fun decodeBitmap(path: String, reqSizePx: Int): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        val file = File(path)
        if (!file.exists()) return@withContext null
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqSizePx, reqSizePx)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun saveScaledJpeg(
        context: Context,
        sourceUri: Uri,
        targetFile: File,
        maxDimension: Int,
        quality: Int,
        prefixToDelete: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext null

            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val scaled = scaleDownIfNeeded(decoded, maxDimension)

            // Clean old versions for this profile so storage stays clean
            targetFile.parentFile?.listFiles()?.forEach { f ->
                if (f.name.startsWith(prefixToDelete) && f.absolutePath != targetFile.absolutePath) {
                    f.delete()
                }
            }

            FileOutputStream(targetFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            targetFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val matrix = Matrix().apply { postScale(ratio, ratio) }
        return Bitmap.createBitmap(src, 0, 0, w, h, matrix, true)
    }

    private fun computeInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (rawH > reqH || rawW > reqW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun sanitize(id: String): String =
        id.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
}
