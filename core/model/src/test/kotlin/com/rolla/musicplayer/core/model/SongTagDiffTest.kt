package com.rolla.musicplayer.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SongTagDiffTest {

    private fun ids(tags: Set<Long> = emptySet(), subTags: Set<Long> = emptySet()) = CustomTagIds(tags, subTags)

    private fun diff(removed: CustomTagIds = ids(), added: CustomTagIds = ids()) =
        SongTagDiff("a", removed = removed, added = added)

    @Test
    fun apply_removesRemovedAndAddsAddedThatIsKnown() {
        val result = diff(removed = ids(tags = setOf(14)), added = ids(tags = setOf(15)))
            .applyTo(inFile = ids(tags = setOf(14, 2)), known = ids(tags = setOf(2, 15)))

        assertEquals(ids(tags = setOf(2, 15)), result)
    }

    @Test
    fun apply_neverAddsAnIdMissingFromTheList() {
        // 15 was deleted on the phone after the update was queued; it must stay deleted.
        val result = diff(removed = ids(tags = setOf(14)), added = ids(tags = setOf(15, 16), subTags = setOf(3)))
            .applyTo(inFile = ids(tags = setOf(14, 2)), known = ids(tags = setOf(2, 16)))

        assertEquals(ids(tags = setOf(2, 16)), result)
    }

    @Test
    fun apply_keepsIdsTheDiffDoesNotName() {
        // 2 and 9 are not named by the diff; 9 is not in the list either, and is still kept as it is.
        val result = diff(removed = ids(tags = setOf(14)), added = ids(subTags = setOf(5)))
            .applyTo(
                inFile = ids(tags = setOf(14, 2, 9), subTags = setOf(1)),
                known = ids(tags = setOf(2), subTags = setOf(1, 5)),
            )

        assertEquals(ids(tags = setOf(2, 9), subTags = setOf(1, 5)), result)
    }

    @Test
    fun apply_removedIdAbsentFromTheFile_isANoOp() {
        val result = diff(removed = ids(tags = setOf(14)))
            .applyTo(inFile = ids(tags = setOf(2)), known = ids(tags = setOf(2, 14)))

        assertEquals(ids(tags = setOf(2)), result)
    }

    @Test
    fun apply_isIdempotent() {
        val diff = diff(
            removed = ids(tags = setOf(14), subTags = setOf(7)),
            added = ids(tags = setOf(15, 16), subTags = setOf(8)),
        )
        val known = ids(tags = setOf(2, 15), subTags = setOf(1, 8))
        val inFile = ids(tags = setOf(14, 2, 9), subTags = setOf(7, 1))

        val once = diff.applyTo(inFile, known)
        val twice = diff.applyTo(once, known)

        assertEquals(once, twice)
    }

    @Test
    fun apply_kindsAreIndependent() {
        // Removing tag 7 leaves subtag 7 and removing subtag 9 leaves tag 9; subtag 15 being known does not let tag 15
        // in, and tag 4 being known does not let subtag 4 in.
        val result = diff(
            removed = ids(tags = setOf(7), subTags = setOf(9)),
            added = ids(tags = setOf(15), subTags = setOf(4)),
        ).applyTo(
            inFile = ids(tags = setOf(7, 2, 9), subTags = setOf(7, 9)),
            known = ids(tags = setOf(2, 4, 9), subTags = setOf(7, 9, 15)),
        )

        assertEquals(ids(tags = setOf(2, 9), subTags = setOf(7)), result)
    }

    @Test
    fun apply_addedIdAlreadyInTheFileButMissingFromTheList_isKept() {
        // `∩ known` only stops an ID being added; an ID the file already carries is left in place, not stripped.
        val result = diff(added = ids(tags = setOf(15)))
            .applyTo(inFile = ids(tags = setOf(15, 2)), known = ids(tags = setOf(2)))

        assertEquals(ids(tags = setOf(15, 2)), result)
    }
}
