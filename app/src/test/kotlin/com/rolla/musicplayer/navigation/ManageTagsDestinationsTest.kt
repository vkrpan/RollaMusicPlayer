package com.rolla.musicplayer.navigation

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rolla.musicplayer.core.data.repository.CustomTagRepositoryImpl
import com.rolla.musicplayer.core.data.repository.TagSyncRepository
import com.rolla.musicplayer.core.designsystem.theme.RollaMusicPlayerTheme
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.sync.PairOutcome
import com.rolla.musicplayer.core.sync.SyncOutcome
import com.rolla.musicplayer.core.sync.TagSyncEngine
import com.rolla.musicplayer.core.sync.TagSyncNotifier
import com.rolla.musicplayer.core.sync.net.DiscoveredPc
import com.rolla.musicplayer.core.sync.net.PcDiscovery
import com.rolla.musicplayer.core.tagio.RollaTagsFileIo
import com.rolla.musicplayer.core.testing.FakeCustomTagDao
import com.rolla.musicplayer.core.testing.FakeSongRepository
import com.rolla.musicplayer.feature.tageditor.managetags.MANAGE_TAGS_MESSAGE_KEY
import com.rolla.musicplayer.feature.tageditor.managetags.ManageCustomTagsViewModel
import com.rolla.musicplayer.feature.tageditor.managetags.pairing.PAIRED_MESSAGE
import com.rolla.musicplayer.feature.tageditor.managetags.pairing.PairWithPcViewModel
import com.rolla.musicplayer.manageTagsDestinations
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/**
 * Tag sync phase B, Task 6: Manage tags' ⋮ "Pair with PC" pushes the PairWithPc route, and a granted pairing pops back
 * to Manage tags, which shows "Paired with your PC". The test hosts the real [manageTagsDestinations] (MainActivity's
 * wiring) with both ViewModels built from fakes inside their own back-stack entries (`viewModel { }`, scoped like
 * hiltViewModel()); the engine and discovery are mockk fakes. A ViewModel's own SavedStateHandle is not the entry's
 * (one per ViewModel key), so the hand-back must go through the entry: this test is what proves it.
 *
 * Trivial stub: the ⋮ item navigates nowhere → the route stays ManageCustomTags → RED. Mutations: pop back without
 * handing the message to Manage tags' entry → "Paired with your PC" never shows → RED; the host stops clearing the
 * key before showing it → the key stays and the line shows again after a push and back → RED.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h640dp", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ManageTagsDestinationsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var navController: NavHostController

    private val pc = DiscoveredPc("192.168.1.20", 47321, (0 until 32).joinToString("") { "%02x".format(it) })
    private val paired = MutableStateFlow(false)
    private val engine: TagSyncEngine = mockk {
        every { observePaired() } returns paired
        every { isSyncing } returns MutableStateFlow(false)
        every { lastOutcome } returns MutableStateFlow<SyncOutcome?>(null)
        coEvery { pair(any(), any()) } coAnswers {
            paired.value = true
            PairOutcome.Paired
        }
    }
    private val discovery: PcDiscovery = mockk { coEvery { discover(any(), any(), any()) } returns listOf(pc) }
    private val tagSyncRepository: TagSyncRepository = mockk {
        every { observeState() } returns MutableStateFlow<TagSyncState?>(null)
        every { observePendingFileUpdateCount() } returns MutableStateFlow(0)
    }
    private val notifier = TagSyncNotifier(ApplicationProvider.getApplicationContext())

    private fun setHost() {
        composeRule.setContent {
            navController = rememberNavController()
            RollaMusicPlayerTheme(darkTheme = true) {
                NavHost(
                    navController = navController,
                    startDestination = Home,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    composable<Home> {}
                    manageTagsDestinations(
                        navController = navController,
                        provideManageViewModel = { viewModel { manageViewModel() } },
                        providePairViewModel = { viewModel { PairWithPcViewModel(discovery, engine) } },
                    )
                }
            }
        }
    }

    /**
     * Tag sync phase C, Task 6: the notification's deep link opens Manage tags, and while Manage tags is resumed the
     * notifier knows (its banner shows, so no notification); a screen pushed on top clears that. Mutations: drop the
     * deep link → the route stays Home → RED; drop the resume effect → the flag stays false → RED.
     */
    @Test
    fun manageTagsDeepLink_opensManageTags_andWhileResumedTheNotifierHoldsBack() {
        setHost()

        composeRule.runOnIdle {
            navController.handleDeepLink(Intent(Intent.ACTION_VIEW, Uri.parse(TagSyncNotifier.MANAGE_TAGS_DEEP_LINK)))
        }
        composeRule.waitForIdle()

        assertTrue("the deep link opens Manage tags", currentRouteIs<ManageCustomTags>())
        assertTrue("Manage tags is resumed", notifier.isManageTagsInForeground)
        composeRule.runOnIdle { navController.navigate(PairWithPc) }
        composeRule.waitForIdle()
        assertFalse("Pair with PC covers Manage tags", notifier.isManageTagsInForeground)
    }

    // LongMethod: the push, the pairing and the way back, in one composition.
    @Suppress("LongMethod")
    @Test
    fun pairWithPc_opensThePairingScreen_andAGrantedPairingReturnsWithTheMessageOnce() {
        setHost()
        composeRule.runOnIdle { navController.navigate(ManageCustomTags) }
        composeRule.onNodeWithText("Not paired with a PC").assertExists("control: Manage tags is open, not paired")

        composeRule.onNodeWithContentDescription("More options").performClick()
        composeRule.onNodeWithText("Pair with PC").performClick()
        composeRule.waitForIdle()
        assertTrue(
            "the ⋮ item opens the PairWithPc route (now ${navController.currentDestination?.route})",
            currentRouteIs<PairWithPc>(),
        )
        assertTrue(
            "a plain push: Manage tags stays under it",
            composeRule.runOnIdle {
                navController.previousBackStackEntry?.destination?.hasRoute<ManageCustomTags>() == true
            },
        )

        composeRule.onNodeWithText("192.168.1.20").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("123456")
        composeRule.onNodeWithText("Pair").performClick()
        composeRule.waitForIdle()

        assertTrue("a granted pairing pops back to Manage tags", currentRouteIs<ManageCustomTags>())
        composeRule.onNodeWithText("Paired with your PC").assertExists("the pairing screen's message shows")
        coVerify(exactly = 1) { engine.pair(pc, "123456") }

        // Exactly once (review Minor 1): the host clears the entry's key before showing the line, so leaving Manage
        // tags and coming back (the destination's effect runs again on its entry) does not show it a second time.
        assertNull(
            "the hand-back key is cleared",
            composeRule.runOnIdle {
                navController.currentBackStackEntry?.savedStateHandle?.get<String>(MANAGE_TAGS_MESSAGE_KEY)
            },
        )
        composeRule.mainClock.advanceTimeBy(SNACKBAR_GONE_MS)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Paired with your PC").assertDoesNotExist() // control: the snackbar went
        composeRule.runOnIdle { navController.navigate(PairWithPc) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { navController.navigateUp() }
        composeRule.waitForIdle()
        assertTrue("back on Manage tags (control)", currentRouteIs<ManageCustomTags>())
        composeRule.onNodeWithText("Paired with your PC").assertDoesNotExist()
    }

    /**
     * POST_NOTIFICATIONS (2026-11-26): the pairing's hand-back line asks for it on API 33+ (Robolectric runs 34); any
     * other line does not. Mutations: drop the launch → no request → RED; launch for every line → the control asks →
     * RED.
     */
    @Test
    fun pairedHandBack_asksForNotifications_otherLinesDoNot() {
        setHost()
        composeRule.runOnIdle { navController.navigate(ManageCustomTags) }
        composeRule.waitForIdle()

        handBack("x")
        assertNull("control: another line asks nothing", shadowOf(composeRule.activity).lastRequestedPermission)

        handBack(PAIRED_MESSAGE)
        assertEquals(
            listOf(Manifest.permission.POST_NOTIFICATIONS),
            shadowOf(composeRule.activity).lastRequestedPermission?.requestedPermissions?.toList(),
        )
    }

    private fun handBack(line: String) {
        composeRule.runOnIdle {
            navController.currentBackStackEntry?.savedStateHandle?.set(MANAGE_TAGS_MESSAGE_KEY, line)
        }
        composeRule.waitForIdle()
    }

    private inline fun <reified T : Any> currentRouteIs(): Boolean =
        composeRule.runOnIdle { navController.currentBackStackEntry?.destination?.hasRoute<T>() == true }

    private companion object {
        /** Longer than a short snackbar (4 s) stays up. */
        const val SNACKBAR_GONE_MS = 10_000L
    }

    private fun manageViewModel() = ManageCustomTagsViewModel(
        songRepository = FakeSongRepository(),
        songFileResolver = mockk(),
        tagSaveFinalizer = mockk(relaxed = true),
        customTagRepository = CustomTagRepositoryImpl(
            customTagDao = FakeCustomTagDao(),
            sortDispatcher = Dispatchers.Unconfined,
            ioDispatcher = Dispatchers.Unconfined,
        ),
        rollaTagsFileIo = RollaTagsFileIo(),
        customTagListDocuments = mockk(),
        ioDispatcher = Dispatchers.Unconfined,
        syncEngine = engine,
        tagSyncRepository = tagSyncRepository,
        timeZone = { TimeZone.getTimeZone("UTC") },
        tagSyncNotifier = notifier,
    )
}
