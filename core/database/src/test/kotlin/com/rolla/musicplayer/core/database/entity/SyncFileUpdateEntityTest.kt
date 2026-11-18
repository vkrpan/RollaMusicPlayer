package com.rolla.musicplayer.core.database.entity

import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.SongTagDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

/** The comma-list codec of the v8 file-update queue rows (tag sync phase B, Task 2). */
class SyncFileUpdateEntityTest {

    // Mutation: sort the IDs as strings (or not at all) → "100,15,2" → RED.
    @Test
    fun of_storesAscendingCommaLists() {
        val diff = SongTagDiff(
            songId = "a",
            removed = CustomTagIds(tagIds = setOf(14L, 3L), subTagIds = emptySet()),
            added = CustomTagIds(tagIds = setOf(15L, 2L, 100L), subTagIds = setOf(7L)),
        )

        val row = SyncFileUpdateEntity.of(diff, createdAt = 42L)

        assertEquals(SyncFileUpdateEntity("a", "3,14", "2,15,100", "", "7", 42L), row)
    }

    // Mutation: decode an empty column as setOf(0) (split gives [""]) → NumberFormatException or a stray 0 → RED.
    @Test
    fun toDiff_roundTripsIncludingEmptyLists() {
        val diff = SongTagDiff(
            songId = "a",
            removed = CustomTagIds(tagIds = setOf(14L), subTagIds = emptySet()),
            added = CustomTagIds(tagIds = emptySet(), subTagIds = setOf(1L, 40L)),
        )

        assertEquals(diff, SyncFileUpdateEntity.of(diff, createdAt = 0L).toDiff())
    }

    // A value the codec did not write is not silently read as fewer IDs: the queue drives file writes.
    @Test
    fun toDiff_corruptList_throws() {
        val row = SyncFileUpdateEntity("a", "3,x", "", "", "", 0L)

        try {
            row.toDiff()
            fail("A corrupt ID list must throw")
        } catch (expected: NumberFormatException) {
            // expected
        }
    }
}
