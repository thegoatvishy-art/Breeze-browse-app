package app.breeze.browser.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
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
        var decoded: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    val source = ImageDecoder.createSource(context.contentResolver, sourceUri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = true
                        val w = info.size.width
                        val h = info.size.height
                        if (w > 0 && h > 0 && (w > maxDimension || h > maxDimension)) {
                            val ratio = maxDimension.toFloat() / maxOf(w, h).toFloat()
                            decoder.setTargetSize(
                                (w * ratio).toInt().coerceAtLeast(1),
                                (h * ratio).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                }.getOrNull()
            } else null

            if (decoded == null) {
                decoded = decodeViaTempCopy(context, sourceUri, maxDimension)
            }
            val srcBitmap = decoded ?: return@withContext null
            scaled = scaleDownIfNeeded(srcBitmap, maxDimension)

            // Clean old versions for this profile so storage stays clean
            targetFile.parentFile?.listFiles()?.forEach { f ->
                if (f.name.startsWith(prefixToDelete) && f.absolutePath != targetFile.absolutePath) {
                    f.delete()
                }
            }

            FileOutputStream(targetFile).use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                    return@withContext null
                }
            }
            targetFile.absolutePath
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        } finally {
            if (scaled != null && scaled !== decoded) scaled.recycle()
            decoded?.recycle()
        }
    }

    private fun decodeViaTempCopy(context: Context, sourceUri: Uri, maxDimension: Int): Bitmap? {
        val tempFile = File(context.cacheDir, "profile_pick_${System.currentTimeMillis()}.tmp")
        return try {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            if (!tempFile.exists() || tempFile.length() <= 0L) return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension, maxDimension)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts) ?: return null
            applyExifOrientation(raw, tempFile.absolutePath)
        } catch (_: Exception) {
            null
        } finally {
            try {
                if (tempFile.exists()) tempFile.delete()
            } catch (_: Exception) {}
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, path: String): Bitmap {
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } catch (_: Exception) {
            bitmap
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
