package com.rolla.musicplayer.core.database.dao

import com.rolla.musicplayer.core.database.entity.SyncFileUpdateEntity
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.FileOpKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** The pure steps of [TagSyncDao.applySync]'s file-update queueing (tag sync phase B, Task 2 fix round 1). */
class FileUpdateQueueTest {

    private fun remap(from: Long, to: Long, kind: CustomTagKind = CustomTagKind.TAG) =
        FileOp(kind, FileOpKind.REMAP, from, to)

    private fun ids(tags: Set<Long> = emptySet(), subTags: Set<Long> = emptySet()) = CustomTagIds(tags, subTags)

    @Suppress("LongParameterList")
    private fun row(
        songId: String,
        removedTags: String = "",
        addedTags: String = "",
        removedSubTags: String = "",
        addedSubTags: String = "",
        createdAt: Long = 1L,
    ) = SyncFileUpdateEntity(songId, removedTags, addedTags, removedSubTags, addedSubTags, createdAt)

    @Test
    fun fromsByKind_groupsTheFromsOfEachKind() {
        val ops = listOf(remap(1L, 2L), remap(3L, 4L), remap(1L, 5L, CustomTagKind.SUBTAG), remap(1L, 6L))

        assertEquals(
            mapOf(CustomTagKind.TAG to setOf(1L, 3L), CustomTagKind.SUBTAG to setOf(1L)),
            FileUpdateQueue.fromsByKind(ops),
        )
    }

    // Task 1 ruling: a song whose pending row adds a `from` is affected even if its links do not carry it; a pending
    // add of the same number in the other kind is not. Mutation: select by link carriers only → RED; ignore the kind
    // → "s" selected → RED.
    @Test
    fun affected_isLinkCarriersPlusPendingAddsOfAFromPerKind() {
        val pending = mapOf(
            "p" to row("p", removedTags = "14", addedTags = "15").toDiff(),
            "s" to row("s", addedSubTags = "15").toDiff(),
            "q" to row("q", addedTags = "99").toDiff(),
        )

        val affected = FileUpdateQueue.affected(mapOf(CustomTagKind.TAG to setOf(15L)), listOf("x", "x"), pending)

        assertEquals(listOf("p", "x"), affected.toList())
    }

    // Mutation: created_at = now for every row → "a" gets 9 → RED.
    @Test
    fun writes_newRowGetsNow_updatedRowKeepsItsCreatedAt() {
        val links = mapOf("a" to ids(tags = setOf(1L)), "b" to ids(tags = setOf(2L)))
        val pendingRows = mapOf("a" to row("a", "1", "2", createdAt = 4L))

        val writes = FileUpdateQueue.writes(listOf(remap(2L, 3L)), links, pendingRows, now = 9L)

        assertEquals(listOf(row("a", "1", "3", createdAt = 4L), row("b", "2", "3", createdAt = 9L)), writes.upserts)
        assertEquals(emptyList<String>(), writes.deletes)
    }

    // Controller ruling: an affected song's pending row that cancelled out is deleted; a pending row of a song the
    // batch does not affect is neither rewritten nor deleted. Mutation: no deletes → ["a"] missing → RED.
    @Test
    fun writes_cancelledPendingRowIsDeleted() {
        val links = mapOf("a" to ids(tags = setOf(1L)))
        val pendingRows = mapOf("a" to row("a", "1", "2"), "b" to row("b", "7", "8"))

        val writes = FileUpdateQueue.writes(listOf(remap(2L, 1L)), links, pendingRows, now = 9L)

        assertEquals(emptyList<SyncFileUpdateEntity>(), writes.upserts)
        assertEquals(listOf("a"), writes.deletes)
    }

    // Task 1 ruling: pending −14 +15, no links (EMPTY), batch 15→16 → removed EMPTY, added {16}.
    @Test
    fun writes_affectedSongWithoutLinks_isReplanned() {
        val writes = FileUpdateQueue.writes(
            listOf(remap(15L, 16L)),
            mapOf("a" to CustomTagIds.EMPTY),
            mapOf("a" to row("a", "14", "15", createdAt = 2L)),
            now = 9L,
        )

        assertEquals(listOf(row("a", addedTags = "16", createdAt = 2L)), writes.upserts)
        assertEquals(emptyList<String>(), writes.deletes)
    }

    // Phase C: the upserts are exactly the rows this batch inserts or changes (`queuedSongs`). "a" (links {1}, pending
    // −1 +2) is affected by 1→3 but its plan is the same row (before {2} has no 1); "b" is new; "c" (links {1, 7},
    // pending −7 +8) changes to −1,7 +3,8. Mutation: keep the unchanged row → 3 upserts → RED.
    @Test
    fun writes_rowThePlanLeavesAsItWas_isNotRewritten() {
        val links = mapOf("a" to ids(tags = setOf(1L)), "b" to ids(tags = setOf(1L)), "c" to ids(tags = setOf(1L, 7L)))
        val pendingRows = mapOf("a" to row("a", "1", "2", createdAt = 2L), "c" to row("c", "7", "8", createdAt = 3L))

        val writes = FileUpdateQueue.writes(listOf(remap(1L, 3L)), links, pendingRows, now = 9L)

        assertEquals(listOf(row("b", "1", "3", createdAt = 9L), row("c", "1,7", "3,8", createdAt = 3L)), writes.upserts)
        assertEquals(emptyList<String>(), writes.deletes)
    }

    // Phase C gap: a row whose lists don't decode is set apart by song ID, never thrown and never read as fewer IDs.
    // Mutation: decode with an unguarded toDiff() → NumberFormatException → RED; treat a damaged row as valid → RED.
    @Test
    fun decode_setsRowsWhoseListsDoNotDecodeApart() {
        val rows = listOf(
            row("a", "1", "2"),
            row("b", removedTags = "3,x"),
            row("c", addedSubTags = ",4"),
            row("d", removedSubTags = "5"),
        )

        val decoded = FileUpdateQueue.decode(rows)

        assertEquals(listOf(row("a", "1", "2"), row("d", removedSubTags = "5")), decoded.valid)
        assertEquals(listOf("b", "c"), decoded.damaged)
    }

    // Control: nothing damaged, nothing set apart, the order kept.
    @Test
    fun decode_allValid_keepsEveryRowInOrder() {
        val rows = listOf(row("b", addedTags = "9"), row("a", "1", "2"))

        val decoded = FileUpdateQueue.decode(rows)

        assertEquals(rows, decoded.valid)
        assertEquals(emptyList<String>(), decoded.damaged)
    }
}
