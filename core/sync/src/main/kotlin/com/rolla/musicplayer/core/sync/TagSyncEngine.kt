package com.rolla.musicplayer.core.sync

import android.os.Build
import android.util.Log
import com.rolla.musicplayer.core.data.repository.ApplySyncResult
import com.rolla.musicplayer.core.data.repository.CustomTagRepository
import com.rolla.musicplayer.core.data.repository.TagSyncRepository
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.sync.api.ApiResult
import com.rolla.musicplayer.core.sync.api.SyncCounters
import com.rolla.musicplayer.core.sync.api.SyncEndpoint
import com.rolla.musicplayer.core.sync.api.SyncRequest
import com.rolla.musicplayer.core.sync.api.SyncResponse
import com.rolla.musicplayer.core.sync.api.TagSyncApi
import com.rolla.musicplayer.core.sync.di.SyncClock
import com.rolla.musicplayer.core.sync.di.SyncScope
import com.rolla.musicplayer.core.sync.net.DiscoveredPc
import com.rolla.musicplayer.core.sync.net.PcDiscovery
import com.rolla.musicplayer.core.sync.pairing.PairingStore
import com.rolla.musicplayer.core.sync.pairing.SyncPairing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pairs this phone with YoutubePlaylistService and syncs the custom tag lists with it, one sync at a time.
 *
 * - **Single flight:** [syncNow] called while a sync runs joins that run and returns its outcome; the run lives in the
 *   app-long [scope], so a caller that goes away (a closed screen) never abandons an answer the PC already merged.
 *   [pair], [unpair] and [runExclusive] wait behind a running sync (one [Mutex] serialises runs, pairing, unpairing
 *   and [runExclusive]'s blocks).
 * - **Compare-and-swap:** the answer is applied only if the phone's lists still equal what was sent; when they changed,
 *   the sync is sent again from a fresh export with the **same** base revision (the phone has not merged anything),
 *   at most [MAX_ATTEMPTS] times in all.
 * - **The PC moved:** when the saved address does not answer, discovery (on the paired port) looks for a PC with the
 *   **pinned** fingerprint; a reply with any other fingerprint is ignored. The sync is retried once at that address,
 *   and the address is saved only once a pinned exchange there succeeded.
 *
 * Nothing here throws for a failed sync or pairing: every way one ends is a [SyncOutcome] or a [PairOutcome] (a
 * failure of this phone's own store, or any other unexpected failure inside a sync run, maps to
 * [SyncOutcome.Rejected]). Once the PC issued a token, [pair] saves it and clears the old sync state even if its caller
 * is cancelled. Only outcome kinds and exception class names are logged, never a host, a fingerprint, a token, a
 * pairing code or an exception message. Each run's outcome (one per run, however many callers joined it) goes to
 * [onSyncEnded], the [TagSyncNotifier] in this module, with the file-update queue's count when the run queued any; a
 * failure there never fails the sync.
 */
@Singleton
// LongParameterList: the engine's collaborators plus its test seams (clock, scope, model name, log). TooManyFunctions:
// one public entry per sync use (sync, pair, unpair, runExclusive) plus the run's steps.
@Suppress("LongParameterList", "TooManyFunctions")
class TagSyncEngine internal constructor(
    private val api: TagSyncApi,
    private val discovery: PcDiscovery,
    private val store: PairingStore,
    private val tags: CustomTagRepository,
    private val sync: TagSyncRepository,
    private val clock: () -> Long,
    private val scope: CoroutineScope,
    private val deviceModel: String?,
    private val log: (String) -> Unit,
    private val onSyncEnded: (SyncOutcome, Int) -> Unit,
) {

    @Inject
    constructor(
        api: TagSyncApi,
        discovery: PcDiscovery,
        store: PairingStore,
        tags: CustomTagRepository,
        sync: TagSyncRepository,
        @SyncClock clock: () -> Long,
        @SyncScope scope: CoroutineScope,
        notifier: TagSyncNotifier,
    ) : this(
        api, discovery, store, tags, sync, clock, scope, Build.MODEL, { Log.w(LOG_TAG, it) }, notifier::onSyncEnded,
    )

    /** Serialises sync runs, [pair], [unpair] and [runExclusive]. */
    private val mutex = Mutex()

    /** Guards [inFlight]: joining or starting a run is one step. */
    private val flightLock = Any()
    private var inFlight: Deferred<SyncOutcome>? = null

    private val syncing = MutableStateFlow(false)

    /** True from the moment a sync is requested until it ends (also during [pair]'s first sync). */
    val isSyncing: StateFlow<Boolean> = syncing.asStateFlow()

    private val last = MutableStateFlow<SyncOutcome?>(null)

    /** How the last sync ended (also [pair]'s first sync); null before the first one and after [unpair]. */
    val lastOutcome: StateFlow<SyncOutcome?> = last.asStateFlow()

    /** Null until the pairing file was read once (lazily, by [observePaired] or a sync). */
    private val paired = MutableStateFlow<Boolean?>(null)

    /** Whether this phone holds a pairing; emits again on [pair] and [unpair]. */
    fun observePaired(): Flow<Boolean> = paired
        .onStart { if (paired.value == null) paired.compareAndSet(null, store.load() != null) }
        .filterNotNull()

    /** Syncs now, or joins the sync that is already running, and returns how it ended. */
    suspend fun syncNow(): SyncOutcome = joinOrStart().await()

    /**
     * One automatic check, the automatic triggers' only entry; null when nothing was needed or the phone is not
     * paired. Not paired: nothing goes out and [lastOutcome] is untouched. No sync state yet, or lists changed since
     * the last applied sync: [syncNow]. Otherwise it polls the PC's revision (a read, outside the lock): the same
     * revision means up to date, and clears only the outcome it saw before polling, never a newer one; any other
     * answer runs [syncNow], which maps every failure. A failure reading this phone's own store counts as "sync
     * needed". Must not be called inside [runExclusive] (the lock is not reentrant).
     */
    @Suppress("ReturnCount") // One guard clause per step of the check reads clearer than a nested chain.
    suspend fun syncIfNeeded(): SyncOutcome? {
        val pairing = guarded("reading the pairing") { store.load() }.getOrElse { return syncNow() } ?: return null
        val state = guarded("reading the sync state") { sync.state() }.getOrElse { return syncNow() }
        if (state == null || guarded("comparing the lists") { sync.hasUnsyncedListChanges() }.getOrDefault(true)) {
            return syncNow()
        }
        val seen = last.value
        val poll = guarded("polling the revision") { api.revision(pairing.endpoint, pairing.token) }
            .getOrElse { return syncNow() }
        if (poll is ApiResult.Ok && poll.value.revision == state.revision) {
            last.compareAndSet(seen, null)
            return null
        }
        return syncNow()
    }

    private fun joinOrStart(): Deferred<SyncOutcome> = synchronized(flightLock) {
        inFlight?.takeIf { it.isActive } ?: scope.async {
            syncing.value = true
            try {
                // Run-wide catch: any failure the run did not map (a store breaking its no-throw contract, a bug) ends
                // it as Rejected for every joined caller, instead of an exception rethrown by each await().
                mutex.withLock {
                    guarded("the sync") { runSync() }.getOrDefault(SyncOutcome.Rejected).also { last.value = it }
                }.also { notifyEnded(it) }
            } finally {
                syncing.value = false
            }
        }.also { inFlight = it }
    }

    /**
     * Pairs with [pc] using the owner's [code] (shown on the PC by `--pairing-code`). On success the pairing is saved,
     * the old sync state is forgotten (the first sync merges from base 0), and that first sync runs; its outcome is in
     * [lastOutcome] and does not change [PairOutcome.Paired].
     */
    suspend fun pair(pc: DiscoveredPc, code: String): PairOutcome {
        val outcome = mutex.withLock { pairLocked(pc, code) }
        if (outcome == PairOutcome.Paired) {
            syncNow()
        } else {
            log("pairing ended: ${outcome.kind()}")
        }
        return outcome
    }

    /**
     * Forgets the pairing and the sync state, after a running sync ends. The pending file updates are kept: they
     * describe this phone's files.
     */
    suspend fun unpair() {
        mutex.withLock {
            store.clear()
            guarded("clearing the sync state") { sync.clearSyncState() }
            paired.value = false
            last.value = null
        }
    }

    /**
     * Runs [block] while no sync, pairing or unpairing runs: it waits for a running one to end, and one requested
     * meanwhile starts only after [block] returns. Manage tags' Apply writes each file and its links inside it, so sync
     * never plans between the two. [block] must not call [syncNow], [pair], [unpair] or [runExclusive] (the lock is
     * not reentrant).
     */
    suspend fun <T> runExclusive(block: suspend () -> T): T = mutex.withLock { block() }

    // ------------------------------------------------------------------------------------------------------ sync

    /** One sync run, under [mutex]: requests until one ends it (see [attempt]). */
    private suspend fun runSync(): SyncOutcome {
        val pairing = store.load()
        paired.value = pairing != null
        val outcome = if (pairing == null) {
            SyncOutcome.NotPaired
        } else {
            guarded("reading the sync state") { sync.state() }.fold(
                onSuccess = { state ->
                    val run = Run(pairing, base = state?.revision ?: 0L)
                    var ended: SyncOutcome? = null
                    while (ended == null) ended = attempt(run)
                    ended
                },
                onFailure = { SyncOutcome.Rejected },
            )
        }
        if (outcome !is SyncOutcome.Synced) log("sync ended: ${outcome.kind()}")
        return outcome
    }

    /** One request and its handling; null to send again (lists changed, or the PC was found at a new address). */
    private suspend fun attempt(run: Run): SyncOutcome? {
        val sent = guarded("exporting the lists") { tags.exportLists() }.getOrElse { return SyncOutcome.Rejected }
        val pairing = run.pairing
        val request = SyncRequest(clientId = pairing.clientId, baseRevision = run.base, lists = sent)
        return when (val result = api.sync(pairing.endpoint, pairing.token, request)) {
            is ApiResult.Ok -> {
                keepNewAddress(run)
                applyAnswer(run, sent, result.value)
            }
            is ApiResult.Unreachable, ApiResult.RefusedAddress -> moveOrGiveUp(run)
            // At a rediscovered address, another certificate means the reply was not the paired PC.
            ApiResult.PinMismatch -> if (run.rediscovered) SyncOutcome.PcNotReachable else SyncOutcome.PairingInvalid
            else -> refusal(result)
        }
    }

    private suspend fun applyAnswer(run: Run, sent: CustomTagListFile, answer: SyncResponse): SyncOutcome? {
        val now = clock()
        val applied = guarded("applying the answer") {
            sync.applySyncResult(sent, answer.lists, answer.counters.toIds(), answer.revision, answer.fileOps, now)
        }.getOrNull()
        return when (applied) {
            is ApplySyncResult.Applied ->
                SyncOutcome.Synced(newCount = applied.newCount, at = now, queuedSongs = applied.queuedSongs)
            ApplySyncResult.ListsChanged -> {
                run.attempts++
                if (run.attempts >= MAX_ATTEMPTS) SyncOutcome.PcBusy else null
            }
            ApplySyncResult.InvalidLists, null -> SyncOutcome.Rejected
        }
    }

    /** The saved address did not answer: look for the pinned PC once per run; null to send again at its address. */
    private suspend fun moveOrGiveUp(run: Run): SyncOutcome? {
        val found = if (run.rediscovered) null else rediscover(run.pairing)
        run.rediscovered = true
        return if (found == null) {
            SyncOutcome.PcNotReachable
        } else {
            run.pairing = run.pairing.copy(host = found.host, port = found.port)
            null
        }
    }

    /** The first discovery reply whose fingerprint is the pinned one; every other reply is ignored. */
    @Suppress("TooGenericExceptionCaught") // Discovery's platform failures (see YpsSyncApi's sendGuarded) end in null.
    private suspend fun rediscover(pairing: SyncPairing): DiscoveredPc? {
        val replies = try {
            discovery.discover(port = pairing.port)
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            log("discovery failed: ${error.javaClass.simpleName}")
            emptyList()
        } catch (error: RuntimeException) {
            log("discovery failed: ${error.javaClass.simpleName}")
            emptyList()
        }
        return replies.firstOrNull { it.fingerprint == pairing.fingerprint }
    }

    /** Saves a rediscovered address once a pinned exchange there succeeded; a failed save keeps syncing. */
    private suspend fun keepNewAddress(run: Run) {
        if (run.pairing == run.stored) return
        run.stored = run.pairing
        try {
            store.save(run.pairing)
        } catch (error: IOException) {
            log("saving the new address failed: ${error.javaClass.simpleName}")
        }
    }

    // ------------------------------------------------------------------------------------------------------ pair

    /** The pairing call and its handling, under [mutex]. */
    private suspend fun pairLocked(pc: DiscoveredPc, code: String): PairOutcome {
        val name = deviceName(deviceModel)
        val endpoint = runCatching { SyncEndpoint(pc.host, pc.port, pc.fingerprint) }
            .getOrElse { return PairOutcome.Failed }
        return when (val result = api.completePairing(endpoint, code, name)) {
            // The PC has issued the token: saving it and forgetting the old base must finish even if the caller is
            // cancelled now, or a new pairing could sit next to an old base revision.
            is ApiResult.Ok -> withContext(NonCancellable) {
                savePairing(
                    SyncPairing(pc.host, pc.port, pc.fingerprint, result.value.clientId, result.value.token, name),
                )
            }
            is ApiResult.Forbidden -> PairOutcome.WrongCode
            ApiResult.PairingExpired -> PairOutcome.CodeExpired
            is ApiResult.RateLimited -> PairOutcome.TooManyAttempts
            ApiResult.NotSeeded -> PairOutcome.PcNotSetUp
            is ApiResult.Unreachable, ApiResult.RefusedAddress -> PairOutcome.PcNotReachable
            else -> PairOutcome.Failed // Another certificate than the one shown, 401, 400, 5xx, a malformed answer.
        }
    }

    /**
     * Saves [pairing] and forgets the old sync state. If the state cannot be cleared, the new pairing is removed again:
     * a new pairing must never sync from an old base revision.
     */
    private suspend fun savePairing(pairing: SyncPairing): PairOutcome {
        val saved = try {
            store.save(pairing)
            true
        } catch (error: IOException) {
            log("saving the pairing failed: ${error.javaClass.simpleName}")
            false
        }
        val cleared = saved && guarded("clearing the sync state") { sync.clearSyncState() }.isSuccess
        if (saved && !cleared) store.clear()
        if (saved) paired.value = cleared
        return if (cleared) PairOutcome.Paired else PairOutcome.Failed
    }

    // ---------------------------------------------------------------------------------------------------- helpers

    /**
     * Hands the run's [outcome] to [onSyncEnded] with the whole file-update queue's count (the banner's N) when the run
     * queued any, else 0. A failure there, reading the count or in the notifier, is logged by class name and never
     * fails the sync: every joined caller still gets the outcome.
     */
    private suspend fun notifyEnded(outcome: SyncOutcome) {
        guarded("notifying") {
            val queued = (outcome as? SyncOutcome.Synced)?.queuedSongs ?: 0
            onSyncEnded(outcome, if (queued > 0) sync.observePendingFileUpdateCount().first() else 0)
        }
    }

    /**
     * Runs a call into this phone's own store; any failure but cancellation is logged by class name and returned as
     * a failed [Result] (e.g. `TagSyncDao.applySync` throws on a damaged pending row, by design).
     */
    @Suppress("TooGenericExceptionCaught") // Any store failure must end the sync, never crash the app.
    private suspend fun <T> guarded(what: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        log("$what failed: ${error.javaClass.simpleName}")
        Result.failure(error)
    }

    /** One sync run's mutable state. */
    private class Run(var stored: SyncPairing, val base: Long) {
        var pairing: SyncPairing = stored
        var rediscovered = false
        var attempts = 0
    }

    private companion object {
        const val LOG_TAG = "TagSync"

        /** Requests per run while the phone's lists keep changing under the answer. */
        const val MAX_ATTEMPTS = 3

        fun SyncCounters.toIds() = CustomTagIds(tagIds = setOf(tag), subTagIds = setOf(subTag))

        fun Any.kind(): String = javaClass.simpleName
    }
}

/** The [SyncOutcome] of a sync answer that is neither applied nor a sign that the PC moved. */
private fun refusal(result: ApiResult<SyncResponse>): SyncOutcome = when (result) {
    ApiResult.Unauthorized, is ApiResult.Forbidden -> SyncOutcome.PairingInvalid
    ApiResult.NotSeeded -> SyncOutcome.PcNotSetUp
    is ApiResult.RateLimited, ApiResult.ServerError -> SyncOutcome.PcBusy
    else -> SyncOutcome.Rejected // 400, 413, 415, another status, a body that does not decode.
}
