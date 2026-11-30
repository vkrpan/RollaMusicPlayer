package com.rolla.musicplayer.feature.tageditor.managetags

import android.app.RecoverableSecurityException
import android.os.Build
import androidx.lifecycle.viewModelScope
import com.rolla.musicplayer.core.data.repository.CustomTagRepositoryImpl
import com.rolla.musicplayer.core.data.repository.PendingFileUpdate
import com.rolla.musicplayer.core.database.entity.SongCustomTagCrossRef
import com.rolla.musicplayer.core.database.entity.SongEntity
import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.Song
import com.rolla.musicplayer.core.model.SongTagDiff
import com.rolla.musicplayer.core.tagio.RollaTagsFileIo
import com.rolla.musicplayer.core.tagio.RollaTagsJson
import com.rolla.musicplayer.core.testing.FakeCustomTagDao
import com.rolla.musicplayer.core.testing.FakeSongRepository
import com.rolla.musicplayer.core.testing.MainDispatcherRule
import com.rolla.musicplayer.core.testing.audio.AudioFixtures
import com.rolla.musicplayer.core.testing.audio.M4aFixture
import com.rolla.musicplayer.feature.tageditor.TagSaveFinalizer
import com.rolla.musicplayer.feature.tageditor.io.SongFileResolver
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.TimeZone

/**
 * Tag sync phase C: the "Update N tracks for synced tag changes · Apply" banner's count and the Apply flow of
 * [ManageCustomTagsViewModel], which writes the PC's queued tag changes into the song files after the one consent
 * prompt.
 *
 * As in `ManageCustomTagsViewModelTest`: the lists and links are the real [CustomTagRepositoryImpl] over
 * [FakeCustomTagDao] (behind a spy, so a test can make a read fail); each song's file is a real MP3 or M4A fixture
 * ([originals]) that the mocked [SongFileResolver] copies, persists back and deletes for real, and the field goes
 * through a spy on the real [RollaTagsFileIo]. The queue is [FakeTagSync.fileUpdates], whose `completeFileUpdate` is
 * the repository's compare-and-swap.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ManageCustomTagsApplyViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val fakeSongRepository = FakeSongRepository()
    private val songFileResolver: SongFileResolver = mockk()
    private val tagSaveFinalizer: TagSaveFinalizer = mockk(relaxed = true)
    private val customTagDao = FakeCustomTagDao()
    private val customTagRepository = spyk(
        CustomTagRepositoryImpl(
            customTagDao = customTagDao,
            sortDispatcher = mainDispatcherRule.testDispatcher,
            ioDispatcher = mainDispatcherRule.testDispatcher,
        ),
    )
    private val rollaTagsFileIo: RollaTagsFileIo = spyk(RollaTagsFileIo())
    private val tagSync = FakeTagSync(isPaired = true)
    private val queue get() = tagSync.fileUpdates

    private val originals = mutableMapOf<String, File>()
    private val librarySongs = mutableListOf<Song>()
    private val cacheDir: File by lazy { folder.newFolder("cache") }
    private val createdViewModels = mutableListOf<ManageCustomTagsViewModel>()

    @Before
    fun stubResolver() {
        coEvery { songFileResolver.createEditableCopy(any()) } coAnswers {
            val song = firstArg<Song>()
            val original = originals.getValue(song.id)
            original.copyTo(File(cacheDir, "${song.id}_edit.${original.extension}"))
        }
        coEvery { songFileResolver.persistEditedCopy(any(), any()) } coAnswers {
            secondArg<File>().copyTo(originals.getValue(firstArg<Song>().id), overwrite = true)
            Unit
        }
        coEvery { songFileResolver.deleteEditableCopy(any()) } coAnswers {
            firstArg<File>().delete()
            Unit
        }
    }

    @After
    fun tearDown() = runBlocking {
        createdViewModels.forEach { viewModel -> viewModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
    }

    private fun TestScope.newViewModel(): ManageCustomTagsViewModel = ManageCustomTagsViewModel(
        songRepository = fakeSongRepository,
        songFileResolver = songFileResolver,
        tagSaveFinalizer = tagSaveFinalizer,
        customTagRepository = customTagRepository,
        rollaTagsFileIo = rollaTagsFileIo,
        customTagListDocuments = mockk(),
        ioDispatcher = mainDispatcherRule.testDispatcher,
        syncEngine = tagSync.engine,
        tagSyncRepository = tagSync.repository,
        timeZone = { TimeZone.getTimeZone("UTC") },
        tagSyncNotifier = mockk(relaxed = true),
    ).also {
        createdViewModels += it
        advanceUntilIdle()
    }

    private val ManageCustomTagsViewModel.state get() = uiState.value

    /** Creates [count] entries in [kind]'s list, so they get IDs 1 to [count]; returns them. */
    private suspend fun createEntries(kind: CustomTagKind, count: Int): List<CustomTag> =
        (1..count).map { id ->
            customTagRepository.create(kind, "$kind $id")
            CustomTag(kind, id.toLong(), "$kind $id")
        }

    private fun mp3Carrying(ids: CustomTagIds): ByteArray {
        val file = File.createTempFile("fixture", ".mp3", folder.root).apply { writeBytes(AudioFixtures.mp3Bytes()) }
        if (!ids.isEmpty) RollaTagsFileIo().writeCustomTagIds(file, ids)
        return file.readBytes()
    }

    private fun m4aCarrying(ids: CustomTagIds): ByteArray {
        val atom = M4aFixture.FreeformAtom("com.apple.iTunes", RollaTagsJson.FIELD_NAME, RollaTagsJson.encode(ids))
        return M4aFixture.bytes(freeformAtoms = listOf(atom))
    }

    /** Library song [id] whose file is [bytes]; Room links it to [links] (what the scan read from the file). */
    private suspend fun seedSong(
        id: String,
        bytes: ByteArray,
        extension: String = "mp3",
        links: CustomTagIds = CustomTagIds.EMPTY,
    ): Song {
        val song = Song(
            id = id,
            title = "Title $id",
            artist = "Artist",
            album = "Album",
            albumId = 1L,
            durationMs = 200_000L,
            trackNumber = 1,
            year = 2020,
            contentUri = "content://media/external/audio/media/$id",
            artworkUri = "rolla-artwork://song/$id?v=1000",
        )
        originals[id] = File(folder.root, "$id.$extension").apply { writeBytes(bytes) }
        librarySongs += song
        fakeSongRepository.emit(librarySongs.toList())
        customTagDao.seedSongs(listOf(song.toEntity()))
        val refs = links.tagIds.map { SongCustomTagCrossRef(id, CustomTagKind.TAG, it) } +
            links.subTagIds.map { SongCustomTagCrossRef(id, CustomTagKind.SUBTAG, it) }
        if (refs.isNotEmpty()) customTagDao.insertLinks(refs)
        return song
    }

    private fun idsOnDisk(songId: String): CustomTagIds =
        RollaTagsFileIo().read(originals.getValue(songId)).customTagIds

    private fun copiesLeft(): List<String> = cacheDir.list().orEmpty().toList()

    private fun tagIds(vararg ids: Long) = CustomTagIds(tagIds = ids.toSet(), subTagIds = emptySet())

    private fun queueTags(songId: String, removed: CustomTagIds = CustomTagIds.EMPTY, added: CustomTagIds) =
        queue.queue(SongTagDiff(songId, removed = removed, added = added))

    /** Makes [song]'s first persist throw a [RecoverableSecurityException] (API 29); later ones persist as usual. */
    private fun refuseFirstPersist(song: Song): RecoverableSecurityException {
        val recoverable = mockk<RecoverableSecurityException>()
        var refused = false
        coEvery { songFileResolver.persistEditedCopy(song, any()) } coAnswers {
            if (!refused) {
                refused = true
                throw recoverable
            }
            secondArg<File>().copyTo(originals.getValue(song.id), overwrite = true)
            Unit
        }
        return recoverable
    }

    /** Apply, then grant the one consent prompt. */
    private fun TestScope.applyWithConsent(viewModel: ManageCustomTagsViewModel) {
        viewModel.onApplyClick()
        advanceUntilIdle()
        viewModel.onConsentGranted()
        advanceUntilIdle()
    }

    // The banner's count is the queue's, live. Stub: never collected → 0 → RED.
    @Test
    fun pendingCount_followsTheQueue() = runTest {
        queueTags("1", added = tagIds(1L))
        queueTags("2", added = tagIds(1L))
        val viewModel = newViewModel()
        assertEquals(2, viewModel.state.pendingFileUpdateCount)

        queueTags("3", added = tagIds(1L))
        advanceUntilIdle()
        assertEquals(3, viewModel.state.pendingFileUpdateCount)
    }

    // Apply asks for ONE prompt covering every queued song's file and writes nothing before it is granted; then each
    // file gets (inFile − removed) ∪ (added ∩ list), an ID the diff doesn't name (99) kept, every row is removed, and
    // the written songs are re-indexed once. Mutation: skip the consent (run the loop from onApplyClick) → files
    // written before the grant → RED.
    @Test
    fun apply_asksConsentFirst_thenWritesEachDiffAndRemovesTheRows() = runTest {
        createEntries(CustomTagKind.TAG, 5)
        createEntries(CustomTagKind.SUBTAG, 2)
        val inFile1 = tagIds(1L, 99L)
        val first = seedSong("1", mp3Carrying(inFile1), links = inFile1)
        val bytes1 = originals.getValue("1").readBytes()
        val second = seedSong("2", mp3Carrying(tagIds(2L)), links = tagIds(2L))
        queueTags("1", removed = tagIds(1L), added = CustomTagIds(tagIds = setOf(3L), subTagIds = setOf(2L)))
        queueTags("2", added = tagIds(4L))
        val viewModel = newViewModel()

        viewModel.onApplyClick()
        advanceUntilIdle()

        assertEquals(listOf(first.contentUri, second.contentUri), viewModel.state.consentRequest)
        assertTrue("busy while the prompt is up", viewModel.state.isBusy)
        coVerify(exactly = 0) { songFileResolver.createEditableCopy(any()) }
        assertArrayEquals("nothing written before consent", bytes1, originals.getValue("1").readBytes())
        assertEquals(2, queue.rows.size)

        viewModel.onConsentGranted()
        advanceUntilIdle()

        assertEquals(CustomTagIds(tagIds = setOf(3L, 99L), subTagIds = setOf(2L)), idsOnDisk("1"))
        assertEquals(tagIds(2L, 4L), idsOnDisk("2"))
        assertEquals(emptyMap<String, PendingFileUpdate>(), queue.rows)
        coVerify(exactly = 1) { tagSaveFinalizer.onSongsSaved(listOf(first, second)) }
        val state = viewModel.state
        assertNull("no message, progress or prompt", state.message ?: state.progress ?: state.consentRequest)
        assertFalse(state.isBusy)
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // A declined prompt writes nothing and keeps every row, a library-less song's row too, and says so. Mutation:
    // skip the consent → files copied and written → RED.
    @Test
    fun apply_consentDeclined_keepsEveryRowAndWritesNothing() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        val bytes = originals.getValue("1").readBytes()
        val row = queueTags("1", added = tagIds(2L))
        val orphan = queueTags("9", added = tagIds(2L))
        val viewModel = newViewModel()

        viewModel.onApplyClick()
        advanceUntilIdle()
        viewModel.onConsentDenied()
        advanceUntilIdle()

        coVerify(exactly = 0) { songFileResolver.createEditableCopy(any()) }
        assertArrayEquals(bytes, originals.getValue("1").readBytes())
        assertEquals(mapOf("1" to row, "9" to orphan), queue.rows)
        coVerify(exactly = 0) { tagSync.repository.completeFileUpdate(any(), any()) }
        coVerify(exactly = 0) { tagSaveFinalizer.onSongsSaved(any()) }
        val state = viewModel.state
        assertEquals("Tracks not updated. They stay pending.", state.message)
        assertNull(state.consentRequest)
        assertFalse(state.isBusy)
        assertEquals(2, state.pendingFileUpdateCount)
    }

    // Review Focus 1: the PC queued +15 for a song, then 15 is deleted here (the screen's delete; no file carries it
    // yet, so no prompt). Apply never writes 15 back; the known ID queued with it (4) still lands. Mutation: pass every
    // ID as known (drop ∩ list) → 15 written → RED.
    @Test
    fun deleteThenApply_keepsTheTagDeleted() = runTest {
        val entries = createEntries(CustomTagKind.TAG, 15)
        seedSong("1", mp3Carrying(tagIds(3L)), links = tagIds(3L))
        queueTags("1", added = tagIds(4L, 15L))
        val viewModel = newViewModel()

        viewModel.onDeleteClick(entries[14])
        viewModel.onDeleteConfirm()
        advanceUntilIdle()
        assertEquals((1L..14L).toSet(), viewModel.state.tags.map { it.tag.id }.toSet())
        applyWithConsent(viewModel)

        assertEquals(tagIds(3L, 4L), idsOnDisk("1"))
        verify(exactly = 0) { rollaTagsFileIo.writeCustomTagIds(any(), match { 15L in it.tagIds }) }
        assertEquals(emptyMap<String, PendingFileUpdate>(), queue.rows)
        assertNull(viewModel.state.message)
    }

    // A song whose format can't take the field (M4A) is not written; its row is removed and counted in the message.
    // Mutation: keep the format row (treat it as Failed) → row left → RED.
    @Test
    fun apply_formatRows_areCountedAndRemoved() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        val mp3 = seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        val m4aBytes = m4aCarrying(tagIds(1L))
        seedSong("2", m4aBytes, extension = "m4a", links = tagIds(1L))
        queueTags("1", added = tagIds(2L))
        queueTags("2", added = tagIds(2L))
        val viewModel = newViewModel()

        applyWithConsent(viewModel)

        assertEquals(tagIds(2L), idsOnDisk("1"))
        assertArrayEquals(m4aBytes, originals.getValue("2").readBytes())
        assertEquals(emptyMap<String, PendingFileUpdate>(), queue.rows)
        coVerify(exactly = 1) { tagSaveFinalizer.onSongsSaved(listOf(mp3)) }
        assertEquals("Updated 1 of 2 tracks. 1 can't be updated (format).", viewModel.state.message)
    }

    // A file that fails keeps its row (the banner still counts it); the others go on. Mutation: complete the row on
    // Failed → row 1 removed → RED.
    @Test
    fun apply_failure_keepsTheRow() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        seedSong("2", mp3Carrying(CustomTagIds.EMPTY))
        val failing = queueTags("1", added = tagIds(2L))
        queueTags("2", added = tagIds(2L))
        every { rollaTagsFileIo.writeCustomTagIds(match { it.name.startsWith("1_") }, any()) } throws
            IOException("disk full")
        val viewModel = newViewModel()

        applyWithConsent(viewModel)

        assertEquals(CustomTagIds.EMPTY, idsOnDisk("1"))
        assertEquals(tagIds(2L), idsOnDisk("2"))
        assertEquals(mapOf("1" to failing), queue.rows)
        val state = viewModel.state
        assertEquals("Updated 1 of 2 tracks.", state.message)
        assertEquals(1, state.pendingFileUpdateCount)
        assertFalse(state.isBusy)
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // A sync queues a newer diff for a song while Apply writes it: the older row's removal is refused (CAS), so the
    // newer row stays pending. Mutation: complete a fresh read of the row instead of the one Apply read → the newer
    // row is removed → RED.
    @Test
    fun apply_newerRowQueuedDuringApply_survives() = runTest {
        createEntries(CustomTagKind.TAG, 3)
        val song = seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        queueTags("1", added = tagIds(2L))
        var newer: PendingFileUpdate? = null
        coEvery { songFileResolver.persistEditedCopy(song, any()) } coAnswers {
            secondArg<File>().copyTo(originals.getValue("1"), overwrite = true)
            newer = queueTags("1", added = tagIds(2L, 3L))
            Unit
        }
        val viewModel = newViewModel()

        applyWithConsent(viewModel)

        assertEquals(tagIds(2L), idsOnDisk("1"))
        assertEquals(mapOf("1" to newer), queue.rows)
        assertEquals(1, viewModel.state.pendingFileUpdateCount)
        assertFalse(viewModel.state.isBusy)
    }

    // A queued song no longer in the library is not in the prompt; once granted its row is removed and it is counted
    // nowhere (N is the library songs only). Mutation: count it as a track → "of 2 tracks" → RED.
    @Test
    fun apply_songNotInLibrary_completesItsRowAndCountsNothing() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        val m4a = seedSong("1", m4aCarrying(CustomTagIds.EMPTY), extension = "m4a")
        queueTags("1", added = tagIds(2L))
        queueTags("9", added = tagIds(2L))
        val viewModel = newViewModel()

        viewModel.onApplyClick()
        advanceUntilIdle()
        assertEquals(listOf(m4a.contentUri), viewModel.state.consentRequest)
        viewModel.onConsentGranted()
        advanceUntilIdle()

        assertEquals(emptyMap<String, PendingFileUpdate>(), queue.rows)
        assertEquals("Updated 0 of 1 tracks. 1 can't be updated (format).", viewModel.state.message)
    }

    // Only library-less rows: nothing to write, so no prompt; the rows are removed and nothing is reported. Stub: no
    // Apply → rows left → RED.
    @Test
    fun apply_onlySongsNotInLibrary_removesTheRowsWithoutAPrompt() = runTest {
        queueTags("8", added = tagIds(2L))
        queueTags("9", added = tagIds(2L))
        val viewModel = newViewModel()

        viewModel.onApplyClick()
        advanceUntilIdle()

        assertNull(viewModel.state.consentRequest)
        assertEquals(emptyMap<String, PendingFileUpdate>(), queue.rows)
        assertNull(viewModel.state.message)
        assertFalse(viewModel.state.isBusy)
        coVerify(exactly = 0) { songFileResolver.createEditableCopy(any()) }
    }

    // API 29: a refused persist pauses on that file; a declined recovery keeps its row and the loop resumes.
    // Mutation: complete the row on Failed → row 1 removed → RED.
    @Test
    fun apply_api29RecoveryDeclined_keepsThatRowAndResumes() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        val first = seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        val second = seedSong("2", mp3Carrying(CustomTagIds.EMPTY))
        val kept = queueTags("1", added = tagIds(2L))
        queueTags("2", added = tagIds(2L))
        val recoverable = refuseFirstPersist(first)
        val viewModel = newViewModel().apply { sdkIntProvider = { Build.VERSION_CODES.Q } }

        applyWithConsent(viewModel)
        assertEquals(recoverable, viewModel.state.recoveryRequest)
        assertTrue(viewModel.state.isBusy)
        viewModel.onConsentDenied()
        advanceUntilIdle()

        assertEquals(CustomTagIds.EMPTY, idsOnDisk("1"))
        assertEquals(tagIds(2L), idsOnDisk("2"))
        assertEquals(mapOf("1" to kept), queue.rows)
        coVerify(exactly = 1) { tagSaveFinalizer.onSongsSaved(listOf(second)) }
        val state = viewModel.state
        assertNull(state.recoveryRequest)
        assertEquals("Updated 1 of 2 tracks.", state.message)
        assertFalse(state.isBusy)
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // API 29: granting the recovery persists the already-edited copy, removes its row with the IDs the copy holds
    // (inside runExclusive), and the loop resumes.
    @Test
    fun apply_api29RecoveryGranted_writesAndResumes() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        val first = seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        val second = seedSong("2", mp3Carrying(CustomTagIds.EMPTY))
        queueTags("1", added = tagIds(2L))
        queueTags("2", added = tagIds(2L))
        refuseFirstPersist(first)
        val viewModel = newViewModel().apply { sdkIntProvider = { Build.VERSION_CODES.Q } }

        applyWithConsent(viewModel)
        viewModel.onRecoveryGranted()
        advanceUntilIdle()

        assertEquals(tagIds(2L), idsOnDisk("1"))
        assertEquals(tagIds(2L), idsOnDisk("2"))
        assertEquals(
            listOf(
                FakeTagSync.Completion("1", tagIds(2L), insideExclusive = true),
                FakeTagSync.Completion("2", tagIds(2L), insideExclusive = true),
            ),
            tagSync.completions,
        )
        assertEquals(emptyMap<String, PendingFileUpdate>(), queue.rows)
        coVerify(exactly = 1) { tagSaveFinalizer.onSongsSaved(listOf(first, second)) }
        assertNull(viewModel.state.message)
        assertFalse(viewModel.state.isBusy)
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // Apply and the delete share the one prompt: while either waits on it, the other is ignored, and the grant runs
    // the one that asked. Mutation: dispatch the grant to the Apply loop whenever rows are queued → the delete's grant
    // writes the queued tag → RED.
    @Test
    fun applyAndDelete_neverOverlap() = runTest {
        val entries = createEntries(CustomTagKind.TAG, 2)
        seedSong("1", mp3Carrying(tagIds(1L)), links = tagIds(1L))
        val row = queueTags("1", added = tagIds(2L))
        val viewModel = newViewModel()

        viewModel.onDeleteClick(entries[0])
        viewModel.onDeleteConfirm()
        advanceUntilIdle()
        viewModel.onApplyClick()
        advanceUntilIdle()
        viewModel.onConsentGranted()
        advanceUntilIdle()

        assertEquals("the delete ran, not Apply", CustomTagIds.EMPTY, idsOnDisk("1"))
        assertEquals(mapOf("1" to row), queue.rows)

        viewModel.onApplyClick()
        advanceUntilIdle()
        viewModel.onDeleteClick(entries[1])
        assertNull("no delete while Apply waits on its prompt", viewModel.state.deleteConfirm)
        viewModel.onConsentGranted()
        advanceUntilIdle()

        assertEquals(tagIds(2L), idsOnDisk("1"))
        assertEquals(emptyMap<String, PendingFileUpdate>(), queue.rows)
    }

    // ── Task 4 fix round 1: links follow the file, and no sync interleaves ──

    // Each row is completed with the IDs now in its file, so Room's links match the file in the same transaction: the
    // IDs written ("1"), the IDs found ("2", already right) and none for a format that can't take the field ("3").
    // Each file's write and its completion run inside runExclusive, so no sync plans between them.
    // Mutations: complete without the file's IDs → RED; run outside runExclusive → RED.
    @Test
    fun apply_completesEachRowWithItsFilesIds_insideRunExclusive() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        val first = seedSong("1", mp3Carrying(tagIds(1L)), links = tagIds(1L))
        seedSong("2", mp3Carrying(tagIds(2L)), links = tagIds(2L))
        seedSong("3", m4aCarrying(CustomTagIds.EMPTY), extension = "m4a")
        queueTags("1", added = tagIds(2L))
        queueTags("2", added = tagIds(2L))
        queueTags("3", added = tagIds(2L))
        val persistedInside = mutableListOf<Boolean>()
        coEvery { songFileResolver.persistEditedCopy(first, any()) } coAnswers {
            persistedInside += tagSync.isExclusive
            secondArg<File>().copyTo(originals.getValue("1"), overwrite = true)
            Unit
        }
        val viewModel = newViewModel()

        applyWithConsent(viewModel)

        assertEquals(tagIds(1L, 2L), idsOnDisk("1"))
        assertEquals(listOf(true), persistedInside)
        assertEquals(
            listOf(
                FakeTagSync.Completion("1", tagIds(1L, 2L), insideExclusive = true),
                FakeTagSync.Completion("2", tagIds(2L), insideExclusive = true),
                FakeTagSync.Completion("3", null, insideExclusive = true),
            ),
            tagSync.completions,
        )
        assertEquals(emptyMap<String, PendingFileUpdate>(), queue.rows)
    }

    // A running sync may change the queue Apply would read: Apply is ignored until it ends (nothing read, no prompt,
    // not busy), then works as usual. Mutation: drop the isSyncing check → the prompt is asked → RED.
    @Test
    fun applyIgnoredWhileSyncing() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        val song = seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        val row = queueTags("1", added = tagIds(2L))
        tagSync.syncing.value = true
        val viewModel = newViewModel()

        viewModel.onApplyClick()
        advanceUntilIdle()

        assertNull(viewModel.state.consentRequest)
        assertFalse(viewModel.state.isBusy)
        coVerify(exactly = 0) { tagSync.repository.pendingFileUpdates() }
        assertEquals(mapOf("1" to row), queue.rows)

        tagSync.syncing.value = false
        advanceUntilIdle()
        viewModel.onApplyClick()
        advanceUntilIdle()

        assertEquals(listOf(song.contentUri), viewModel.state.consentRequest)
    }

    // A sync that changed a row after Apply read it (here during the first file) makes that song's diff stale: its
    // file is not written and the newer row stays for the next Apply. Writing the old diff and failing the
    // compare-and-swap would leave the links behind the file. Mutation: drop the pending check → "2" written → RED.
    @Test
    fun apply_rowChangedBeforeItsFile_isNotWritten() = runTest {
        createEntries(CustomTagKind.TAG, 3)
        val first = seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        seedSong("2", mp3Carrying(CustomTagIds.EMPTY))
        queueTags("1", added = tagIds(2L))
        queueTags("2", added = tagIds(2L))
        var newer: PendingFileUpdate? = null
        coEvery { songFileResolver.persistEditedCopy(first, any()) } coAnswers {
            secondArg<File>().copyTo(originals.getValue("1"), overwrite = true)
            newer = queueTags("2", added = tagIds(3L))
            Unit
        }
        val viewModel = newViewModel()

        applyWithConsent(viewModel)

        assertEquals(tagIds(2L), idsOnDisk("1"))
        assertEquals(CustomTagIds.EMPTY, idsOnDisk("2"))
        assertEquals(mapOf("2" to newer), queue.rows)
        assertEquals("Updated 1 of 2 tracks.", viewModel.state.message)
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // API 29: the copy paused for recovery was edited from the row as read. A sync that changed the row while the
    // prompt was up makes it stale: the grant persists nothing, deletes the copy and keeps the newer row.
    // Mutation: drop the pending check on the recovery path → the stale copy is persisted → RED.
    @Test
    fun apply_api29RowChangedDuringRecovery_isNotPersisted() = runTest {
        createEntries(CustomTagKind.TAG, 3)
        val first = seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        seedSong("2", mp3Carrying(CustomTagIds.EMPTY))
        queueTags("1", added = tagIds(2L))
        queueTags("2", added = tagIds(2L))
        refuseFirstPersist(first)
        val viewModel = newViewModel().apply { sdkIntProvider = { Build.VERSION_CODES.Q } }

        applyWithConsent(viewModel)
        val newer = queueTags("1", added = tagIds(3L))
        viewModel.onRecoveryGranted()
        advanceUntilIdle()

        assertEquals(CustomTagIds.EMPTY, idsOnDisk("1"))
        assertEquals(tagIds(2L), idsOnDisk("2"))
        assertEquals(mapOf("1" to newer), queue.rows)
        assertEquals("Updated 1 of 2 tracks.", viewModel.state.message)
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // Review Minor 1: the lists can't be read for a file (a failing table): that file is not written and its row stays,
    // the next file goes on. Mutation: read unreadable lists as empty → the row is completed → RED.
    @Test
    fun apply_listsUnreadable_keepsTheRowAndWritesNothing() = runTest {
        createEntries(CustomTagKind.TAG, 2)
        val bytes = mp3Carrying(tagIds(1L))
        seedSong("1", bytes, links = tagIds(1L))
        seedSong("2", mp3Carrying(CustomTagIds.EMPTY))
        val kept = queueTags("1", removed = tagIds(1L), added = tagIds(2L))
        queueTags("2", added = tagIds(2L))
        // The same lists through a second repository: mockk's callOriginal can't resume a suspending original.
        val lists = CustomTagRepositoryImpl(
            customTagDao = customTagDao,
            sortDispatcher = mainDispatcherRule.testDispatcher,
            ioDispatcher = mainDispatcherRule.testDispatcher,
        )
        var exports = 0
        coEvery { customTagRepository.exportLists() } coAnswers {
            if (++exports == 1) throw IOException("table gone") else lists.exportLists()
        }
        val viewModel = newViewModel()

        applyWithConsent(viewModel)

        assertArrayEquals(bytes, originals.getValue("1").readBytes())
        assertEquals(tagIds(2L), idsOnDisk("2"))
        assertEquals(mapOf("1" to kept), queue.rows)
        assertEquals("Updated 1 of 2 tracks.", viewModel.state.message)
    }

    // Review Minor 2: the queue can't be read: nothing is asked or written, and the screen says tracks stay pending.
    // Mutation: drop the null check (treat a failed read as an empty queue) → no message → RED.
    @Test
    fun apply_pendingReadFails_saysTracksNotUpdated() = runTest {
        seedSong("1", mp3Carrying(CustomTagIds.EMPTY))
        queueTags("1", added = tagIds(2L))
        coEvery { tagSync.repository.pendingFileUpdates() } throws IOException("table gone")
        val viewModel = newViewModel()

        viewModel.onApplyClick()
        advanceUntilIdle()

        assertEquals("Tracks not updated. They stay pending.", viewModel.state.message)
        assertNull(viewModel.state.consentRequest)
        assertFalse(viewModel.state.isBusy)
        coVerify(exactly = 0) { songFileResolver.createEditableCopy(any()) }
    }
}

private fun Song.toEntity(): SongEntity = SongEntity(
    id = id,
    mediaStoreId = id.toLong(),
    title = title,
    artist = artist,
    album = album,
    albumId = albumId,
    durationMs = durationMs,
    trackNumber = trackNumber,
    year = year,
    contentUri = contentUri,
    artworkUri = artworkUri,
    dateModified = 1_000L,
    folderPath = "Music",
)
