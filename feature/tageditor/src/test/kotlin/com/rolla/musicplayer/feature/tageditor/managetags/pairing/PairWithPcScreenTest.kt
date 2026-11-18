package com.rolla.musicplayer.feature.tageditor.managetags.pairing

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rolla.musicplayer.core.designsystem.theme.RollaMusicPlayerTheme
import com.rolla.musicplayer.core.sync.PairOutcome
import com.rolla.musicplayer.core.sync.TagSyncEngine
import com.rolla.musicplayer.core.sync.net.DiscoveredPc
import com.rolla.musicplayer.core.sync.net.PcDiscovery
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "Pair with PC" screen, driven through [Harness]: a stand-in for [PairWithPcViewModel] that applies each event to
 * the state the way the ViewModel does (a row opens the confirm step, the code keeps 6 digits), so each test exercises
 * the screen's half of the round trip. Every address and fingerprint is synthetic.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PairWithPcScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    // The confirm step for the SECOND of two rows: exactly that PC's full fingerprint, 16 groups of 4 in order, four to
    // a line, in the kit's monospace style; the first PC's is nowhere. Then the compare line, and Pair enabled only for
    // 6 digits. Mutations, each RED: show only the short fingerprint; show the first row's fingerprint for any row;
    // repeat the first quarter; reverse the group order (the non-repeating fingerprints make each one visible).
    @Test
    fun confirmStep_showsTheFullFingerprintInGroups_andPairNeedsSixDigits() {
        val harness = Harness(PairWithPcUiState(hasSearched = true, searchResults = listOf(PC_A, PC_B)))
        setScreen(harness)

        composeRule.onNodeWithText("192.168.1.30").performClick()
        assertEquals("the row opens the confirm step", listOf(PC_B), harness.chosen)

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(GROUPED_B, useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val rendered = layouts.single().layoutInput
        assertEquals("monospace", FontFamily.Monospace, rendered.style.fontFamily)
        assertEquals(
            "the chosen PC's 16 groups of 4, in order",
            PC_B.fingerprint.chunked(4),
            rendered.text.text.split(' ', '\n'),
        )
        composeRule.onNodeWithText(GROUPED_A, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Compare it with the fingerprint shown on the PC (--pairing-code)")
            .assertIsDisplayed()

        composeRule.onNodeWithText("Pair").assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performTextInput("12345")
        assertEquals("12345", harness.state.confirm?.code)
        composeRule.onNodeWithText("Pair").assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performTextInput("6")
        composeRule.onNodeWithText("Pair").assertIsEnabled().performClick()
        assertEquals("Pair pairs", 1, harness.pairs)
    }

    // A new search while the step is open never changes the PC it shows; after "Search again" returns other PCs,
    // choosing a row shows that row's fingerprint, never the earlier one's. Mutation: show the first row's fingerprint
    // for any row → GROUPED_C instead of GROUPED_B → RED.
    @Test
    fun confirmStep_neverShowsAStalePc() {
        val harness = Harness(PairWithPcUiState(hasSearched = true, searchResults = listOf(PC_A, PC_B)))
        setScreen(harness)
        composeRule.onNodeWithText("192.168.1.30").performClick()

        composeRule.runOnIdle { harness.state = harness.state.copy(searchResults = listOf(PC_C, PC_D)) }
        composeRule.onNodeWithText(GROUPED_B, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(GROUPED_C, useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Navigate up").performClick()
        composeRule.onNodeWithText("192.168.1.30").assertDoesNotExist()
        composeRule.onNodeWithText("192.168.1.50").performClick()

        composeRule.onNodeWithText(GROUPED_D, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(GROUPED_B, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText(GROUPED_C, useUnmergedTree = true).assertDoesNotExist()
    }

    // The list while a closed step's pairing still runs: the progress line; then its outcome line. A Find's row hides
    // "No PC found on this network" (the line would contradict the row).
    @Test
    fun listStep_showsABackgroundPairingAndItsOutcome() {
        val harness = Harness(
            PairWithPcUiState(hasSearched = true, addressResults = listOf(PC_A), isPairingInBackground = true),
        )
        setScreen(harness)

        composeRule.onNodeWithText("Pairing with your PC…").assertIsDisplayed()
        composeRule.onNodeWithText("No PC found on this network").assertDoesNotExist()
        composeRule.onNodeWithText("192.168.1.20").assertIsDisplayed()

        composeRule.runOnIdle {
            harness.state = harness.state.copy(isPairingInBackground = false, pairingMessage = "Wrong code")
        }
        composeRule.onNodeWithText("Pairing with your PC…").assertDoesNotExist()
        composeRule.onNodeWithText("Wrong code").assertIsDisplayed()
    }

    // Back during a pairing (the real route and ViewModel, with a held engine.pair): the list shows, the call keeps
    // running, and when it ends Paired the route hands "Paired with your PC" to the host. Mutation: cancel the pairing
    // on Back → nothing delivered → RED.
    @Test
    fun backDuringPairing_pairingCompletes_navigatesBackWithPairedMessage() {
        val gate = CompletableDeferred<PairOutcome>()
        var cancelled = false
        val discovery: PcDiscovery = mockk { coEvery { discover(any(), any(), any()) } returns listOf(PC_A) }
        val engine = heldEngine(gate) { cancelled = true }
        val viewModel = PairWithPcViewModel(discovery, engine).also { routeViewModel = it }
        val delivered = mutableListOf<String>()
        composeRule.setContent {
            RollaMusicPlayerTheme(darkTheme = true) {
                PairWithPcRoute(onNavigateUp = {}, onPaired = { delivered += it }, viewModel = viewModel)
            }
        }

        composeRule.onNodeWithText("192.168.1.20").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("123456")
        composeRule.onNodeWithText("Pair").performClick()
        composeRule.onNodeWithContentDescription("Pairing").assertIsDisplayed()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pairing with your PC…").assertIsDisplayed()
        assertEquals("nothing delivered yet", emptyList<String>(), delivered)

        composeRule.runOnIdle { gate.complete(PairOutcome.Paired) }
        composeRule.waitForIdle()

        assertEquals(listOf("Paired with your PC"), delivered)
        assertEquals("the call was never cancelled", false, cancelled)
        coVerify(exactly = 1) { engine.pair(PC_A, "123456") }
    }

    // The confirm step's outcome line and progress: an error shows under the code; while pairing, Pair is busy.
    @Test
    fun confirmStep_showsTheOutcomeLine() {
        val confirm = PairConfirm(PC_A, code = "123456", error = "Wrong code")
        val harness = Harness(PairWithPcUiState(searchResults = listOf(PC_A), confirm = confirm))
        setScreen(harness)

        composeRule.onNodeWithText("Wrong code", useUnmergedTree = true).assertIsDisplayed()
        composeRule.runOnIdle { harness.state = harness.state.copy(confirm = confirm.copy(isPairing = true)) }
        composeRule.onNodeWithContentDescription("Pairing").assertIsDisplayed().assertIsNotEnabled()
    }

    // Back (Navigate up) on the confirm step returns to the list; on the list it leaves the screen.
    @Test
    fun navigateUp_onConfirm_returnsToTheList() {
        val harness = Harness(PairWithPcUiState(searchResults = listOf(PC_A), confirm = PairConfirm(PC_A)))
        setScreen(harness)

        composeRule.onNodeWithContentDescription("Navigate up").performClick()
        assertEquals("back to the list", 1, harness.confirmDismisses)
        composeRule.onNodeWithText("192.168.1.20").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Navigate up").performClick()
        assertEquals("leaves the screen", 1, harness.navigateUps)
    }

    // The list while searching: the spinner row; each PC found is a row with its address and short fingerprint;
    // "Search again" disabled. Stub: no "Looking for your PC…" → RED.
    @Test
    fun listStep_searching_showsTheSpinnerRowAndRows() {
        val harness = Harness(PairWithPcUiState(isSearching = true, searchResults = listOf(PC_A)))
        setScreen(harness)

        composeRule.onNodeWithText("Pair with PC").assertIsDisplayed()
        composeRule.onNodeWithText("Looking for your PC…").assertIsDisplayed()
        composeRule.onNode(hasText("192.168.1.20") and hasText("0001 0203 0405 0607")).assertIsDisplayed()
        composeRule.onNodeWithText("Search again").assertIsNotEnabled()
    }

    // After a search that found nothing: the empty line, and "Search again" once enabled searches.
    @Test
    fun listStep_nothingFound_saysSo_andSearchAgainSearches() {
        val harness = Harness(PairWithPcUiState(hasSearched = true))
        setScreen(harness)

        composeRule.onNodeWithText("No PC found on this network").assertIsDisplayed()
        composeRule.onNodeWithText("Looking for your PC…").assertDoesNotExist()
        composeRule.onNodeWithText("Search again").assertIsEnabled().performClick()
        assertEquals(1, harness.searches)
    }

    // "Enter address" opens the field; "Find" is enabled once there is text; no answer shows its line.
    @Test
    fun enterAddress_opensTheField_andFindReportsNoAnswer() {
        val harness = Harness(PairWithPcUiState(hasSearched = true, searchResults = listOf(PC_A)))
        setScreen(harness)

        composeRule.onNodeWithText("Enter address").performClick()
        composeRule.onNodeWithText("Find").assertIsNotEnabled()
        composeRule.onNode(hasSetTextAction()).performTextInput("192.168.1.30")
        composeRule.onNodeWithText("Find").assertIsEnabled().performClick()
        assertEquals(1, harness.finds)

        composeRule.runOnIdle {
            harness.state = harness.state.copy(addressMessage = "No PC answered at that address")
        }
        composeRule.onNodeWithText("No PC answered at that address", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Enter address").assertDoesNotExist()
    }

    private fun setScreen(harness: Harness) {
        composeRule.setContent {
            RollaMusicPlayerTheme(darkTheme = true) { HarnessScreen(harness) }
        }
    }

    /** The screen's state and every event, applied the way [PairWithPcViewModel] applies them. */
    private class Harness(initial: PairWithPcUiState) {
        var state by mutableStateOf(initial)
        val chosen = mutableListOf<DiscoveredPc>()
        var pairs = 0
        var searches = 0
        var finds = 0
        var navigateUps = 0
        var confirmDismisses = 0
    }

    @Composable
    private fun HarnessScreen(harness: Harness) {
        PairWithPcScreen(
            uiState = harness.state,
            onNavigateUp = { harness.navigateUps++ },
            onSearchAgain = { harness.searches++ },
            onEnterAddressClick = { harness.state = harness.state.copy(isAddressOpen = true) },
            onAddressChange = { harness.state = harness.state.copy(address = it, addressMessage = null) },
            onFind = { harness.finds++ },
            onPcClick = { pc ->
                harness.chosen += pc
                harness.state = harness.state.copy(confirm = PairConfirm(pc))
            },
            onCodeChange = { text ->
                val confirm = harness.state.confirm
                if (confirm != null) {
                    val code = text.filter { it in '0'..'9' }.take(PAIRING_CODE_LENGTH)
                    harness.state = harness.state.copy(confirm = confirm.copy(code = code, error = null))
                }
            },
            onPair = { harness.pairs++ },
            onConfirmDismiss = {
                harness.confirmDismisses++
                harness.state = harness.state.copy(confirm = null)
            },
        )
    }

    /** An engine whose `pair` waits for [gate]; a cancelled wait calls [onCancelled]. */
    private fun heldEngine(gate: CompletableDeferred<PairOutcome>, onCancelled: () -> Unit): TagSyncEngine = mockk {
        coEvery { pair(any(), any()) } coAnswers {
            try {
                gate.await()
            } catch (e: CancellationException) {
                onCancelled()
                throw e
            }
        }
    }

    private var routeViewModel: PairWithPcViewModel? = null

    // The route test's ViewModel lives outside a ViewModelStore: end its scope so nothing outlives the test.
    @After
    fun cancelRouteViewModel() {
        routeViewModel?.viewModelScope?.cancel()
    }

    private companion object {
        /** 32 consecutive bytes from [start] as 64 hex characters: no group repeats, so a wrong group shows. */
        fun fingerprint(start: Int) = (start until start + 32).joinToString("") { "%02x".format(it) }

        val PC_A = DiscoveredPc("192.168.1.20", 47321, fingerprint(0x00))
        val PC_B = DiscoveredPc("192.168.1.30", 47321, fingerprint(0x20))
        val PC_C = DiscoveredPc("192.168.1.40", 47321, fingerprint(0x40))
        val PC_D = DiscoveredPc("192.168.1.50", 47321, fingerprint(0x60))

        // Written out, not computed with the code under test.
        const val GROUPED_A = "0001 0203 0405 0607\n0809 0a0b 0c0d 0e0f\n1011 1213 1415 1617\n1819 1a1b 1c1d 1e1f"
        const val GROUPED_B = "2021 2223 2425 2627\n2829 2a2b 2c2d 2e2f\n3031 3233 3435 3637\n3839 3a3b 3c3d 3e3f"
        const val GROUPED_C = "4041 4243 4445 4647\n4849 4a4b 4c4d 4e4f\n5051 5253 5455 5657\n5859 5a5b 5c5d 5e5f"
        const val GROUPED_D = "6061 6263 6465 6667\n6869 6a6b 6c6d 6e6f\n7071 7273 7475 7677\n7879 7a7b 7c7d 7e7f"
    }
}
