package com.rolla.musicplayer.feature.tageditor.managetags

import android.app.RecoverableSecurityException
import androidx.compose.runtime.Immutable
import com.rolla.musicplayer.core.data.repository.CustomTagRepository
import com.rolla.musicplayer.core.data.repository.ImportClash
import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.sync.SyncOutcome
import com.rolla.musicplayer.core.ui.customtags.CustomTagNameDialogState
import com.rolla.musicplayer.core.ui.tracksCountLabel
import com.rolla.musicplayer.feature.tageditor.BatchProgress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** One row of Manage tags: a list entry and the number of tracks that carry it (its "N tracks" subtitle). */
@Immutable
data class ManagedTag(val tag: CustomTag, val songCount: Int)

/** The ⋮'s item callbacks, one per item ([ManageMenu]). */
internal class ManageMenuActions(
    val onExportClick: () -> Unit,
    val onImportClick: () -> Unit,
    val onPairWithPcClick: () -> Unit,
    val onSyncClick: () -> Unit,
    val onUnpairClick: () -> Unit,
)

/** The open delete confirmation: the entry to delete and the number of tracks it will be removed from. */
@Immutable
data class DeleteConfirm(val tag: CustomTag, val songCount: Int)

/**
 * The open import confirmation: the decoded list [file] that Import will apply, and the [clashes] it would cause (tags
 * first, then subtags, each by ID; [CustomTagRepository.previewImport]), one [warningLine] each.
 */
@Immutable
data class ImportConfirm(val file: CustomTagListFile, val clashes: List<ImportClash>)

/**
 * The clash's line in the import confirmation (spec §5.2): "2: Techno → Jazz, on 14 tracks" for a renamed ID, "5: House
 * → removed, on 3 tracks" for one the file lacks; the count reads as [tracksCountLabel] words ("on 1 track").
 */
fun ImportClash.warningLine(): String =
    "$id: $currentName → ${importedName ?: "removed"}, on ${tracksCountLabel(songCount)}"

/**
 * Manage tags screen UI state (custom tags phase 3; [ManageCustomTagsViewModel]).
 *
 * - [page], [tagQuery], [subTagQuery]: the open page and each page's search text; the screen filters [tags] and
 *   [subTags] with the picker's `filterCustomTags`.
 * - [tags], [subTags]: both lists in library order, each entry with its song count.
 * - [nameDialog]: the open name dialog, with the reason the last name was refused; [renaming] is the entry it renames,
 *   or null when it creates one.
 * - [deleteConfirm]: the open delete confirmation.
 * - [importConfirm]: the open import confirmation ("Replace your tags?"), with the file and its clashes.
 * - [consentRequest] / [recoveryRequest]: the one write-permission prompt covering every file that carries the entry
 *   being deleted (or every file Apply updates), and API 29's per-file recovery prompt, resolved by the screen with
 *   `MediaWriteRequester`.
 * - [progress]: files done of the delete's (or Apply's) files, while its per-file loop runs.
 * - [message]: a one-shot line ("Updated X of N tracks.", with " M can't be updated (format)." after an Apply, "Tracks
 *   not updated. They stay pending.", "Tags exported", "Couldn't export the tags.", "Couldn't read that file.", "Tags
 *   imported"); [ManageCustomTagsViewModel.dismissMessage] once shown.
 * - [isBusy]: true from a confirmed delete or an Apply until it ends, and while an export writes, an import's file is
 *   read and previewed, or a confirmed import is applied; creating, renaming, deleting, applying, exporting and
 *   importing are ignored meanwhile.
 * - Tag sync (phase B): [isPaired] picks the ⋮'s sync items ("Pair with PC" alone, or "Sync with PC", "Pair with PC"
 *   and "Unpair"); [isSyncing] shows the progress ring on "Sync with PC"; [syncStatus] is the line under the top bar
 *   ([syncStatusLine]), null until the pairing is known; [isUnpairConfirmOpen] is the open "Unpair from the PC?".
 * - Tag sync (phase C): [pendingFileUpdateCount] is the number of tracks whose file still has a synced tag change to
 *   take; above 0, while the screen is not busy and no sync runs ([isSyncing]), the banner "Update N tracks for synced
 *   tag changes · Apply" shows.
 */
@Immutable
data class ManageCustomTagsUiState(
    val page: CustomTagKind = CustomTagKind.TAG,
    val tagQuery: String = "",
    val subTagQuery: String = "",
    val tags: List<ManagedTag> = emptyList(),
    val subTags: List<ManagedTag> = emptyList(),
    val nameDialog: CustomTagNameDialogState? = null,
    val renaming: CustomTag? = null,
    val deleteConfirm: DeleteConfirm? = null,
    val importConfirm: ImportConfirm? = null,
    val consentRequest: List<String>? = null,
    val recoveryRequest: RecoverableSecurityException? = null,
    val progress: BatchProgress? = null,
    val message: String? = null,
    val isBusy: Boolean = false,
    val isPaired: Boolean = false,
    val isSyncing: Boolean = false,
    val syncStatus: String? = null,
    val isUnpairConfirmOpen: Boolean = false,
    val pendingFileUpdateCount: Int = 0,
)

/**
 * The line under Manage tags' top bar (tag sync phase B):
 * - not paired: "Not paired with a PC";
 * - the last sync failed ([outcome], the engine's last outcome): "PC not reachable", "Pair with the PC again" (the PC
 *   refused the pairing), "The PC's tag list is not set up yet", or "Sync failed. Try again later" (busy or rejected);
 * - otherwise, once a sync was applied ([state]): "Last synced 14:32 · 2 new tags", the time as HH:mm in [timeZone]
 *   (the device's), the count part only when the sync brought tags in ("1 new tag", "N new tags"); before the state
 *   row is read back after a sync ([outcome] is [SyncOutcome.Synced], [state] still empty), the same line from the
 *   outcome, so a first sync never flashes "Not synced yet";
 * - paired but never synced (no sync state and no last outcome, e.g. the first sync's outcome gone with the process):
 *   "Not synced yet".
 * Null only on the screen's own initial state, before the pairing is known.
 */
internal fun syncStatusLine(
    isPaired: Boolean,
    outcome: SyncOutcome?,
    state: TagSyncState?,
    timeZone: TimeZone,
): String =
    if (!isPaired) {
        NOT_PAIRED
    } else {
        outcome.failureLine()
            ?: state?.let { synced -> synced.lastSyncedAt?.let { lastSyncedLine(it, synced.lastNewCount, timeZone) } }
            ?: (outcome as? SyncOutcome.Synced)?.let { lastSyncedLine(it.at, it.newCount, timeZone) }
            ?: NOT_SYNCED_YET
    }

/**
 * What "Sync with PC" shows as a one-shot message when [outcome] is how it ended: a failure's status line ("PC not
 * reachable", "Pair with the PC again", "The PC's tag list is not set up yet", "Sync failed. Try again later"); null
 * for [SyncOutcome.Synced] (the status line itself changes) and [SyncOutcome.NotPaired].
 */
internal fun syncFeedback(outcome: SyncOutcome): String? = outcome.failureLine()

/** The line of a sync that failed; null for a success, no sync yet, or NotPaired (see below). */
private fun SyncOutcome?.failureLine(): String? = when (this) {
    SyncOutcome.PcNotReachable -> "PC not reachable"
    SyncOutcome.PairingInvalid -> "Pair with the PC again"
    SyncOutcome.PcNotSetUp -> "The PC's tag list is not set up yet"
    SyncOutcome.PcBusy, SyncOutcome.Rejected -> "Sync failed. Try again later"
    // Synced is the state row's own sync. NotPaired while the pairing reads as present is a race (an unpair or a pair
    // in between) that the next pairing emission settles.
    is SyncOutcome.Synced, SyncOutcome.NotPaired, null -> null
}

/** "Last synced 14:32", plus " · 1 new tag" or " · N new tags" when [newCount] > 0; [at] is epoch milliseconds. */
private fun lastSyncedLine(at: Long, newCount: Int, timeZone: TimeZone): String {
    // HH:mm always (spec copy), with ASCII digits whatever the locale.
    val time = SimpleDateFormat("HH:mm", Locale.ROOT).apply { this.timeZone = timeZone }.format(Date(at))
    val count = when {
        newCount <= 0 -> ""
        newCount == 1 -> " · 1 new tag"
        else -> " · $newCount new tags"
    }
    return "Last synced $time$count"
}

private const val NOT_PAIRED = "Not paired with a PC"
private const val NOT_SYNCED_YET = "Not synced yet"
