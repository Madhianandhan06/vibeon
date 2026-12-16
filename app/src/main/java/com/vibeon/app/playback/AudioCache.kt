package com.vibeon.app.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.vibeon.app.data.api.ApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File

@UnstableApi
object AudioCache {
    private const val MAX_CACHE_BYTES = 256L * 1024 * 1024
    private const val PREFETCH_BYTES = 384L * 1024

    @Volatile
    private var cache: SimpleCache? = null

    @Volatile
    private var upstreamFactory: OkHttpDataSource.Factory? = null

    fun get(context: Context): SimpleCache {
        cache?.let { return it }
        synchronized(this) {
            cache?.let { return it }
            val instance = SimpleCache(
                File(context.applicationContext.cacheDir, "audio-cache"),
                LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
            )
            cache = instance
            return instance
        }
    }

    fun dataSourceFactory(context: Context): CacheDataSource.Factory {
        val upstream = upstreamFactory ?: synchronized(this) {
            upstreamFactory ?: OkHttpDataSource.Factory(ApiClient.streamingHttpClient)
                .setUserAgent("VibeonAndroid/1.0")
                .also { upstreamFactory = it }
        }
        return CacheDataSource.Factory()
            .setCache(get(context))
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    suspend fun prefetch(context: Context, url: String?) {
        if (url.isNullOrBlank()) return
        withContext(Dispatchers.IO) {
            val simpleCache = get(context)
            if (simpleCache.getCachedBytes(url, 0L, PREFETCH_BYTES) >= PREFETCH_BYTES) {
                return@withContext
            }
            val dataSource = dataSourceFactory(context).createDataSourceForDownloading()
            val dataSpec = DataSpec.Builder()
                .setUri(url)
                .setPosition(0L)
                .setLength(PREFETCH_BYTES)
                .build()
            val writer = CacheWriter(dataSource, dataSpec, null, null)
            val handle = coroutineContext.job.invokeOnCompletion { writer.cancel() }
            try {
                writer.cache()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
            } finally {
                handle.dispose()
            }
        }
    }
}
