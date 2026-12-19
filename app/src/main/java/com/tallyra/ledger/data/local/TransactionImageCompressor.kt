package com.tallyra.ledger.data.local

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
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

class ImageTooLargeException(val byteSize: Int, val maxBytes: Int) :
    IllegalArgumentException("Compressed image ($byteSize bytes) exceeds the ${maxBytes / 1000} KB limit.")

class ImageDecodeException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

data class CompressedTransactionImage(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val mimeType: String = TransactionImageEntity.MIME_WEBP
) {
    val byteSize: Int get() = bytes.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CompressedTransactionImage) return false
        return bytes.contentEquals(other.bytes) &&
            width == other.width &&
            height == other.height &&
            mimeType == other.mimeType
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + mimeType.hashCode()
        return result
    }
}

/**
 * Memory-friendly image compression pipeline targeting small WebP BLOBs in
 * pocket_ledger_local.db, safely below Android's 2 MB SQLite CursorWindow limit.
 */
object TransactionImageCompressor {
    const val PRIMARY_MAX_EDGE = 960
    const val PRIMARY_QUALITY = 60
    const val RETRY_THRESHOLD_BYTES = 250_000
    const val FALLBACK_MAX_EDGE = 720
    const val FALLBACK_QUALITY = 40
    const val MAX_BYTE_SIZE = TransactionImageEntity.MAX_BYTE_SIZE
    const val CAMERA_CACHE_DIR = "camera"

    fun computeTargetDimensions(srcWidth: Int, srcHeight: Int, maxEdge: Int): Pair<Int, Int> {
        if (srcWidth <= 0 || srcHeight <= 0) {
            throw ImageDecodeException("Image has invalid dimensions ($srcWidth x $srcHeight).")
        }
        val largest = max(srcWidth, srcHeight)
        if (largest <= maxEdge) return srcWidth to srcHeight
        val scale = maxEdge.toDouble() / largest.toDouble()
        val w = (srcWidth * scale).roundToInt().coerceAtLeast(1)
        val h = (srcHeight * scale).roundToInt().coerceAtLeast(1)
        return w to h
    }

    fun validateByteSize(byteSize: Int, maxBytes: Int = MAX_BYTE_SIZE) {
        if (byteSize > maxBytes) {
            throw ImageTooLargeException(byteSize, maxBytes)
        }
    }

    fun createTempCameraFile(context: Context): File {
        val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
        return File(dir, "receipt_${UUID.randomUUID()}.jpg")
    }

    fun deleteTempCameraFile(context: Context, filePath: String?) {
        if (filePath.isNullOrBlank()) return
        runCatching {
            val cameraRoot = File(context.cacheDir, CAMERA_CACHE_DIR).canonicalFile
            val target = File(filePath).canonicalFile
            if (target.path.startsWith(cameraRoot.path) && target.exists()) {
                target.delete()
            }
        }
    }

    suspend fun compressFromUri(
        context: Context,
        uri: Uri,
        tempFilePathToDelete: String? = null
    ): CompressedTransactionImage = withContext(Dispatchers.IO) {
        try {
            val primary = decodeAndScale(context, uri, PRIMARY_MAX_EDGE)
            val primaryResult = try {
                encodeWebp(primary, PRIMARY_QUALITY)
            } finally {
                if (!primary.isRecycled) primary.recycle()
            }

            val finalResult = if (primaryResult.byteSize > RETRY_THRESHOLD_BYTES) {
                val fallback = decodeAndScale(context, uri, FALLBACK_MAX_EDGE)
                try {
                    encodeWebp(fallback, FALLBACK_QUALITY)
                } finally {
                    if (!fallback.isRecycled) fallback.recycle()
                }
            } else {
                primaryResult
            }

            validateByteSize(finalResult.byteSize, MAX_BYTE_SIZE)
            finalResult
        } finally {
            deleteTempCameraFile(context, tempFilePathToDelete)
        }
    }

    internal fun compressBitmap(bitmap: Bitmap): CompressedTransactionImage {
        val primary = scaleDownIfNeeded(bitmap, PRIMARY_MAX_EDGE)
        val primaryResult = try {
            encodeWebp(primary, PRIMARY_QUALITY)
        } finally {
            if (primary !== bitmap && !primary.isRecycled) primary.recycle()
        }

        val finalResult = if (primaryResult.byteSize > RETRY_THRESHOLD_BYTES) {
            val fallback = scaleDownIfNeeded(bitmap, FALLBACK_MAX_EDGE)
            try {
                encodeWebp(fallback, FALLBACK_QUALITY)
            } finally {
                if (fallback !== bitmap && !fallback.isRecycled) fallback.recycle()
            }
        } else {
            primaryResult
        }

        validateByteSize(finalResult.byteSize, MAX_BYTE_SIZE)
        return finalResult
    }

    private fun decodeAndScale(context: Context, uri: Uri, maxEdge: Int): Bitmap {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (tw, th) = computeTargetDimensions(info.size.width, info.size.height, maxEdge)
                    decoder.setTargetSize(tw, th)
                }
            } else {
                decodeLegacyWithExif(context, uri, maxEdge)
            }
        } catch (e: ImageDecodeException) {
            throw e
        } catch (e: Exception) {
            throw ImageDecodeException("Unable to read selected image.", e)
        }
    }

    private fun decodeLegacyWithExif(context: Context, uri: Uri, maxEdge: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw ImageDecodeException("Could not open image stream.")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw ImageDecodeException("Selected file is not a valid image.")
        }

        var inSampleSize = 1
        val largest = max(bounds.outWidth, bounds.outHeight)
        while ((largest / inSampleSize) > maxEdge * 2) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw ImageDecodeException("Failed to decode image.")

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotated = applyExifRotation(decoded, orientation)
        if (rotated !== decoded && !decoded.isRecycled) decoded.recycle()

        val scaled = scaleDownIfNeeded(rotated, maxEdge)
        if (scaled !== rotated && !rotated.isRecycled) rotated.recycle()
        return scaled
    }

    private fun applyExifRotation(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val (tw, th) = computeTargetDimensions(bitmap.width, bitmap.height, maxEdge)
        if (tw == bitmap.width && th == bitmap.height) return bitmap
        return Bitmap.createScaledBitmap(bitmap, tw, th, true)
    }

    @Suppress("DEPRECATION")
    private fun encodeWebp(bitmap: Bitmap, quality: Int): CompressedTransactionImage {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        val out = ByteArrayOutputStream()
        val ok = bitmap.compress(format, quality, out)
        if (!ok) {
            throw ImageDecodeException("Failed to compress image to WebP.")
        }
        val bytes = out.toByteArray()
        return CompressedTransactionImage(
            bytes = bytes,
            width = bitmap.width,
            height = bitmap.height,
            mimeType = TransactionImageEntity.MIME_WEBP
        )
    }
}
