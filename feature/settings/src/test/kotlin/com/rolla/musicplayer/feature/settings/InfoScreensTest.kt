package com.rolla.musicplayer.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rolla.musicplayer.core.designsystem.theme.RollaMusicPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** About and Privacy call the app "Rolla Music" in UI copy, never "RollaMusicPlayer" (Phase 6b ruling 7). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h640dp")
class InfoScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    // Trivial stub: the old copy → "Rolla Music" missing on About. Mutation: the old About string "RollaMusicPlayer" →
    // RED. Control: the version line shows. The flip to Privacy checks its statement in the same composition.
    @Test
    fun aboutAndPrivacyNameTheAppRollaMusic() {
        var showPrivacy by mutableStateOf(false)
        composeRule.setContent {
            RollaMusicPlayerTheme(darkTheme = true) {
                if (showPrivacy) {
                    PrivacyRoute(onNavigateUp = {})
                } else {
                    AboutRoute(buildInfo = AppBuildInfo(versionName = "1.0", versionCode = 1L), onNavigateUp = {})
                }
            }
        }
        // Each screen's positive assertion ("Rolla Music" on About, "Rolla Music's only network use" on Privacy) is the
        // control of its "never says RollaMusicPlayer" absence check: the copy renders, under the new name.
        assertEquals("About names the app Rolla Music", 1, textCount("Rolla Music"))
        assertEquals("About shows its version line (control)", 1, textCount("Version 1.0 (1)"))
        assertEquals("About never says RollaMusicPlayer", 0, substringCount("RollaMusicPlayer"))

        composeRule.runOnIdle { showPrivacy = true }
        assertEquals("Privacy names Rolla Music", 1, substringCount("Rolla Music's only network use"))
        assertEquals("Privacy never says RollaMusicPlayer", 0, substringCount("RollaMusicPlayer"))
    }

    // Spec §2: the UI says "Equaliser". Trivial stub: the old copy "equalizer presets" → RED on both assertions.
    // Mutation: restore "equalizer presets" in PRIVACY_NO_COLLECTION → RED. Control: the positive "equaliser presets"
    // assertion shows the sentence renders, so the absence check is not vacuous.
    @Test
    fun privacySaysEqualiserPresets() {
        composeRule.setContent {
            RollaMusicPlayerTheme(darkTheme = true) {
                PrivacyRoute(onNavigateUp = {})
            }
        }
        assertEquals("Privacy says equaliser presets", 1, substringCount("equaliser presets"))
        assertEquals("Privacy never says equalizer", 0, substringCount("equalizer"))
    }

    // Tag sync phase A declares INTERNET (:core:sync), so the old "fully offline" / "no internet permission" copy is
    // false. RED on the old copy: every assertion below. Mutation: restore either old sentence → RED on its absence
    // check. Control: each screen's positive assertion shows its copy renders, so the absence checks are not vacuous.
    @Test
    fun infoScreensDescribeTheLanTagSyncHonestly() {
        var showPrivacy by mutableStateOf(false)
        composeRule.setContent {
            RollaMusicPlayerTheme(darkTheme = true) {
                if (showPrivacy) {
                    PrivacyRoute(onNavigateUp = {})
                } else {
                    AboutRoute(buildInfo = AppBuildInfo(versionName = "1.0", versionCode = 1L), onNavigateUp = {})
                }
            }
        }
        assertEquals("About calls the app privacy-first", 1, substringCount("A privacy-first music player"))
        assertEquals("About never says offline", 0, substringCount("offline", ignoreCase = true))

        composeRule.runOnIdle { showPrivacy = true }
        assertEquals(
            "Privacy names tag list sync with the owner's PC as the only network use",
            1,
            substringCount("only network use is syncing your custom tag lists with your own PC on your home network"),
        )
        assertEquals("Privacy lists the network permission", 1, textCount("Network access (tag sync only)"))
        assertEquals(
            "Privacy never claims there is no internet permission",
            0,
            substringCount("no internet permission"),
        )
        assertEquals("Privacy never says offline", 0, substringCount("offline", ignoreCase = true))
    }

    private fun textCount(text: String): Int =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun substringCount(text: String, ignoreCase: Boolean = false): Int =
        composeRule.onAllNodes(hasText(text, substring = true, ignoreCase = ignoreCase), useUnmergedTree = true)
            .fetchSemanticsNodes().size
}
