package com.rolla.musicplayer.core.data.repository

import com.rolla.musicplayer.core.model.CUSTOM_TAG_NAME_MAX_LENGTH
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.TagSyncState
import kotlinx.coroutines.flow.Flow

/** The outcome of [TagSyncRepository.applySyncResult]. */
sealed interface ApplySyncResult {
    /** The answer is applied; [newCount] entries of the merged lists (both kinds) were not in what the phone sent. */
    data class Applied(val newCount: Int) : ApplySyncResult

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
     * counters and stores [revision] with [now] (epoch milliseconds) and the new-entry count as the sync state.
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

    /** Forgets the sync state (Unpair). The pending file updates are kept: they describe this phone's files. */
    suspend fun clearSyncState()
}
