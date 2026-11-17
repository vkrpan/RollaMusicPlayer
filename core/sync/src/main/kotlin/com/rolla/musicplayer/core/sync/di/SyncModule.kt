package com.rolla.musicplayer.core.sync.di

import android.content.Context
import com.rolla.musicplayer.core.sync.net.PinnedHttps
import com.rolla.musicplayer.core.sync.pairing.SyncPairingStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.net.InetAddress
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * Qualifies the [CoroutineDispatcher] `:core:sync` runs its blocking network IO on (HTTPS exchanges, UDP discovery).
 * Local to the module, like `:core:data`'s `CoreDataIoDispatcher`.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SyncIoDispatcher

/**
 * Binds [SyncIoDispatcher] to the real [Dispatchers.IO] and provides [PinnedHttps] with the real resolver
 * ([InetAddress.getByName]), the real direct opener ([PinnedHttps.openDirect]), a 3 s connect timeout and a 10 s read
 * timeout. Hilt cannot inject the transport's function-typed seams, hence `@Provides`. Provides the one
 * [SyncPairingStore], on `noBackupFilesDir/tag-sync-pairing.json` so the token is never in a backup.
 */
@Module
@InstallIn(SingletonComponent::class)
object SyncModule {

    private const val CONNECT_TIMEOUT_MILLIS = 3_000
    private const val READ_TIMEOUT_MILLIS = 10_000
    private const val PAIRING_FILE_NAME = "tag-sync-pairing.json"

    @Provides
    @SyncIoDispatcher
    fun provideSyncIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    fun providePinnedHttps(@SyncIoDispatcher dispatcher: CoroutineDispatcher): PinnedHttps = PinnedHttps(
        resolve = { host -> InetAddress.getByName(host) },
        open = { url -> PinnedHttps.openDirect(url) },
        connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS,
        readTimeoutMillis = READ_TIMEOUT_MILLIS,
        dispatcher = dispatcher,
    )

    // A singleton, so its lock serialises every load, save and clear of the one file.
    @Provides
    @Singleton
    fun provideSyncPairingStore(
        @ApplicationContext context: Context,
        @SyncIoDispatcher dispatcher: CoroutineDispatcher,
    ): SyncPairingStore = SyncPairingStore(File(context.noBackupFilesDir, PAIRING_FILE_NAME), dispatcher)
}
