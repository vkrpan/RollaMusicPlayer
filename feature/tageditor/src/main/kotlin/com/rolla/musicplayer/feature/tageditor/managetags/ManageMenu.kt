@file:Suppress("FunctionNaming")

package com.rolla.musicplayer.feature.tageditor.managetags

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.rolla.musicplayer.core.designsystem.component.OneUiDialog
import com.rolla.musicplayer.core.designsystem.component.OneUiDropdownMenu
import com.rolla.musicplayer.core.designsystem.component.OneUiIconButton
import com.rolla.musicplayer.core.designsystem.component.OneUiMenuItem
import com.rolla.musicplayer.core.designsystem.component.OneUiTextButton
import com.rolla.musicplayer.core.designsystem.icon.RollaIcons
import com.rolla.musicplayer.core.designsystem.theme.RollaDimens
import com.rolla.musicplayer.core.designsystem.theme.caption

// Manage tags' bar menu and tag sync's pieces of the screen (tag sync phase B), used by [ManageCustomTagsScreen].

/**
 * The bar's ⋮: Export and Import of the list file, then tag sync's items: "Pair with PC" alone while not paired;
 * "Sync with PC" (with a progress ring while a sync runs, [isSyncing], spoken as "Syncing"), "Pair with PC" (to pair
 * again) and "Unpair" once paired. Disabled while the screen is busy (a delete, an export or an import).
 */
@Composable
internal fun ManageMenu(enabled: Boolean, isPaired: Boolean, isSyncing: Boolean, actions: ManageMenuActions) {
    var expanded by remember { mutableStateOf(false) }
    // Each item closes the menu, then acts.
    val item: (() -> Unit) -> () -> Unit = { action ->
        {
            expanded = false
            action()
        }
    }
    Box {
        OneUiIconButton(
            icon = RollaIcons.More,
            contentDescription = "More options",
            onClick = { expanded = true },
            enabled = enabled,
        )
        OneUiDropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            OneUiMenuItem(text = "Export", onClick = item(actions.onExportClick))
            OneUiMenuItem(text = "Import", onClick = item(actions.onImportClick))
            if (isPaired) {
                SyncMenuItem(isSyncing = isSyncing, onClick = item(actions.onSyncClick))
            }
            OneUiMenuItem(text = "Pair with PC", onClick = item(actions.onPairWithPcClick))
            if (isPaired) {
                OneUiMenuItem(text = "Unpair", onClick = item(actions.onUnpairClick))
            }
        }
    }
}

/** "Sync with PC", with a progress ring while a sync runs ([isSyncing]) that TalkBack speaks as "Syncing". */
@Composable
private fun SyncMenuItem(isSyncing: Boolean, onClick: () -> Unit) {
    OneUiMenuItem(text = "Sync with PC", onClick = onClick, loading = isSyncing, loadingDescription = "Syncing")
}

/**
 * Tag sync's status line under the top bar ([syncStatusLine]): caption type in the secondary colour, inset like the
 * rows. A polite live region, so TalkBack reads a new outcome ("PC not reachable") without moving focus.
 */
@Composable
internal fun SyncStatusLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = RollaDimens.listThumbStart, vertical = RollaDimens.editorFieldGap)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** "Unpair from the PC?" with the body "Tags stay on this phone.", "Cancel" and "Unpair". */
@Composable
internal fun UnpairConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    OneUiDialog(
        onDismissRequest = onDismiss,
        title = "Unpair from the PC?",
        confirmButton = { OneUiTextButton(text = "Unpair", onClick = onConfirm) },
        dismissButton = { OneUiTextButton(text = "Cancel", onClick = onDismiss) },
        text = { Text(text = "Tags stay on this phone.") },
    )
}
