package com.rolla.musicplayer.core.data.repository

import com.rolla.musicplayer.core.model.CUSTOM_TAG_NAME_MAX_LENGTH
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.SongTagDiff
import com.rolla.musicplayer.core.model.TagSyncState
import kotlinx.coroutines.flow.Flow

/** The outcome of [TagSyncRepository.applySyncResult]. */
sealed interface ApplySyncResult {
    /**
     * The answer is applied; [newCount] entries of the merged lists (both kinds) were not in what the phone sent, and
     * [queuedSongs] songs got a pending file update that is new or changed by this answer (a row it left as it was, or
     * deleted because the diff cancelled out, is not counted).
     */
    data class Applied(val newCount: Int, val queuedSongs: Int) : ApplySyncResult

    /** The phone's lists changed since the export that was sent; nothing was written. Sync again from the new lists. */
    data object ListsChanged : ApplySyncResult

    /**
     * The merged lists break the import rules, lack an entry the phone sent that no op of its kind removes (a strip or
     * a remap from that ID), or a counter set holds more than one ID or one outside 0 to the ID ceiling; nothing was
     * written. The sent lists' own names are never the cause: they are checked only against the stored rows.
     */
    data object InvalidLists : ApplySyncResult
}

/**
 * One song's pending file update as Apply reads it: the [diff] to write into the song's file, and a [token] (the queue
 * row as it was read) that [TagSyncRepository.completeFileUpdate] compares with the row then, so a newer diff a sync
 * queued meanwhile is never removed. Build one only through [TagSyncRepository.pendingFileUpdates] (a fake may pass any
 * token to its own fake).
 */
data class PendingFileUpdate(val diff: SongTagDiff, internal val token: Any)

/**
 * This phone's side of tag sync in Room: the sync state (the master's revision last merged) and the per-song
 * file-update queue a sync answer fills. A sync answer is applied all or nothing ([applySyncResult]).
 */
interface TagSyncRepository {

    /** The sync state, or null before the first sync (or after [clearSyncState]); emits again when it changes. */
    fun observeState(): Flow<TagSyncState?>

    /** The number of songs whose file still has a custom tag update pending; emits again when it changes. */
    fun observePendingFileUpdateCount(): Flow<Int>

    /** The sync state, or null before the first sync (or after [clearSyncState]). */
    suspend fun state(): TagSyncState?

    /** True when the custom tag lists differ from what the last applied sync left, or when no sync was applied. */
    suspend fun hasUnsyncedListChanges(): Boolean

    /**
     * Applies a sync answer iff the phone's lists still equal [sent] (the export the request carried).
     *
     * [merged] is validated like an import (names trimmed, 1 to [CUSTOM_TAG_NAME_MAX_LENGTH] code points, IDs in
     * range, no two entries of a list sharing an ID or a name ignoring case) and must hold every ID of [sent] (per
     * kind) that no op of its kind in [ops] has as its `from`, and [counters] (the master's counters) must hold at most
     * one ID per kind, in 0 to the ID ceiling (an empty set reads as 0, which raises nothing). If a check fails, the
     * result is [ApplySyncResult.InvalidLists] and nothing is written. [sent] is not checked against the rules.
     * Otherwise one transaction checks the lists against [sent] ([ApplySyncResult.ListsChanged] when they differ,
     * nothing written), queues the file updates of [ops] (in order), replaces the lists with [merged], raises the
     * counters and stores [revision] with [now] (epoch milliseconds) and the new-entry count as the sync state. A
     * pending row whose ID lists don't decode is deleted in that transaction (one warning, naming the rule only)
     * instead of failing the answer; [ApplySyncResult.Applied.queuedSongs] counts the rows the answer inserted or
     * changed.
     */
    @Suppress("LongParameterList") // The sync answer's parts, as the engine receives them.
    suspend fun applySyncResult(
        sent: CustomTagListFile,
        merged: CustomTagListFile,
        counters: CustomTagIds,
        revision: Long,
        ops: List<FileOp>,
        now: Long,
    ): ApplySyncResult

    /**
     * Every pending file update, by song ID, each with the row it was read from. A row whose ID lists don't decode is
     * deleted in the same transaction, with one warning naming the rule only, and is not returned.
     */
    suspend fun pendingFileUpdates(): List<PendingFileUpdate>

    /**
     * True iff [update]'s queue row is still the row [pendingFileUpdates] read (same song, same lists, same
     * `created_at`): Apply writes a file only from a row no sync has changed since it was read.
     */
    suspend fun isFileUpdatePending(update: PendingFileUpdate): Boolean

    /**
     * Removes [update]'s queue row iff it is still the row [pendingFileUpdates] read (same song, same lists, same
     * `created_at`); call it only after the song's file was written or found already correct, or its format can't be
     * written. In the same transaction, when [fileIds] is not null (the IDs now in the file: written, or read and
     * already correct), the song's links become [fileIds], its file-tags generation is bumped (a file pass read of the
     * old file is then dropped) and each kind's counter is raised to the highest of them, as a file pass read would; so
     * the next sync plans from links that match the file. Null (a format that can't take the field) leaves the links.
     * Returns false and writes nothing when a sync changed the row meanwhile (the newer diff stays pending) or it is
     * gone.
     */
    suspend fun completeFileUpdate(update: PendingFileUpdate, fileIds: CustomTagIds?): Boolean

    /** Forgets the sync state (Unpair). The pending file updates are kept: they describe this phone's files. */
    suspend fun clearSyncState()
}
