package com.rolla.musicplayer.core.designsystem.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.rolla.musicplayer.core.designsystem.theme.RollaDimens
import com.rolla.musicplayer.core.designsystem.theme.accentText
import com.rolla.musicplayer.core.designsystem.theme.destructiveText
import com.rolla.musicplayer.core.designsystem.theme.songTitle

/** The One UI dropdown menu (spec §8.7): surfaceContainerHigh, the medium shape. */
@Composable
fun OneUiDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = content,
    )
}

/**
 * A menu item in songTitle (spec §8.7), drawn in the menu's onSurface. [destructive] draws the label in destructiveText
 * instead (never error as text), for an item that deletes something, such as the Tracks selection's "Remove artwork".
 * [loading] shows a small indeterminate progress ring after the label (accentText, the settings progress size), for an
 * item whose work is running in the background, such as Manage tags' "Sync with PC"; the item stays clickable.
 * [loadingDescription] is the ring's spoken label ("Syncing"), so TalkBack says the work runs.
 */
// LongParameterList: the item's label and action, the modifier, its three states (enabled, destructive, loading) and
// the ring's spoken label.
@Suppress("LongParameterList")
@Composable
fun OneUiMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    loading: Boolean = false,
    loadingDescription: String? = null,
) {
    // Through the item's colours, not the Text, so a disabled item still fades (to DISABLED_CONTENT_ALPHA, M3's 0.38).
    val colors = if (destructive) {
        val danger = MaterialTheme.colorScheme.destructiveText
        MenuDefaults.itemColors(textColor = danger, disabledTextColor = danger.copy(alpha = DISABLED_CONTENT_ALPHA))
    } else {
        MenuDefaults.itemColors()
    }
    DropdownMenuItem(
        text = { Text(text = text, style = MaterialTheme.typography.songTitle) },
        onClick = onClick,
        modifier = modifier,
        trailingIcon = if (loading) {
            {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.accentText,
                    strokeWidth = RollaDimens.settingsProgressStroke,
                    modifier = Modifier
                        .size(RollaDimens.settingsProgressSize)
                        .semantics { loadingDescription?.let { contentDescription = it } },
                )
            }
        } else {
            null
        },
        enabled = enabled,
        colors = colors,
    )
}
