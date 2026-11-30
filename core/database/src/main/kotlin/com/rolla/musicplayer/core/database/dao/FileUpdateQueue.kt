package com.rolla.musicplayer.core.database.dao

import com.rolla.musicplayer.core.database.entity.SyncFileUpdateEntity
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.SongTagDiff
import com.rolla.musicplayer.core.model.TagFileUpdatePlanner
import java.util.SortedSet

/**
 * The pure steps of [TagSyncDao.applySync]'s file-update queueing, apart from the queries so the JVM tests reach them.
 * The DAO runs them inside its transaction, on links and pending rows it reads there.
 */
internal object FileUpdateQueue {

    /**
     * The rows to upsert, each one new or changed (so their number is the batch's queued songs), and the song IDs
     * whose rows to delete.
     */
    data class Writes(val upserts: List<SyncFileUpdateEntity>, val deletes: List<String>)

    /** [valid]: the rows whose ID lists decode, in their order; [damaged]: the song IDs of the rows that don't. */
    data class Decoded(val valid: List<SyncFileUpdateEntity>, val damaged: List<String>)

    /**
     * Sets apart the rows whose ID lists [SyncFileUpdateEntity.toDiff] can't decode. Such a row is never read as
     * fewer IDs (the queue drives file writes) and never thrown (it would fail every sync and every Apply): the DAO
     * deletes it.
     */
    fun decode(rows: List<SyncFileUpdateEntity>): Decoded {
        val (valid, damaged) = rows.partition { it.decodes() }
        return Decoded(valid = valid, damaged = damaged.map { it.songId })
    }

    /** Each kind's op `from`s; a kind without ops is absent. */
    fun fromsByKind(ops: List<FileOp>): Map<CustomTagKind, Set<Long>> =
        ops.groupBy { it.kind }.mapValues { (_, kindOps) -> kindOps.mapTo(mutableSetOf()) { it.from } }

    /**
     * The songs the batch affects: [linkCarriers] (the songs whose links carry a `from` of its kind) plus the songs
     * whose [pending] diff adds a `from` of its kind, each once, by song ID.
     */
    fun affected(
        froms: Map<CustomTagKind, Set<Long>>,
        linkCarriers: Collection<String>,
        pending: Map<String, SongTagDiff>,
    ): SortedSet<String> {
        val affected = linkCarriers.toSortedSet()
        froms.forEach { (kind, kindFroms) ->
            pending.values.filter { diff -> diff.added.of(kind).any { it in kindFroms } }.mapTo(affected) { it.songId }
        }
        return affected
    }

    /**
     * Plans [ops] for the affected songs, the keys of [links] (each song's current links, [CustomTagIds.EMPTY] for
     * none), composed onto their [pendingRows]: every planned diff that differs from the song's pending row becomes a
     * row to upsert (a new row created at [now], an updated one keeping its `created_at`; a plan equal to the pending
     * row is left alone), and every affected song with a pending row the plan dropped (its diff cancelled out) a row
     * to delete. Pending rows of songs not in [links] are left alone. [pendingRows] must all decode ([decode]).
     */
    fun writes(
        ops: List<FileOp>,
        links: Map<String, CustomTagIds>,
        pendingRows: Map<String, SyncFileUpdateEntity>,
        now: Long,
    ): Writes {
        val affectedRows = pendingRows.filterKeys { it in links }
        val planned = TagFileUpdatePlanner.plan(ops, links, affectedRows.mapValues { (_, row) -> row.toDiff() })
        return Writes(
            upserts = planned.values.sortedBy { it.songId }
                .map { diff -> SyncFileUpdateEntity.of(diff, createdAt = affectedRows[diff.songId]?.createdAt ?: now) }
                .filter { row -> row != affectedRows[row.songId] },
            deletes = affectedRows.keys.filter { it !in planned }.sorted(),
        )
    }

    private fun SyncFileUpdateEntity.decodes(): Boolean = try {
        toDiff()
        true
    } catch (ignored: NumberFormatException) {
        false
    }

    private fun CustomTagIds.of(kind: CustomTagKind): Set<Long> = when (kind) {
        CustomTagKind.TAG -> tagIds
        CustomTagKind.SUBTAG -> subTagIds
    }
}
