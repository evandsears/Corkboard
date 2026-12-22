package com.corkboard.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.disk.DiskCache
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.map.Mapper
import coil.memory.MemoryCache
import coil.request.Options
import com.corkboard.app.util.Base64ImageModel
import com.corkboard.app.util.ImageUtils
import okio.Buffer

class CorkboardApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                // Intercept raw data:image Strings BEFORE Coil's built-in StringMapper converts them to Uri
                add(Base64DataUrlMapper())
                add(Base64ImageKeyer())
                add(Base64ImageFetcher.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(150)
            .respectCacheHeaders(false)
            .build()
    }
}

/**
 * Maps raw `data:image/...;base64,...` strings into [Base64ImageModel] before Coil's built-in
 * StringMapper turns them into `android.net.Uri`.
 */
internal class Base64DataUrlMapper : Mapper<String, Base64ImageModel> {
    override fun map(data: String, options: Options): Base64ImageModel? {
        if (!ImageUtils.isBase64DataUrl(data)) return null
        return Base64ImageModel(dataUrl = data, cacheKey = ImageUtils.cacheKeyFor(data))
    }
}

/**
 * Computes an O(1) deterministic MemoryCache key for [Base64ImageModel] without decoding on main thread.
 */
internal class Base64ImageKeyer : Keyer<Base64ImageModel> {
    override fun key(data: Base64ImageModel, options: Options): String = data.cacheKey
}

/**
 * Decodes inline `data:image/...;base64,...` payloads off the main thread on Coil's IO dispatcher
 * so Coil's BitmapFactoryDecoder can downsample to exact target view dimensions and cache bitmaps.
 */
internal class Base64ImageFetcher(
    private val data: Base64ImageModel,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val bytes = ImageUtils.getDecodedBytes(data.dataUrl)
            ?: throw IllegalArgumentException("Invalid base64 image data URL")
        val mimeType = data.dataUrl.substringAfter("data:", missingDelimiterValue = "")
            .substringBefore(";", missingDelimiterValue = "")
            .takeIf { it.isNotBlank() }
        val buffer = Buffer().write(bytes)
        return SourceResult(
            source = ImageSource(source = buffer, context = options.context),
            mimeType = mimeType,
            dataSource = DataSource.MEMORY
        )
    }

    class Factory : Fetcher.Factory<Base64ImageModel> {
        override fun create(data: Base64ImageModel, options: Options, imageLoader: ImageLoader): Fetcher {
            return Base64ImageFetcher(data, options)
        }
    }
}
