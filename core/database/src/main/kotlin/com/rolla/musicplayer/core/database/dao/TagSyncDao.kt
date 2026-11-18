package com.rolla.musicplayer.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.rolla.musicplayer.core.database.entity.CustomTagEntity
import com.rolla.musicplayer.core.database.entity.SongCustomTagCrossRef
import com.rolla.musicplayer.core.database.entity.SyncFileUpdateEntity
import com.rolla.musicplayer.core.database.entity.TagSyncStateEntity
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.FileOp
import kotlinx.coroutines.flow.Flow

/**
 * Tag sync's Room side (v8, tag sync phase B): the single sync state row (`tag_sync_state`), the per-song file-update
 * queue (`sync_file_updates`) and [applySync], the one transaction that applies a sync answer.
 *
 * The primitives ([currentTags], [deleteAllTags], [insertTags], [raiseCounter], [upsertState], [deleteUpdates],
 * [upsertUpdates], [linksOfChunk], [songIdsCarryingAnyChunk]) are interface members so the `@Transaction` default
 * body can compose them inside one transaction (the same reason as [CustomTagDao]); callers use the other members.
 * [raiseCounter] is the same statement as [CustomTagDao.raiseCounter]. The list-taking primitives are called in chunks
 * of [MAX_BOUND_IDS], below SQLite's 999 bound-variable limit before 3.32 (Android before API 31; minSdk is 24).
 */
@Suppress("TooManyFunctions")
@Dao
interface TagSyncDao {

    /** The sync state, or null when this phone has never synced (or was unpaired). */
    @Query("SELECT * FROM tag_sync_state WHERE id = ${TagSyncStateEntity.SINGLE_ROW_ID}")
    suspend fun state(): TagSyncStateEntity?

    /** [state] as a stream that emits again whenever the row changes. */
    @Query("SELECT * FROM tag_sync_state WHERE id = ${TagSyncStateEntity.SINGLE_ROW_ID}")
    fun observeState(): Flow<TagSyncStateEntity?>

    /** Every pending file update, by song ID. */
    @Query("SELECT * FROM sync_file_updates ORDER BY song_id ASC")
    suspend fun pendingUpdates(): List<SyncFileUpdateEntity>

    /** The number of songs with a pending file update, emitted again whenever the queue changes. */
    @Query("SELECT COUNT(*) FROM sync_file_updates")
    fun observePendingCount(): Flow<Int>

    /**
     * Applies a sync answer, all or nothing, iff the phone's lists still equal what was sent.
     *
     * The compare-and-swap: the current `custom_tags` rows of each kind must equal [expectedTags] and [expectedSubTags]
     * exactly, as (kind, id, name) per entry (order aside; a duplicate in an expected list never matches). If they do
     * not (a tag was added, renamed or deleted on the phone since the export), returns false and writes nothing; the
     * caller syncs again from the current lists. If they do, in this order:
     * 1. queues the file updates of [ops]: the affected songs, per kind, are those whose links carry any op's `from`
     *    and those whose pending row's added set holds one; their links (`CustomTagIds.EMPTY` for none) and pending
     *    rows, read here, go to `TagFileUpdatePlanner.plan` (through [FileUpdateQueue]); each planned diff is upserted
     *    (a new row gets [now] as its `created_at`, an updated row keeps its own), and an affected song's pending row
     *    the plan dropped (its diff cancelled out) is deleted;
     * 2. replaces both lists with [newTags] and [newSubTags] (as [CustomTagDao.replaceAll]: song links are kept);
     * 3. raises each kind's counter to the highest of its new list's IDs and [counterTag] / [counterSubTag], never
     *    lowering it (a counter of 0 or less is ignored);
     * 4. stores [state] as the single state row.
     * Returns true.
     *
     * The `@Transaction` is load-bearing: the check, the reads the plan is made from and the writes must not
     * interleave with a tag the user adds or a file pass that changes a song's links meanwhile, and a failure in any
     * step (a clash in the new lists, a damaged pending row) rolls every write back, so a sync answer is never half
     * applied and its file ops are planned exactly once.
     *
     * @throws IllegalArgumentException, before anything is written, when an entry is in the wrong kind's list or
     * [state] is not the single row ([TagSyncStateEntity.SINGLE_ROW_ID]).
     */
    @Suppress("LongParameterList")
    @Transaction
    suspend fun applySync(
        expectedTags: List<CustomTagEntity>,
        expectedSubTags: List<CustomTagEntity>,
        newTags: List<CustomTagEntity>,
        newSubTags: List<CustomTagEntity>,
        counterTag: Long,
        counterSubTag: Long,
        state: TagSyncStateEntity,
        ops: List<FileOp>,
        now: Long,
    ): Boolean {
        require((expectedTags + newTags).all { it.kind == CustomTagKind.TAG }) { "tags must all be TAG entries" }
        require((expectedSubTags + newSubTags).all { it.kind == CustomTagKind.SUBTAG }) {
            "subTags must all be SUBTAG entries"
        }
        require(state.id == TagSyncStateEntity.SINGLE_ROW_ID) { "state must be the single state row" }

        val current = currentTags()
        val unchanged = current.filter { it.kind == CustomTagKind.TAG }.sameEntriesAs(expectedTags) &&
            current.filter { it.kind == CustomTagKind.SUBTAG }.sameEntriesAs(expectedSubTags)
        if (!unchanged) return false

        queueFileUpdates(ops, now)
        deleteAllTags()
        insertTags(newTags + newSubTags)
        raiseCounterIfPositive(CustomTagKind.TAG, maxOf(newTags.maxOfOrNull { it.id } ?: 0L, counterTag))
        raiseCounterIfPositive(CustomTagKind.SUBTAG, maxOf(newSubTags.maxOfOrNull { it.id } ?: 0L, counterSubTag))
        upsertState(state)
        return true
    }

    /** Deletes the sync state (Unpair). The pending file updates are kept: they describe the phone's files. */
    @Query("DELETE FROM tag_sync_state")
    suspend fun clearState()

    @Query("SELECT * FROM custom_tags ORDER BY kind ASC, id ASC")
    suspend fun currentTags(): List<CustomTagEntity>

    @Query("DELETE FROM custom_tags")
    suspend fun deleteAllTags()

    @Insert
    suspend fun insertTags(tags: List<CustomTagEntity>)

    /** As [CustomTagDao.raiseCounter]: raises the kind's counter to [candidate], never lowering it. */
    @Query(
        """
        INSERT OR REPLACE INTO custom_tag_counters (kind, highest_id)
        VALUES (:kind, MAX(:candidate, COALESCE((SELECT highest_id FROM custom_tag_counters WHERE kind = :kind), 0)))
        """,
    )
    suspend fun raiseCounter(kind: CustomTagKind, candidate: Long)

    @Upsert
    suspend fun upsertState(state: TagSyncStateEntity)

    @Query("DELETE FROM sync_file_updates WHERE song_id IN (:songIds)")
    suspend fun deleteUpdates(songIds: List<String>)

    @Upsert
    suspend fun upsertUpdates(updates: List<SyncFileUpdateEntity>)

    @Query("SELECT * FROM song_custom_tags WHERE song_id IN (:songIds)")
    suspend fun linksOfChunk(songIds: List<String>): List<SongCustomTagCrossRef>

    @Query("SELECT DISTINCT song_id FROM song_custom_tags WHERE kind = :kind AND tag_id IN (:ids)")
    suspend fun songIdsCarryingAnyChunk(kind: CustomTagKind, ids: List<Long>): List<String>

    companion object {
        /** The most IDs one statement binds (SQLite before 3.32 allows 999 variables in all). */
        const val MAX_BOUND_IDS = 900
    }
}

/**
 * Step 1 of [TagSyncDao.applySync], inside its transaction: selects the songs [ops] affect, plans their diffs from the
 * links and pending rows read now, upserts the planned rows and deletes the affected rows that cancelled out (the pure
 * steps are [FileUpdateQueue]'s).
 */
private suspend fun TagSyncDao.queueFileUpdates(ops: List<FileOp>, now: Long) {
    if (ops.isEmpty()) return
    val pendingRows = pendingUpdates().associateBy { it.songId }
    val froms = FileUpdateQueue.fromsByKind(ops)
    val linkCarriers = froms.flatMap { (kind, ids) ->
        ids.toList().chunked(TagSyncDao.MAX_BOUND_IDS).flatMap { songIdsCarryingAnyChunk(kind, it) }
    }
    val affected = FileUpdateQueue.affected(froms, linkCarriers, pendingRows.mapValues { (_, row) -> row.toDiff() })
    if (affected.isEmpty()) return

    val writes = FileUpdateQueue.writes(ops, linksOf(affected.toList()), pendingRows, now)
    upsertUpdates(writes.upserts)
    writes.deletes.chunked(TagSyncDao.MAX_BOUND_IDS).forEach { deleteUpdates(it) }
}

/** Each of [songIds]'s links as [CustomTagIds], [CustomTagIds.EMPTY] for a song with none. */
private suspend fun TagSyncDao.linksOf(songIds: List<String>): Map<String, CustomTagIds> {
    val rows = songIds.chunked(TagSyncDao.MAX_BOUND_IDS).flatMap { linksOfChunk(it) }.groupBy { it.songId }
    return songIds.associateWith { songId ->
        val songRows = rows[songId].orEmpty()
        CustomTagIds(
            tagIds = songRows.filter { it.kind == CustomTagKind.TAG }.mapTo(mutableSetOf()) { it.tagId },
            subTagIds = songRows.filter { it.kind == CustomTagKind.SUBTAG }.mapTo(mutableSetOf()) { it.tagId },
        )
    }
}

private suspend fun TagSyncDao.raiseCounterIfPositive(kind: CustomTagKind, candidate: Long) {
    if (candidate > 0) raiseCounter(kind, candidate)
}

/** Equal as (kind, id, name) per entry, order aside; a duplicate on either side makes the sizes differ. */
private fun List<CustomTagEntity>.sameEntriesAs(expected: List<CustomTagEntity>): Boolean {
    fun List<CustomTagEntity>.keys() = map { Triple(it.kind, it.id, it.name) }.sortedBy { it.second }
    return keys() == expected.keys()
}
