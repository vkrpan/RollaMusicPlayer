package com.rolla.musicplayer

import android.app.Application
import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.rolla.musicplayer.artwork.NetworkImageRefusedInterceptor
import com.rolla.musicplayer.artwork.SongArtworkInterceptor
import com.rolla.musicplayer.core.data.artwork.SongArtworkCache
import com.rolla.musicplayer.core.media.PlaybackController
import com.rolla.musicplayer.core.sync.TagSyncTriggers
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Implements [ImageLoaderFactory] so Coil's singleton loader (used by every `AsyncImage`) is built
 * with [SongArtworkInterceptor], routing each track's artwork value through the app-local, per-track
 * [SongArtworkCache]. Coil calls [newImageLoader] lazily on the first image request — long after
 * `onCreate` has run Hilt field injection — so [songArtworkCache] is always populated by then.
 */
@HiltAndroidApp
class RollaApp : Application(), ImageLoaderFactory {

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    lateinit var songArtworkCache: SongArtworkCache

    @Inject
    lateinit var tagSyncTriggers: TagSyncTriggers

    override fun onCreate() {
        super.onCreate()
        tagSyncTriggers.start()
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                // Every foreground, process start included: one automatic tag sync check (Wi-Fi only).
                override fun onStart(owner: LifecycleOwner) {
                    tagSyncTriggers.onAppStarted()
                }

                override fun onDestroy(owner: LifecycleOwner) {
                    playbackController.release()
                }
            },
        )
    }

    override fun newImageLoader(): ImageLoader = rollaImageLoader(this, songArtworkCache)
}

/**
 * The app's Coil loader: [NetworkImageRefusedInterceptor] first, so no http(s) data ever reaches Coil's OkHttp fetcher
 * (Privacy first, LAN sync only), then [SongArtworkInterceptor].
 */
internal fun rollaImageLoader(context: Context, songArtworkCache: SongArtworkCache): ImageLoader =
    ImageLoader.Builder(context)
        .components {
            add(NetworkImageRefusedInterceptor())
            add(SongArtworkInterceptor(songArtworkCache))
        }
        .build()
