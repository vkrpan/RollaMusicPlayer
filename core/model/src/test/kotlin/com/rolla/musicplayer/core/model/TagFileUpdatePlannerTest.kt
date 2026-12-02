package com.rolla.musicplayer.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TagFileUpdatePlannerTest {

    private fun ids(tags: Set<Long> = emptySet(), subTags: Set<Long> = emptySet()) = CustomTagIds(tags, subTags)

    private fun remap(from: Long, to: Long, kind: CustomTagKind = CustomTagKind.TAG) =
        FileOp(kind, FileOpKind.REMAP, from = from, to = to)

    private fun strip(from: Long, kind: CustomTagKind = CustomTagKind.TAG) =
        FileOp(kind, FileOpKind.STRIP, from = from, to = null)

    private fun diff(songId: String, removed: CustomTagIds, added: CustomTagIds) =
        songId to SongTagDiff(songId, removed = removed, added = added)

    @Test
    fun plan_remapPresent_removesFromAndAddsTo() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 14, to = 15)),
            links = mapOf("a" to ids(tags = setOf(14, 2))),
            pending = emptyMap(),
        )

        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(14)), added = ids(tags = setOf(15)))), plan)
    }

    @Test
    fun plan_remapOntoAnIdTheSongAlreadyCarries_onlyRemovesFrom() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 14, to = 15)),
            links = mapOf("a" to ids(tags = setOf(14, 15))),
            pending = emptyMap(),
        )

        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(14)), added = ids())), plan)
    }

    @Test
    fun plan_remapAbsent_noRow() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 14, to = 15)),
            links = mapOf("a" to ids(tags = setOf(3))),
            pending = emptyMap(),
        )

        assertEquals(emptyMap<String, SongTagDiff>(), plan)
    }

    @Test
    fun plan_strip_removesFrom() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(strip(from = 14)),
            links = mapOf("a" to ids(tags = setOf(14, 2), subTags = setOf(14))),
            pending = emptyMap(),
        )

        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(14)), added = ids())), plan)
    }

    @Test
    fun plan_opsOfTheOtherKind_leaveTheSongsIdsOfThisKindUntouched() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 14, to = 15, kind = CustomTagKind.SUBTAG), strip(from = 7)),
            links = mapOf(
                "tagOnly" to ids(tags = setOf(14)),
                "both" to ids(tags = setOf(14), subTags = setOf(14, 7)),
            ),
            pending = emptyMap(),
        )

        // A subtag remap of 14 leaves tag 14 alone, and a tag strip of 7 leaves subtag 7 alone.
        assertEquals(
            mapOf(diff("both", removed = ids(subTags = setOf(14)), added = ids(subTags = setOf(15)))),
            plan,
        )
    }

    @Test
    fun plan_appliesOpsInOrder() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 14, to = 15), remap(from = 3, to = 14)),
            links = mapOf("a" to ids(tags = setOf(3))),
            pending = emptyMap(),
        )

        // 14→15 finds no 14, then 3→14 gives 14. Applied the other way round, the song would end with 15.
        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(3)), added = ids(tags = setOf(14)))), plan)
    }

    @Test
    fun plan_chainAcrossBatches_composes() {
        val links = mapOf("a" to ids(tags = setOf(14)))

        val first = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 14, to = 15)),
            links = links,
            pending = emptyMap(),
        )
        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(14)), added = ids(tags = setOf(15)))), first)

        // The user has not applied the first batch: Room still links 14, but the song's effective IDs are {15}, which
        // hold no 3, so the second batch's 3→14 must not touch it (the file must end with 15, not 14).
        val second = TagFileUpdatePlanner.plan(ops = listOf(remap(from = 3, to = 14)), links = links, pending = first)
        assertEquals(first, second)
    }

    @Test
    fun plan_pendingDiff_isComposedWithTheNewBatch() {
        val pending = mapOf(diff("a", removed = ids(tags = setOf(14)), added = ids(tags = setOf(15))))

        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(strip(from = 20), remap(from = 15, to = 16)),
            links = mapOf("a" to ids(tags = setOf(14, 20))),
            pending = pending,
        )

        // Room {14, 20}; effective {15, 20}; after {16}.
        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(14, 20)), added = ids(tags = setOf(16)))), plan)
    }

    @Test
    fun plan_pendingDiffWhoseResultEqualsTheLinks_isDropped() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 15, to = 14)),
            links = mapOf("a" to ids(tags = setOf(14))),
            pending = mapOf(diff("a", removed = ids(tags = setOf(14)), added = ids(tags = setOf(15)))),
        )

        assertEquals(emptyMap<String, SongTagDiff>(), plan)
    }

    @Test
    fun plan_onlyTheSongsInLinksArePlanned() {
        val otherRow = diff("other", removed = ids(tags = setOf(14)), added = ids(tags = setOf(30)))

        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(strip(from = 15)),
            links = mapOf("a" to ids(tags = setOf(15)), "other" to ids(tags = setOf(14))),
            pending = mapOf(otherRow),
        )

        // "other" is passed with its pending row; no op names 14 or 30, so its row comes back as it was.
        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(15)), added = ids()), otherRow), plan)
    }

    @Test
    fun plan_pendingSongMissingFromLinks_throws() {
        // A song with a pending row must be passed in links (EMPTY when it has none), or its row could not be
        // composed or cleared: the planner refuses rather than skip it silently.
        val error = assertThrows(IllegalArgumentException::class.java) {
            TagFileUpdatePlanner.plan(
                ops = listOf(strip(from = 15)),
                links = mapOf("a" to ids(tags = setOf(15))),
                pending = mapOf(diff("other", removed = ids(tags = setOf(14)), added = ids(tags = setOf(15)))),
            )
        }
        assertTrue(error.message.orEmpty().contains("pending"))
    }

    @Test
    fun plan_songWithNoLinksButPendingAdd_isPlanned() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 15, to = 16)),
            links = mapOf("a" to CustomTagIds.EMPTY),
            pending = mapOf(diff("a", removed = ids(tags = setOf(14)), added = ids(tags = setOf(15)))),
        )

        // The effective IDs {15} hold the op's 15, so the pending add moves on to 16. The diff is against the links,
        // which mirror the file: with no links the file holds no 14, so the pending −14 is dropped.
        assertEquals(mapOf(diff("a", removed = ids(), added = ids(tags = setOf(16)))), plan)
    }

    @Test
    fun plan_cancelledAddOnASongWithNoLinks_isDropped() {
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(strip(from = 15)),
            links = mapOf("a" to CustomTagIds.EMPTY),
            pending = mapOf(diff("a", removed = ids(tags = setOf(14)), added = ids(tags = setOf(15)))),
        )

        // The add cancels out and the file holds no 14 (no links), so nothing is left to write: no row, and the
        // caller deletes the pending one.
        assertEquals(emptyMap<String, SongTagDiff>(), plan)
    }

    @Test
    fun plan_sameBatchTwiceOnUnchangedLinks_isIdempotentOnlyThroughTheTransaction() {
        // The planner is not idempotent: a remap chain planned twice on the same links composes a second time. What
        // keeps one batch from being planned twice is Task 2's transaction, which stores the file updates together
        // with the new revision (all or nothing), so a batch whose answer was applied is never answered again and one
        // that was not applied left no pending rows behind.
        val ops = listOf(remap(from = 14, to = 15), remap(from = 3, to = 14))
        val links = mapOf("a" to ids(tags = setOf(3)))

        val once = TagFileUpdatePlanner.plan(ops = ops, links = links, pending = emptyMap())
        val twice = TagFileUpdatePlanner.plan(ops = ops, links = links, pending = once)

        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(3)), added = ids(tags = setOf(14)))), once)
        assertEquals(mapOf(diff("a", removed = ids(tags = setOf(3)), added = ids(tags = setOf(15)))), twice)
        assertNotEquals(once, twice)
    }

    // NTK-KI-14: YPS never echoes this phone's own delete back (its strip is filtered by origin). Manage tags strips
    // the deleted ID from the files at delete time, so the later answer can only carry other clients' remaps of it.

    @Test
    fun ownDelete_fileStrippedAtDeleteTime_remapOfTheDeletedIdQueuesNothing() {
        // Song "a" carried 5; the delete rewrote its file and dropped its link. Another client's remap 5→12 arrives.
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 5, to = 12)),
            links = mapOf("a" to ids(tags = setOf(2))),
            pending = emptyMap(),
        )

        assertEquals(emptyMap<String, SongTagDiff>(), plan)
    }

    @Test
    fun ownDelete_pendingAddRemappedOntoTheDeletedMappedId_isNeverWritten() {
        // A queued add of 5 survives the delete (the file did not carry 5 yet). The answer remaps 5→12, and YPS
        // deleted 12 (the mapped ID), so 12 is not in the lists: Apply's ∩ known keeps it out of the file.
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 5, to = 12)),
            links = mapOf("a" to ids(tags = setOf(2))),
            pending = mapOf(diff("a", removed = ids(), added = ids(tags = setOf(5)))),
        )

        assertEquals(mapOf(diff("a", removed = ids(), added = ids(tags = setOf(12)))), plan)
        val known = ids(tags = setOf(2))
        assertEquals(ids(tags = setOf(2)), plan.getValue("a").applyTo(inFile = ids(tags = setOf(2)), known))
    }

    @Test
    fun ownDelete_mappedIdStillLive_pendingAddIsWrittenButAStrippedFileIsNotRestored() {
        // Y10 / Y5.1: another client joined 5 into 12, which this phone kept, so YPS skipped the delete and 12 stays
        // in the lists. A queued add of 5 lands on 12. A file the delete already stripped of 5 is not given 12 back:
        // the known limit recorded for NTK-KI-14 (the phone user's delete wins on this phone's files).
        val plan = TagFileUpdatePlanner.plan(
            ops = listOf(remap(from = 5, to = 12)),
            links = mapOf("pending" to ids(tags = setOf(2)), "stripped" to ids(tags = setOf(2))),
            pending = mapOf(diff("pending", removed = ids(), added = ids(tags = setOf(5)))),
        )

        val known = ids(tags = setOf(2, 12))
        assertEquals(setOf("pending"), plan.keys)
        assertEquals(ids(tags = setOf(2, 12)), plan.getValue("pending").applyTo(inFile = ids(tags = setOf(2)), known))
    }
}
