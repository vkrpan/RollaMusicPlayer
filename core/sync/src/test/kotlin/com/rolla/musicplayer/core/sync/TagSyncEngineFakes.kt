package com.rolla.musicplayer.core.sync

import com.rolla.musicplayer.core.data.repository.ApplySyncResult
import com.rolla.musicplayer.core.data.repository.CustomTagNameResult
import com.rolla.musicplayer.core.data.repository.CustomTagRepository
import com.rolla.musicplayer.core.data.repository.ImportClash
import com.rolla.musicplayer.core.data.repository.PendingFileUpdate
import com.rolla.musicplayer.core.data.repository.TagSyncRepository
import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.SongCustomTags
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.sync.api.ApiResult
import com.rolla.musicplayer.core.sync.api.PairingResponse
import com.rolla.musicplayer.core.sync.api.RevisionResponse
import com.rolla.musicplayer.core.sync.api.SyncEndpoint
import com.rolla.musicplayer.core.sync.api.SyncRequest
import com.rolla.musicplayer.core.sync.api.SyncResponse
import com.rolla.musicplayer.core.sync.api.TagSyncApi
import com.rolla.musicplayer.core.sync.net.DiscoveredPc
import com.rolla.musicplayer.core.sync.net.PcDiscovery
import com.rolla.musicplayer.core.sync.pairing.PairingStore
import com.rolla.musicplayer.core.sync.pairing.SyncPairing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.net.InetAddress

/** The phone's Room lists, shared by [FakeCustomTagRepository] (export) and [FakeTagSyncRepository] (apply). */
class FakePhoneLists(var lists: CustomTagListFile)

/** Every side effect the engine causes, in order, so a test can check what happened before what. */
class EventLog {
    val events = mutableListOf<String>()

    fun add(event: String) {
        events += event
    }
}

/** Only [exportLists] is used by the engine; it can be made to throw. */
@Suppress("TooManyFunctions")
class FakeCustomTagRepository(private val phone: FakePhoneLists) : CustomTagRepository {
    var exportFailure: Exception? = null
    var exports = 0

    override suspend fun exportLists(): CustomTagListFile {
        exports++
        exportFailure?.let { throw it }
        return phone.lists
    }

    override fun observeCustomTags(kind: CustomTagKind): Flow<List<CustomTag>> = error("not used")
    override suspend fun create(kind: CustomTagKind, name: String): CustomTagNameResult = error("not used")
    override suspend fun rename(kind: CustomTagKind, id: Long, name: String): CustomTagNameResult = error("not used")
    override fun observeSongCustomTagIds(songId: String): Flow<CustomTagIds> = error("not used")
    override fun observeSongCustomTags(): Flow<Map<String, SongCustomTags>> = error("not used")
    override suspend fun delete(kind: CustomTagKind, id: Long): Unit = error("not used")
    override suspend fun songIdsCarrying(kind: CustomTagKind, id: Long): List<String> = error("not used")
    override fun observeLinkCounts(kind: CustomTagKind): Flow<Map<Long, Int>> = error("not used")
    override suspend fun previewImport(file: CustomTagListFile): List<ImportClash> = error("not used")
    override suspend fun applyImport(file: CustomTagListFile): Unit = error("not used")
    override suspend fun reserveIds(ids: CustomTagIds): Unit = error("not used")
}

/** One [FakeTagSyncRepository.applySyncResult] call as the engine made it. */
data class ApplyCall(
    val sent: CustomTagListFile,
    val merged: CustomTagListFile,
    val counters: CustomTagIds,
    val revision: Long,
    val ops: List<FileOp>,
    val now: Long,
)

/**
 * The compare-and-swap of the real repository, in memory: applies only when the phone's lists still equal what was
 * sent. [invalid] answers [ApplySyncResult.InvalidLists]; [applyFailure] throws (a failure in the real DAO).
 */
class FakeTagSyncRepository(private val phone: FakePhoneLists, private val log: EventLog) : TagSyncRepository {
    private val state = MutableStateFlow<TagSyncState?>(null)
    val applyCalls = mutableListOf<ApplyCall>()
    var invalid = false
    var applyFailure: Exception? = null
    var stateFailure: Exception? = null
    var clearFailure: Exception? = null
    var clears = 0

    /** What an applied answer reports as [ApplySyncResult.Applied.queuedSongs]. */
    var queuedSongs = 0

    /** Runs inside [applySyncResult] before the compare-and-swap: the user acting while the answer is applied. */
    var beforeApply: (Int) -> Unit = {}

    fun setState(value: TagSyncState?) {
        state.value = value
    }

    override fun observeState(): Flow<TagSyncState?> = state

    /** The whole file-update queue's row count (the banner's N). */
    val pendingCount = MutableStateFlow(0)

    override fun observePendingFileUpdateCount(): Flow<Int> = pendingCount

    override suspend fun state(): TagSyncState? {
        stateFailure?.let { throw it }
        return state.value
    }

    /** What [hasUnsyncedListChanges] answers; [unsyncedFailure] makes it throw instead. */
    var unsyncedListChanges = false
    var unsyncedFailure: Exception? = null

    override suspend fun hasUnsyncedListChanges(): Boolean {
        unsyncedFailure?.let { throw it }
        return unsyncedListChanges
    }

    override suspend fun applySyncResult(
        sent: CustomTagListFile,
        merged: CustomTagListFile,
        counters: CustomTagIds,
        revision: Long,
        ops: List<FileOp>,
        now: Long,
    ): ApplySyncResult {
        applyCalls += ApplyCall(sent, merged, counters, revision, ops, now)
        beforeApply(applyCalls.size)
        applyFailure?.let { throw it }
        return when {
            invalid -> ApplySyncResult.InvalidLists
            sent != phone.lists -> ApplySyncResult.ListsChanged
            else -> {
                val newCount = (merged.tags - sent.tags.toSet()).size + (merged.subTags - sent.subTags.toSet()).size
                phone.lists = merged
                state.value = TagSyncState(revision = revision, lastSyncedAt = now, lastNewCount = newCount)
                log.add("apply")
                ApplySyncResult.Applied(newCount, queuedSongs)
            }
        }
    }

    override suspend fun pendingFileUpdates(): List<PendingFileUpdate> = error("not used")

    override suspend fun isFileUpdatePending(update: PendingFileUpdate): Boolean = error("not used")

    override suspend fun completeFileUpdate(update: PendingFileUpdate, fileIds: CustomTagIds?): Boolean =
        error("not used")

    override suspend fun clearSyncState() {
        clears++
        clearFailure?.let { throw it }
        state.value = null
        log.add("clearSyncState")
    }
}

class FakePairingStore(var pairing: SyncPairing?, private val log: EventLog) : PairingStore {
    val saved = mutableListOf<SyncPairing>()
    var saveFailure: IOException? = null

    /** A load that breaks the store's no-throw contract. */
    var loadFailure: RuntimeException? = null

    /** When set, [save] waits for it first (a write in progress), so a test can cancel the caller during the save. */
    var saveGate: CompletableDeferred<Unit>? = null

    override suspend fun load(): SyncPairing? {
        loadFailure?.let { throw it }
        return pairing
    }

    override suspend fun save(pairing: SyncPairing) {
        saveGate?.await()
        saveFailure?.let { throw it }
        saved += pairing
        this.pairing = pairing
        log.add("save")
    }

    override suspend fun clear() {
        pairing = null
        log.add("clearPairing")
    }
}

/** One discovery as the engine asked for it. */
data class DiscoverCall(val target: InetAddress, val port: Int, val timeoutMillis: Int)

class FakeDiscovery : PcDiscovery {
    val calls = mutableListOf<DiscoverCall>()
    var replies: List<DiscoveredPc> = emptyList()
    var failure: Exception? = null

    override suspend fun discover(target: InetAddress, port: Int, timeoutMillis: Int): List<DiscoveredPc> {
        calls += DiscoverCall(target, port, timeoutMillis)
        failure?.let { throw it }
        return replies
    }

    // The engine rediscovers by broadcast only; asking a typed address is the pairing screen's.
    override suspend fun discoverAt(host: String, port: Int): List<DiscoveredPc> =
        error("the engine never discovers at a typed address")
}

/** One `POST /tags/sync` as the engine sent it. */
data class SyncCall(val endpoint: SyncEndpoint, val token: String, val request: SyncRequest)

/** One `POST /pairing/complete` as the engine sent it. */
data class PairCall(val endpoint: SyncEndpoint, val code: String, val deviceName: String)

class FakeTagSyncApi : TagSyncApi {
    val syncCalls = mutableListOf<SyncCall>()
    val pairCalls = mutableListOf<PairCall>()

    /** The answer to the n-th sync call (1-based); may suspend (a gate) to hold a sync in flight. */
    var onSync: suspend (call: SyncCall, n: Int) -> ApiResult<SyncResponse> = { _, _ -> ApiResult.ServerError }
    var onPair: suspend (call: PairCall) -> ApiResult<PairingResponse> = { ApiResult.ServerError }

    /** Every `GET /tags/revision` as the engine sent it (endpoint and token). */
    val revisionCalls = mutableListOf<Pair<SyncEndpoint, String>>()

    /** What `GET /tags/revision` answers. */
    var revisionResult: ApiResult<RevisionResponse> = ApiResult.ServerError

    /** When set, the poll waits for it first, so a test can act while the poll is in flight. */
    var revisionGate: CompletableDeferred<Unit>? = null

    /** When set, the poll throws it (a bug past the API's own mapping). */
    var revisionFailure: Exception? = null

    override suspend fun revision(endpoint: SyncEndpoint, token: String): ApiResult<RevisionResponse> {
        revisionCalls += endpoint to token
        revisionGate?.await()
        revisionFailure?.let { throw it }
        return revisionResult
    }

    override suspend fun sync(endpoint: SyncEndpoint, token: String, request: SyncRequest): ApiResult<SyncResponse> {
        val call = SyncCall(endpoint, token, request)
        syncCalls += call
        return onSync(call, syncCalls.size)
    }

    override suspend fun completePairing(
        endpoint: SyncEndpoint,
        code: String,
        deviceName: String,
    ): ApiResult<PairingResponse> {
        val call = PairCall(endpoint, code, deviceName)
        pairCalls += call
        return onPair(call)
    }
}
