package com.rolla.musicplayer.feature.tageditor.managetags

import com.rolla.musicplayer.core.data.repository.PendingFileUpdate
import com.rolla.musicplayer.core.data.repository.TagSyncRepository
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.SongTagDiff
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.sync.SyncOutcome
import com.rolla.musicplayer.core.sync.TagSyncEngine
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tag sync as Manage tags sees it: a mockk [TagSyncEngine] whose [TagSyncEngine.observePaired],
 * [TagSyncEngine.isSyncing] and [TagSyncEngine.lastOutcome] are [paired], [syncing] and [last], and a mockk
 * [TagSyncRepository] whose [TagSyncRepository.observeState] is [state]. [TagSyncEngine.syncNow] answers from
 * [syncAnswer] (it may suspend, to hold a sync in flight); [TagSyncEngine.unpair] does nothing;
 * [TagSyncEngine.runExclusive] runs its block, with [isExclusive] true meanwhile. As in the engine, one mutex
 * serialises [TagSyncEngine.syncNow]'s answer and [TagSyncEngine.runExclusive]'s blocks: a block waits for a sync in
 * flight, and a sync requested meanwhile waits for the block. The repository's
 * [TagSyncRepository.clearSyncState] runs [onClearSyncState] (it may read what the lists hold at that moment), and its
 * file-update queue is [fileUpdates]; each `completeFileUpdate` call is recorded in [completions]. Calls are checked on
 * [engine] and [repository] with mockk.
 */
internal class FakeTagSync(isPaired: Boolean = false) {
    val paired = MutableStateFlow(isPaired)
    val syncing = MutableStateFlow(false)
    val last = MutableStateFlow<SyncOutcome?>(null)
    val state = MutableStateFlow<TagSyncState?>(null)
    var syncAnswer: suspend () -> SyncOutcome = { SyncOutcome.Synced(newCount = 0, at = 0L) }
    var onClearSyncState: suspend () -> Unit = {}
    val fileUpdates = FakeFileUpdateQueue()

    /** Every `completeFileUpdate` call, in order, whether or not it removed the row. */
    val completions = mutableListOf<Completion>()

    private var exclusiveDepth = 0

    /** The engine's mutex: held by a sync's answer and by a [TagSyncEngine.runExclusive] block. */
    private val lock = Mutex()

    /** True while a [TagSyncEngine.runExclusive] block runs: no sync could start meanwhile. */
    val isExclusive: Boolean get() = exclusiveDepth > 0

    val engine: TagSyncEngine = mockk {
        every { observePaired() } returns paired
        every { isSyncing } returns syncing
        every { lastOutcome } returns last
        coEvery { syncNow() } coAnswers { lock.withLock { syncAnswer() } }
        coEvery { unpair() } just Runs
        coEvery { runExclusive<Any?>(any()) } coAnswers {
            lock.withLock {
                exclusiveDepth++
                try {
                    firstArg<suspend () -> Any?>().invoke()
                } finally {
                    exclusiveDepth--
                }
            }
        }
    }

    val repository: TagSyncRepository = mockk {
        every { observeState() } returns state
        coEvery { clearSyncState() } coAnswers { onClearSyncState() }
        every { observePendingFileUpdateCount() } returns fileUpdates.count
        coEvery { pendingFileUpdates() } coAnswers { fileUpdates.rows.values.toList() }
        coEvery { isFileUpdatePending(any()) } coAnswers { fileUpdates.isPending(firstArg()) }
        coEvery { completeFileUpdate(any(), any()) } coAnswers {
            val update = firstArg<PendingFileUpdate>()
            val fileIds = secondArg<CustomTagIds?>()
            completions += Completion(update.diff.songId, fileIds, insideExclusive = isExclusive)
            fileUpdates.complete(update)
        }
    }

    /** One `completeFileUpdate(update, fileIds)` call: the song, the IDs passed, and whether it ran exclusive. */
    data class Completion(val songId: String, val fileIds: CustomTagIds?, val insideExclusive: Boolean)
}

/**
 * The per-song file-update queue in memory, one row per song as in Room. Each [queue] makes a new row with a new token
 * (as a new `created_at` would), and [complete] is the repository's compare-and-swap: it removes a row only while it is
 * still the one that was read ([isPending]). [count] follows the rows.
 */
internal class FakeFileUpdateQueue {
    val rows = linkedMapOf<String, PendingFileUpdate>()
    val count = MutableStateFlow(0)
    private var nextToken = 1L

    /** Queues [diff] for its song, replacing any row it had; returns the new row. */
    fun queue(diff: SongTagDiff): PendingFileUpdate =
        PendingFileUpdate(diff, token = nextToken++).also {
            rows[diff.songId] = it
            count.value = rows.size
        }

    fun isPending(update: PendingFileUpdate): Boolean = rows[update.diff.songId] == update

    fun complete(update: PendingFileUpdate): Boolean {
        if (!isPending(update)) return false
        rows.remove(update.diff.songId)
        count.value = rows.size
        return true
    }
}
