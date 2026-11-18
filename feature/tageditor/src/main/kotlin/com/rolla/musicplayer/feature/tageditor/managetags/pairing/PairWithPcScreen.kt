@file:Suppress("FunctionNaming")

package com.rolla.musicplayer.feature.tageditor.managetags.pairing

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rolla.musicplayer.core.designsystem.component.ContentPanel
import com.rolla.musicplayer.core.designsystem.component.InsetDivider
import com.rolla.musicplayer.core.designsystem.component.OneUiDetailTopBar
import com.rolla.musicplayer.core.designsystem.component.OneUiPillButton
import com.rolla.musicplayer.core.designsystem.component.OneUiTextField
import com.rolla.musicplayer.core.designsystem.theme.RollaDimens
import com.rolla.musicplayer.core.designsystem.theme.RollaMusicPlayerTheme
import com.rolla.musicplayer.core.designsystem.theme.accentText
import com.rolla.musicplayer.core.designsystem.theme.caption
import com.rolla.musicplayer.core.designsystem.theme.emptyState
import com.rolla.musicplayer.core.designsystem.theme.fingerprint
import com.rolla.musicplayer.core.designsystem.theme.sectionHeader
import com.rolla.musicplayer.core.designsystem.theme.songTitle
import com.rolla.musicplayer.core.sync.net.DiscoveredPc

/**
 * Stateful entry point for "Pair with PC". [onPaired] runs once with [PAIRED_MESSAGE] when a pairing succeeded
 * ([PairWithPcUiState.isPaired]), even one whose confirm step the owner already closed; the host goes back to Manage
 * tags and shows the message. Leaving the screen ends the ViewModel, which cancels a search or a pairing call in flight
 * (the engine still saves a pairing the PC already granted; Manage tags reads it from `observePaired`).
 */
@Composable
fun PairWithPcRoute(
    onNavigateUp: () -> Unit,
    onPaired: (message: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PairWithPcViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnPaired by rememberUpdatedState(onPaired)
    LaunchedEffect(uiState.isPaired) {
        if (uiState.isPaired) {
            viewModel.onPairedHandled()
            currentOnPaired(PAIRED_MESSAGE)
        }
    }

    PairWithPcScreen(
        uiState = uiState,
        onNavigateUp = onNavigateUp,
        onSearchAgain = remember(viewModel) { viewModel::onSearchAgain },
        onEnterAddressClick = remember(viewModel) { viewModel::onEnterAddressClick },
        onAddressChange = remember(viewModel) { viewModel::onAddressChange },
        onFind = remember(viewModel) { viewModel::onFind },
        onPcClick = remember(viewModel) { viewModel::onPcClick },
        onCodeChange = remember(viewModel) { viewModel::onCodeChange },
        onPair = remember(viewModel) { viewModel::onPair },
        onConfirmDismiss = remember(viewModel) { viewModel::onConfirmDismiss },
        modifier = modifier,
    )
}

/**
 * "Pair with PC": `OneUiDetailTopBar` over one [ContentPanel] holding one of two steps.
 *
 * - **List:** status lines ([ListStatus]): "Pairing with your PC…" while a closed step's pairing runs, then its
 *   outcome line; "Looking for your PC…" while a search runs; "No PC found on this network". Each PC is a row: its
 *   address over its short fingerprint (the first 4 groups, [shortFingerprint]) in the kit's monospace `fingerprint`
 *   style; a tap opens the confirm step. Under the rows, the
 *   tonal pills "Search again" (disabled per [PairWithPcUiState.canSearchAgain]) and "Enter address"; the latter
 *   becomes the "PC address" field with its "Find" pill and the "No PC answered at that address" line.
 * - **Confirm:** the PC's address, then "Fingerprint" over the full fingerprint in 16 groups of 4, four to a line
 *   ([groupedFingerprint], monospace), the line "Compare it with the fingerprint shown on the PC (--pairing-code)", the
 *   "Pairing code" field (number keyboard; the outcome's line under it) and the "Pair" pill, enabled for 6 digits and
 *   showing a progress ring ("Pairing") while the pairing runs. Back or Navigate up returns to the list; a pairing in
 *   flight keeps running there.
 *
 * Insets as Manage tags: the bar owns the status bar, the body the keyboard minus the navigation bar, and each step
 * pads its bottom by the navigation bar.
 */
// One callback per screen event plus the modifier. LongMethod: the back handling, the Scaffold and the step switch.
@Suppress("LongParameterList", "LongMethod")
@Composable
fun PairWithPcScreen(
    uiState: PairWithPcUiState,
    onNavigateUp: () -> Unit,
    onSearchAgain: () -> Unit,
    onEnterAddressClick: () -> Unit,
    onAddressChange: (String) -> Unit,
    onFind: () -> Unit,
    onPcClick: (DiscoveredPc) -> Unit,
    onCodeChange: (String) -> Unit,
    onPair: () -> Unit,
    onConfirmDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val confirm = uiState.confirm
    BackHandler(enabled = confirm != null, onBack = onConfirmDismiss)

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            OneUiDetailTopBar(
                title = "Pair with PC",
                onNavigateUp = if (confirm != null) onConfirmDismiss else onNavigateUp,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(top = innerPadding.calculateTopPadding())
                // The keyboard's owner: each step already pads by the navigation bar.
                .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
                .fillMaxSize(),
        ) {
            Spacer(modifier = Modifier.height(RollaDimens.panelTopGap))
            ContentPanel {
                if (confirm == null) {
                    PcListStep(
                        uiState = uiState,
                        onSearchAgain = onSearchAgain,
                        onEnterAddressClick = onEnterAddressClick,
                        onAddressChange = onAddressChange,
                        onFind = onFind,
                        onPcClick = onPcClick,
                    )
                } else {
                    ConfirmStep(confirm = confirm, onCodeChange = onCodeChange, onPair = onPair)
                }
            }
        }
    }
}

/** The list step: the search's status, the PC rows, then the search and address controls. */
// The list's slice of the state and its five events. LongMethod: one scrolling column of the step's parts.
@Suppress("LongParameterList", "LongMethod")
@Composable
private fun PcListStep(
    uiState: PairWithPcUiState,
    onSearchAgain: () -> Unit,
    onEnterAddressClick: () -> Unit,
    onAddressChange: (String) -> Unit,
    onFind: () -> Unit,
    onPcClick: (DiscoveredPc) -> Unit,
) {
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pcs = uiState.pcs
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomPadding),
    ) {
        ListStatus(uiState = uiState)
        pcs.forEachIndexed { index, pc ->
            PcRow(pc = pc, onClick = { onPcClick(pc) }, showDivider = index < pcs.lastIndex)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = RollaDimens.listThumbStart, vertical = RollaDimens.editorFieldGap),
            horizontalArrangement = Arrangement.spacedBy(RollaDimens.editorFieldGap),
        ) {
            OneUiPillButton(
                text = "Search again",
                onClick = onSearchAgain,
                enabled = uiState.canSearchAgain,
                tonal = true,
                modifier = Modifier.weight(1f),
            )
            // Once open, the field replaces the pill: a second tap would do nothing.
            if (!uiState.isAddressOpen) {
                OneUiPillButton(
                    text = "Enter address",
                    onClick = onEnterAddressClick,
                    tonal = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (uiState.isAddressOpen) {
            OneUiTextField(
                value = uiState.address,
                onValueChange = onAddressChange,
                label = "PC address",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = RollaDimens.listThumbStart, vertical = RollaDimens.editorFieldGap),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                supportingText = uiState.addressMessage,
                trailingControl = {
                    OneUiPillButton(
                        text = "Find",
                        onClick = onFind,
                        // Full strength while its ring shows; the pill ignores taps while loading.
                        enabled = uiState.canFind || uiState.isFinding,
                        loading = uiState.isFinding,
                        loadingDescription = "Finding",
                        modifier = Modifier.padding(start = RollaDimens.editorFieldGap),
                    )
                },
            )
        }
    }
}

/**
 * The list's status lines, above the rows: a closed step's pairing still running ("Pairing with your PC…") or its
 * outcome line; the search running ("Looking for your PC…"); and "No PC found on this network" after a search that
 * found nothing, unless a Find added a row (the line would read as contradicting it).
 */
@Composable
private fun ListStatus(uiState: PairWithPcUiState) {
    val message = uiState.pairingMessage
    when {
        uiState.isPairingInBackground -> ProgressRow(text = PAIRING_IN_BACKGROUND)
        message != null -> StatusLine(text = message)
    }
    when {
        uiState.isSearching -> ProgressRow(text = LOOKING_FOR_PC)
        uiState.hasSearched && uiState.searchResults.isEmpty() && uiState.addressResults.isEmpty() ->
            StatusLine(text = NO_PC_FOUND)
    }
}

/** [text] behind a spinner centred where a row's thumbnail would be, the text at listTextStart. */
@Composable
private fun ProgressRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RollaDimens.singleLineRowHeight)
            .padding(horizontal = RollaDimens.listThumbStart),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(RollaDimens.listThumb), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.accentText,
                strokeWidth = RollaDimens.settingsProgressStroke,
                modifier = Modifier.size(RollaDimens.settingsProgressSize),
            )
        }
        Spacer(modifier = Modifier.width(RollaDimens.listThumbTextGap))
        Text(
            text = text,
            style = MaterialTheme.typography.emptyState,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A one-line status at listTextStart, in line with the rows' text. */
@Composable
private fun StatusLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.emptyState,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = RollaDimens.listTextStart, vertical = RollaDimens.editorFieldGap),
    )
}

/** One PC: its address over its short fingerprint; one button for TalkBack, a tap opens the confirm step. */
@Composable
private fun PcRow(pc: DiscoveredPc, onClick: () -> Unit, showDivider: Boolean) {
    Column {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RollaDimens.listRowHeight)
                .clickable(onClickLabel = "Choose", onClick = onClick)
                .padding(
                    start = RollaDimens.listTextStart,
                    end = RollaDimens.topBarEdge,
                    top = RollaDimens.editorFieldGap,
                    bottom = RollaDimens.editorFieldGap,
                ),
            verticalArrangement = Arrangement.Center,
        ) {
            PcRowText(pc = pc)
        }
        // No hairline under the list's last row.
        if (showDivider) {
            InsetDivider(startInset = RollaDimens.listTextStart)
        }
    }
}

/** A PC row's two lines: the address, then the short fingerprint in the monospace style. */
@Composable
private fun PcRowText(pc: DiscoveredPc) {
    Text(text = pc.host, style = MaterialTheme.typography.songTitle, color = MaterialTheme.colorScheme.onSurface)
    Text(
        text = shortFingerprint(pc.fingerprint),
        style = MaterialTheme.typography.fingerprint,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

/** The confirm step: the PC, its full fingerprint to compare, the code field and Pair. */
// LongMethod: one scrolling column of the step's five parts.
@Suppress("LongMethod")
@Composable
private fun ConfirmStep(confirm: PairConfirm, onCodeChange: (String) -> Unit, onPair: () -> Unit) {
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomPadding)
            .padding(horizontal = RollaDimens.listThumbStart, vertical = RollaDimens.editorFieldGap),
        verticalArrangement = Arrangement.spacedBy(RollaDimens.editorFieldGap),
    ) {
        Text(
            text = confirm.pc.host,
            style = MaterialTheme.typography.songTitle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Column {
            Text(
                text = "Fingerprint",
                style = MaterialTheme.typography.sectionHeader,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = groupedFingerprint(confirm.pc.fingerprint),
                style = MaterialTheme.typography.fingerprint,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = "Compare it with the fingerprint shown on the PC (--pairing-code)",
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OneUiTextField(
            value = confirm.code,
            onValueChange = onCodeChange,
            label = "Pairing code",
            modifier = Modifier.fillMaxWidth(),
            enabled = !confirm.isPairing,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = confirm.error != null,
            supportingText = confirm.error,
        )
        OneUiPillButton(
            text = "Pair",
            onClick = onPair,
            modifier = Modifier.fillMaxWidth(),
            // Full strength while its ring shows; the pill ignores taps while loading.
            enabled = confirm.canPair || confirm.isPairing,
            loading = confirm.isPairing,
            loadingDescription = "Pairing",
        )
    }
}

private val PREVIEW_PC = DiscoveredPc("192.168.1.20", port = 47321, fingerprint = "0123456789abcdef".repeat(4))
private val PREVIEW_PC_2 = DiscoveredPc("192.168.1.31", port = 47321, fingerprint = "fedcba9876543210".repeat(4))

@Suppress("UnusedPrivateMember")
@Preview(name = "Pair with PC - Light")
@Preview(name = "Pair with PC - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewPairWithPcSearching() {
    PreviewPairWithPc(PairWithPcUiState(isSearching = true, searchResults = listOf(PREVIEW_PC, PREVIEW_PC_2)))
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Pair with PC Address - Light")
@Preview(name = "Pair with PC Address - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewPairWithPcAddress() {
    PreviewPairWithPc(
        PairWithPcUiState(
            hasSearched = true,
            isAddressOpen = true,
            address = "my-pc",
            addressMessage = NO_PC_AT_ADDRESS,
        ),
    )
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Pair with PC Confirm - Light")
@Preview(name = "Pair with PC Confirm - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PreviewPairWithPcConfirm() {
    PreviewPairWithPc(
        PairWithPcUiState(confirm = PairConfirm(PREVIEW_PC, code = "12345", error = "Wrong code")),
    )
}

/** The screen in the app theme with every callback a no-op. */
@Composable
private fun PreviewPairWithPc(uiState: PairWithPcUiState) {
    RollaMusicPlayerTheme {
        PairWithPcScreen(
            uiState = uiState,
            onNavigateUp = {},
            onSearchAgain = {},
            onEnterAddressClick = {},
            onAddressChange = {},
            onFind = {},
            onPcClick = {},
            onCodeChange = {},
            onPair = {},
            onConfirmDismiss = {},
        )
    }
}
