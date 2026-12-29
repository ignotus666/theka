package dev.daryl.folio

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.key.Keyer
import coil.memory.MemoryCache
import dev.daryl.folio.data.LocalThumb
import dev.daryl.folio.data.LocalThumbnailFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FolioApp : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch { LocalThumbnailFetcher.trimCache(this@FolioApp) }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(Keyer<LocalThumb> { data, _ -> data.cacheKey })
                add(LocalThumbnailFetcher.Factory(this@FolioApp))
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .crossfade(false)
            .build()
}
