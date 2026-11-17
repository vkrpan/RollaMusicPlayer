@file:Suppress("FunctionNaming")

package com.rolla.musicplayer.feature.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.rolla.musicplayer.core.designsystem.component.OneUiDetailTopBar
import com.rolla.musicplayer.core.designsystem.theme.RollaDimens
import com.rolla.musicplayer.core.designsystem.theme.RollaMusicPlayerTheme
import com.rolla.musicplayer.core.designsystem.theme.settingSubtitle
import com.rolla.musicplayer.core.designsystem.theme.settingTitle

private const val PRIVACY_STATEMENT =
    "Rolla Music's only network use is syncing your custom tag lists with your own PC on your home " +
        "network, and only once you have paired it. Nothing else leaves this device — what you play " +
        "and search stays here."

private const val PRIVACY_NO_COLLECTION =
    "There are no analytics, no tracking, no crash reporting to outside services, no accounts, and no ads. " +
        "Your library index, playlists, equaliser presets, and settings are stored only in this " +
        "app's local storage."

private const val PERMISSION_AUDIO_LABEL = "Music and audio access"
private const val PERMISSION_AUDIO_DETAIL =
    "READ_MEDIA_AUDIO on Android 13 and newer (READ_EXTERNAL_STORAGE on older versions). Used " +
        "for exactly one thing: finding and playing the music files already on your device."

private const val PERMISSION_LEGACY_WRITE_LABEL = "Legacy storage write (Android 9 and older only)"
private const val PERMISSION_LEGACY_WRITE_DETAIL =
    "WRITE_EXTERNAL_STORAGE, requested only when you save tag edits on Android 9 or older, " +
        "where no per-file consent dialog exists. On Android 10+ the app never holds this " +
        "permission — the system asks you per edit instead."

private const val PERMISSION_NETWORK_LABEL = "Network access (tag sync only)"
private const val PERMISSION_NETWORK_DETAIL =
    "INTERNET. Used for exactly one thing: syncing your custom tag lists with the PC you paired, on " +
        "your home network. The app connects only to private network addresses, never to the internet."

/**
 * Read-only privacy and permissions summary, reached from Settings' "Privacy & permissions" row.
 *
 * Deliberately contains NO toggles: the app collects nothing and sends nothing anywhere but the PC the owner
 * paired for tag list sync, so there is nothing to opt in or out of, and adding switches here would only imply
 * otherwise (see
 * docs/08 Project/History/v1-phases/PHASE6-SETTINGS.md's "no decorative toggles" note and CLAUDE.md's
 * Offline & Privacy Architecture, which this text
 * restates in plain language). The permission facts mirror the actual manifests:
 * `:core:permissions` declares the version-aware audio-read permission, `:feature:tageditor`
 * declares WRITE_EXTERNAL_STORAGE with maxSdkVersion=28 for the legacy tag-save path, and `:core:sync` declares
 * INTERNET for LAN tag sync with the paired PC only.
 */
@Composable
fun PrivacyRoute(onNavigateUp: () -> Unit, modifier: Modifier = Modifier) {
    PrivacyScreen(onNavigateUp = onNavigateUp, modifier = modifier)
}

// One flat scaffold with two header/card sections.
@Suppress("LongMethod")
@Composable
private fun PrivacyScreen(onNavigateUp: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { OneUiDetailTopBar(title = "Privacy & permissions", onNavigateUp = onNavigateUp) },
    ) { innerPadding ->
        // Each SettingsSectionHeader owns the gap above it and each card its side inset, so sections just stack.
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            SettingsSectionHeader(title = "Your privacy")
            SettingsSectionCard {
                PrivacyParagraph(text = PRIVACY_STATEMENT)
                SettingsRowDivider()
                PrivacyParagraph(text = PRIVACY_NO_COLLECTION)
            }
            SettingsSectionHeader(title = "Permissions")
            SettingsSectionCard {
                PermissionSummary(label = PERMISSION_AUDIO_LABEL, detail = PERMISSION_AUDIO_DETAIL)
                SettingsRowDivider()
                PermissionSummary(
                    label = PERMISSION_LEGACY_WRITE_LABEL,
                    detail = PERMISSION_LEGACY_WRITE_DETAIL,
                )
                SettingsRowDivider()
                PermissionSummary(label = PERMISSION_NETWORK_LABEL, detail = PERMISSION_NETWORK_DETAIL)
            }
            Spacer(Modifier.height(RollaDimens.settingsSectionGap))
        }
    }
}

@Composable
private fun PrivacyParagraph(text: String, modifier: Modifier = Modifier) {
    SettingsTextBlock(modifier = modifier) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun PermissionSummary(label: String, detail: String, modifier: Modifier = Modifier) {
    SettingsTextBlock(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.settingTitle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.settingSubtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Privacy - Light")
@Preview(name = "Privacy - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewPrivacyScreen() {
    RollaMusicPlayerTheme {
        PrivacyScreen(onNavigateUp = {})
    }
}
