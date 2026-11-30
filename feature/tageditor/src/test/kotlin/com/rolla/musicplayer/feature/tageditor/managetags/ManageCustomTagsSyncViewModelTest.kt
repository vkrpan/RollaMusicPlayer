package com.rolla.musicplayer.feature.tageditor.managetags

import androidx.lifecycle.viewModelScope
import com.rolla.musicplayer.core.data.repository.CustomTagRepositoryImpl
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.sync.SyncOutcome
import com.rolla.musicplayer.core.tagio.RollaTagsFileIo
import com.rolla.musicplayer.core.testing.FakeCustomTagDao
import com.rolla.musicplayer.core.testing.FakeSongRepository
import com.rolla.musicplayer.core.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.TimeZone

/**
 * Tag sync on Manage tags (phase B, Task 6): how [ManageCustomTagsViewModel] maps the engine's pairing, its running
 * sync and its last outcome, plus the stored sync state, to the ⋮'s sync items and the status line, and how Sync,
 * Unpair and the pairing screen's message reach it. The engine and the sync state are [FakeTagSync]; the time zone is
 * fixed per test through the injected provider ([zone]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ManageCustomTagsSyncViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val tagSync = FakeTagSync()
    private var zone: TimeZone = TimeZone.getTimeZone("Europe/Zagreb")
    private val createdViewModels = mutableListOf<ManageCustomTagsViewModel>()

    @After
    fun tearDown() = runBlocking {
        createdViewModels.forEach { it.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
    }

    private fun TestScope.newViewModel(): ManageCustomTagsViewModel = ManageCustomTagsViewModel(
        songRepository = FakeSongRepository(),
        songFileResolver = mockk(),
        tagSaveFinalizer = mockk(relaxed = true),
        customTagRepository = CustomTagRepositoryImpl(
            customTagDao = FakeCustomTagDao(),
            sortDispatcher = mainDispatcherRule.testDispatcher,
            ioDispatcher = mainDispatcherRule.testDispatcher,
        ),
        rollaTagsFileIo = RollaTagsFileIo(),
        customTagListDocuments = mockk(),
        ioDispatcher = mainDispatcherRule.testDispatcher,
        syncEngine = tagSync.engine,
        tagSyncRepository = tagSync.repository,
        timeZone = { zone },
        tagSyncNotifier = mockk(relaxed = true),
    ).also {
        createdViewModels += it
        advanceUntilIdle()
    }

    private val ManageCustomTagsViewModel.state get() = uiState.value

    // Not paired: the menu offers "Pair with PC" alone and the line says so. Stub: no sync collection → isPaired
    // stays false but the line is null → RED.
    @Test
    fun notPaired_saysNotPairedWithAPc() = runTest {
        val viewModel = newViewModel()

        assertFalse("not paired", viewModel.state.isPaired)
        assertEquals("Not paired with a PC", viewModel.state.syncStatus)
    }

    // A sync applied at 13:32 UTC reads in the device's zone: 14:32 in Zagreb (UTC+1 in November), 13:32 in UTC.
    // Two zones prove the zone is the injected one, not a fixed one. Mutation: format in UTC (ignore the provider)
    // → "Last synced 13:32" in Zagreb → RED.
    @Test
    fun synced_lastSyncedInTheDeviceZone_withTheNewCount() = runTest {
        tagSync.paired.value = true
        tagSync.state.value = TagSyncState(revision = 4L, lastSyncedAt = AT_13_32_UTC, lastNewCount = 2)
        tagSync.last.value = SyncOutcome.Synced(newCount = 2, at = AT_13_32_UTC)
        val viewModel = newViewModel()

        assertTrue("paired", viewModel.state.isPaired)
        assertEquals("Last synced 14:32 · 2 new tags", viewModel.state.syncStatus)

        zone = TimeZone.getTimeZone("UTC")
        val utcViewModel = newViewModel()
        assertEquals("Last synced 13:32 · 2 new tags", utcViewModel.state.syncStatus)
    }

    // The count part: "1 new tag" (singular), and nothing at 0. Mutation: always "N new tags" → "1 new tags" → RED;
    // show the count part at 0 → "· 0 new tags" → RED.
    @Test
    fun synced_countPart_singularAndOnlyAboveZero() = runTest {
        tagSync.paired.value = true
        tagSync.state.value = TagSyncState(revision = 4L, lastSyncedAt = AT_13_32_UTC, lastNewCount = 1)
        val viewModel = newViewModel()
        assertEquals("Last synced 14:32 · 1 new tag", viewModel.state.syncStatus)

        tagSync.state.value = TagSyncState(revision = 5L, lastSyncedAt = AT_13_32_UTC + MINUTE, lastNewCount = 0)
        advanceUntilIdle()
        assertEquals("Last synced 14:33", viewModel.state.syncStatus)
    }

    // A sync that failed says why, over the older "Last synced" (the state row still holds the earlier sync).
    // Mutation: prefer the state's line over a failed outcome → "Last synced 14:32" → RED.
    @Test
    fun failedOutcomes_mapToTheirLines() = runTest {
        tagSync.paired.value = true
        tagSync.state.value = TagSyncState(revision = 4L, lastSyncedAt = AT_13_32_UTC, lastNewCount = 0)
        val viewModel = newViewModel()

        val expected = listOf(
            SyncOutcome.PcNotReachable to "PC not reachable",
            SyncOutcome.PairingInvalid to "Pair with the PC again",
            SyncOutcome.PcNotSetUp to "The PC's tag list is not set up yet",
            SyncOutcome.PcBusy to "Sync failed. Try again later",
            SyncOutcome.Rejected to "Sync failed. Try again later",
        )
        expected.forEach { (outcome, line) ->
            tagSync.last.value = outcome
            advanceUntilIdle()
            assertEquals("$outcome", line, viewModel.state.syncStatus)
        }

        tagSync.last.value = SyncOutcome.Synced(newCount = 0, at = AT_13_32_UTC)
        advanceUntilIdle()
        assertEquals("a later success replaces the failure", "Last synced 14:32", viewModel.state.syncStatus)
    }

    // Paired, never synced (no sync state, no last outcome; e.g. the first sync's outcome lost with the process):
    // "Not synced yet" (controller copy ruling, fix round 1). Control: the pairing is known. Mutation: no line (null)
    // or "Not paired with a PC" → RED.
    @Test
    fun pairedNeverSynced_saysNotSyncedYet() = runTest {
        tagSync.paired.value = true
        val viewModel = newViewModel()

        assertTrue("paired (control)", viewModel.state.isPaired)
        assertEquals("Not synced yet", viewModel.state.syncStatus)
    }

    // Right after a first sync the engine's outcome is Synced while the state row has not been read back yet: the
    // line is built from the outcome, never a "Not synced yet" flash. Mutation: drop the outcome fallback → "Not synced
    // yet" → RED.
    @Test
    fun synced_beforeTheStateRowArrives_showsLastSyncedFromTheOutcome() = runTest {
        tagSync.paired.value = true
        tagSync.last.value = SyncOutcome.Synced(newCount = 2, at = AT_13_32_UTC)
        val viewModel = newViewModel()

        assertEquals("Last synced 14:32 · 2 new tags", viewModel.state.syncStatus)

        tagSync.state.value = TagSyncState(revision = 1L, lastSyncedAt = AT_13_32_UTC, lastNewCount = 2)
        advanceUntilIdle()
        assertEquals("the row, once there, says the same", "Last synced 14:32 · 2 new tags", viewModel.state.syncStatus)
    }

    // A failing sync-state table reads as no state (as the lists' failing table reads as empty lists): the pairing
    // still drives the menu, and the line is "Not synced yet", with no crash of the collection. Mutation: drop the
    // catch on observeState() → the combine dies, isPaired stays false and the line null → RED.
    @Test
    fun failingSyncStateTable_readsAsNoState() = runTest {
        tagSync.paired.value = true
        val broken = flow<TagSyncState?> { throw IllegalStateException("tag_sync_state broken") }
        every { tagSync.repository.observeState() } returns broken
        val viewModel = newViewModel()

        assertTrue("the menu still offers the sync items", viewModel.state.isPaired)
        assertEquals("Not synced yet", viewModel.state.syncStatus)
    }

    // The ⋮'s ring follows the engine's isSyncing, and Sync asks the engine (which joins a running sync). Stub:
    // onSyncClick does nothing → syncNow never called → RED.
    @Test
    fun syncClick_runsTheEngine_andIsSyncingFollowsIt() = runTest {
        tagSync.paired.value = true
        val reply = CompletableDeferred<SyncOutcome>()
        tagSync.syncAnswer = {
            tagSync.syncing.value = true
            reply.await().also { tagSync.syncing.value = false }
        }
        val viewModel = newViewModel()

        viewModel.onSyncClick()
        advanceUntilIdle()
        assertTrue("syncing while the engine runs", viewModel.state.isSyncing)
        coVerify(exactly = 1) { tagSync.engine.syncNow() }

        reply.complete(SyncOutcome.PcNotReachable)
        tagSync.last.value = SyncOutcome.PcNotReachable
        advanceUntilIdle()
        assertFalse("the ring goes when the sync ends", viewModel.state.isSyncing)
        assertEquals("PC not reachable", viewModel.state.syncStatus)
    }

    // "Sync with PC" closes the menu before it acts, so its end must be visible: a failure shows the status line's text
    // as the one-shot message; a success shows none (the line itself changes). Mutation: no message on a failure →
    // null → RED; a message on Synced too → not null → RED.
    @Test
    fun syncClick_failureShowsItsLineAsAMessage_successShowsNone() = runTest {
        tagSync.paired.value = true
        val viewModel = newViewModel()
        val expected = listOf(
            SyncOutcome.PcNotReachable to "PC not reachable",
            SyncOutcome.PairingInvalid to "Pair with the PC again",
            SyncOutcome.PcNotSetUp to "The PC's tag list is not set up yet",
            SyncOutcome.PcBusy to "Sync failed. Try again later",
            SyncOutcome.Rejected to "Sync failed. Try again later",
        )
        expected.forEach { (outcome, line) ->
            tagSync.syncAnswer = { outcome }
            viewModel.onSyncClick()
            advanceUntilIdle()
            assertEquals("$outcome", line, viewModel.state.message)
            viewModel.dismissMessage()
        }

        tagSync.syncAnswer = { SyncOutcome.Synced(newCount = 1, at = AT_13_32_UTC) }
        viewModel.onSyncClick()
        advanceUntilIdle()
        assertNull("Synced: the status line says it", viewModel.state.message)
    }

    // A confirmed Unpair waits behind a running sync; leaving Manage tags meanwhile must not drop it. Mutation: run it
    // in viewModelScope alone (no NonCancellable) → the wait is cancelled with the screen, unpair never finishes → RED.
    @Test
    fun unpairConfirmed_completesEvenWhenTheScreenGoesAway() = runTest {
        tagSync.paired.value = true
        val syncEnds = CompletableDeferred<Unit>()
        var unpaired = false
        coEvery { tagSync.engine.unpair() } coAnswers {
            syncEnds.await() // The engine's mutex, held by a running sync.
            unpaired = true
        }
        val viewModel = newViewModel()

        viewModel.onUnpairClick()
        viewModel.onUnpairConfirm()
        advanceUntilIdle()
        viewModel.viewModelScope.coroutineContext[Job]!!.cancel()
        syncEnds.complete(Unit)
        advanceUntilIdle()

        assertTrue("the confirmed unpair ran to the end", unpaired)
    }

    // Unpair asks first; Cancel changes nothing; Unpair in the dialog unpairs, and the line follows the engine to
    // "Not paired with a PC". Mutation: unpair on the menu item without the dialog → unpair called before confirm →
    // RED.
    @Test
    fun unpair_asksFirst_thenUnpairs() = runTest {
        tagSync.paired.value = true
        tagSync.state.value = TagSyncState(revision = 4L, lastSyncedAt = AT_13_32_UTC, lastNewCount = 0)
        val viewModel = newViewModel()

        viewModel.onUnpairClick()
        assertTrue("the confirmation opens", viewModel.state.isUnpairConfirmOpen)
        viewModel.onUnpairDismiss()
        advanceUntilIdle()
        assertFalse("Cancel closes it", viewModel.state.isUnpairConfirmOpen)
        coVerify(exactly = 0) { tagSync.engine.unpair() }

        viewModel.onUnpairClick()
        viewModel.onUnpairConfirm()
        advanceUntilIdle()
        assertFalse("Unpair closes it", viewModel.state.isUnpairConfirmOpen)
        coVerify(exactly = 1) { tagSync.engine.unpair() }

        // The engine forgets the pairing and the state; the line follows.
        tagSync.paired.value = false
        tagSync.state.value = null
        advanceUntilIdle()
        assertFalse(viewModel.state.isPaired)
        assertEquals("Not paired with a PC", viewModel.state.syncStatus)
    }

    // The pairing screen's line ("Paired with your PC"), passed on by the host, becomes the one-shot message.
    // Stub: showMessage ignored → message null → RED. (Delivering it once through the back stack is
    // ManageTagsDestinationsTest's.)
    @Test
    fun showMessage_setsTheOneShotMessage() = runTest {
        val viewModel = newViewModel()

        viewModel.showMessage("Paired with your PC")

        assertEquals("Paired with your PC", viewModel.state.message)
        viewModel.dismissMessage()
        assertNull(viewModel.state.message)
    }

    private companion object {
        /** 2026-11-18 13:32:00 UTC. */
        const val AT_13_32_UTC = 1_795_008_720_000L
        const val MINUTE = 60_000L
    }
}
