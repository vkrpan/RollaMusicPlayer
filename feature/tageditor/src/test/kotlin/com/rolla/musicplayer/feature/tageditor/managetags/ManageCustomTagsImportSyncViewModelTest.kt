package com.rolla.musicplayer.feature.tageditor.managetags

import androidx.lifecycle.viewModelScope
import com.rolla.musicplayer.core.data.repository.CustomTagRepositoryImpl
import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.sync.SyncOutcome
import com.rolla.musicplayer.core.tagio.CustomTagListJson
import com.rolla.musicplayer.core.tagio.RollaTagsFileIo
import com.rolla.musicplayer.core.testing.FakeCustomTagDao
import com.rolla.musicplayer.core.testing.FakeSongRepository
import com.rolla.musicplayer.core.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.util.TimeZone

/**
 * Manage tags' import while the phone is paired (tag sync phase C, Task 5): the import and the forgetting of the sync
 * base run inside [com.rolla.musicplayer.core.sync.TagSyncEngine.runExclusive], so they wait for a sync in flight and
 * no sync plans between them; a failed forget is retried once, and a second failure says so.
 *
 * The engine is [FakeTagSync], whose sync answer and exclusive blocks share one mutex as in the engine. A test's sync
 * ([simulateSync]) behaves as the engine's run: it reads the base revision once, sends the lists, and, when the lists
 * changed under the answer, sends them again with the same base (the compare-and-swap retry).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ManageCustomTagsImportSyncViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val tagSync = FakeTagSync(isPaired = true)
    private val customTagRepository = CustomTagRepositoryImpl(
        customTagDao = FakeCustomTagDao(),
        sortDispatcher = mainDispatcherRule.testDispatcher,
        ioDispatcher = mainDispatcherRule.testDispatcher,
    )
    private val documents: CustomTagListDocuments = mockk()
    private val createdViewModels = mutableListOf<ManageCustomTagsViewModel>()

    /** The sync base revision the stored sync state holds; clearing the state makes it 0 (a first sync). */
    private var revision = 4L

    /** Every request a simulated sync sent: its base revision and the tag names it carried. */
    private val requests = mutableListOf<Request>()

    /** The order of the steps that matter: a sync's end and each clearing of the sync state. */
    private val events = mutableListOf<String>()

    /** What the VM logged. */
    private val logs = mutableListOf<String>()

    @After
    fun tearDown() = runBlocking {
        createdViewModels.forEach { it.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
    }

    private fun TestScope.newViewModel(): ManageCustomTagsViewModel = ManageCustomTagsViewModel(
        songRepository = FakeSongRepository(),
        songFileResolver = mockk(),
        tagSaveFinalizer = mockk(relaxed = true),
        customTagRepository = customTagRepository,
        rollaTagsFileIo = RollaTagsFileIo(),
        customTagListDocuments = documents,
        ioDispatcher = mainDispatcherRule.testDispatcher,
        syncEngine = tagSync.engine,
        tagSyncRepository = tagSync.repository,
        timeZone = { TimeZone.getTimeZone("UTC") },
        tagSyncNotifier = mockk(relaxed = true),
    ).also {
        it.log = { line -> logs += line }
        createdViewModels += it
        advanceUntilIdle()
    }

    /** The phone's lists (Acid, Techno, Deep, Dub, House) and the import file, previewed and waiting for "Import". */
    private suspend fun TestScope.viewModelWithImportConfirm(): ManageCustomTagsViewModel {
        listOf("Acid", "Techno", "Deep", "Dub", "House").forEach { customTagRepository.create(CustomTagKind.TAG, it) }
        coEvery { documents.read(IMPORT_URI) } returns CustomTagListJson.encode(IMPORT_FILE)
        val viewModel = newViewModel()
        viewModel.onImportDocumentChosen(IMPORT_URI)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun tagNames(): List<String> = customTagRepository.exportLists().tags.map { it.name }

    /**
     * Makes each sync behave as the engine's run: the base read once, the lists sent, the answer awaited (the reply
     * returned here), and while the lists changed under it, sent again with the same base; then the answer's revision
     * is stored.
     */
    private fun simulateSync(): CompletableDeferred<Unit> {
        val reply = CompletableDeferred<Unit>()
        tagSync.syncAnswer = {
            val base = revision
            var sent = tagNames()
            requests += Request(base, sent)
            reply.await()
            while (tagNames() != sent) {
                sent = tagNames()
                requests += Request(base, sent)
            }
            revision = base + 1
            events += "sync ended"
            SyncOutcome.Synced(newCount = 0, at = 0L)
        }
        return reply
    }

    // A sync is in flight (its request sent with base 4, the answer not back yet) when the owner confirms an import.
    // The import waits for the sync: the sync's answer applies to the lists it sent, and only then are the lists
    // replaced and the sync state cleared, so the next sync is a first sync (base 0) with the imported lists. If the
    // import ran during the sync, the sync's compare-and-swap retry would send the imported lists with the old base,
    // and the PC would read every entry the file lacks (Dub, House) as deleted. Mutation: run the import outside
    // runExclusive → the retry sends the imported lists with base 4 → RED.
    @Test
    fun importDuringSync_runsAfterItAndClearsState() = runTest {
        val reply = simulateSync()
        tagSync.onClearSyncState = {
            revision = 0L
            events += "cleared (exclusive=${tagSync.isExclusive}) with ${tagNames()}"
        }
        val viewModel = viewModelWithImportConfirm()

        viewModel.onSyncClick()
        advanceUntilIdle()
        viewModel.onImportConfirm()
        advanceUntilIdle()
        val namesWhileSyncing = tagNames()
        reply.complete(Unit)
        advanceUntilIdle()

        val importedWithOldBase = requests.any { it.base != 0L && it.names == IMPORTED_NAMES }
        assertFalse("the sync's retry never sends the imported lists with the old base: $requests", importedWithOldBase)
        assertEquals("the import waits for the sync", PHONE_NAMES, namesWhileSyncing)
        assertEquals(listOf(Request(base = 4L, names = PHONE_NAMES)), requests)
        assertEquals(
            "cleared once, exclusive, after the sync ended and after the import",
            listOf("sync ended", "cleared (exclusive=true) with $IMPORTED_NAMES"),
            events,
        )
        assertEquals("Tags imported", viewModel.uiState.value.message)

        viewModel.onSyncClick()
        advanceUntilIdle()
        assertEquals("the next sync is a first sync", Request(base = 0L, names = IMPORTED_NAMES), requests.last())
    }

    // The confirmed import waits behind a running sync; leaving Manage tags meanwhile must not drop it, nor separate
    // the import from the clearing of the sync state (lists imported with the old base would delete on the PC).
    // Mutation: run it in viewModelScope alone (no NonCancellable) → the wait is cancelled with the screen, the lists
    // stay the phone's and the state is never cleared → RED.
    @Test
    fun importConfirmed_completesEvenWhenTheScreenGoesAway() = runTest {
        val reply = simulateSync()
        val viewModel = viewModelWithImportConfirm()

        // The engine's sync runs in its own scope, not the screen's.
        launch { tagSync.engine.syncNow() }
        advanceUntilIdle()
        viewModel.onImportConfirm()
        advanceUntilIdle()
        assertEquals("the import waits for the sync (control)", PHONE_NAMES, tagNames())
        viewModel.viewModelScope.coroutineContext[Job]!!.cancel()
        reply.complete(Unit)
        advanceUntilIdle()

        assertEquals("the confirmed import ran to the end", IMPORTED_NAMES, tagNames())
        coVerify(exactly = 1) { tagSync.repository.clearSyncState() }
    }

    // Clearing the sync state fails once (a transient database error): it is retried once, at once and still exclusive,
    // and the import reads as done. Mutation: no retry → cleared once, the warning shown → RED.
    @Test
    fun importWhilePaired_clearFailsOnce_retriesAndSaysImported() = runTest {
        val attemptsExclusive = mutableListOf<Boolean>()
        tagSync.onClearSyncState = {
            attemptsExclusive += tagSync.isExclusive
            if (attemptsExclusive.size == 1) throw IOException("database is locked")
        }
        val viewModel = viewModelWithImportConfirm()

        viewModel.onImportConfirm()
        advanceUntilIdle()

        assertEquals("one retry, both inside the exclusive section", listOf(true, true), attemptsExclusive)
        assertEquals("Tags imported", viewModel.uiState.value.message)
        assertEquals("nothing logged", emptyList<String>(), logs)
        assertEquals(IMPORTED_NAMES, tagNames())
    }

    // Clearing fails twice: the import stands, but the next sync could send it with the old base, so the owner is told
    // to pair again; only the exception's class name is logged (its message may name a host or a file). Mutations:
    // the old "Tags imported" or another line → RED; a second retry → cleared three times → RED; log the message →
    // RED.
    @Test
    fun importWhilePaired_clearFailsTwice_warnsAndLogsTheClassName() = runTest {
        var attempts = 0
        tagSync.onClearSyncState = {
            attempts++
            throw IOException("tag_sync_state at 192.168.1.20 is locked")
        }
        val viewModel = viewModelWithImportConfirm()

        viewModel.onImportConfirm()
        advanceUntilIdle()

        assertEquals(
            "Import done, but the next sync may remove tags on the PC. Unpair and pair again to be safe.",
            viewModel.uiState.value.message,
        )
        assertEquals("tried twice, no more", 2, attempts)
        assertEquals(1, logs.size)
        assertTrue("the class name is logged: $logs", logs.single().endsWith("IOException"))
        assertFalse("never the message: $logs", logs.single().contains("192.168"))
        assertEquals("the import stands", IMPORTED_NAMES, tagNames())
        assertFalse(viewModel.uiState.value.isBusy)
    }

    /** One sync request: its base revision and the tag names it carried. */
    private data class Request(val base: Long, val names: List<String>)

    private companion object {
        const val IMPORT_URI = "content://com.android.providers.downloads.documents/document/11"

        /** The phone's tag names in ID order, as an export (and so a sync request) lists them. */
        val PHONE_NAMES = listOf("Acid", "Techno", "Deep", "Dub", "House")

        /** Keeps Acid (1) and Deep (3), renames Techno (2) to Jazz, lacks Dub (4) and House (5), adds Ambient (7). */
        val IMPORT_FILE = CustomTagListFile(
            tags = listOf(
                CustomTag(CustomTagKind.TAG, 1L, "Acid"),
                CustomTag(CustomTagKind.TAG, 2L, "Jazz"),
                CustomTag(CustomTagKind.TAG, 3L, "Deep"),
                CustomTag(CustomTagKind.TAG, 7L, "Ambient"),
            ),
            subTags = emptyList(),
        )
        val IMPORTED_NAMES = IMPORT_FILE.tags.map { it.name }
    }
}
