package com.rolla.musicplayer.feature.tageditor.managetags.pairing

import androidx.lifecycle.viewModelScope
import com.rolla.musicplayer.core.sync.PairOutcome
import com.rolla.musicplayer.core.sync.TagSyncEngine
import com.rolla.musicplayer.core.sync.net.DiscoveredPc
import com.rolla.musicplayer.core.sync.net.PcDiscovery
import com.rolla.musicplayer.core.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

/**
 * Unit tests for [PairWithPcViewModel]. Discovery and the engine are mockk fakes: the broadcast [PcDiscovery.discover]
 * and [PcDiscovery.discoverAt] answer from [broadcastAnswer] and [addressAnswer] (each may suspend, to hold a search in
 * flight), and [TagSyncEngine.pair] from [pairAnswer]. Every address and fingerprint is synthetic.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PairWithPcViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var broadcastAnswer: suspend () -> List<DiscoveredPc> = { listOf(PC_A) }
    private var addressAnswer: suspend (String) -> List<DiscoveredPc> = { listOf(PC_B) }
    private var pairAnswer: suspend () -> PairOutcome = { PairOutcome.Paired }

    private val discovery: PcDiscovery = mockk {
        coEvery { discover(any(), any(), any()) } coAnswers { broadcastAnswer() }
        coEvery { discoverAt(any(), any()) } coAnswers { addressAnswer(firstArg()) }
    }
    private val engine: TagSyncEngine = mockk {
        coEvery { pair(any(), any()) } coAnswers { pairAnswer() }
    }
    private val createdViewModels = mutableListOf<PairWithPcViewModel>()

    @After
    fun tearDown() = runBlocking {
        createdViewModels.forEach { it.viewModelScope.coroutineContext[Job]?.cancelAndJoin() }
    }

    private fun newViewModel() = PairWithPcViewModel(discovery, engine).also { createdViewModels += it }

    private val PairWithPcViewModel.state get() = uiState.value

    /** Lets the first search end, then opens the confirm step for PC_A, types a valid code and taps Pair. */
    private fun TestScope.pairWithPcA(viewModel: PairWithPcViewModel) {
        runCurrent()
        viewModel.onPcClick(PC_A)
        viewModel.onCodeChange("123456")
        viewModel.onPair()
        runCurrent()
    }

    // Opening the screen searches at once: the spinner row while it runs, then each PC found as a row. Stub: no
    // search → isSearching false → RED.
    @Test
    fun open_searches_thenShowsTheFoundPcs() = runTest {
        val reply = CompletableDeferred<List<DiscoveredPc>>()
        broadcastAnswer = { reply.await() }

        val viewModel = newViewModel()
        assertTrue("searching on open", viewModel.state.isSearching)
        assertEquals(emptyList<DiscoveredPc>(), viewModel.state.pcs)

        reply.complete(listOf(PC_A, PC_B))
        runCurrent()

        assertFalse(viewModel.state.isSearching)
        assertTrue(viewModel.state.hasSearched)
        assertEquals(listOf(PC_A, PC_B), viewModel.state.pcs)
        coVerify(exactly = 1) { discovery.discover(any(), any(), any()) }
    }

    // "Search again" is disabled only while a search runs; a tap meanwhile does nothing. It is enabled as soon as the
    // search ends: discovery itself spaces every request of the app at least 1 s apart (YpsDiscovery's guard), so no
    // screen-side wait duplicates it. Mutation: re-add a 1 s hold after the search → canSearchAgain false at 0 ms →
    // RED.
    @Test
    fun searchAgain_isDisabledOnlyWhileASearchRuns() = runTest {
        val reply = CompletableDeferred<List<DiscoveredPc>>()
        broadcastAnswer = { reply.await() }
        val viewModel = newViewModel()
        runCurrent()
        assertFalse("not while searching", viewModel.state.canSearchAgain)
        viewModel.onSearchAgain()
        coVerify(exactly = 1) { discovery.discover(any(), any(), any()) }

        reply.complete(listOf(PC_A))
        runCurrent()
        assertTrue("as soon as the search ends", viewModel.state.canSearchAgain)

        broadcastAnswer = { listOf(PC_B) }
        viewModel.onSearchAgain()
        runCurrent()
        coVerify(exactly = 2) { discovery.discover(any(), any(), any()) }
        assertEquals("the new search replaces the old rows", listOf(PC_B), viewModel.state.pcs)
    }

    // A search that cannot even be sent (no network) reads as "nothing found", never a crash.
    @Test
    fun searchFailure_readsAsNothingFound() = runTest {
        broadcastAnswer = { throw IOException("Network is unreachable") }

        val viewModel = newViewModel()
        runCurrent()

        assertFalse(viewModel.state.isSearching)
        assertTrue(viewModel.state.hasSearched)
        assertEquals(emptyList<DiscoveredPc>(), viewModel.state.pcs)
    }

    // "Enter address" opens the field; "Find" asks that address (trimmed) and shows the reply as a row next to the
    // broadcast's. Stub: discoverAt never called → RED.
    @Test
    fun find_showsTheReplyAsARow() = runTest {
        val viewModel = newViewModel()
        runCurrent()
        assertFalse(viewModel.state.isAddressOpen)

        viewModel.onEnterAddressClick()
        assertTrue(viewModel.state.isAddressOpen)
        assertFalse("blank: Find disabled", viewModel.state.canFind)
        viewModel.onAddressChange(" 192.168.1.30 ")
        assertTrue(viewModel.state.canFind)
        viewModel.onFind()
        runCurrent()

        coVerify(exactly = 1) { discovery.discoverAt("192.168.1.30", any()) }
        assertEquals(listOf(PC_A, PC_B), viewModel.state.pcs)
        assertNull(viewModel.state.addressMessage)
        assertFalse(viewModel.state.isFinding)
    }

    // No reply at the address says so; editing the address clears the line. Control: a blank field asks nothing.
    // Mutation: drop the message → null → RED.
    @Test
    fun find_noReply_saysNoPcAnswered() = runTest {
        addressAnswer = { emptyList() }
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onEnterAddressClick()

        viewModel.onFind()
        coVerify(exactly = 0) { discovery.discoverAt(any(), any()) }

        viewModel.onAddressChange("my-pc")
        viewModel.onFind()
        runCurrent()

        assertEquals("No PC answered at that address", viewModel.state.addressMessage)
        assertEquals(listOf(PC_A), viewModel.state.pcs)
        viewModel.onAddressChange("my-pc2")
        assertNull("editing clears the line", viewModel.state.addressMessage)
    }

    // A failed Find (no network) reads as no answer.
    @Test
    fun find_failure_saysNoPcAnswered() = runTest {
        addressAnswer = { throw IOException("Network is unreachable") }
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onEnterAddressClick()
        viewModel.onAddressChange("192.168.1.30")

        viewModel.onFind()
        runCurrent()

        assertEquals("No PC answered at that address", viewModel.state.addressMessage)
        assertFalse(viewModel.state.isFinding)
    }

    // Find is disabled only while it runs (a tap meanwhile asks nothing), and enabled as soon as it ends: discovery
    // spaces the requests itself. Mutation: re-add a 1 s hold after a Find → canFind false at 0 ms → RED.
    @Test
    fun find_isDisabledOnlyWhileItRuns() = runTest {
        val reply = CompletableDeferred<List<DiscoveredPc>>()
        addressAnswer = { reply.await() }
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onEnterAddressClick()
        viewModel.onAddressChange("192.168.1.30")
        viewModel.onFind()
        runCurrent()
        assertFalse("not while it runs", viewModel.state.canFind)
        viewModel.onFind()
        coVerify(exactly = 1) { discovery.discoverAt(any(), any()) }

        reply.complete(listOf(PC_B))
        runCurrent()
        assertTrue("as soon as it ends", viewModel.state.canFind)
    }

    // Choosing a row opens the confirm step for that PC with an empty code.
    @Test
    fun pcClick_opensTheConfirmStep() = runTest {
        val viewModel = newViewModel()
        runCurrent()

        viewModel.onPcClick(PC_A)

        assertEquals(PairConfirm(PC_A), viewModel.state.confirm)
        assertEquals("", viewModel.state.confirm?.code)
    }

    // The code keeps digits only, at most 6; Pair is enabled for exactly 6, and a Pair tap with fewer asks nothing.
    // Mutation: enable Pair for 5 digits (length >= 5) → canPair true at "12345" → RED.
    @Test
    fun code_pairOnlyForSixDigits() = runTest {
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onPcClick(PC_A)

        viewModel.onCodeChange("12345")
        assertFalse("5 digits", viewModel.state.confirm!!.canPair)
        viewModel.onPair()
        coVerify(exactly = 0) { engine.pair(any(), any()) }

        viewModel.onCodeChange("12a3 4-5678")
        assertEquals("digits only, at most 6", "123456", viewModel.state.confirm!!.code)
        assertTrue("6 digits", viewModel.state.confirm!!.canPair)
    }

    // Pair → engine.pair with the chosen PC and the code; Paired is a one-shot the route turns into "back to Manage
    // tags". Stub: never pairs → RED.
    @Test
    fun pair_paired_isReportedOnce() = runTest {
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onPcClick(PC_B)
        viewModel.onCodeChange("123456")

        viewModel.onPair()
        runCurrent()

        coVerify(exactly = 1) { engine.pair(PC_B, "123456") }
        assertTrue(viewModel.state.isPaired)
        // Until the route leaves, Pair stays busy: a tap in that frame must not re-pair with the consumed code.
        assertFalse("Pair stays disabled after Paired", viewModel.state.confirm!!.canPair)
        viewModel.onPairedHandled()
        assertFalse("handled once", viewModel.state.isPaired)
    }

    // Every other outcome keeps the confirm step open with its line, and Pair can be tried again. Mutation: map
    // WrongCode to the expired message → "Wrong code" expected → RED.
    @Test
    fun pair_outcomes_showTheirMessage() = runTest {
        val expected = listOf(
            PairOutcome.WrongCode to "Wrong code",
            PairOutcome.CodeExpired to "The code has expired. Get a new one on the PC",
            PairOutcome.TooManyAttempts to "Too many attempts. Try again later",
            PairOutcome.PcNotSetUp to "The PC's tag list is not set up yet",
            PairOutcome.PcNotReachable to "PC not reachable",
            PairOutcome.Failed to "Pairing failed",
        )
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onPcClick(PC_A)
        viewModel.onCodeChange("123456")

        expected.forEach { (outcome, message) ->
            pairAnswer = { outcome }
            viewModel.onPair()
            runCurrent()
            val confirm = viewModel.state.confirm!!
            assertEquals("$outcome", message, confirm.error)
            assertFalse("$outcome", confirm.isPairing)
            assertTrue("$outcome: can try again", confirm.canPair)
            assertFalse("$outcome", viewModel.state.isPaired)
        }
    }

    // While a pairing runs, Pair shows progress and a second tap does nothing; typing clears an old error line.
    @Test
    fun pair_inFlight_ignoresASecondTap_andTypingClearsTheError() = runTest {
        val gate = CompletableDeferred<PairOutcome>()
        pairAnswer = { gate.await() }
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onPcClick(PC_A)
        viewModel.onCodeChange("123456")

        viewModel.onPair()
        runCurrent()
        assertTrue(viewModel.state.confirm!!.isPairing)
        assertFalse(viewModel.state.confirm!!.canPair)
        viewModel.onPair()
        coVerify(exactly = 1) { engine.pair(any(), any()) }

        gate.complete(PairOutcome.WrongCode)
        runCurrent()
        assertEquals("Wrong code", viewModel.state.confirm!!.error)
        viewModel.onCodeChange("12345")
        assertNull(viewModel.state.confirm!!.error)
    }

    // Back during a pairing closes the confirm step only: the call keeps running (the PC may already have granted it),
    // no row can be chosen meanwhile, and a late Paired is still delivered. Mutation: cancel the job on Back (round 0's
    // behaviour) → the call is cancelled, isPaired never set → RED.
    @Test
    fun backDuringPairing_pairingCompletes_isStillDelivered() = runTest {
        val gate = CompletableDeferred<PairOutcome>()
        var cancelled = false
        pairAnswer = {
            try {
                gate.await()
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            }
        }
        val viewModel = newViewModel()
        pairWithPcA(viewModel)

        viewModel.onConfirmDismiss()
        runCurrent()
        assertNull("back to the list", viewModel.state.confirm)
        assertTrue("the list says a pairing runs", viewModel.state.isPairingInBackground)
        viewModel.onPcClick(PC_B)
        assertNull("no row can be chosen meanwhile", viewModel.state.confirm)

        gate.complete(PairOutcome.Paired)
        runCurrent()

        assertFalse("the pairing call is not cancelled", cancelled)
        assertTrue(viewModel.state.isPaired)
        assertFalse(viewModel.state.isPairingInBackground)
        coVerify(exactly = 1) { engine.pair(PC_A, "123456") }
    }

    // Any other outcome of a pairing whose step was closed shows its line on the list, and a row can be chosen again
    // (which clears the line). Stub: the outcome is dropped → null → RED.
    @Test
    fun backDuringPairing_wrongCode_showsMessageOnList() = runTest {
        val gate = CompletableDeferred<PairOutcome>()
        pairAnswer = { gate.await() }
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onPcClick(PC_A)
        viewModel.onCodeChange("123456")
        viewModel.onPair()
        runCurrent()
        viewModel.onConfirmDismiss()

        gate.complete(PairOutcome.WrongCode)
        runCurrent()

        assertNull("the step stays closed", viewModel.state.confirm)
        assertEquals("Wrong code", viewModel.state.pairingMessage)
        assertFalse(viewModel.state.isPairingInBackground)
        assertFalse(viewModel.state.isPaired)
        viewModel.onPcClick(PC_A)
        assertEquals(PairConfirm(PC_A), viewModel.state.confirm)
        assertNull("choosing a row clears the line", viewModel.state.pairingMessage)
    }

    // A search that ends while the confirm step is open never changes the chosen PC, and Pair pairs with exactly that
    // PC (the fingerprint the owner compared). Mutation: refresh the step from the first row → PC_C → RED.
    @Test
    fun searchEndingWhileConfirmOpen_keepsTheChosenPc_andPairsWithIt() = runTest {
        val viewModel = newViewModel()
        runCurrent()
        viewModel.onPcClick(PC_A)
        broadcastAnswer = { listOf(PC_C, PC_B) }

        viewModel.onSearchAgain()
        runCurrent()
        viewModel.onCodeChange("123456")
        viewModel.onPair()
        runCurrent()

        assertEquals(listOf(PC_C, PC_B), viewModel.state.pcs)
        assertEquals(PC_A, viewModel.state.confirm?.pc)
        coVerify(exactly = 1) { engine.pair(PC_A, "123456") }
    }

    // Leaving the screen (the ViewModel's scope ends) cancels a running discovery. Mutation: run it in a scope of its
    // own → never cancelled → RED.
    @Test
    fun leavingTheScreen_cancelsDiscovery() = runTest {
        var cancelled = false
        broadcastAnswer = {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val viewModel = newViewModel()
        runCurrent()
        assertTrue(viewModel.state.isSearching)

        viewModel.viewModelScope.coroutineContext[Job]!!.cancelAndJoin()

        assertTrue("discovery cancelled with the screen", cancelled)
    }

    private companion object {
        /** 32 consecutive bytes from [start] as 64 hex characters: no group repeats, so a wrong group shows. */
        fun fingerprint(start: Int) = (start until start + 32).joinToString("") { "%02x".format(it) }

        val PC_A = DiscoveredPc("192.168.1.20", 47321, fingerprint(0x00))
        val PC_B = DiscoveredPc("192.168.1.30", 47321, fingerprint(0x20))
        val PC_C = DiscoveredPc("192.168.1.40", 47321, fingerprint(0x40))
    }
}
