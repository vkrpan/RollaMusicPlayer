package com.rolla.musicplayer.core.data.repository

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rolla.musicplayer.core.database.dao.TagSyncDao
import com.rolla.musicplayer.core.database.entity.CustomTagEntity
import com.rolla.musicplayer.core.database.entity.SongCustomTagCrossRef
import com.rolla.musicplayer.core.database.entity.SyncFileUpdateEntity
import com.rolla.musicplayer.core.database.entity.TagSyncStateEntity
import com.rolla.musicplayer.core.model.CUSTOM_TAG_NAME_MAX_LENGTH
import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.FileOpKind
import com.rolla.musicplayer.core.model.MAX_CUSTOM_TAG_ID
import com.rolla.musicplayer.core.model.SongTagDiff
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.testing.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog

/**
 * [TagSyncRepositoryImpl] against [RecordingTagSyncDao], an in-memory [TagSyncDao] that records each [applySync] call
 * and then runs the interface's own default body, so the compare-and-swap, the list replace, the counters and the state
 * row behave as in Room. The file-update queue's default bodies (the planning, the damaged-row drop, the queue's
 * compare-and-swap) run here too; Room's transaction and the songs cascade are the device tests'. Robolectric runs it
 * for `Log`, whose warnings the refusal and damaged-row tests read back through [ShadowLog].
 */
@RunWith(AndroidJUnit4::class)
class TagSyncRepositoryImplTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val dao = RecordingTagSyncDao()
    private val repository = TagSyncRepositoryImpl(dao, mainDispatcherRule.testDispatcher)

    // ── validation ────────────────────────────────────────────────────────────

    // Mutation: skip the validation → the DAO is called with the invalid list → RED.
    @Test
    fun applySyncResult_duplicateNameIgnoringCase_isInvalidListsAndDaoNotCalled() = runTest {
        seed(TECHNO)
        val merged = CustomTagListFile(
            tags = listOf(TECHNO, CustomTag(CustomTagKind.TAG, 2L, " techno ")),
            subTags = emptyList(),
        )

        val result = repository.applySyncResult(SENT, merged, NO_COUNTERS, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.InvalidLists, result)
        assertEquals(0, dao.calls.size)
        assertNull(dao.state())
        assertWarnedOnly("sync answer refused: duplicate name ignoring case in tags")
    }

    // The bad ID is in the subtag list. Mutation: validate the tag list only → the DAO is called → RED.
    @Test
    fun applySyncResult_idZero_isInvalidListsAndDaoNotCalled() = runTest {
        seed(TECHNO)
        val merged = CustomTagListFile(
            tags = listOf(TECHNO),
            subTags = listOf(CustomTag(CustomTagKind.SUBTAG, 0L, "Hard")),
        )

        val result = repository.applySyncResult(SENT, merged, NO_COUNTERS, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.InvalidLists, result)
        assertEquals(0, dao.calls.size)
        assertWarnedOnly("sync answer refused: ID out of range in subTags")
    }

    // 41 emoji: 41 code points, 82 UTF-16 units; the import rule counts code points.
    @Test
    fun applySyncResult_fortyOneCodePointName_isInvalidListsAndDaoNotCalled() = runTest {
        seed(TECHNO)
        val tooLong = "😀".repeat(CUSTOM_TAG_NAME_MAX_LENGTH + 1)
        val merged = CustomTagListFile(
            tags = listOf(TECHNO, CustomTag(CustomTagKind.TAG, 2L, tooLong)),
            subTags = emptyList(),
        )

        val result = repository.applySyncResult(SENT, merged, NO_COUNTERS, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.InvalidLists, result)
        assertEquals(0, dao.calls.size)
        assertWarnedOnly("sync answer refused: name too long in tags")
    }

    // A counter past the ceiling would leave the list unable to issue an ID. Mutation: no counter check → RED.
    @Test
    fun applySyncResult_counterAboveCeiling_isInvalidListsAndDaoNotCalled() = runTest {
        seed(TECHNO)
        val counters = CustomTagIds(tagIds = setOf(MAX_CUSTOM_TAG_ID + 1), subTagIds = setOf(0L))

        val result = repository.applySyncResult(SENT, SENT, counters, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.InvalidLists, result)
        assertEquals(0, dao.calls.size)
        assertWarnedOnly("sync answer refused: counter out of range in tags")
    }

    // Mutation: lower bound of the counter range removed (or −1 allowed) → the DAO is called → RED.
    @Test
    fun applySyncResult_negativeCounter_isInvalidListsAndDaoNotCalled() = runTest {
        seed(TECHNO)
        val counters = CustomTagIds(tagIds = setOf(0L), subTagIds = setOf(-1L))

        val result = repository.applySyncResult(SENT, SENT, counters, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.InvalidLists, result)
        assertEquals(0, dao.calls.size)
        assertWarnedOnly("sync answer refused: counter out of range in subTags")
    }

    // The master has one counter per kind: a set holding two is not an answer. Mutation: use the highest → RED.
    @Test
    fun applySyncResult_moreThanOneCounterInAKind_isInvalidListsAndDaoNotCalled() = runTest {
        seed(TECHNO)
        val counters = CustomTagIds(tagIds = setOf(2L, 9L), subTagIds = setOf(0L))

        val result = repository.applySyncResult(SENT, SENT, counters, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.InvalidLists, result)
        assertEquals(0, dao.calls.size)
        assertWarnedOnly("sync answer refused: more than one counter in tags")
    }

    // An empty set reads as 0, which the DAO ignores: the counters rise only to the lists' own highest IDs.
    @Test
    fun applySyncResult_emptyCounterSets_areZeroAndRaiseNothing() = runTest {
        seed(TECHNO)
        val counters = CustomTagIds(tagIds = emptySet(), subTagIds = emptySet())

        val result = repository.applySyncResult(SENT, SENT, counters, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 0, queuedSongs = 0), result)
        assertEquals(0L to 0L, dao.calls.single().let { it.counterTag to it.counterSubTag })
        assertEquals(1L to 0L, dao.counter(CustomTagKind.TAG) to dao.counter(CustomTagKind.SUBTAG))
    }

    // Both ends of 0..MAX_CUSTOM_TAG_ID are counters (0: nothing issued yet; the ceiling: the last ID issued).
    // Mutation: an exclusive range (0 until MAX, or 1..MAX) → InvalidLists → RED.
    @Test
    fun applySyncResult_countersAtZeroAndCeiling_areApplied() = runTest {
        seed(TECHNO)
        val counters = CustomTagIds(tagIds = setOf(MAX_CUSTOM_TAG_ID), subTagIds = setOf(0L))

        val result = repository.applySyncResult(SENT, SENT, counters, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 0, queuedSongs = 0), result)
        assertEquals(MAX_CUSTOM_TAG_ID to 0L, dao.calls.single().let { it.counterTag to it.counterSubTag })
        assertEquals(emptyList<String>(), ShadowLog.getLogsForTag(LOG_TAG).map { it.msg })
    }

    // The phone holds a name today's rules refuse (as if a rule were tightened after it was saved). `sent` is not
    // checked against the rules, only by the DAO against the stored rows, so a valid answer still applies and renames
    // it. Mutation: validate `sent` with the import rules → InvalidLists → RED.
    @Test
    fun applySyncResult_sentWithANameTodaysRulesRefuse_stillApplies() = runTest {
        val legacy = CustomTag(CustomTagKind.TAG, 1L, "😀".repeat(CUSTOM_TAG_NAME_MAX_LENGTH + 1))
        seed(legacy)
        val sent = CustomTagListFile(tags = listOf(legacy), subTags = emptyList())
        val merged = CustomTagListFile(tags = listOf(CustomTag(CustomTagKind.TAG, 1L, "Fixed")), subTags = emptyList())

        val result = repository.applySyncResult(sent, merged, NO_COUNTERS, revision = 5L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 0, queuedSongs = 0), result)
        assertEquals(listOf("Fixed"), dao.currentTags().map { it.name })
    }

    // ── phone-side check: a sync never removes a phone entry silently (anti-goal) ──

    // The PC's merged list lacks TAG 2, which the phone sent, and no op names it: a YPS bug would delete the phone's
    // tag (its links left as an unknown ID). Refused, nothing written. Mutation: skip the check → Applied → RED.
    @Test
    fun applySyncResult_sentEntryMissingFromMerged_isInvalidListsAndDaoNotCalled() = runTest {
        val house = CustomTag(CustomTagKind.TAG, 2L, "House")
        seed(TECHNO, house)
        val sent = CustomTagListFile(tags = listOf(TECHNO, house), subTags = emptyList())

        val result = repository.applySyncResult(sent, SENT, NO_COUNTERS, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.InvalidLists, result)
        assertEquals(0, dao.calls.size)
        assertNull(dao.state())
        assertWarnedOnly("sync answer refused: sent entry missing in tags")
    }

    // Per kind: SUBTAG 3 is missing, and the only op naming 3 is a TAG op, which says nothing about subtag 3.
    // Mutation: accept an op of any kind as the reason → Applied → RED.
    @Test
    fun applySyncResult_sentSubTagMissing_anOpOfTheOtherKindDoesNotExcuseIt() = runTest {
        val hard = CustomTag(CustomTagKind.SUBTAG, 3L, "Hard")
        seed(TECHNO, hard)
        val sent = CustomTagListFile(tags = listOf(TECHNO), subTags = listOf(hard))
        val ops = listOf(FileOp(CustomTagKind.TAG, FileOpKind.STRIP, from = 3L, to = null))

        val result = repository.applySyncResult(sent, SENT, NO_COUNTERS, revision = 4L, ops = ops, now = NOW)

        assertEquals(ApplySyncResult.InvalidLists, result)
        assertEquals(0, dao.calls.size)
        assertWarnedOnly("sync answer refused: sent entry missing in subTags")
    }

    // Exception 1: the master deleted TAG 2 (Y8, or another client's delete): the answer strips it, so its absence is
    // the merge's own. Mutation: no exception (every sent ID must stay) → InvalidLists → RED.
    @Test
    fun applySyncResult_sentEntryStrippedByAnOp_isApplied() = runTest {
        val house = CustomTag(CustomTagKind.TAG, 2L, "House")
        seed(TECHNO, house)
        val sent = CustomTagListFile(tags = listOf(TECHNO, house), subTags = emptyList())
        val ops = listOf(FileOp(CustomTagKind.TAG, FileOpKind.STRIP, from = 2L, to = null))

        val result = repository.applySyncResult(sent, SENT, NO_COUNTERS, revision = 4L, ops = ops, now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 0, queuedSongs = 0), result)
        assertEquals(listOf("Techno"), dao.currentTags().map { it.name })
    }

    // Exception 2: SUBTAG 3 was joined into SUBTAG 1 (Y13, or another client's join): the answer remaps 3 → 1.
    // Mutation: excuse strips only → InvalidLists → RED.
    @Test
    fun applySyncResult_sentEntryRemappedByAnOp_isApplied() = runTest {
        val hard = CustomTag(CustomTagKind.SUBTAG, 1L, "Hard")
        val heavy = CustomTag(CustomTagKind.SUBTAG, 3L, "Heavy")
        seed(TECHNO, hard, heavy)
        val sent = CustomTagListFile(tags = listOf(TECHNO), subTags = listOf(hard, heavy))
        val merged = CustomTagListFile(tags = listOf(TECHNO), subTags = listOf(hard))
        val ops = listOf(FileOp(CustomTagKind.SUBTAG, FileOpKind.REMAP, from = 3L, to = 1L))

        val result = repository.applySyncResult(sent, merged, NO_COUNTERS, revision = 4L, ops = ops, now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 0, queuedSongs = 0), result)
        assertEquals(ops, dao.calls.single().ops)
    }

    // ── apply ─────────────────────────────────────────────────────────────────

    // Sent: TAG 1 "Techno". Merged: TAG 1, TAG 2 " House " (trimmed as an import trims) and SUBTAG 1 "Hard".
    // Mutations: newCount 0 or counted against merged → ≠ 2; counters swapped or dropped; state without newCount → RED.
    @Test
    fun applySyncResult_applied_passesListsCountersOpsAndState() = runTest {
        seed(TECHNO)
        val merged = CustomTagListFile(
            tags = listOf(TECHNO, CustomTag(CustomTagKind.TAG, 2L, " House ")),
            subTags = listOf(CustomTag(CustomTagKind.SUBTAG, 1L, "Hard")),
        )
        val counters = CustomTagIds(tagIds = setOf(9L), subTagIds = setOf(3L))
        val ops = listOf(
            FileOp(CustomTagKind.TAG, FileOpKind.REMAP, from = 5L, to = 1L),
            FileOp(CustomTagKind.SUBTAG, FileOpKind.STRIP, from = 2L, to = null),
        )

        val result = repository.applySyncResult(SENT, merged, counters, revision = 7L, ops = ops, now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 2, queuedSongs = 0), result)
        val call = dao.calls.single()
        assertEquals(listOf(entity(CustomTagKind.TAG, 1L, "Techno")), call.expectedTags)
        assertEquals(emptyList<CustomTagEntity>(), call.expectedSubTags)
        assertEquals(
            listOf(entity(CustomTagKind.TAG, 1L, "Techno"), entity(CustomTagKind.TAG, 2L, "House")),
            call.newTags,
        )
        assertEquals(listOf(entity(CustomTagKind.SUBTAG, 1L, "Hard")), call.newSubTags)
        assertEquals(9L to 3L, call.counterTag to call.counterSubTag)
        assertEquals(ops, call.ops)
        assertEquals(NOW, call.now)
        assertEquals(TagSyncState(revision = 7L, lastSyncedAt = NOW, lastNewCount = 2), repository.state())
        assertEquals(9L to 3L, dao.counter(CustomTagKind.TAG) to dao.counter(CustomTagKind.SUBTAG))
    }

    // IDs are per list: SUBTAG 3 is new although TAG 3 was sent, and TAG 4, stripped by the merge, subtracts nothing.
    // Mutations: count IDs across both kinds → 0; merged size minus sent size → 0; count removed entries → 1 + 1 → RED.
    @Test
    fun applySyncResult_newCount_isPerKindAndIgnoresDroppedEntries() = runTest {
        val sent = CustomTagListFile(
            tags = listOf(CustomTag(CustomTagKind.TAG, 3L, "Acid"), CustomTag(CustomTagKind.TAG, 4L, "Dub")),
            subTags = emptyList(),
        )
        seed(*sent.tags.toTypedArray())
        val merged = CustomTagListFile(
            tags = listOf(CustomTag(CustomTagKind.TAG, 3L, "Acid")),
            subTags = listOf(CustomTag(CustomTagKind.SUBTAG, 3L, "Soft")),
        )

        val strip4 = listOf(FileOp(CustomTagKind.TAG, FileOpKind.STRIP, from = 4L, to = null))

        val result = repository.applySyncResult(sent, merged, NO_COUNTERS, revision = 2L, ops = strip4, now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 1, queuedSongs = 0), result)
        assertEquals(1, repository.state()?.lastNewCount)
    }

    // The phone's list gained "House" after the export: the DAO's compare-and-swap refuses and nothing is written.
    // Mutation: map the DAO's null to Applied → RED.
    @Test
    fun applySyncResult_listsChangedSinceExport_isListsChangedAndWritesNothing() = runTest {
        seed(TECHNO, CustomTag(CustomTagKind.TAG, 2L, "House"))
        val merged = CustomTagListFile(
            tags = listOf(TECHNO, CustomTag(CustomTagKind.TAG, 3L, "Acid")),
            subTags = emptyList(),
        )

        val result = repository.applySyncResult(SENT, merged, NO_COUNTERS, revision = 4L, ops = emptyList(), now = NOW)

        assertEquals(ApplySyncResult.ListsChanged, result)
        assertEquals(1, dao.calls.size)
        assertNull(repository.state())
        assertEquals(listOf("Techno", "House"), dao.currentTags().map { it.name })
    }

    // ── the file-update queue (phase C) ──────────────────────────────────────

    // Batch TAG 1→3. "a" (links 1, pending −1 +2) is planned to the same row; "b" (links 1) is new; "c" (links 1, 7,
    // pending −7 +8) changes; "e" (links 3, pending −3 +1) cancels out and is deleted; "z" is not affected.
    // queuedSongs = "b" + "c". Mutations: count the unchanged row or the deleted one → 3 → RED; always 0 → RED.
    @Test
    fun applySyncResult_queuedSongs_countsRowsInsertedOrChanged() = runTest {
        seed(TECHNO)
        dao.link("a", 1L)
        dao.link("b", 1L)
        dao.link("c", 1L, 7L)
        dao.link("e", 3L)
        dao.link("z", 9L)
        val untouched = row("z", "9", "10")
        dao.upsertUpdates(listOf(row("a", "1", "2"), row("c", "7", "8"), row("e", "3", "1"), untouched))
        val ops = listOf(FileOp(CustomTagKind.TAG, FileOpKind.REMAP, from = 1L, to = 3L))

        val result = repository.applySyncResult(SENT, SENT, NO_COUNTERS, revision = 4L, ops = ops, now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 0, queuedSongs = 2), result)
        assertEquals(
            listOf(row("a", "1", "2"), row("b", "1", "3", createdAt = NOW), row("c", "1,7", "3,8"), untouched),
            dao.pendingUpdates(),
        )
    }

    // Phase B gap: a pending row whose lists don't decode ("d") made every sync throw and roll back, for ever. It is
    // deleted in the answer's transaction with one warning naming the rule only, and the answer applies.
    // Mutations: throw instead of dropping → the call throws → RED; drop without the warning → RED.
    @Test
    fun applySyncResult_damagedPendingRow_isDroppedNotThrown() = runTest {
        seed(TECHNO)
        dao.link("a", 1L)
        dao.upsertUpdates(listOf(row("d", removedTags = "3,x")))
        val ops = listOf(FileOp(CustomTagKind.TAG, FileOpKind.STRIP, from = 1L, to = null))

        val result = repository.applySyncResult(SENT, SENT, NO_COUNTERS, revision = 4L, ops = ops, now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 0, queuedSongs = 1), result)
        assertEquals(listOf(row("a", removedTags = "1", createdAt = NOW)), dao.pendingUpdates())
        assertEquals(TagSyncState(revision = 4L, lastSyncedAt = NOW, lastNewCount = 0), repository.state())
        assertDaoWarnedOnce()
    }

    // Each row's diff, by song ID; the damaged rows ("b", "c") are deleted with one warning (never their IDs) instead
    // of throwing. Mutations: throw instead of dropping → RED; keep the damaged rows in the queue → RED.
    @Test
    fun pendingFileUpdates_returnsEachRowsDiffAndDropsDamagedRows() = runTest {
        val a = row("a", "1", "2", addedSubTags = "5")
        val f = row("f", removedSubTags = "3")
        dao.upsertUpdates(listOf(a, row("b", addedTags = "x"), row("c", removedSubTags = "1,,2"), f))

        val pending = repository.pendingFileUpdates()

        assertEquals(
            listOf(
                SongTagDiff(
                    "a",
                    removed = CustomTagIds(setOf(1L), emptySet()),
                    added = CustomTagIds(setOf(2L), setOf(5L)),
                ),
                SongTagDiff("f", removed = CustomTagIds(emptySet(), setOf(3L)), added = CustomTagIds.EMPTY),
            ),
            pending.map { it.diff },
        )
        assertEquals(listOf(a, f), dao.pendingUpdates())
        assertDaoWarnedOnce()
    }

    // Apply wrote "a"'s file and nothing changed its row since: the row is deleted, "b"'s stays, and in the same step
    // "a"'s links become what the file now holds (2 and 30, a subtag 5), its generation is bumped (a file pass
    // read of the old file is dropped) and the counters rise to the file's IDs. "b"'s links stay.
    // Mutations: never delete (or always false) → RED; don't replace the links → RED; don't bump → RED.
    @Test
    fun completeFileUpdate_unchanged_deletesAndSetsTheLinksToTheFile() = runTest {
        dao.link("a", 1L)
        dao.link("b", 1L)
        dao.upsertUpdates(listOf(row("a", "1", "2"), row("b", addedTags = "4")))
        val a = repository.pendingFileUpdates().first()

        assertTrue(repository.completeFileUpdate(a, fileIds = CustomTagIds(setOf(2L, 30L), setOf(5L))))

        assertEquals(listOf(row("b", addedTags = "4")), dao.pendingUpdates())
        assertEquals(
            setOf(
                SongCustomTagCrossRef("a", CustomTagKind.TAG, 2L),
                SongCustomTagCrossRef("a", CustomTagKind.TAG, 30L),
                SongCustomTagCrossRef("a", CustomTagKind.SUBTAG, 5L),
            ),
            dao.linksOfChunk(listOf("a")).toSet(),
        )
        assertEquals(listOf(SongCustomTagCrossRef("b", CustomTagKind.TAG, 1L)), dao.linksOfChunk(listOf("b")))
        assertEquals(1L, dao.generation("a"))
        assertEquals(0L, dao.generation("b"))
        assertEquals(30L to 5L, dao.counter(CustomTagKind.TAG) to dao.counter(CustomTagKind.SUBTAG))
    }

    // A format that can't take the field: the row is deleted, the links and the generation are left as they are.
    @Test
    fun completeFileUpdate_withoutFileIds_keepsTheLinks() = runTest {
        dao.link("a", 1L)
        dao.upsertUpdates(listOf(row("a", "1", "2")))
        val a = repository.pendingFileUpdates().single()

        assertTrue(repository.completeFileUpdate(a, fileIds = null))

        assertEquals(emptyList<SyncFileUpdateEntity>(), dao.pendingUpdates())
        assertEquals(listOf(SongCustomTagCrossRef("a", CustomTagKind.TAG, 1L)), dao.linksOfChunk(listOf("a")))
        assertEquals(0L, dao.generation("a"))
    }

    // Review Focus 3: a sync composed a newer diff onto "a" (same song, same created_at) while Apply wrote the older
    // one. The newer row survives for the next Apply, and nothing else is written: the links and generation stay.
    // Mutations: compare only song_id → deleted → RED; write the links before the check → RED.
    @Test
    fun completeFileUpdate_rowChangedMeanwhile_keepsItAndTheLinks() = runTest {
        dao.link("a", 1L)
        dao.upsertUpdates(listOf(row("a", "1", "2")))
        val read = repository.pendingFileUpdates().single()
        val newer = row("a", "1", "4")
        dao.upsertUpdates(listOf(newer))

        assertFalse(repository.completeFileUpdate(read, fileIds = CustomTagIds(setOf(2L), emptySet())))

        assertEquals(listOf(newer), dao.pendingUpdates())
        assertEquals(listOf(SongCustomTagCrossRef("a", CustomTagKind.TAG, 1L)), dao.linksOfChunk(listOf("a")))
        assertEquals(0L, dao.generation("a"))
    }

    // The row is gone (the song left the library, or a sync cancelled the diff out): nothing to delete, false.
    @Test
    fun completeFileUpdate_rowGone_isFalse() = runTest {
        dao.upsertUpdates(listOf(row("a", "1", "2")))
        val read = repository.pendingFileUpdates().single()
        dao.deleteUpdates(listOf("a"))

        assertFalse(repository.completeFileUpdate(read, fileIds = CustomTagIds(setOf(2L), emptySet())))

        assertEquals(emptyList<SyncFileUpdateEntity>(), dao.pendingUpdates())
        assertEquals(emptyList<SongCustomTagCrossRef>(), dao.linksOfChunk(listOf("a")))
    }

    // Task 4 review, Important 1: Apply wrote +15 into "s"'s file (links 1) and completed its row with the file's IDs.
    // A sync that then strips 15 must queue "s" (−15): its links now carry 15. Before the fix the links lagged it,
    // "s" was not affected, and 15 stayed in the file with no row left to remove it.
    // Mutation: complete the row without updating the links → nothing queued → RED.
    @Test
    fun applyThenSync_stripOfTheWrittenTag_isQueued() = runTest {
        val fifteen = CustomTag(CustomTagKind.TAG, 15L, "Fifteen")
        seed(TECHNO, fifteen)
        dao.link("s", 1L)
        dao.upsertUpdates(listOf(row("s", addedTags = "15")))
        val update = repository.pendingFileUpdates().single()
        assertTrue(repository.completeFileUpdate(update, fileIds = CustomTagIds(setOf(1L, 15L), emptySet())))

        val sent = CustomTagListFile(tags = listOf(TECHNO, fifteen), subTags = emptyList())
        val strip = listOf(FileOp(CustomTagKind.TAG, FileOpKind.STRIP, from = 15L, to = null))
        val result = repository.applySyncResult(sent, SENT, NO_COUNTERS, revision = 4L, ops = strip, now = NOW)

        assertEquals(ApplySyncResult.Applied(newCount = 0, queuedSongs = 1), result)
        assertEquals(listOf(row("s", removedTags = "15", createdAt = NOW)), dao.pendingUpdates())
    }

    // The fix's guard: Apply writes a file only while its row is still the one read (a sync may have composed a newer
    // diff meanwhile). Mutation: always true → RED.
    @Test
    fun isFileUpdatePending_trueOnlyWhileTheRowIsTheOneRead() = runTest {
        dao.upsertUpdates(listOf(row("a", "1", "2"), row("b", addedTags = "4")))
        val (a, b) = repository.pendingFileUpdates()

        dao.upsertUpdates(listOf(row("b", addedTags = "4,5")))

        assertTrue(repository.isFileUpdatePending(a))
        assertFalse(repository.isFileUpdatePending(b))
        dao.deleteUpdates(listOf("a"))
        assertFalse(repository.isFileUpdatePending(a))
    }

    // ── state ─────────────────────────────────────────────────────────────────

    @Test
    fun observeState_mapsTheRowAndNullBeforeTheFirstSync() = runTest {
        assertNull(repository.observeState().first())

        dao.upsertState(TagSyncStateEntity(revision = 12L, lastSyncedAt = NOW, lastNewCount = 3))

        assertEquals(
            TagSyncState(revision = 12L, lastSyncedAt = NOW, lastNewCount = 3),
            repository.observeState().first(),
        )
    }

    // Unpair forgets the revision but keeps the queue: the pending rows describe this phone's files.
    @Test
    fun clearSyncState_clearsStateAndKeepsPendingUpdates() = runTest {
        dao.upsertState(TagSyncStateEntity(revision = 12L, lastSyncedAt = NOW, lastNewCount = 0))
        dao.upsertUpdates(listOf(SyncFileUpdateEntity("song-1", "", "16", "", "", createdAt = NOW)))

        repository.clearSyncState()

        assertNull(repository.state())
        assertEquals(1, repository.observePendingFileUpdateCount().first())
    }

    // ── local list changes (phase D) ─────────────────────────────────────────

    @Test
    fun hasUnsyncedListChanges_neverSynced_isTrue() = runTest {
        seed(TECHNO)

        assertTrue(repository.hasUnsyncedListChanges())
    }

    // The answer's names carry spaces and its entries are out of ID order, so the stored rows differ from the raw
    // answer. Mutations: hash the raw answer instead of the stored rows → RED; don't store the hash → RED.
    @Test
    fun hasUnsyncedListChanges_afterApply_isFalse() = runTest {
        applyBaseline()

        assertFalse(repository.hasUnsyncedListChanges())
    }

    // Mutation: leave the names out of the hash → RED.
    @Test
    fun hasUnsyncedListChanges_afterRename_isTrue() = runTest {
        applyBaseline()
        replaceLists(TECHNO, ACID.copy(name = "Acid House"), SOFT, HARD)

        assertTrue(repository.hasUnsyncedListChanges())
    }

    // Mutation: hash the tag list only → RED.
    @Test
    fun hasUnsyncedListChanges_afterSubTagCreate_isTrue() = runTest {
        applyBaseline()
        seed(CustomTag(CustomTagKind.SUBTAG, 4L, "Deep"))

        assertTrue(repository.hasUnsyncedListChanges())
    }

    @Test
    fun hasUnsyncedListChanges_afterDelete_isTrue() = runTest {
        applyBaseline()
        replaceLists(TECHNO, ACID, SOFT)

        assertTrue(repository.hasUnsyncedListChanges())
    }

    @Test
    fun hasUnsyncedListChanges_afterClearSyncState_isTrue() = runTest {
        applyBaseline()

        repository.clearSyncState()

        assertTrue(repository.hasUnsyncedListChanges())
    }

    // A v8 state row migrates with no hash: the lists read as changed, so the next check syncs.
    @Test
    fun hasUnsyncedListChanges_stateRowWithoutHash_isTrue() = runTest {
        seed(TECHNO)
        dao.upsertState(TagSyncStateEntity(revision = 4L, lastSyncedAt = NOW, lastNewCount = 0, listsHash = null))

        assertTrue(repository.hasUnsyncedListChanges())
    }

    /**
     * Seeds [TECHNO], then applies an answer whose names an import trims, in a shuffled order; the lists then hold
     * [TECHNO], [ACID], [SOFT] and [HARD].
     */
    private suspend fun applyBaseline() {
        seed(TECHNO)
        val merged = CustomTagListFile(
            tags = listOf(ACID.copy(name = " Acid "), TECHNO),
            subTags = listOf(HARD.copy(name = " Hard "), SOFT),
        )
        val result = repository.applySyncResult(SENT, merged, NO_COUNTERS, revision = 4L, ops = emptyList(), now = NOW)
        assertEquals(ApplySyncResult.Applied(newCount = 3, queuedSongs = 0), result)
    }

    /** Replaces both lists with [tags], as a rename or delete in Manage tags leaves them. */
    private suspend fun replaceLists(vararg tags: CustomTag) {
        dao.deleteAllTags()
        seed(*tags)
    }

    private suspend fun seed(vararg tags: CustomTag) {
        dao.insertTags(tags.map { entity(it.kind, it.id, it.name) })
    }

    private fun entity(kind: CustomTagKind, id: Long, name: String) = CustomTagEntity(kind, id, name, name.lowercase())

    /** The repository logged exactly [message], at warning level, and nothing else. */
    private fun assertWarnedOnly(message: String) {
        assertEquals(listOf(Log.WARN to message), ShadowLog.getLogsForTag(LOG_TAG).map { it.type to it.msg })
    }

    /** The DAO logged the damaged-row warning exactly once (the rule, no song or tag ID), and nothing else. */
    private fun assertDaoWarnedOnce() {
        assertEquals(
            listOf(Log.WARN to "pending file updates dropped: an ID list does not decode"),
            ShadowLog.getLogsForTag(DAO_LOG_TAG).map { it.type to it.msg },
        )
    }

    @Suppress("LongParameterList")
    private fun row(
        songId: String,
        removedTags: String = "",
        addedTags: String = "",
        removedSubTags: String = "",
        addedSubTags: String = "",
        createdAt: Long = 1L,
    ) = SyncFileUpdateEntity(songId, removedTags, addedTags, removedSubTags, addedSubTags, createdAt)

    /** One [TagSyncDao.applySync] call's arguments. */
    private data class ApplyCall(
        val expectedTags: List<CustomTagEntity>,
        val expectedSubTags: List<CustomTagEntity>,
        val newTags: List<CustomTagEntity>,
        val newSubTags: List<CustomTagEntity>,
        val counterTag: Long,
        val counterSubTag: Long,
        val ops: List<FileOp>,
        val now: Long,
    )

    /**
     * An in-memory [TagSyncDao]: the primitives over plain state, [applySync] recorded in [calls] and then run by the
     * interface's own default body, as are [pendingRows] and [completeFileUpdate]. Unlike Room, nothing rolls back.
     */
    @Suppress("TooManyFunctions")
    private class RecordingTagSyncDao : TagSyncDao {
        val calls = mutableListOf<ApplyCall>()
        private val stateFlow = MutableStateFlow<TagSyncStateEntity?>(null)
        private val updatesFlow = MutableStateFlow<Map<String, SyncFileUpdateEntity>>(emptyMap())
        private val tags = mutableListOf<CustomTagEntity>()
        private val links = mutableListOf<SongCustomTagCrossRef>()
        private val counters = mutableMapOf<CustomTagKind, Long>()
        private val generations = mutableMapOf<String, Long>()

        fun counter(kind: CustomTagKind): Long = counters[kind] ?: 0L

        /** The song's file-tags generation; every song starts at 0. */
        fun generation(songId: String): Long = generations[songId] ?: 0L

        /** Links [songId] to [tagIds] (TAG kind), as the file pass would. */
        fun link(songId: String, vararg tagIds: Long) {
            tagIds.forEach { links += SongCustomTagCrossRef(songId, CustomTagKind.TAG, it) }
        }

        override suspend fun applySync(
            expectedTags: List<CustomTagEntity>,
            expectedSubTags: List<CustomTagEntity>,
            newTags: List<CustomTagEntity>,
            newSubTags: List<CustomTagEntity>,
            counterTag: Long,
            counterSubTag: Long,
            state: TagSyncStateEntity,
            ops: List<FileOp>,
            now: Long,
        ): Int? {
            calls += ApplyCall(expectedTags, expectedSubTags, newTags, newSubTags, counterTag, counterSubTag, ops, now)
            return super.applySync(
                expectedTags, expectedSubTags, newTags, newSubTags, counterTag, counterSubTag, state, ops, now,
            )
        }

        override suspend fun state(): TagSyncStateEntity? = stateFlow.value

        override fun observeState(): Flow<TagSyncStateEntity?> = stateFlow

        override suspend fun pendingUpdates(): List<SyncFileUpdateEntity> =
            updatesFlow.value.values.sortedBy { it.songId }

        override fun observePendingCount(): Flow<Int> = updatesFlow.map { it.size }

        override suspend fun pendingRow(songId: String): SyncFileUpdateEntity? = updatesFlow.value[songId]

        override suspend fun clearState() {
            stateFlow.value = null
        }

        override suspend fun currentTags(): List<CustomTagEntity> = tags.sortedWith(compareBy({ it.kind }, { it.id }))

        override suspend fun deleteAllTags() {
            tags.clear()
        }

        override suspend fun insertTags(tags: List<CustomTagEntity>) {
            this.tags += tags
        }

        override suspend fun raiseCounter(kind: CustomTagKind, candidate: Long) {
            counters[kind] = maxOf(counter(kind), candidate)
        }

        override suspend fun upsertState(state: TagSyncStateEntity) {
            stateFlow.value = state
        }

        override suspend fun deleteUpdates(songIds: List<String>) {
            updatesFlow.update { it - songIds.toSet() }
        }

        override suspend fun upsertUpdates(updates: List<SyncFileUpdateEntity>) {
            updatesFlow.update { current -> current + updates.associateBy { it.songId } }
        }

        override suspend fun linksOfChunk(songIds: List<String>): List<SongCustomTagCrossRef> =
            links.filter { it.songId in songIds }

        override suspend fun deleteSongLinks(songId: String) {
            links.removeAll { it.songId == songId }
        }

        override suspend fun insertLinks(links: List<SongCustomTagCrossRef>) {
            this.links += links
        }

        override suspend fun bumpFileTagsGeneration(songId: String) {
            generations[songId] = generation(songId) + 1
        }

        override suspend fun songIdsCarryingAnyChunk(kind: CustomTagKind, ids: List<Long>): List<String> =
            links.filter { it.kind == kind && it.tagId in ids }.map { it.songId }.distinct()
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val LOG_TAG = "TagSyncRepository"
        const val DAO_LOG_TAG = "TagSyncDao"
        val TECHNO = CustomTag(CustomTagKind.TAG, 1L, "Techno")
        val ACID = CustomTag(CustomTagKind.TAG, 3L, "Acid")
        val SOFT = CustomTag(CustomTagKind.SUBTAG, 1L, "Soft")
        val HARD = CustomTag(CustomTagKind.SUBTAG, 2L, "Hard")
        val SENT = CustomTagListFile(tags = listOf(TECHNO), subTags = emptyList())
        val NO_COUNTERS = CustomTagIds(tagIds = setOf(0L), subTagIds = setOf(0L))
    }
}
