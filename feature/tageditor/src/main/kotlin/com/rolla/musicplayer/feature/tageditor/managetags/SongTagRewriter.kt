package com.rolla.musicplayer.feature.tageditor.managetags

import android.app.RecoverableSecurityException
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.Song
import com.rolla.musicplayer.core.tagio.RollaTagsFileIo
import com.rolla.musicplayer.core.tagio.canWriteCustomTags
import com.rolla.musicplayer.feature.tageditor.io.SongFileResolver
import com.rolla.musicplayer.feature.tageditor.io.TagEditorIoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** How one song's [SongTagRewriter.rewrite] (or its API 29 retry) ended. */
sealed interface RewriteOutcome {
    /** The transform changed the file's IDs; the edited copy, holding [ids], was persisted over the file. */
    data class Written(val ids: CustomTagIds) : RewriteOutcome

    /** The transform changed nothing: the file is already right (it holds [ids]), and nothing was written. */
    data class Unchanged(val ids: CustomTagIds) : RewriteOutcome

    /** A format [canWriteCustomTags] rejects (M4A, WAV, OGG): nothing read or written. */
    data object CannotWriteFormat : RewriteOutcome

    /** Any failure on the way (the copy, the read, the write or the persist), or a declined or failed recovery. */
    data object Failed : RewriteOutcome

    /**
     * API 29 refused the persist. The already-edited copy is kept: show [exception]'s prompt, then call
     * [SongTagRewriter.retryAfterRecovery] (granted) or [SongTagRewriter.declineRecovery] (declined).
     */
    class NeedsRecovery(val exception: RecoverableSecurityException) : RewriteOutcome
}

/**
 * The per-song rewrite run of `ROLLA_TAGS` that Manage tags' delete (and the synced tag changes' Apply) share, modelled
 * on `SelectionArtworkViewModel`'s attempt: an editable copy ([SongFileResolver.createEditableCopy]); a format
 * [canWriteCustomTags] rejects is not read; otherwise the copy's field is read fresh, the caller's transform is applied
 * to it, and only when the result differs is it written ([RollaTagsFileIo.writeCustomTagIds], every other ID and field
 * kept) and the copy persisted over the file. The copy is always deleted, except while an API 29 recovery is pending.
 *
 * It holds the copy in flight (and the one paused for recovery) so a teardown can delete it ([discardCopyInFlight]),
 * so one instance serves one caller, one song at a time, on one thread (the ViewModel's main thread). No write
 * permission is asked here: callers obtain consent before [rewrite].
 */
class SongTagRewriter @Inject constructor(
    private val songFileResolver: SongFileResolver,
    private val rollaTagsFileIo: RollaTagsFileIo,
    @TagEditorIoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    /** The copy that exists right now: tracked the instant it is created, cleared once it is deleted. */
    private var copyInFlight: File? = null

    /** The song whose already-edited copy ([copyInFlight]) waits on an API 29 recovery prompt. */
    private var pausedSong: Song? = null

    /** The IDs written into the copy in flight: what [retryAfterRecovery] reports once it persists that copy. */
    private var copyIds: CustomTagIds? = null

    /**
     * One song: copy, read the file's IDs, apply [transform], write and persist only if they changed. Deletes the copy,
     * except on [RewriteOutcome.NeedsRecovery] (only when [isApi29]). Cancellation propagates, leaving the copy to
     * [discardCopyInFlight].
     */
    suspend fun rewrite(song: Song, transform: (CustomTagIds) -> CustomTagIds, isApi29: Boolean): RewriteOutcome {
        pausedSong?.let { declineRecovery(it) }
        val outcome = attempt(song, transform, isApi29)
        if (outcome is RewriteOutcome.NeedsRecovery) pausedSong = song else deleteCopy()
        return outcome
    }

    /**
     * API 29, the recovery prompt granted: persists [song]'s already-edited copy, then deletes it.
     * [RewriteOutcome.Written] reports the IDs the copy holds.
     */
    suspend fun retryAfterRecovery(song: Song): RewriteOutcome {
        val copy = copyInFlight
        val ids = copyIds
        if (pausedSong != song || copy == null || ids == null) return RewriteOutcome.Failed
        pausedSong = null
        val outcome = if (retryPersist(song, copy)) RewriteOutcome.Written(ids) else RewriteOutcome.Failed
        deleteCopy()
        return outcome
    }

    /** API 29, the recovery prompt declined: deletes [song]'s paused copy; nothing is written. */
    suspend fun declineRecovery(song: Song) {
        if (pausedSong != song) return
        pausedSong = null
        deleteCopy()
    }

    /** Teardown (`onCleared`, whose scope is already cancelled): deletes the copy still held, synchronously. */
    fun discardCopyInFlight() {
        copyInFlight?.delete()
        copyInFlight = null
        copyIds = null
        pausedSong = null
    }

    /**
     * One song's copy, rewrite and persist. The copy is tracked the instant it exists. One try/catch covers every step;
     * `RecoverableSecurityException` (API 29+) is caught unconditionally, which is unreachable below API 29 (see
     * TagEditorViewModel.persistAndFinish).
     */
    @Suppress("NewApi", "TooGenericExceptionCaught")
    private suspend fun attempt(
        song: Song,
        transform: (CustomTagIds) -> CustomTagIds,
        isApi29: Boolean,
    ): RewriteOutcome {
        var copy: File? = null
        return try {
            val created = songFileResolver.createEditableCopy(song).also { copyInFlight = it }
            copy = created
            if (canWriteCustomTags(created.extension)) {
                val rewritten = rewriteIds(created, transform)
                if (rewritten.changed) {
                    copyIds = rewritten.ids
                    songFileResolver.persistEditedCopy(song, created)
                    RewriteOutcome.Written(rewritten.ids)
                } else {
                    RewriteOutcome.Unchanged(rewritten.ids)
                }
            } else {
                RewriteOutcome.CannotWriteFormat
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RecoverableSecurityException) {
            if (isApi29 && copy != null) RewriteOutcome.NeedsRecovery(e) else RewriteOutcome.Failed
        } catch (ignored: Exception) {
            RewriteOutcome.Failed
        }
    }

    /**
     * Rewrites [copy]'s `ROLLA_TAGS` field with [transform] of what it holds now, writing nothing when the transform
     * changes nothing. Returns the IDs the copy holds afterwards. Throws what [RollaTagsFileIo] throws.
     */
    private suspend fun rewriteIds(copy: File, transform: (CustomTagIds) -> CustomTagIds): Rewritten =
        withContext(ioDispatcher) {
            val inFile = rollaTagsFileIo.read(copy).customTagIds
            val rewritten = transform(inFile)
            if (rewritten != inFile) rollaTagsFileIo.writeCustomTagIds(copy, rewritten)
            Rewritten(ids = rewritten, changed = rewritten != inFile)
        }

    /** What [rewriteIds] left in the copy: its [ids], and whether they [changed] (and were written). */
    private class Rewritten(val ids: CustomTagIds, val changed: Boolean)

    /** Retries only the persist step for a copy that is already edited (API 29 recovery). */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun retryPersist(song: Song, copy: File): Boolean = try {
        songFileResolver.persistEditedCopy(song, copy)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        false
    }

    /** Deletes the copy in flight, if any, through the resolver. */
    private suspend fun deleteCopy() {
        val copy = copyInFlight ?: return
        songFileResolver.deleteEditableCopy(copy)
        if (copyInFlight == copy) {
            copyInFlight = null
            copyIds = null
        }
    }
}
