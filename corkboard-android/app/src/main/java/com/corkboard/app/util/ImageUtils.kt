package com.corkboard.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.exifinterface.media.ExifInterface
import coil.request.CachePolicy
import coil.request.ImageRequest
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Lightweight Coil model wrapper for inline `data:image/...;base64,...` payloads.
 * Prevents Coil's built-in StringMapper from converting base64 strings into Uri objects
 * and provides O(1) equals/hashCode using the precomputed [cacheKey].
 */
@Immutable
class Base64ImageModel(
    val dataUrl: String,
    val cacheKey: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Base64ImageModel) return false
        return cacheKey == other.cacheKey
    }

    override fun hashCode(): Int = cacheKey.hashCode()
}

object ImageUtils {
    private const val MAX_DIMENSION = 800
    private const val JPEG_QUALITY = 65
    private const val MAX_BASE64_LENGTH = 800_000

    // Leaner byte cache since Coil caches downsampled hardware bitmaps directly in MemoryCache
    private val base64LruCache = object : LruCache<String, ByteArray>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size
    }

    // Fast O(1) aspect-ratio lookup for gallery detail cards
    private val aspectRatioCache = LruCache<String, Float>(256)

    fun isBase64DataUrl(imageString: String?): Boolean {
        return !imageString.isNullOrBlank() && imageString.startsWith("data:image", ignoreCase = true)
    }

    fun cacheKeyFor(imageString: String): String {
        return if (imageString.length > 160) {
            "b64_${imageString.length}_${imageString.take(64).hashCode()}_${imageString.takeLast(64).hashCode()}"
        } else {
            imageString
        }
    }

    /**
     * Builds an optimized Coil [ImageRequest].
     * - Base64 data URLs are wrapped in [Base64ImageModel] so Coil's StringMapper does not convert
     *   them to Uri, and decoded off the main thread by Base64ImageFetcher with instant MemoryCache hits.
     * - Standard HTTP/HTTPS/content/file URLs go straight through Coil's built-in fetchers and caches.
     */
    fun buildImageRequest(context: Context, imageString: String?): ImageRequest? {
        if (imageString.isNullOrBlank()) return null
        return if (isBase64DataUrl(imageString)) {
            val key = cacheKeyFor(imageString)
            ImageRequest.Builder(context)
                .data(Base64ImageModel(dataUrl = imageString, cacheKey = key))
                .memoryCacheKey(key)
                .diskCachePolicy(CachePolicy.DISABLED)
                .crossfade(150)
                .build()
        } else {
            ImageRequest.Builder(context)
                .data(imageString)
                .crossfade(150)
                .build()
        }
    }

    /**
     * Two-pass downsampled + EXIF-corrected photo encoder.
     * Avoids allocating full 12MP–48MP raw bitmaps on the heap before scaling.
     */
    fun uriToBase64DataUrl(context: Context, uri: Uri): String? {
        return try {
            // Pass 1: Bounds only (zero pixel allocation)
            // Note: BitmapFactory.decodeStream always returns null when inJustDecodeBounds = true,
            // so only check openInputStream for null (not the decodeStream return value).
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            val boundsStream = context.contentResolver.openInputStream(uri) ?: return null
            boundsStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            val rawWidth = boundsOptions.outWidth
            val rawHeight = boundsOptions.outHeight
            if (rawWidth <= 0 || rawHeight <= 0) return null

            // Compute largest power-of-2 sample size that keeps dimensions >= MAX_DIMENSION
            var sampleSize = 1
            while ((rawWidth / (sampleSize * 2)) >= MAX_DIMENSION &&
                (rawHeight / (sampleSize * 2)) >= MAX_DIMENSION
            ) {
                sampleSize *= 2
            }

            // Read EXIF orientation so portrait camera photos stay upright
            val rotationDegrees = readExifRotationDegrees(context, uri)

            // Pass 2: Decode downsampled bitmap
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decodedBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val orientedBitmap = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                val rotated = Bitmap.createBitmap(
                    decodedBitmap, 0, 0, decodedBitmap.width, decodedBitmap.height, matrix, true
                )
                if (rotated !== decodedBitmap) decodedBitmap.recycle()
                rotated
            } else {
                decodedBitmap
            }

            val width = orientedBitmap.width
            val height = orientedBitmap.height
            val largestDim = max(width, height)

            val scaledBitmap = if (largestDim > MAX_DIMENSION) {
                val ratio = MAX_DIMENSION.toFloat() / largestDim
                val newWidth = (width * ratio).toInt().coerceAtLeast(1)
                val newHeight = (height * ratio).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(orientedBitmap, newWidth, newHeight, true)
                if (scaled !== orientedBitmap) orientedBitmap.recycle()
                scaled
            } else {
                orientedBitmap
            }

            try {
                val outputStream = ByteArrayOutputStream(64 * 1024)
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, outputStream)
                val bytes = outputStream.toByteArray()

                val base64String = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val dataUrl = "data:image/jpeg;base64,$base64String"

                if (dataUrl.length <= MAX_BASE64_LENGTH) {
                    dataUrl
                } else {
                    outputStream.reset()
                    scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 50, outputStream)
                    val fallbackBytes = outputStream.toByteArray()
                    "data:image/jpeg;base64," + Base64.encodeToString(fallbackBytes, Base64.NO_WRAP)
                }
            } finally {
                scaledBitmap.recycle()
            }
        } catch (e: Exception) {
            android.util.Log.e("ImageUtils", "Failed to encode image URI: ${e.message}", e)
            null
        }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Throwable) {
            0f
        }
    }

    fun getDecodedBytes(imageString: String?): ByteArray? {
        if (!isBase64DataUrl(imageString)) return null
        val nonNull = imageString!!
        val key = cacheKeyFor(nonNull)
        base64LruCache.get(key)?.let { return it }

        return try {
            val commaIndex = nonNull.indexOf("base64,", ignoreCase = true)
            if (commaIndex == -1) return null
            val base64Data = nonNull.substring(commaIndex + 7)
            val decoded = Base64.decode(base64Data, Base64.DEFAULT)
            base64LruCache.put(key, decoded)
            decoded
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Non-blocking cache lookup for previously measured image aspect ratios.
     */
    fun getCachedAspectRatio(imageString: String?): Float? {
        if (imageString.isNullOrBlank()) return null
        return aspectRatioCache.get(cacheKeyFor(imageString))
    }

    fun cacheAspectRatio(imageString: String?, ratio: Float) {
        if (imageString.isNullOrBlank() || ratio <= 0f || ratio.isNaN() || ratio.isInfinite()) return
        aspectRatioCache.put(cacheKeyFor(imageString), ratio)
    }

    /**
     * Extracts image aspect ratio from byte headers (call on a background dispatcher).
     */
    fun computeAspectRatio(imageString: String?): Float? {
        if (imageString.isNullOrBlank()) return null
        val key = cacheKeyFor(imageString)
        aspectRatioCache.get(key)?.let { return it }
        if (!isBase64DataUrl(imageString)) return null

        return try {
            val bytes = getDecodedBytes(imageString) ?: return null
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            if (options.outWidth > 0 && options.outHeight > 0) {
                val ratio = options.outWidth.toFloat() / options.outHeight.toFloat()
                aspectRatioCache.put(key, ratio)
                ratio
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Wraps inline Base64 data URLs in [Base64ImageModel] so Coil bypasses StringMapper and decodes
     * them off the main thread via Base64ImageFetcher; returns standard URLs unchanged.
     */
    fun decodeModel(imageString: String?): Any? {
        if (imageString.isNullOrBlank()) return null
        return if (isBase64DataUrl(imageString)) {
            Base64ImageModel(dataUrl = imageString, cacheKey = cacheKeyFor(imageString))
        } else {
            imageString
        }
    }
}
