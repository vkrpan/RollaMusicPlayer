package com.rolla.musicplayer.core.sync.di

import android.content.Context
import android.util.Log
import com.rolla.musicplayer.core.sync.PeriodicSyncCheck
import com.rolla.musicplayer.core.sync.WorkManagerPeriodicSyncCheck
import com.rolla.musicplayer.core.sync.api.TagSyncApi
import com.rolla.musicplayer.core.sync.api.YpsSyncApi
import com.rolla.musicplayer.core.sync.net.PcDiscovery
import com.rolla.musicplayer.core.sync.net.PinnedHttps
import com.rolla.musicplayer.core.sync.net.YpsDiscovery
import com.rolla.musicplayer.core.sync.pairing.PairingStore
import com.rolla.musicplayer.core.sync.pairing.SyncPairingStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

/** Qualifies the wall clock (epoch milliseconds) the sync engine stamps a sync with. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SyncClock

/**
 * Qualifies the app-long [CoroutineScope] a sync runs in, so a sync that callers share is not cancelled with the first
 * caller (leaving a screen never abandons an answer the PC already merged).
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SyncScope

/**
 * Binds [SyncIoDispatcher] to the real [Dispatchers.IO] and provides [PinnedHttps] with the real resolver
 * ([InetAddress.getByName]), the real direct opener ([PinnedHttps.openDirect]), a 3 s connect timeout and a 10 s read
 * timeout. Hilt cannot inject the transport's function-typed seams, hence `@Provides`. Provides the one
 * [SyncPairingStore], on `noBackupFilesDir/tag-sync-pairing.json` so the token is never in a backup, the engine's
 * [SyncClock], its [SyncScope] and the WorkManager [PeriodicSyncCheck].
 */
@Module
@InstallIn(SingletonComponent::class)
object SyncModule {

    private const val CONNECT_TIMEOUT_MILLIS = 3_000
    private const val READ_TIMEOUT_MILLIS = 10_000
    private const val PAIRING_FILE_NAME = "tag-sync-pairing.json"
    private const val SYNC_SCOPE_LOG_TAG = "TagSync"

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

    @Provides
    @SyncClock
    fun provideSyncClock(): () -> Long = System::currentTimeMillis

    @Provides
    fun providePeriodicSyncCheck(@ApplicationContext context: Context): PeriodicSyncCheck =
        WorkManagerPeriodicSyncCheck(context)

    /**
     * Lives as long as the app and is never cancelled. The engine runs each sync with `async` and catches every
     * failure inside it; a failure in an `async` is held by its `Deferred` and never reaches this handler. The handler
     * only covers a `launch` added later, and logs only the exception's class name (a message could carry the PC's
     * address).
     */
    @Provides
    @Singleton
    @SyncScope
    fun provideSyncScope(): CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, throwable ->
            Log.e(SYNC_SCOPE_LOG_TAG, "uncaught failure in tag sync: ${throwable.javaClass.simpleName}")
        },
    )
}

/** Binds the engine's interfaces to the real network client, discovery and pairing store. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SyncBindingsModule {

    @Binds
    abstract fun bindTagSyncApi(impl: YpsSyncApi): TagSyncApi

    @Binds
    abstract fun bindPcDiscovery(impl: YpsDiscovery): PcDiscovery

    @Binds
    abstract fun bindPairingStore(impl: SyncPairingStore): PairingStore
}
