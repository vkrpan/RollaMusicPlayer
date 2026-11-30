package com.rolla.musicplayer.feature.tageditor.managetags

import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rolla.musicplayer.core.data.repository.CustomTagNameResult
import com.rolla.musicplayer.core.data.repository.CustomTagRepository
import com.rolla.musicplayer.core.data.repository.PendingFileUpdate
import com.rolla.musicplayer.core.data.repository.SongRepository
import com.rolla.musicplayer.core.data.repository.TagSyncRepository
import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.Song
import com.rolla.musicplayer.core.model.applyTo
import com.rolla.musicplayer.core.sync.TagSyncEngine
import com.rolla.musicplayer.core.sync.TagSyncNotifier
import com.rolla.musicplayer.core.tagio.CustomTagListJson
import com.rolla.musicplayer.core.tagio.RollaTagsFileIo
import com.rolla.musicplayer.core.ui.customtags.CustomTagNameDialogState
import com.rolla.musicplayer.feature.tageditor.BatchProgress
import com.rolla.musicplayer.feature.tageditor.TagSaveFinalizer
import com.rolla.musicplayer.feature.tageditor.io.SongFileResolver
import com.rolla.musicplayer.feature.tageditor.io.TagEditorIoDispatcher
import com.rolla.musicplayer.feature.tageditor.minusId
import com.rolla.musicplayer.feature.tageditor.refusalMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone
import javax.inject.Inject

/** A confirmed delete in progress: the entry, the number of tracks carrying it, their songs, and the tally so far. */
private class DeleteRun(val tag: CustomTag, val total: Int, val songs: List<Song>) {
    /** The songs whose file lost the ID and was persisted: what [TagSaveFinalizer] re-indexes. */
    val written = mutableListOf<Song>()

    /** Files updated: [written] plus the files that no longer carried the ID. */
    var updated = 0

    /** Files finished, updated or not: the progress count. */
    var done = 0
}

/**
 * Where the delete's or Apply's per-file loop paused, waiting on an API 29 recovery prompt for [song], whose
 * already-edited copy the [SongTagRewriter] holds; the loop resumes at [resumeIndex].
 */
private class PausedFile(val song: Song, val resumeIndex: Int)

/** One queued file update whose song is in the library: the [song] and the queue row Apply read for it. */
private class ApplyItem(val song: Song, val update: PendingFileUpdate)

/**
 * A confirmed Apply in progress: the queued updates whose songs are in the library ([items], one per song), the rows
 * of songs no longer in it ([orphans]), and the tally so far.
 */
private class ApplyRun(val items: List<ApplyItem>, val orphans: List<PendingFileUpdate>) {
    /** The songs whose file was written and persisted: what [TagSaveFinalizer] re-indexes. */
    val written = mutableListOf<Song>()

    /** Files updated: [written] plus the files already correct. */
    var updated = 0

    /** Files whose format can't take the field (M4A, WAV, OGG): their rows are removed, nothing written. */
    var cannotWrite = 0

    /** Files finished, whatever the outcome: the progress count. */
    var done = 0
}

/**
 * Manage tags (custom tags phase 3, spec §5.2, §5.4 and §6 calls 8 and 13): both lists with their track counts,
 * create, rename, delete with file clean-up, and export and import of the list file.
 *
 * ## Lists
 * Each kind's entries in library order ([CustomTagRepository.observeCustomTags]) joined with the number of songs that
 * carry each ([CustomTagRepository.observeLinkCounts]); a failing table reads as empty lists, as in the editors.
 *
 * ## Create and rename
 * [onCreateClick] and [onRenameClick] open phase 2's name dialog ([ManageCustomTagsUiState.renaming] says which);
 * [onNameConfirm] runs [CustomTagRepository.create] or [CustomTagRepository.rename]. A saved name closes the dialog; a
 * refused one keeps it open with phase 2's reason ([refusalMessage]). A rename of an entry deleted meanwhile
 * (`NotFound`) closes it too: there is nothing left to rename.
 *
 * ## Delete
 * [onDeleteClick] opens the confirmation with the entry's track count. [onDeleteConfirm] finds the songs that carry the
 * entry ([CustomTagRepository.songIdsCarrying]) and asks, through [ManageCustomTagsUiState.consentRequest], for ONE
 * write-permission prompt covering all their files; with none there is no prompt. Nothing is written before
 * [onConsentGranted]. Then, one file at a time, modelled on `SelectionArtworkViewModel`'s loop, [SongTagRewriter] runs
 * each song with "remove the ID" as its transform: an editable copy ([SongFileResolver.createEditableCopy]); a format
 * the field cannot be written to (M4A, WAV, OGG) is not updated; otherwise the copy's `ROLLA_TAGS` field is read and,
 * only if it carries the ID, rewritten without it, keeping every other ID, known or not, and every other field, then
 * persisted. A file that no longer carries the ID counts as updated with nothing written. The copy is always deleted; a
 * failure on one file never stops the others. On API 29 a `RecoverableSecurityException` from the persist pauses the
 * loop on that file ([ManageCustomTagsUiState.recoveryRequest]): [onRecoveryGranted] retries only that persist and
 * resumes, declining it counts only that file as not updated.
 *
 * Then, whatever the files did (a declined prompt writes nothing), the entry and its links are deleted
 * ([CustomTagRepository.delete]), [TagSaveFinalizer.onSongsSaved] re-indexes the written songs, and when fewer files
 * were updated than tracks carried the entry, [ManageCustomTagsUiState.message] reads "Updated X of N tracks." (the
 * literal plural, as the batch editor's "Edited X of N tracks."). The copy in flight is tracked so [onCleared]
 * deletes it even mid-loop.
 *
 * ## Apply (tag sync phase C)
 * The queued file updates a sync answer left ([TagSyncRepository.pendingFileUpdates], one per song) are counted live
 * for the banner ([ManageCustomTagsUiState.pendingFileUpdateCount]). [onApplyClick] (ignored while a sync runs, which
 * may change the queue) reads them; a row whose song is no longer in the library is removed once the run goes ahead,
 * and counted nowhere. For the rest it asks, through the same [ManageCustomTagsUiState.consentRequest] as the delete,
 * for ONE prompt covering all their files; nothing is written
 * before [onConsentGranted], and a declined prompt writes nothing, keeps every row and says "Tracks not updated. They
 * stay pending.". Then [SongTagRewriter] runs each song with its row's diff as the transform:
 * `(inFile − removed) ∪ (added ∩ the lists now)` ([applyTo]), `inFile` read from the fresh copy, the lists read just
 * before that file, so a tag deleted after its update was queued is never written back and an ID the diff does not
 * name is kept. A file written or already correct, and one whose format can't take the field (M4A, WAV, OGG), has its
 * row removed ([TagSyncRepository.completeFileUpdate], a compare-and-swap against the row read, so a newer diff a
 * sync queued meanwhile stays pending); a written or already correct file's IDs become the song's links in the same
 * transaction, so the next sync plans from links that match the file. Each file's write and its row's removal run
 * inside [TagSyncEngine.runExclusive], so no sync plans between them, and a file whose row a sync changed since Apply
 * read it is not written (its newer row stays pending). A failed file keeps its row. API 29's recovery prompt works as
 * in the delete, its retry under the same lock and check.
 * Then [TagSaveFinalizer.onSongsSaved] re-indexes the written songs and, when fewer files were updated than songs
 * were queued, the message reads "Updated X of N tracks.", plus " M can't be updated (format)." ([applyResultMessage]).
 * Apply and the delete share the prompt fields: [ManageCustomTagsUiState.isBusy] keeps them from overlapping.
 *
 * ## Export and import (spec §5.2)
 * The screen's Storage Access Framework prompts pick the document; a cancelled prompt never reaches here.
 * [onExportDocumentChosen] writes [CustomTagListJson.encode] of [CustomTagRepository.exportLists] to it through
 * [CustomTagListDocuments]: "Tags exported", or "Couldn't export the tags." on any failure. [onImportDocumentChosen]
 * reads it and decodes it strictly ([CustomTagListJson.decode]); an unreadable or refused file says "Couldn't read that
 * file." and changes nothing. Otherwise [CustomTagRepository.previewImport] lists the clashes and
 * [ManageCustomTagsUiState.importConfirm] asks "Replace your tags?". Nothing is written before [onImportConfirm], which
 * runs [CustomTagRepository.applyImport] ("Tags imported"; a refusal there, which the strict decode makes unreachable,
 * reads as "Couldn't read that file." and writes nothing); [onImportDismiss] changes nothing. An applied import also
 * forgets the sync state ([TagSyncRepository.clearSyncState]; the pending file updates stay), paired or not (reading
 * the pairing can fail; an unpaired phone has no state to forget), so the next sync is a first sync, a union: the
 * entries the file lacks are never sent to the PC as deletions. Both run inside [TagSyncEngine.runExclusive], after a
 * running sync and to the end even if the screen goes away; a failed forget is retried once, and a second failure reads
 * "Import done, but the next sync may remove tags on the PC. Unpair and pair again to be safe." Each step holds
 * [ManageCustomTagsUiState.isBusy] while it runs and is ignored while another holds it.
 *
 * ## Tag sync (phase B)
 * The engine's pairing ([TagSyncEngine.observePaired]), its running sync ([TagSyncEngine.isSyncing]) and its last
 * outcome ([TagSyncEngine.lastOutcome]), with the stored sync state ([TagSyncRepository.observeState]; a failing table
 * reads as none), give the ⋮'s sync items and the status line ([syncStatusLine], its time in the injected
 * [ManageTagsTimeZone] zone). [onSyncClick] runs [TagSyncEngine.syncNow] (nothing blocks the screen meanwhile) and
 * shows a failed sync's line as the one-shot message ([syncFeedback]); [onUnpairClick] asks first and
 * [onUnpairConfirm] runs [TagSyncEngine.unpair], to the end even if the screen goes away meanwhile. "Pair with PC" is
 * the screen's own navigation; the pairing screen hands its line back through the back-stack entry's saved state under
 * [MANAGE_TAGS_MESSAGE_KEY], and the host passes it to [showMessage] once ([ManageCustomTagsUiState.message]). (This
 * ViewModel's own SavedStateHandle is not the entry's: lifecycle keeps one per ViewModel key.)
 */
// TooManyFunctions: one public handler per screen event plus the delete loop's steps, all one consent flow (as in
// SelectionArtworkViewModel and BatchTagEditorViewModel). LongParameterList: the delete's four file collaborators, the
// repository, the list file's documents and the IO dispatcher, then tag sync's engine, its state and the time zone,
// each an injected seam the tests replace.
@HiltViewModel
@Suppress("TooManyFunctions", "LongParameterList")
class ManageCustomTagsViewModel @Inject constructor(
    private val songRepository: SongRepository,
    private val songFileResolver: SongFileResolver,
    private val tagSaveFinalizer: TagSaveFinalizer,
    private val customTagRepository: CustomTagRepository,
    private val rollaTagsFileIo: RollaTagsFileIo,
    private val customTagListDocuments: CustomTagListDocuments,
    @TagEditorIoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val syncEngine: TagSyncEngine,
    private val tagSyncRepository: TagSyncRepository,
    @ManageTagsTimeZone private val timeZone: @JvmSuppressWildcards () -> TimeZone,
    private val tagSyncNotifier: TagSyncNotifier,
) : ViewModel() {

    /** The same API 29 test seam the tag editors use. */
    internal var sdkIntProvider: () -> Int = { Build.VERSION.SDK_INT }

    /** Where a failure is logged (exception class names only); a test seam, as [sdkIntProvider]. */
    internal var log: (String) -> Unit = { Log.w(LOG_TAG, it) }

    /** The delete's and Apply's per-file run; built here from the injected file collaborators, one per ViewModel. */
    private val songTagRewriter = SongTagRewriter(songFileResolver, rollaTagsFileIo, ioDispatcher)

    private val _uiState = MutableStateFlow(ManageCustomTagsUiState())
    val uiState: StateFlow<ManageCustomTagsUiState> = _uiState.asStateFlow()

    /** True while a create or rename runs, so a second tap on the dialog's button does not run it twice. */
    private var isNaming = false
    private var deleteRun: DeleteRun? = null
    private var applyRun: ApplyRun? = null
    private var pendingRecovery: PausedFile? = null

    init {
        viewModelScope.launch {
            combine(
                customTagRepository.managedTags(CustomTagKind.TAG),
                customTagRepository.managedTags(CustomTagKind.SUBTAG),
            ) { tags, subTags -> tags to subTags }
                .collect { (tags, subTags) -> _uiState.update { it.copy(tags = tags, subTags = subTags) } }
        }
        viewModelScope.launch {
            combine(
                syncEngine.observePaired(),
                syncEngine.isSyncing,
                syncEngine.lastOutcome,
                tagSyncRepository.observeState().catch { emit(null) },
            ) { paired, syncing, outcome, state ->
                SyncView(paired, syncing, syncStatusLine(paired, outcome, state, timeZone()))
            }.collect { view ->
                _uiState.update {
                    it.copy(isPaired = view.isPaired, isSyncing = view.isSyncing, syncStatus = view.statusLine)
                }
            }
        }
        viewModelScope.launch {
            tagSyncRepository.observePendingFileUpdateCount()
                .catch { emit(0) }
                .collect { count -> _uiState.update { it.copy(pendingFileUpdateCount = count) } }
        }
    }

    /** The tab or pager moved to [kind]'s page. */
    fun onPageChange(kind: CustomTagKind) {
        _uiState.update { it.copy(page = kind) }
    }

    /** The search text of [kind]'s page changed. */
    fun onQueryChange(kind: CustomTagKind, query: String) {
        _uiState.update {
            when (kind) {
                CustomTagKind.TAG -> it.copy(tagQuery = query)
                CustomTagKind.SUBTAG -> it.copy(subTagQuery = query)
            }
        }
    }

    /** "New tag"/"New subtag": opens the name dialog for [kind], prefilled with [name] (the search). */
    fun onCreateClick(kind: CustomTagKind, name: String) {
        if (_uiState.value.isBusy) return
        _uiState.update {
            it.copy(nameDialog = CustomTagNameDialogState(kind = kind, initialName = name), renaming = null)
        }
    }

    /** A row tap or its "Rename": opens the name dialog prefilled with [tag]'s name. */
    fun onRenameClick(tag: CustomTag) {
        if (_uiState.value.isBusy) return
        _uiState.update {
            it.copy(nameDialog = CustomTagNameDialogState(kind = tag.kind, initialName = tag.name), renaming = tag)
        }
    }

    /** The name dialog's button: creates or renames (see the class KDoc). Ignored while an earlier one runs. */
    fun onNameConfirm(name: String) {
        val state = _uiState.value
        val dialog = state.nameDialog ?: return
        if (isNaming || state.isBusy) return
        val renaming = state.renaming
        isNaming = true
        viewModelScope.launch {
            try {
                val result = if (renaming == null) {
                    customTagRepository.create(dialog.kind, name)
                } else {
                    customTagRepository.rename(renaming.kind, renaming.id, name)
                }
                applyNameResult(result)
            } finally {
                isNaming = false
            }
        }
    }

    /** Closes the name dialog without saving anything. */
    fun onNameDialogDismiss() {
        _uiState.update { it.copy(nameDialog = null, renaming = null) }
    }

    /** "Delete" in a row's menu: opens the confirmation with the number of tracks carrying [tag]. */
    fun onDeleteClick(tag: CustomTag) {
        val state = _uiState.value
        if (state.isBusy) return
        val entries = if (tag.kind == CustomTagKind.TAG) state.tags else state.subTags
        val songCount = entries.firstOrNull { it.tag.id == tag.id }?.songCount ?: 0
        _uiState.update { it.copy(deleteConfirm = DeleteConfirm(tag, songCount)) }
    }

    /** Closes the confirmation without deleting. */
    fun onDeleteDismiss() {
        _uiState.update { it.copy(deleteConfirm = null) }
    }

    /** "Delete" in the confirmation: asks for the one prompt covering every file that carries the entry. */
    fun onDeleteConfirm() {
        val state = _uiState.value
        val confirm = state.deleteConfirm ?: return
        if (state.isBusy) return
        _uiState.update { it.copy(deleteConfirm = null, isBusy = true) }
        viewModelScope.launch {
            val tag = confirm.tag
            val songIds = customTagRepository.songIdsCarrying(tag.kind, tag.id)
            val byId = songRepository.observeSongs().first().associateBy(Song::id)
            val songs = songIds.mapNotNull { byId[it] }
            // total counts every carrying song; links are cascade-deleted with their song, so it equals songs.size
            // unless a song leaves the library meanwhile, and that file then counts as not updated.
            val run = DeleteRun(tag, total = songIds.size, songs = songs).also { deleteRun = it }
            if (songs.isEmpty()) {
                finishDelete(run)
            } else {
                _uiState.update { it.copy(consentRequest = songs.map(Song::contentUri)) }
            }
        }
    }

    /** Called once `MediaWriteRequester.ensureWritable` reports the one prompt granted: runs the per-file loop. */
    fun onConsentGranted() {
        if (_uiState.value.consentRequest == null) return
        _uiState.update { it.copy(consentRequest = null) }
        viewModelScope.launch { if (applyRun != null) runApplyLoop(startIndex = 0) else runLoop(startIndex = 0) }
    }

    /**
     * A declined prompt. The delete's initial one writes nothing and still deletes the entry ("Updated 0 of N
     * tracks."); Apply's writes nothing and keeps every row ("Tracks not updated. They stay pending."). An API 29
     * recovery decline counts only that file as not updated (Apply keeps its row) and resumes the loop.
     */
    fun onConsentDenied() {
        val apply = applyRun
        if (apply != null) onApplyConsentDenied(apply) else onDeleteConsentDenied()
    }

    /** Called once `MediaWriteRequester.recoverAndRetry` reports consent: retries only the paused file's persist. */
    fun onRecoveryGranted() {
        val apply = applyRun
        if (apply != null) onApplyRecoveryGranted(apply) else onDeleteRecoveryGranted()
    }

    /** The delete's declined prompt (see [onConsentDenied]). */
    private fun onDeleteConsentDenied() {
        val run = deleteRun ?: return
        if (_uiState.value.consentRequest != null) {
            _uiState.update { it.copy(consentRequest = null) }
            viewModelScope.launch { finishDelete(run) }
        } else {
            val recovery = takeRecovery() ?: return
            viewModelScope.launch {
                songTagRewriter.declineRecovery(recovery.song)
                finishFile(run, recovery.song, RewriteOutcome.Failed)
                runLoop(recovery.resumeIndex)
            }
        }
    }

    /** The delete's granted recovery (see [onRecoveryGranted]). */
    private fun onDeleteRecoveryGranted() {
        val run = deleteRun ?: return
        val recovery = takeRecovery() ?: return
        viewModelScope.launch {
            finishFile(run, recovery.song, songTagRewriter.retryAfterRecovery(recovery.song))
            runLoop(recovery.resumeIndex)
        }
    }

    /** The document the export's save prompt created: writes both lists to it (see the class KDoc). */
    fun onExportDocumentChosen(uri: String) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val exported = succeeds {
                customTagListDocuments.write(uri, CustomTagListJson.encode(customTagRepository.exportLists()))
            }
            val message = if (exported) TAGS_EXPORTED else COULD_NOT_EXPORT
            _uiState.update { it.copy(isBusy = false, message = message) }
        }
    }

    /** The document the import's open prompt picked: reads and previews it, then asks to confirm (see class KDoc). */
    fun onImportDocumentChosen(uri: String) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val confirm = resultOrNull {
                CustomTagListJson.decode(customTagListDocuments.read(uri))
                    ?.let { file -> ImportConfirm(file, customTagRepository.previewImport(file)) }
            }
            _uiState.update {
                if (confirm == null) {
                    it.copy(isBusy = false, message = COULD_NOT_READ)
                } else {
                    it.copy(isBusy = false, importConfirm = confirm)
                }
            }
        }
    }

    /**
     * "Import" in the confirmation: replaces both lists with the file's. The import and the forgetting of the sync base
     * run inside [TagSyncEngine.runExclusive] ([importForgettingSyncBase]): they wait for a running sync (whose
     * compare-and-swap retry would otherwise send the imported lists with the old base, and the PC would read every
     * entry the file lacks as deleted), and no sync plans between them. They run whether or not the phone is paired:
     * reading the pairing can fail, and forgetting a base an unpaired phone does not hold is harmless (final review
     * I2). That wait runs [NonCancellable], as Unpair's: leaving Manage tags meanwhile never drops the confirmed
     * import, nor separates it from the forgetting.
     */
    fun onImportConfirm() {
        val state = _uiState.value
        val confirm = state.importConfirm ?: return
        if (state.isBusy) return
        _uiState.update { it.copy(importConfirm = null, isBusy = true) }
        viewModelScope.launch {
            val message =
                withContext(NonCancellable) { syncEngine.runExclusive { importForgettingSyncBase(confirm.file) } }
            _uiState.update { it.copy(isBusy = false, message = message) }
        }
    }

    /** "Cancel" in the import confirmation: closes it and changes nothing. */
    fun onImportDismiss() {
        _uiState.update { it.copy(importConfirm = null) }
    }

    /**
     * "Sync with PC": asks the engine to sync, or joins the sync already running. The run lives in the engine's own
     * scope, so leaving the screen never abandons it; how it ended reaches the status line through the engine. The menu
     * closes before this acts, so a failure is also shown as the one-shot message ([syncFeedback]).
     */
    fun onSyncClick() {
        viewModelScope.launch {
            val feedback = syncFeedback(syncEngine.syncNow())
            if (feedback != null) _uiState.update { it.copy(message = feedback) }
        }
    }

    /** "Unpair": asks first ("Unpair from the PC?"). */
    fun onUnpairClick() {
        _uiState.update { it.copy(isUnpairConfirmOpen = true) }
    }

    /**
     * "Unpair" in the confirmation: forgets the pairing and the sync state (after a running sync); tags stay. The
     * engine's unpair waits behind a running sync, so it runs [NonCancellable]: leaving Manage tags meanwhile never
     * drops an Unpair the owner confirmed.
     */
    fun onUnpairConfirm() {
        if (!_uiState.value.isUnpairConfirmOpen) return
        _uiState.update { it.copy(isUnpairConfirmOpen = false) }
        viewModelScope.launch { withContext(NonCancellable) { syncEngine.unpair() } }
    }

    /** "Cancel" in the unpair confirmation: closes it and changes nothing. */
    fun onUnpairDismiss() {
        _uiState.update { it.copy(isUnpairConfirmOpen = false) }
    }

    /** Manage tags is resumed or not: while it is, a sync that queues file updates posts no notification. */
    fun onForegroundChanged(inForeground: Boolean) {
        tagSyncNotifier.isManageTagsInForeground = inForeground
    }

    /** Shows [line], handed back by a screen pushed from here ("Paired with your PC"), as the one-shot message. */
    fun showMessage(line: String) {
        _uiState.update { it.copy(message = line) }
    }

    /**
     * The banner's "Apply": reads the queued file updates and asks for the one prompt covering every queued song's
     * file (see the class KDoc). Ignored while the screen is busy or a sync runs (it may change the queue; the banner
     * is hidden meanwhile).
     */
    fun onApplyClick() {
        if (_uiState.value.isBusy || syncEngine.isSyncing.value) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val updates = resultOrNull { tagSyncRepository.pendingFileUpdates() }
            if (updates == null) {
                _uiState.update { it.copy(isBusy = false, message = TRACKS_NOT_UPDATED) }
                return@launch
            }
            val byId = songRepository.observeSongs().first().associateBy(Song::id)
            val (inLibrary, orphans) = updates.partition { it.diff.songId in byId }
            val items = inLibrary.map { ApplyItem(byId.getValue(it.diff.songId), it) }
            val run = ApplyRun(items, orphans).also { applyRun = it }
            if (items.isEmpty()) {
                finishApply(run)
            } else {
                _uiState.update { it.copy(consentRequest = items.map { item -> item.song.contentUri }) }
            }
        }
    }

    /** Clears a shown [ManageCustomTagsUiState.message]. */
    fun dismissMessage() {
        _uiState.update { it.copy(message = null) }
    }

    /** Same rationale as TagEditorViewModel.onCleared: the scope is already cancelled, so delete synchronously. */
    override fun onCleared() {
        songTagRewriter.discardCopyInFlight()
    }

    /** The paused file's recovery, clearing the prompt; null when no recovery prompt is pending. */
    private fun takeRecovery(): PausedFile? {
        val recovery = pendingRecovery
        if (recovery == null || _uiState.value.recoveryRequest == null) return null
        pendingRecovery = null
        _uiState.update { it.copy(recoveryRequest = null) }
        return recovery
    }

    /**
     * The import, inside [TagSyncEngine.runExclusive] (so it must not call the engine): applies [file], then forgets
     * the sync base (paired or not), so the next sync merges the imported lists as a first sync and infers no deletion.
     * [CustomTagRepository.applyImport] refuses only a file the codec would have refused: a refused import writes
     * nothing and forgets nothing ("Couldn't read that file."). A failed forget is tried once more at once; failing
     * again, the import stands but the next sync could send it with the old base, so the line asks the owner to pair
     * again, and only the exception's class name is logged.
     */
    private suspend fun importForgettingSyncBase(file: CustomTagListFile): String {
        if (!succeeds { customTagRepository.applyImport(file) }) return COULD_NOT_READ
        val failure = failureOf { tagSyncRepository.clearSyncState() }
            ?.let { failureOf { tagSyncRepository.clearSyncState() } }
        if (failure != null) log("clearing the sync state after an import failed: ${failure.javaClass.simpleName}")
        return if (failure == null) TAGS_IMPORTED else IMPORTED_SYNC_MAY_REMOVE
    }

    /** Closes the dialog on a saved name (or a rename whose entry is gone), else shows the reason. */
    private fun applyNameResult(result: CustomTagNameResult) {
        val error = result.refusalMessage()
        _uiState.update {
            if (error == null) {
                it.copy(nameDialog = null, renaming = null)
            } else {
                it.copy(nameDialog = it.nameDialog?.copy(error = error))
            }
        }
    }

    /**
     * Cleans the delete's files from [startIndex] on, one at a time, past any per-file failure. Returns early, without
     * finishing, when a file needs API 29 recovery; [pendingRecovery] then marks where to resume.
     */
    private suspend fun runLoop(startIndex: Int) {
        val run = deleteRun ?: return
        var index = startIndex
        while (index < run.songs.size) {
            val song = run.songs[index]
            val outcome = songTagRewriter.rewrite(
                song,
                transform = { it.minusId(run.tag.kind, run.tag.id) },
                isApi29 = sdkIntProvider() == Build.VERSION_CODES.Q,
            )
            if (outcome is RewriteOutcome.NeedsRecovery) {
                pendingRecovery = PausedFile(song, resumeIndex = index + 1)
                _uiState.update { it.copy(recoveryRequest = outcome.exception) }
                return
            }
            finishFile(run, song, outcome)
            index++
        }
        finishDelete(run)
    }

    /**
     * Tallies the file as updated or not (its copy already deleted by [SongTagRewriter]) and republishes the progress.
     * A format that cannot be written and any failure count as not updated.
     */
    private fun finishFile(run: DeleteRun, song: Song, outcome: RewriteOutcome) {
        when (outcome) {
            is RewriteOutcome.Written -> {
                run.written += song
                run.updated++
            }
            is RewriteOutcome.Unchanged -> run.updated++
            RewriteOutcome.CannotWriteFormat, RewriteOutcome.Failed -> Unit
            is RewriteOutcome.NeedsRecovery -> error("NeedsRecovery is handled by runLoop")
        }
        run.done++
        _uiState.update { it.copy(progress = BatchProgress(done = run.done, total = run.songs.size)) }
    }

    /** Deletes the entry and its links, re-indexes the written songs, then reports a partial result. */
    private suspend fun finishDelete(run: DeleteRun) {
        customTagRepository.delete(run.tag.kind, run.tag.id)
        tagSaveFinalizer.onSongsSaved(run.written.toList())
        val message = if (run.updated < run.total) "Updated ${run.updated} of ${run.total} tracks." else null
        _uiState.update { it.copy(isBusy = false, progress = null, message = message) }
        deleteRun = null
    }

    /**
     * Apply's granted recovery: persists the paused file's already-edited copy and removes its row, inside
     * [TagSyncEngine.runExclusive], unless a sync changed the row while the prompt was up (the copy was edited from the
     * old row: it is discarded and the newer row stays pending). Then tallies the file and resumes.
     */
    private fun onApplyRecoveryGranted(run: ApplyRun) {
        val recovery = takeRecovery() ?: return
        viewModelScope.launch {
            val item = run.itemBefore(recovery)
            val outcome = syncEngine.runExclusive { retryApplyFile(item) }
            tallyApplyFile(run, item, outcome)
            runApplyLoop(recovery.resumeIndex)
        }
    }

    /**
     * Apply's declined prompt: the initial one ends the run with nothing written and every row kept; an API 29 recovery
     * decline keeps only that file's row and resumes.
     */
    private fun onApplyConsentDenied(run: ApplyRun) {
        if (_uiState.value.consentRequest != null) {
            applyRun = null
            _uiState.update { it.copy(consentRequest = null, isBusy = false, message = TRACKS_NOT_UPDATED) }
        } else {
            val recovery = takeRecovery() ?: return
            viewModelScope.launch {
                songTagRewriter.declineRecovery(recovery.song)
                tallyApplyFile(run, run.itemBefore(recovery), RewriteOutcome.Failed)
                runApplyLoop(recovery.resumeIndex)
            }
        }
    }

    /**
     * Writes Apply's files from [startIndex] on, one at a time, past any per-file failure, each inside
     * [TagSyncEngine.runExclusive] ([applyFile]). Returns early, without finishing, when a file needs API 29 recovery;
     * [pendingRecovery] then marks where to resume.
     */
    private suspend fun runApplyLoop(startIndex: Int) {
        val run = applyRun ?: return
        var index = startIndex
        while (index < run.items.size) {
            val item = run.items[index]
            val outcome = syncEngine.runExclusive { applyFile(item) }
            if (outcome is RewriteOutcome.NeedsRecovery) {
                pendingRecovery = PausedFile(item.song, resumeIndex = index + 1)
                _uiState.update { it.copy(recoveryRequest = outcome.exception) }
                return
            }
            tallyApplyFile(run, item, outcome)
            index++
        }
        finishApply(run)
    }

    /**
     * One Apply file, run inside [TagSyncEngine.runExclusive] so no sync plans between the file's write and its links'
     * update: the row's diff applied to what the file holds now, against the lists now ([applyTo]), so a tag
     * deleted meanwhile is never written back; then its row removed with the IDs now in the file ([completeRow]). The
     * file is not written, and its row stays pending, when the lists can't be read (a failing table) or a sync changed
     * the row since Apply read it (its diff is stale; the next Apply writes the newer one).
     */
    private suspend fun applyFile(item: ApplyItem): RewriteOutcome {
        val known = resultOrNull { currentListIds() }
        val outcome = if (known == null || !isStillPending(item.update)) {
            RewriteOutcome.Failed
        } else {
            songTagRewriter.rewrite(
                item.song,
                transform = { inFile -> item.update.diff.applyTo(inFile, known) },
                isApi29 = sdkIntProvider() == Build.VERSION_CODES.Q,
            )
        }
        completeRow(item.update, outcome)
        return outcome
    }

    /**
     * [onApplyRecoveryGranted]'s file, inside [TagSyncEngine.runExclusive]: persists the paused copy, removes its row
     * iff the row is still the one read; otherwise discards the copy and keeps the newer row.
     */
    private suspend fun retryApplyFile(item: ApplyItem): RewriteOutcome {
        val outcome = if (isStillPending(item.update)) {
            songTagRewriter.retryAfterRecovery(item.song)
        } else {
            songTagRewriter.declineRecovery(item.song)
            RewriteOutcome.Failed
        }
        completeRow(item.update, outcome)
        return outcome
    }

    /**
     * Removes [update]'s row when its file was written or found already correct (with the IDs now in the file, which
     * become the song's links in the same transaction) or is a format that can't take the field (links untouched); a
     * failed file keeps its row. The removal is the repository's compare-and-swap against the row Apply read, so a
     * newer diff a sync queued meanwhile stays pending. A refusal or a failure leaves the row pending, which is safe:
     * the rewrite is idempotent, so the next Apply finds the file already correct.
     */
    private suspend fun completeRow(update: PendingFileUpdate, outcome: RewriteOutcome) {
        val fileIds = when (outcome) {
            is RewriteOutcome.Written -> outcome.ids
            is RewriteOutcome.Unchanged -> outcome.ids
            RewriteOutcome.CannotWriteFormat -> null
            RewriteOutcome.Failed, is RewriteOutcome.NeedsRecovery -> return
        }
        succeeds { tagSyncRepository.completeFileUpdate(update, fileIds) }
    }

    /** True iff [update]'s row is still the one Apply read; false when a sync changed it or it can't be read. */
    private suspend fun isStillPending(update: PendingFileUpdate): Boolean =
        resultOrNull { tagSyncRepository.isFileUpdatePending(update) } == true

    /** Tallies one finished Apply file (its row already handled by [completeRow]) and republishes the progress. */
    private fun tallyApplyFile(run: ApplyRun, item: ApplyItem, outcome: RewriteOutcome) {
        when (outcome) {
            is RewriteOutcome.Written -> {
                run.written += item.song
                run.updated++
            }
            is RewriteOutcome.Unchanged -> run.updated++
            RewriteOutcome.CannotWriteFormat -> run.cannotWrite++
            RewriteOutcome.Failed -> Unit
            is RewriteOutcome.NeedsRecovery -> error("NeedsRecovery is handled by runApplyLoop")
        }
        run.done++
        _uiState.update { it.copy(progress = BatchProgress(done = run.done, total = run.items.size)) }
    }

    /** Removes the rows of songs no longer in the library, re-indexes the written songs, then reports the result. */
    private suspend fun finishApply(run: ApplyRun) {
        // No file to write or read: the row goes, the song's links (if any are left) stay.
        run.orphans.forEach { succeeds { tagSyncRepository.completeFileUpdate(it, fileIds = null) } }
        tagSaveFinalizer.onSongsSaved(run.written.toList())
        val message = applyResultMessage(updated = run.updated, total = run.items.size, cannotWrite = run.cannotWrite)
        _uiState.update { it.copy(isBusy = false, progress = null, message = message) }
        applyRun = null
    }

    /** The IDs in both custom tag lists now, per kind: the `known` of [applyTo]. */
    private suspend fun currentListIds(): CustomTagIds {
        val lists = customTagRepository.exportLists()
        return CustomTagIds(
            tagIds = lists.tags.mapTo(mutableSetOf(), CustomTag::id),
            subTagIds = lists.subTags.mapTo(mutableSetOf(), CustomTag::id),
        )
    }
}

/** The item of the file [recovery] paused on: the one just before where the loop resumes. */
private fun ApplyRun.itemBefore(recovery: PausedFile): ApplyItem = items[recovery.resumeIndex - 1]

/**
 * Apply's result line, null when every file was updated: "Updated X of N tracks." (the delete's literal plural), plus
 * " M can't be updated (format)." when M files' format can't take the field. N counts the queued songs in the library.
 */
internal fun applyResultMessage(updated: Int, total: Int, cannotWrite: Int): String? {
    if (updated >= total) return null
    val formats = if (cannotWrite > 0) " $cannotWrite can't be updated (format)." else ""
    return "Updated $updated of $total tracks.$formats"
}

/** [kind]'s entries in library order with their track counts; empty when the table fails. */
private fun CustomTagRepository.managedTags(kind: CustomTagKind): Flow<List<ManagedTag>> =
    combine(observeCustomTags(kind), observeLinkCounts(kind)) { tags, counts ->
        tags.map { ManagedTag(tag = it, songCount = counts[it.id] ?: 0) }
    }.catch { emit(emptyList()) }

/** True when [block] completes; false when it throws anything but cancellation. */
private suspend fun succeeds(block: suspend () -> Unit): Boolean = failureOf(block) == null

/** [block]'s result, or null when it throws anything but cancellation (a provider's own exceptions included). */
@Suppress("TooGenericExceptionCaught")
private suspend fun <T : Any> resultOrNull(block: suspend () -> T?): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (ignored: Exception) {
    null
}

/** What [block] threw, anything but cancellation; null when it completes. */
@Suppress("TooGenericExceptionCaught")
private suspend fun failureOf(block: suspend () -> Unit): Exception? = try {
    block()
    null
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    e
}

private const val TAGS_EXPORTED = "Tags exported"
private const val COULD_NOT_EXPORT = "Couldn't export the tags."
private const val COULD_NOT_READ = "Couldn't read that file."
private const val TAGS_IMPORTED = "Tags imported"
private const val TRACKS_NOT_UPDATED = "Tracks not updated. They stay pending."
private const val IMPORTED_SYNC_MAY_REMOVE =
    "Import done, but the next sync may remove tags on the PC. Unpair and pair again to be safe."
private const val LOG_TAG = "ManageTags"

/**
 * The key a screen pushed from Manage tags sets in Manage tags' back-stack entry's `savedStateHandle` to have a
 * one-shot line shown there as its snackbar ("Pair with PC" hands back "Paired with your PC"); the host reads it,
 * clears it and calls [ManageCustomTagsViewModel.showMessage].
 */
const val MANAGE_TAGS_MESSAGE_KEY = "manage_tags_message"

/** One combined reading of tag sync for the ⋮ and the status line. */
private class SyncView(val isPaired: Boolean, val isSyncing: Boolean, val statusLine: String?)
