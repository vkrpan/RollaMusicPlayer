package com.rolla.musicplayer.core.database.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rolla.musicplayer.core.database.MusicDatabase
import com.rolla.musicplayer.core.database.entity.CustomTagEntity
import com.rolla.musicplayer.core.database.entity.SongCustomTagCrossRef
import com.rolla.musicplayer.core.database.entity.SongEntity
import com.rolla.musicplayer.core.database.entity.SyncFileUpdateEntity
import com.rolla.musicplayer.core.database.entity.TagSyncStateEntity
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.FileOpKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The v8 tag sync state, the per-song file-update queue and the compare-and-swap [TagSyncDao.applySync], which plans
 * the file updates from the links and pending rows it reads inside its own transaction (tag sync phase B, Task 2), and
 * Apply's queue maintenance: [TagSyncDao.pendingRows] and [TagSyncDao.completeFileUpdate] (phase C, Task 2).
 */
@RunWith(AndroidJUnit4::class)
class TagSyncDaoTest {

    private lateinit var database: MusicDatabase
    private lateinit var dao: TagSyncDao
    private lateinit var tagDao: CustomTagDao
    private lateinit var songDao: SongDao

    /** The rows [seedSynced] leaves: "a" −1 +2, "b" SUBTAG −1 +3, both queued at time 1. */
    private val seededRows = listOf(row("a", "1", "2"), row("b", removedSubTags = "1", addedSubTags = "3"))

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MusicDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.tagSyncDao()
        tagDao = database.customTagDao()
        songDao = database.songDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun song(id: String, mediaStoreId: Long = id.hashCode().toLong()) = SongEntity(
        id = id,
        mediaStoreId = mediaStoreId,
        title = "Song $id",
        artist = "Artist",
        album = "Album",
        albumId = 10L,
        durationMs = 180_000L,
        trackNumber = 1,
        year = 2024,
        contentUri = "content://media/external/audio/media/$mediaStoreId",
        artworkUri = "rolla-artwork://song/$id",
        dateModified = 1_000L,
    )

    private fun tag(id: Long, name: String) = CustomTagEntity(CustomTagKind.TAG, id, name, name.lowercase())

    private fun subTag(id: Long, name: String) = CustomTagEntity(CustomTagKind.SUBTAG, id, name, name.lowercase())

    private fun remap(from: Long, to: Long, kind: CustomTagKind = CustomTagKind.TAG) =
        FileOp(kind, FileOpKind.REMAP, from, to)

    private fun strip(from: Long, kind: CustomTagKind = CustomTagKind.TAG) = FileOp(kind, FileOpKind.STRIP, from, null)

    @Suppress("LongParameterList")
    private fun row(
        songId: String,
        removedTags: String = "",
        addedTags: String = "",
        removedSubTags: String = "",
        addedSubTags: String = "",
        createdAt: Long = 1L,
    ) = SyncFileUpdateEntity(songId, removedTags, addedTags, removedSubTags, addedSubTags, createdAt)

    private fun state(revision: Long, at: Long? = 1_000L, newCount: Int = 0) =
        TagSyncStateEntity(revision = revision, lastSyncedAt = at, lastNewCount = newCount)

    /** Sets the song's links, as the file pass does. */
    private suspend fun links(songId: String, tags: Set<Long> = emptySet(), subTags: Set<Long> = emptySet()) {
        assertTrue(tagDao.applyFileTags(songId, CustomTagIds(tags, subTags), null, expectedGeneration = 0L))
    }

    private suspend fun tags(): List<CustomTagEntity> = tagDao.observeCustomTags(CustomTagKind.TAG).first()

    private suspend fun subTags(): List<CustomTagEntity> = tagDao.observeCustomTags(CustomTagKind.SUBTAG).first()

    private suspend fun counters() =
        tagDao.highestId(CustomTagKind.TAG) to tagDao.highestId(CustomTagKind.SUBTAG)

    /** applySync with the lists unchanged: the phone's current lists are both what was sent and what came back. */
    private suspend fun applyKeepingLists(state: TagSyncStateEntity, ops: List<FileOp> = emptyList(), now: Long = 1L) =
        dao.applySync(
            expectedTags = tags(),
            expectedSubTags = subTags(),
            newTags = tags(),
            newSubTags = subTags(),
            counterTag = 0L,
            counterSubTag = 0L,
            state = state,
            ops = ops,
            now = now,
        )

    /**
     * Songs "a" (links TAG 1) and "b" (links SUBTAG 1), TAG Techno 1, SUBTAG Peak 1, state revision 3, and the pending
     * rows of a first batch (TAG 1→2, SUBTAG 1→3) at time 1: [seededRows].
     */
    private suspend fun seedSynced() {
        songDao.upsertSongs(listOf(song("a", mediaStoreId = 1L), song("b", mediaStoreId = 2L)))
        tagDao.insertNew(CustomTagKind.TAG, "Techno", "techno")
        tagDao.insertNew(CustomTagKind.SUBTAG, "Peak", "peak")
        links("a", tags = setOf(1L))
        links("b", subTags = setOf(1L))
        val queued = applyKeepingLists(state(revision = 3L), ops = listOf(remap(1L, 2L), remap(1L, 3L, SUB)), now = 1L)
        assertEquals(2, queued)
        assertEquals(seededRows, dao.pendingUpdates())
    }

    @Test
    fun state_neverSynced_isNull() = runTest {
        assertNull(dao.state())
        assertNull(dao.observeState().first())
        assertEquals(0, dao.observePendingCount().first())
    }

    // Review Focus 1: a tag created on the phone while the sync was in flight. Mutation: drop the expected-lists check
    // → true, House gone, revision 4, "a" re-planned → RED.
    @Test
    fun applySync_listsChanged_writesNothing() = runTest {
        seedSynced()
        val sentTags = tags()
        val sentSubTags = subTags()
        tagDao.insertNew(CustomTagKind.TAG, "House", "house")

        val applied = dao.applySync(
            expectedTags = sentTags,
            expectedSubTags = sentSubTags,
            newTags = sentTags + tag(9L, "Trance"),
            newSubTags = sentSubTags,
            counterTag = 9L,
            counterSubTag = 4L,
            state = state(revision = 4L, newCount = 1),
            ops = listOf(remap(2L, 9L)),
            now = 7L,
        )

        assertNull(applied)
        assertEquals(listOf(tag(1L, "Techno"), tag(2L, "House")), tags())
        assertEquals(listOf(subTag(1L, "Peak")), subTags())
        assertEquals(2L to 1L, counters())
        assertEquals(state(revision = 3L), dao.state())
        assertEquals(seededRows, dao.pendingUpdates())
    }

    // The comparison covers the name, not only the IDs. Mutation: compare (kind, id) only → true → RED.
    @Test
    fun applySync_renamedSinceExport_writesNothing() = runTest {
        seedSynced()
        val sentTags = tags()
        val sentSubTags = subTags()
        tagDao.rename(CustomTagKind.SUBTAG, 1L, "Peak time", "peak time")

        val applied = dao.applySync(
            sentTags, sentSubTags, sentTags, sentSubTags, 0L, 0L, state(revision = 4L), listOf(strip(2L)), 7L,
        )

        assertNull(applied)
        assertEquals(listOf(subTag(1L, "Peak time")), subTags())
        assertEquals(state(revision = 3L), dao.state())
        assertEquals(seededRows, dao.pendingUpdates())
    }

    // A tag deleted on the phone since the export (the expected list holds an entry the phone no longer has).
    // Mutation: check only that every current row is expected → true → RED.
    @Test
    fun applySync_deletedSinceExport_writesNothing() = runTest {
        seedSynced()
        val sentTags = tags()
        val sentSubTags = subTags()
        tagDao.deleteCustomTag(CustomTagKind.TAG, 1L)

        val applied = dao.applySync(
            sentTags, sentSubTags, sentTags, sentSubTags, 0L, 0L, state(revision = 4L), emptyList(), 7L,
        )

        assertNull(applied)
        assertEquals(emptyList<CustomTagEntity>(), tags())
        assertEquals(state(revision = 3L), dao.state())
    }

    // "a" carries TAG 1 and 5, "b" SUBTAG 1, "c" TAG 5 only (not affected). Mutation: skip the state upsert or the
    // queue step → state null / queue empty → RED.
    @Test
    fun applySync_writesListsCountersStateAndUpdates() = runTest {
        songDao.upsertSongs(listOf(song("a"), song("b"), song("c")))
        tagDao.insertNew(CustomTagKind.TAG, "Techno", "techno")
        tagDao.insertNew(CustomTagKind.SUBTAG, "Peak", "peak")
        links("a", tags = setOf(1L, 5L))
        links("b", subTags = setOf(1L))
        links("c", tags = setOf(5L))
        val merged = listOf(tag(1L, "Techno"), tag(7L, "Trance"))
        val mergedSub = listOf(subTag(3L, "Warm-up"))
        val synced = state(revision = 12L, at = 5L, newCount = 2)
        val ops = listOf(remap(1L, 7L), strip(1L, SUB))

        assertEquals(2, dao.applySync(tags(), subTags(), merged, mergedSub, 9L, 4L, synced, ops, 5L))

        assertEquals(merged + mergedSub, tags() + subTags())
        assertEquals(9L to 4L, counters())
        assertEquals(synced, dao.state())
        assertEquals(synced, dao.observeState().first())
        assertEquals(
            listOf(row("a", "1", "7", createdAt = 5L), row("b", removedSubTags = "1", createdAt = 5L)),
            dao.pendingUpdates(),
        )
        assertEquals(2, dao.observePendingCount().first())
    }

    // Review Focus 2: a step fails after the queue was written ("a" re-planned −1 +3, "b" cancelled and deleted): the
    // new lists clash on a name key. Asserts that it throws, whatever the type, and that nothing changed.
    // Mutation: drop @Transaction from applySync → the queue keeps the re-planned rows → RED.
    @Test
    fun applySync_isAllOrNothing() = runTest {
        seedSynced()
        val sentTags = tags()
        val sentSubTags = subTags()

        val result = runCatching {
            dao.applySync(
                expectedTags = sentTags,
                expectedSubTags = sentSubTags,
                newTags = listOf(tag(9L, "Trance"), CustomTagEntity(CustomTagKind.TAG, 10L, "TRANCE", "trance")),
                newSubTags = emptyList(),
                counterTag = 12L,
                counterSubTag = 0L,
                state = state(revision = 4L),
                ops = listOf(remap(2L, 3L), remap(3L, 1L, SUB)),
                now = 7L,
            )
        }

        assertTrue("applySync must throw on the clash", result.isFailure)
        assertEquals(listOf(tag(1L, "Techno")), tags())
        assertEquals(listOf(subTag(1L, "Peak")), subTags())
        assertEquals(1L to 1L, counters())
        assertEquals(state(revision = 3L), dao.state())
        assertEquals(seededRows, dao.pendingUpdates())
    }

    // Fix round 1 ruling: the plan is made from the links applySync reads itself. A file pass changed "a" from {14}
    // to {15} before the answer was applied; the batch 15→16 must use {15}. Mutation: plan from an empty links map →
    // no row → RED.
    @Test
    fun applySync_plansFromLinksReadInsideTheTransaction() = runTest {
        songDao.upsertSongs(listOf(song("a")))
        links("a", tags = setOf(14L))
        links("a", tags = setOf(15L))

        assertEquals(1, applyKeepingLists(state(revision = 1L), ops = listOf(remap(15L, 16L)), now = 3L))

        assertEquals(listOf(row("a", "15", "16", createdAt = 3L)), dao.pendingUpdates())
    }

    // A later batch cancels "a"'s pending −1 +2 out (2→1): its row is deleted; "b"'s row, not affected, stays.
    // Mutation: skip the delete of cancelled rows → "a" stays → RED.
    @Test
    fun applySync_cancelledPendingRowIsDeleted() = runTest {
        seedSynced()

        assertEquals(0, applyKeepingLists(state(revision = 5L), ops = listOf(remap(2L, 1L)), now = 9L))

        assertEquals(listOf(seededRows[1]), dao.pendingUpdates())
        assertEquals(state(revision = 5L), dao.state())
    }

    // Task 1 ruling: pending −14 +15, no links any more, batch 15→16 → removed EMPTY, added {16} (diffs are against
    // the current links). Mutation: select affected songs by links only → the row stays −14 +15 → RED.
    @Test
    fun applySync_affectedSongWithoutLinks_isReplanned() = runTest {
        songDao.upsertSongs(listOf(song("a")))
        links("a", tags = setOf(14L))
        assertEquals(1, applyKeepingLists(state(revision = 1L), ops = listOf(remap(14L, 15L)), now = 2L))
        assertEquals(listOf(row("a", "14", "15", createdAt = 2L)), dao.pendingUpdates())
        links("a")

        assertEquals(1, applyKeepingLists(state(revision = 2L), ops = listOf(remap(15L, 16L)), now = 4L))

        assertEquals(listOf(row("a", addedTags = "16", createdAt = 2L)), dao.pendingUpdates())
    }

    // A later batch composes onto "a"'s pending row (2→4): the row is replaced and keeps its created_at.
    // Mutation: created_at = now for every row → 9 → RED; plain @Insert → constraint failure → RED.
    @Test
    fun applySync_keepsCreatedAtOfAnUpdatedRow() = runTest {
        seedSynced()

        assertEquals(1, applyKeepingLists(state(revision = 4L), ops = listOf(remap(2L, 4L)), now = 9L))

        assertEquals(listOf(row("a", "1", "4", createdAt = 1L), seededRows[1]), dao.pendingUpdates())
    }

    // Per kind, one row per song: a TAG op never selects a song for its SUBTAG with the same number.
    @Test
    fun applySync_selectsPerKindOneRowPerSong() = runTest {
        songDao.upsertSongs(listOf(song("a"), song("c")))
        links("a", tags = setOf(1L, 2L))
        links("c", subTags = setOf(1L))

        assertEquals(1, applyKeepingLists(state(revision = 1L), ops = listOf(strip(1L), strip(2L)), now = 3L))

        assertEquals(listOf(row("a", removedTags = "1,2", createdAt = 3L)), dao.pendingUpdates())
    }

    // More `from`s than SQLite's old 999-variable limit (API < 31) are selected in chunks.
    @Test
    fun applySync_manyOps_selectsInChunks() = runTest {
        songDao.upsertSongs(listOf(song("a"), song("z")))
        links("a", tags = setOf(1L))
        links("z", tags = setOf(1_500L))

        assertEquals(2, applyKeepingLists(state(revision = 1L), ops = (1L..1_500L).map { strip(it) }, now = 3L))

        assertEquals(
            listOf(row("a", removedTags = "1", createdAt = 3L), row("z", removedTags = "1500", createdAt = 3L)),
            dao.pendingUpdates(),
        )
    }

    // Counters only rise, and a 0 counter is ignored. Mutation: set the counter to the answer's value → 5 → RED.
    @Test
    fun counters_neverLowered() = runTest {
        tagDao.raiseCounter(CustomTagKind.TAG, 20L)

        val applied = dao.applySync(
            emptyList(), emptyList(), listOf(tag(3L, "Techno")), emptyList(), 5L, 0L, state(revision = 1L),
            emptyList(), 1L,
        )

        assertEquals(0, applied)
        assertEquals(20L, tagDao.highestId(CustomTagKind.TAG))
        assertNull("0 is ignored: no SUBTAG counter row", tagDao.highestId(CustomTagKind.SUBTAG))
    }

    // As replaceAll: a list entry above the answer's counter still raises it, so its ID is never reissued.
    // Mutation: raise only to the counter arguments → TAG null, SUBTAG 2 → RED.
    @Test
    fun applySync_raisesCountersToTheListsHighestIds() = runTest {
        val applied = dao.applySync(
            emptyList(), emptyList(), listOf(tag(4L, "Techno"), tag(11L, "House")), listOf(subTag(6L, "Peak")),
            0L, 2L, state(revision = 1L), emptyList(), 1L,
        )

        assertEquals(0, applied)
        assertEquals(11L to 6L, counters())
    }

    // The single state row: a second sync replaces it.
    @Test
    fun applySync_secondSync_replacesTheStateRow() = runTest {
        seedSynced()

        assertEquals(0, applyKeepingLists(state(revision = 8L, at = 2_000L, newCount = 3)))

        assertEquals(state(revision = 8L, at = 2_000L, newCount = 3), dao.state())
        database.openHelper.writableDatabase.query("SELECT COUNT(*) FROM tag_sync_state").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
    }

    // Wrong kinds or a second state row are programming errors, rejected before anything is written.
    @Test
    fun applySync_wrongKindOrStateRow_throwsAndWritesNothing() = runTest {
        seedSynced()
        val sentTags = tags()
        val sentSubTags = subTags()
        val ops = listOf(remap(2L, 4L))

        val wrongKind = runCatching {
            dao.applySync(
                sentTags, sentSubTags, sentTags + subTag(5L, "Hard"), sentSubTags,
                0L, 0L, state(revision = 4L), ops, 7L,
            )
        }
        val wrongRow = runCatching {
            dao.applySync(
                sentTags, sentSubTags, sentTags, sentSubTags,
                0L, 0L, state(revision = 4L).copy(id = 2), ops, 7L,
            )
        }

        assertTrue(wrongKind.exceptionOrNull() is IllegalArgumentException)
        assertTrue(wrongRow.exceptionOrNull() is IllegalArgumentException)
        assertEquals(sentTags, tags())
        assertEquals(state(revision = 3L), dao.state())
        assertEquals(seededRows, dao.pendingUpdates())
    }

    // ── phase C: queue maintenance ───────────────────────────────────────────

    // queuedSongs counts the rows an answer inserts or changes: "c" (links TAG 1) is new; "a" (links 1, pending −1 +2)
    // is affected by 1→3 but its plan is the row it has; "b" is not affected. Mutation: count the unchanged row → 2 →
    // RED.
    @Test
    fun applySync_queuedSongs_countsOnlyRowsInsertedOrChanged() = runTest {
        seedSynced()
        songDao.upsertSongs(listOf(song("c", mediaStoreId = 3L)))
        links("c", tags = setOf(1L))

        assertEquals(1, applyKeepingLists(state(revision = 4L), ops = listOf(remap(1L, 3L)), now = 9L))

        assertEquals(seededRows + row("c", "1", "3", createdAt = 9L), dao.pendingUpdates())
    }

    // Phase B gap: "d"'s row does not decode ("3,x"). It used to throw and roll every sync back, for ever; now it is
    // deleted inside the answer's transaction and the answer applies ("a" re-planned −1 +4).
    // Mutation: throw instead of dropping a damaged row → the call throws → RED.
    @Test
    fun applySync_damagedPendingRow_isDroppedNotThrown() = runTest {
        seedSynced()
        songDao.upsertSongs(listOf(song("d", mediaStoreId = 4L)))
        dao.upsertUpdates(listOf(row("d", removedTags = "3,x")))

        assertEquals(1, applyKeepingLists(state(revision = 4L), ops = listOf(remap(2L, 4L)), now = 9L))

        assertEquals(listOf(row("a", "1", "4", createdAt = 1L), seededRows[1]), dao.pendingUpdates())
        assertEquals(state(revision = 4L), dao.state())
    }

    // Apply's read: the rows that decode; the damaged one is deleted, not thrown and not returned.
    // Mutation: return pendingUpdates() as is → "d" returned and kept → RED.
    @Test
    fun pendingRows_damagedRow_isDeletedAndTheRestReturned() = runTest {
        seedSynced()
        songDao.upsertSongs(listOf(song("d", mediaStoreId = 4L)))
        dao.upsertUpdates(listOf(row("d", addedSubTags = "1,,2")))

        assertEquals(seededRows, dao.pendingRows())

        assertEquals(seededRows, dao.pendingUpdates())
        assertEquals(2, dao.observePendingCount().first())
    }

    // Apply wrote "a"'s file (TAG 2 and 30, SUBTAG 5) and its row is unchanged: deleted, "b"'s row stays, and in the
    // same transaction "a"'s links become the file's IDs, its generation is bumped (a file pass read of the old file,
    // queried at generation 0, is dropped) and the TAG counter rises to 30. "b"'s links and generation stay.
    // Mutations: never delete → RED; don't replace the links → RED; don't bump the generation → the stale read applies
    // → RED.
    @Test
    fun completeFileUpdate_unchanged_deletesAndSetsTheLinksToTheFile() = runTest {
        seedSynced()
        val read = dao.pendingRows().first()

        assertTrue(dao.completeFileUpdate(read, fileIds = CustomTagIds(setOf(2L, 30L), setOf(5L))))

        assertEquals(listOf(seededRows[1]), dao.pendingUpdates())
        assertEquals(
            // The query orders by kind as stored, text: SUBTAG before TAG.
            listOf(
                SongCustomTagCrossRef("a", SUB, 5L),
                SongCustomTagCrossRef("a", CustomTagKind.TAG, 2L),
                SongCustomTagCrossRef("a", CustomTagKind.TAG, 30L),
            ),
            tagDao.observeSongCustomTagIds("a").first(),
        )
        assertEquals(1L, tagDao.fileTagsGeneration("a"))
        assertFalse(
            "a read of the old file is dropped",
            tagDao.applyFileTags("a", CustomTagIds(setOf(1L), emptySet()), null, expectedGeneration = 0L),
        )
        assertEquals(listOf(SongCustomTagCrossRef("b", SUB, 1L)), tagDao.observeSongCustomTagIds("b").first())
        assertEquals(0L, tagDao.fileTagsGeneration("b"))
        assertEquals(30L to 5L, counters())
    }

    // A format that can't take the field: the row is deleted, the links and the generation are left as they are.
    @Test
    fun completeFileUpdate_withoutFileIds_keepsTheLinks() = runTest {
        seedSynced()
        val read = dao.pendingRows().first()

        assertTrue(dao.completeFileUpdate(read, fileIds = null))

        assertEquals(listOf(seededRows[1]), dao.pendingUpdates())
        assertEquals(
            listOf(SongCustomTagCrossRef("a", CustomTagKind.TAG, 1L)),
            tagDao.observeSongCustomTagIds("a").first(),
        )
        assertEquals(0L, tagDao.fileTagsGeneration("a"))
    }

    // Review Focus 3: a sync composed 2→4 onto "a" (same song, same created_at) after Apply read it. The newer row
    // survives, and nothing else is written: the links and the generation stay.
    // Mutations: compare only song_id in completeFileUpdate → deleted → RED; write the links before the check → RED.
    @Test
    fun completeFileUpdate_rowChangedMeanwhile_keepsItAndTheLinks() = runTest {
        seedSynced()
        val read = dao.pendingRows().first()
        assertEquals(1, applyKeepingLists(state(revision = 4L), ops = listOf(remap(2L, 4L)), now = 9L))

        assertFalse(dao.completeFileUpdate(read, fileIds = CustomTagIds(setOf(2L), emptySet())))

        assertEquals(listOf(row("a", "1", "4", createdAt = 1L), seededRows[1]), dao.pendingUpdates())
        assertEquals(
            listOf(SongCustomTagCrossRef("a", CustomTagKind.TAG, 1L)),
            tagDao.observeSongCustomTagIds("a").first(),
        )
        assertEquals(0L, tagDao.fileTagsGeneration("a"))
    }

    // After Apply read "a", a sync cancelled its row and a later one queued the same lists again at a later now: the
    // row differs only in created_at, so it is a newer row and stays (phase C final review I1, Task 2 Minor 1).
    // Mutation: leave created_at out of completeFileUpdate's comparison → deleted → RED.
    @Test
    fun completeFileUpdate_requeuedLater_keepsTheNewerRow() = runTest {
        seedSynced()
        val read = dao.pendingRows().first()
        val requeued = read.copy(createdAt = 9L)
        dao.upsertUpdates(listOf(requeued))

        assertFalse(dao.completeFileUpdate(read, fileIds = CustomTagIds(setOf(2L), emptySet())))

        assertEquals(listOf(requeued, seededRows[1]), dao.pendingUpdates())
        assertEquals(0L, tagDao.fileTagsGeneration("a"))
    }

    // The song left the library after Apply read its row (the cascade deleted it): nothing to delete, false, and no
    // link is inserted for a song that is gone (it would break the songs foreign key).
    @Test
    fun completeFileUpdate_rowGone_isFalse() = runTest {
        seedSynced()
        val read = dao.pendingRows().first()
        songDao.deleteByMediaStoreIds(listOf(1L))

        assertFalse(dao.completeFileUpdate(read, fileIds = CustomTagIds(setOf(2L), emptySet())))

        assertEquals(listOf(seededRows[1]), dao.pendingUpdates())
        assertEquals(emptyList<SongCustomTagCrossRef>(), tagDao.observeSongCustomTagIds("a").first())
    }

    // The queue describes the phone's files, so clearing the sync state (Unpair) keeps it.
    @Test
    fun clearState_keepsPendingUpdates() = runTest {
        seedSynced()

        dao.clearState()

        assertNull(dao.state())
        assertEquals(seededRows, dao.pendingUpdates())
    }

    // Mutation: the songs foreign key without ON DELETE CASCADE → the row outlives the song → RED.
    @Test
    fun deletingASong_dropsItsUpdate() = runTest {
        seedSynced()

        songDao.deleteByMediaStoreIds(listOf(1L))

        assertEquals(listOf(seededRows[1]), dao.pendingUpdates())
        assertEquals(1, dao.observePendingCount().first())
    }

    // Control for the cascade's safety: the scanner's @Upsert updates a song in place, so its pending row stays.
    @Test
    fun upsertingASong_keepsItsUpdate() = runTest {
        seedSynced()

        songDao.upsertSongs(listOf(song("a", mediaStoreId = 1L).copy(title = "Renamed")))

        assertEquals(seededRows, dao.pendingUpdates())
    }

    private companion object {
        val SUB = CustomTagKind.SUBTAG
    }
}
