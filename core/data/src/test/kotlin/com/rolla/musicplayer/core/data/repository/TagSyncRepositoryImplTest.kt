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
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.testing.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowLog

/**
 * [TagSyncRepositoryImpl] against [RecordingTagSyncDao], an in-memory [TagSyncDao] that records each [applySync] call
 * and then runs the interface's own default body, so the compare-and-swap, the list replace, the counters and the state
 * row behave as in Room (the per-song queue is Task 2's device tests). Robolectric runs it for `Log`, whose warnings
 * the refusal tests read back through [ShadowLog].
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

        assertEquals(ApplySyncResult.Applied(newCount = 0), result)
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

        assertEquals(ApplySyncResult.Applied(newCount = 0), result)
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

        assertEquals(ApplySyncResult.Applied(newCount = 0), result)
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

        assertEquals(ApplySyncResult.Applied(newCount = 0), result)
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

        assertEquals(ApplySyncResult.Applied(newCount = 0), result)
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

        assertEquals(ApplySyncResult.Applied(newCount = 2), result)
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

        assertEquals(ApplySyncResult.Applied(newCount = 1), result)
        assertEquals(1, repository.state()?.lastNewCount)
    }

    // The phone's list gained "House" after the export: the DAO's compare-and-swap refuses and nothing is written.
    // Mutation: map the DAO's false to Applied → RED.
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

    private suspend fun seed(vararg tags: CustomTag) {
        dao.insertTags(tags.map { entity(it.kind, it.id, it.name) })
    }

    private fun entity(kind: CustomTagKind, id: Long, name: String) = CustomTagEntity(kind, id, name, name.lowercase())

    /** The repository logged exactly [message], at warning level, and nothing else. */
    private fun assertWarnedOnly(message: String) {
        assertEquals(listOf(Log.WARN to message), ShadowLog.getLogsForTag(LOG_TAG).map { it.type to it.msg })
    }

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
     * interface's own default body. Unlike Room, nothing rolls back.
     */
    @Suppress("TooManyFunctions")
    private class RecordingTagSyncDao : TagSyncDao {
        val calls = mutableListOf<ApplyCall>()
        private val stateFlow = MutableStateFlow<TagSyncStateEntity?>(null)
        private val updatesFlow = MutableStateFlow<Map<String, SyncFileUpdateEntity>>(emptyMap())
        private val tags = mutableListOf<CustomTagEntity>()
        private val links = mutableListOf<SongCustomTagCrossRef>()
        private val counters = mutableMapOf<CustomTagKind, Long>()

        fun counter(kind: CustomTagKind): Long = counters[kind] ?: 0L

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
        ): Boolean {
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

        override suspend fun songIdsCarryingAnyChunk(kind: CustomTagKind, ids: List<Long>): List<String> =
            links.filter { it.kind == kind && it.tagId in ids }.map { it.songId }.distinct()
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val LOG_TAG = "TagSyncRepository"
        val TECHNO = CustomTag(CustomTagKind.TAG, 1L, "Techno")
        val SENT = CustomTagListFile(tags = listOf(TECHNO), subTags = emptyList())
        val NO_COUNTERS = CustomTagIds(tagIds = setOf(0L), subTagIds = setOf(0L))
    }
}
