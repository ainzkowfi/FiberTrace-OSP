package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Kotlin codec for storing ordered offline photo filenames in a Room text column.
 */
object PhotoAttachmentCodec {
    private val SAFE_NAME_REGEX = Regex("^[A-Za-z0-9._-]+$")

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split('|')
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.contains("..") && SAFE_NAME_REGEX.matches(it) }
            .distinct()
            .toList()
    }

    fun encode(photoIds: List<String>): String {
        return photoIds.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.contains("..") && SAFE_NAME_REGEX.matches(it) }
            .distinct()
            .joinToString("|")
    }

    fun append(existingRaw: String?, newIds: List<String>): String {
        return encode(decode(existingRaw) + newIds)
    }

    fun remove(existingRaw: String?, removeId: String): String {
        return encode(decode(existingRaw).filterNot { it == removeId })
    }
}

/**
 * Offline-only private storage helper for pin and repair field photos.
 * Imports picked or camera-captured photos into app-private filesDir/field_photos/
 * with EXIF auto-rotation and max-1600px JPEG downscaling so images stay crisp offline.
 */
object OfflinePhotoStorage {

    private const val FIELD_PHOTOS_DIR = "field_photos"
    private const val CAMERA_TEMP_DIR = "camera_temp"

    fun photoDir(context: Context): File {
        return File(context.filesDir, FIELD_PHOTOS_DIR).apply { mkdirs() }
    }

    fun resolvePhotoFile(context: Context, photoId: String): File? {
        val clean = photoId.trim()
        if (clean.isEmpty() || clean.contains('/') || clean.contains('\\') || clean.contains("..")) {
            return null
        }
        return File(photoDir(context), clean)
    }

    fun photoExists(context: Context, photoId: String): Boolean {
        val file = resolvePhotoFile(context, photoId) ?: return false
        return file.exists() && file.length() > 0L
    }

    fun createTempCameraCapture(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, CAMERA_TEMP_DIR).apply { mkdirs() }
        val file = File(dir, "capture_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }

    fun importImageFromUri(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = 1600
    ): String? {
        return runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val orientation = resolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            persistProcessedBitmap(context, decoded, orientation, maxDimensionPx)
        }.getOrNull()
    }

    fun importCapturedCameraFile(
        context: Context,
        tempFile: File,
        maxDimensionPx: Int = 1600
    ): String? {
        if (!tempFile.exists() || tempFile.length() == 0L) {
            tempFile.delete()
            return null
        }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val orientation = runCatching {
                ExifInterface(tempFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts) ?: return null
            persistProcessedBitmap(context, decoded, orientation, maxDimensionPx)
        } finally {
            tempFile.delete()
        }
    }

    fun decodeBitmap(
        context: Context,
        photoId: String,
        maxDimensionPx: Int
    ): Bitmap? {
        val file = resolvePhotoFile(context, photoId) ?: return null
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun deletePhotoFile(context: Context, photoId: String) {
        val file = resolvePhotoFile(context, photoId) ?: return
        if (file.exists()) {
            file.delete()
        }
    }

    private fun persistProcessedBitmap(
        context: Context,
        decoded: Bitmap,
        orientation: Int,
        maxDimensionPx: Int
    ): String {
        val oriented = applyExifOrientation(decoded, orientation)
        val scaled = scaleDownIfNeeded(oriented, maxDimensionPx)
        val photoId = "osp_${UUID.randomUUID()}.jpg"
        val destFile = File(photoDir(context), photoId)
        FileOutputStream(destFile).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 84, out)
        }
        if (scaled !== oriented) scaled.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()
        return photoId
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        val largest = max(width, height)
        while (largest / (sample * 2) >= maxDim) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimensionPx: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDimensionPx) return bitmap
        val ratio = maxDimensionPx.toFloat() / maxSide.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
