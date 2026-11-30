package com.rolla.musicplayer.core.sync

import android.content.Context
import android.util.Log
import com.rolla.musicplayer.core.data.repository.CustomTagRepository
import com.rolla.musicplayer.core.data.repository.TagSyncRepository
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.sync.di.SyncScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import com.rolla.musicplayer.core.sync.net.isOnWifi as activeNetworkIsWifi

/** Keeps the 15-minute background check scheduled while paired. `SyncModule` binds [WorkManagerPeriodicSyncCheck]. */
interface PeriodicSyncCheck {
    fun schedule()

    fun cancel()
}

/**
 * Turns app start and list changes into automatic checks ([TagSyncEngine.syncIfNeeded]), on Wi-Fi only, and keeps
 * [PeriodicSyncCheck] scheduled while paired.
 *
 * - Requests go through one conflated channel with one consumer: checks never overlap, and any number of requests made
 *   during a check run exactly one more.
 * - A list change requests a check [DEBOUNCE] after the last change, and only when the lists are then unsynced
 *   (`TagSyncRepository.hasUnsyncedListChanges`; a failed compare counts as unsynced): a sync's own apply changes
 *   the lists too and must not cause a follow-up poll. The lists' first emission (the current lists) and identical
 *   lists trigger nothing.
 * - Off Wi-Fi a request is dropped: nothing goes out. A failure is logged by class name only.
 */
@Singleton
// LongParameterList: the triggers' sources plus their test seams (Wi-Fi check, scope, log).
@Suppress("LongParameterList")
class TagSyncTriggers internal constructor(
    private val paired: Flow<Boolean>,
    private val lists: Flow<Any>,
    private val check: suspend () -> Unit,
    private val hasUnsyncedListChanges: suspend () -> Boolean,
    private val isOnWifi: () -> Boolean,
    private val periodic: PeriodicSyncCheck,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit,
) {

    @Inject
    constructor(
        engine: TagSyncEngine,
        tags: CustomTagRepository,
        tagSync: TagSyncRepository,
        @ApplicationContext context: Context,
        periodic: PeriodicSyncCheck,
        @SyncScope scope: CoroutineScope,
    ) : this(
        paired = engine.observePaired(),
        lists = combine(
            tags.observeCustomTags(CustomTagKind.TAG),
            tags.observeCustomTags(CustomTagKind.SUBTAG),
        ) { tagList, subTagList -> tagList to subTagList },
        check = { engine.syncIfNeeded() },
        hasUnsyncedListChanges = { tagSync.hasUnsyncedListChanges() },
        isOnWifi = { activeNetworkIsWifi(context) },
        periodic = periodic,
        scope = scope,
        log = { Log.w(LOG_TAG, it) },
    )

    private val requests = Channel<Unit>(Channel.CONFLATED)

    /** Call once, from Application.onCreate. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            paired.distinctUntilChanged().collect { schedulePeriodic(it) }
        }
        scope.launch {
            lists.distinctUntilChanged()
                .drop(1)
                .debounce(DEBOUNCE)
                .catch { log("watching the lists failed: ${it.javaClass.simpleName}") }
                .collect { if (listsUnsynced()) requests.trySend(Unit) }
        }
        scope.launch {
            requests.consumeEach { runCheck() }
        }
    }

    /** The app came to the foreground (process start included): one check, on Wi-Fi only. */
    fun onAppStarted() {
        requests.trySend(Unit)
    }

    @Suppress("TooGenericExceptionCaught") // A failed check must never stop later ones.
    private suspend fun runCheck() {
        try {
            if (isOnWifi()) check()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log("automatic check failed: ${error.javaClass.simpleName}")
        }
    }

    @Suppress("TooGenericExceptionCaught") // Unsure counts as unsynced, as in TagSyncEngine.syncIfNeeded.
    private suspend fun listsUnsynced(): Boolean = try {
        hasUnsyncedListChanges()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        log("comparing the lists failed: ${error.javaClass.simpleName}")
        true
    }

    @Suppress("TooGenericExceptionCaught") // A failed schedule or cancel must never stop later pairing changes.
    private fun schedulePeriodic(isPaired: Boolean) {
        try {
            if (isPaired) periodic.schedule() else periodic.cancel()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log("scheduling the periodic check failed: ${error.javaClass.simpleName}")
        }
    }

    private companion object {
        const val LOG_TAG = "TagSync"
        val DEBOUNCE = 5.seconds
    }
}
