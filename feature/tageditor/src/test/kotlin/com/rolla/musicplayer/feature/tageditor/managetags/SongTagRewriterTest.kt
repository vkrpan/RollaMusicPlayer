package com.rolla.musicplayer.feature.tageditor.managetags

import android.app.RecoverableSecurityException
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.Song
import com.rolla.musicplayer.core.tagio.RollaTagsFileIo
import com.rolla.musicplayer.core.tagio.RollaTagsJson
import com.rolla.musicplayer.core.testing.audio.AudioFixtures
import com.rolla.musicplayer.core.testing.audio.M4aFixture
import com.rolla.musicplayer.feature.tageditor.io.SongFileResolver
import com.rolla.musicplayer.feature.tageditor.minusId
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * Unit tests for [SongTagRewriter], the per-song rewrite run Manage tags' delete and Apply use.
 *
 * As in `ManageCustomTagsViewModelTest`: each song's file is a real MP3 or M4A fixture in a temporary folder
 * ([originals]); the mocked [SongFileResolver] copies it into [cacheDir] as the editable copy, persists by copying the
 * copy back over it, and deletes copies for real, so a test sees the file as it is on disk and any copy left behind.
 * The `ROLLA_TAGS` field is read and written by a spy on the real [RollaTagsFileIo].
 */
class SongTagRewriterTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val songFileResolver: SongFileResolver = mockk()
    private val rollaTagsFileIo: RollaTagsFileIo = spyk(RollaTagsFileIo())
    private val originals = mutableMapOf<String, File>()
    private val cacheDir: File by lazy { folder.newFolder("cache") }

    @Before
    fun stubResolver() {
        coEvery { songFileResolver.createEditableCopy(any()) } coAnswers {
            val song = firstArg<Song>()
            val original = originals.getValue(song.id)
            original.copyTo(File(cacheDir, "${song.id}_edit.${original.extension}"))
        }
        coEvery { songFileResolver.persistEditedCopy(any(), any()) } coAnswers {
            secondArg<File>().copyTo(originals.getValue(firstArg<Song>().id), overwrite = true)
            Unit
        }
        coEvery { songFileResolver.deleteEditableCopy(any()) } coAnswers {
            firstArg<File>().delete()
            Unit
        }
    }

    private fun TestScope.newRewriter() =
        SongTagRewriter(songFileResolver, rollaTagsFileIo, StandardTestDispatcher(testScheduler))

    private fun tagIds(vararg ids: Long) = CustomTagIds(tagIds = ids.toSet(), subTagIds = emptySet())

    private fun mp3Carrying(ids: CustomTagIds): ByteArray {
        val file = File.createTempFile("fixture", ".mp3", folder.root).apply { writeBytes(AudioFixtures.mp3Bytes()) }
        if (!ids.isEmpty) RollaTagsFileIo().writeCustomTagIds(file, ids)
        return file.readBytes()
    }

    private fun m4aCarrying(ids: CustomTagIds): ByteArray {
        val atom = M4aFixture.FreeformAtom("com.apple.iTunes", RollaTagsJson.FIELD_NAME, RollaTagsJson.encode(ids))
        return M4aFixture.bytes(freeformAtoms = listOf(atom))
    }

    private fun song(id: String, bytes: ByteArray, extension: String = "mp3"): Song {
        originals[id] = File(folder.root, "$id.$extension").apply { writeBytes(bytes) }
        return Song(
            id = id,
            title = "Title $id",
            artist = "Artist",
            album = "Album",
            albumId = 1L,
            durationMs = 200_000L,
            trackNumber = 1,
            year = 2020,
            contentUri = "content://media/external/audio/media/$id",
            artworkUri = "rolla-artwork://song/$id?v=1000",
        )
    }

    private fun idsOnDisk(songId: String): CustomTagIds =
        RollaTagsFileIo().read(originals.getValue(songId)).customTagIds

    private fun copiesLeft(): List<String> = cacheDir.list().orEmpty().toList()

    /** A persist refusal: while [refusing], every persist of its song throws [exception]. */
    private class Refusal(val exception: RecoverableSecurityException) {
        var refusing = true
    }

    /** Makes [song]'s persists throw a [RecoverableSecurityException] (API 29) while the returned refusal holds. */
    private fun refusePersist(song: Song): Refusal {
        val refusal = Refusal(mockk())
        coEvery { songFileResolver.persistEditedCopy(song, any()) } coAnswers {
            if (refusal.refusing) throw refusal.exception
            secondArg<File>().copyTo(originals.getValue(song.id), overwrite = true)
            Unit
        }
        return refusal
    }

    // The transform receives what the file holds at write time (not what Room says); its result is what lands and what
    // the outcome reports (Apply stores it as the song's links). Mutation: report the IDs read → RED.
    @Test
    fun rewrite_appliesTransformToTheFreshRead() = runTest {
        val song = song("1", mp3Carrying(CustomTagIds(tagIds = setOf(2L, 99L), subTagIds = setOf(3L))))
        val seen = mutableListOf<CustomTagIds>()

        val outcome = newRewriter().rewrite(song, { inFile ->
            seen += inFile
            inFile.minusId(CustomTagKind.TAG, 2L)
        }, isApi29 = false)

        assertEquals(RewriteOutcome.Written(CustomTagIds(tagIds = setOf(99L), subTagIds = setOf(3L))), outcome)
        assertEquals(listOf(CustomTagIds(tagIds = setOf(2L, 99L), subTagIds = setOf(3L))), seen)
        assertEquals(CustomTagIds(tagIds = setOf(99L), subTagIds = setOf(3L)), idsOnDisk("1"))
        coVerify(exactly = 1) { songFileResolver.persistEditedCopy(song, any()) }
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // A transform that changes nothing writes nothing: no field rewrite, no persist; the copy is still deleted.
    @Test
    fun rewrite_unchanged_persistsNothing() = runTest {
        val bytes = mp3Carrying(tagIds(5L))
        val song = song("1", bytes)

        val outcome = newRewriter().rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = false)

        assertEquals(RewriteOutcome.Unchanged(tagIds(5L)), outcome)
        verify(exactly = 0) { rollaTagsFileIo.writeCustomTagIds(any(), any()) }
        coVerify(exactly = 0) { songFileResolver.persistEditedCopy(any(), any()) }
        assertArrayEquals(bytes, originals.getValue("1").readBytes())
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // An M4A (read, never written) is refused before its field is read: no transform, no write, no persist.
    @Test
    fun rewrite_m4a_cannotWriteFormatWithoutWriting() = runTest {
        val bytes = m4aCarrying(tagIds(2L))
        val song = song("1", bytes, extension = "m4a")
        var transformed = false

        val outcome = newRewriter().rewrite(song, {
            transformed = true
            CustomTagIds.EMPTY
        }, isApi29 = false)

        assertSame(RewriteOutcome.CannotWriteFormat, outcome)
        assertFalse(transformed)
        verify(exactly = 0) { rollaTagsFileIo.writeCustomTagIds(any(), any()) }
        coVerify(exactly = 0) { songFileResolver.persistEditedCopy(any(), any()) }
        assertArrayEquals(bytes, originals.getValue("1").readBytes())
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // Any failure on the way (here the field write) is Failed, the file is untouched and the copy is deleted.
    @Test
    fun rewrite_exception_failedAndCopyDeleted() = runTest {
        val bytes = mp3Carrying(tagIds(2L))
        val song = song("1", bytes)
        every { rollaTagsFileIo.writeCustomTagIds(any(), any()) } throws IOException("disk full")

        val outcome = newRewriter().rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = false)

        assertSame(RewriteOutcome.Failed, outcome)
        assertArrayEquals(bytes, originals.getValue("1").readBytes())
        coVerify(exactly = 1) { songFileResolver.deleteEditableCopy(any()) }
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // A copy that could not even be made is Failed, with nothing to delete.
    @Test
    fun rewrite_copyFails_failedWithNothingToDelete() = runTest {
        val song = song("1", mp3Carrying(tagIds(2L)))
        coEvery { songFileResolver.createEditableCopy(song) } throws IOException("gone")

        val outcome = newRewriter().rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = false)

        assertSame(RewriteOutcome.Failed, outcome)
        coVerify(exactly = 0) { songFileResolver.deleteEditableCopy(any()) }
    }

    // Cancellation is never turned into an outcome: it propagates to the caller.
    @Test
    fun rewrite_cancellation_rethrown() = runTest {
        val song = song("1", mp3Carrying(tagIds(2L)))
        coEvery { songFileResolver.persistEditedCopy(song, any()) } throws CancellationException("left the screen")

        try {
            newRewriter().rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = false)
            fail("cancellation was swallowed")
        } catch (expected: CancellationException) {
            assertEquals("left the screen", expected.message)
        }
    }

    // Cancellation leaves the copy tracked, so the teardown's discardCopyInFlight still deletes it. Mutation: forget
    // the copy (copyInFlight = null) before rethrowing → the discard finds nothing and the copy stays → RED.
    @Test
    fun rewrite_cancellation_leavesTheCopyForDiscard() = runTest {
        val song = song("1", mp3Carrying(tagIds(2L)))
        coEvery { songFileResolver.persistEditedCopy(song, any()) } throws CancellationException("left the screen")
        val rewriter = newRewriter()

        try {
            rewriter.rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = false)
            fail("cancellation was swallowed")
        } catch (expected: CancellationException) {
            assertEquals("the copy is still there for the teardown", 1, copiesLeft().size)
        }
        rewriter.discardCopyInFlight()

        assertEquals(emptyList<String>(), copiesLeft())
        assertEquals(tagIds(2L), idsOnDisk("1"))
    }

    // A recovery still pending when the next song is rewritten is declined first: its copy is deleted, its file stays
    // as it was, and it can no longer be retried. Mutation: drop the guard in rewrite → the paused copy leaks → RED.
    @Test
    fun rewrite_whileARecoveryIsPending_declinesIt() = runTest {
        val first = song("1", mp3Carrying(tagIds(2L)))
        val second = song("2", mp3Carrying(tagIds(2L)))
        refusePersist(first)
        val rewriter = newRewriter()
        val paused = rewriter.rewrite(first, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = true)
        assertTrue(paused is RewriteOutcome.NeedsRecovery)

        val outcome = rewriter.rewrite(second, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = true)

        assertEquals(RewriteOutcome.Written(CustomTagIds.EMPTY), outcome)
        assertEquals(CustomTagIds.EMPTY, idsOnDisk("2"))
        assertEquals("the paused song's file is untouched", tagIds(2L), idsOnDisk("1"))
        assertEquals("the paused copy is deleted", emptyList<String>(), copiesLeft())
        assertSame(RewriteOutcome.Failed, rewriter.retryAfterRecovery(first))
    }

    // A persist the platform refuses outside API 29 is a plain failure, its copy deleted.
    @Test
    fun rewrite_recoverableRefusalBelowApi29Path_failedAndCopyDeleted() = runTest {
        val song = song("1", mp3Carrying(tagIds(2L)))
        refusePersist(song)

        val outcome = newRewriter().rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = false)

        assertSame(RewriteOutcome.Failed, outcome)
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // API 29: a refused persist keeps the already-edited copy; the retry persists only that copy, deletes it, reports
    // the IDs the copy holds. Mutation: forget the paused IDs (report EMPTY) → RED.
    @Test
    fun rewrite_api29Refusal_needsRecoveryThenRetryPersistsTheEditedCopy() = runTest {
        val song = song("1", mp3Carrying(tagIds(2L, 5L)))
        val refusal = refusePersist(song)
        val rewriter = newRewriter()

        val outcome = rewriter.rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = true)

        assertTrue(outcome is RewriteOutcome.NeedsRecovery)
        assertSame(refusal.exception, (outcome as RewriteOutcome.NeedsRecovery).exception)
        assertEquals(tagIds(2L, 5L), idsOnDisk("1"))
        val paused = copiesLeft().single()
        assertEquals(tagIds(5L), RollaTagsFileIo().read(File(cacheDir, paused)).customTagIds)

        refusal.refusing = false
        assertEquals(RewriteOutcome.Written(tagIds(5L)), rewriter.retryAfterRecovery(song))

        assertEquals(tagIds(5L), idsOnDisk("1"))
        verify(exactly = 1) { rollaTagsFileIo.writeCustomTagIds(any(), any()) }
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // API 29: a retry that fails again is Failed, and its copy is deleted.
    @Test
    fun retryAfterRecovery_failsAgain_failedAndCopyDeleted() = runTest {
        val song = song("1", mp3Carrying(tagIds(2L)))
        refusePersist(song)
        val rewriter = newRewriter()
        rewriter.rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = true)

        assertSame(RewriteOutcome.Failed, rewriter.retryAfterRecovery(song))

        assertEquals(tagIds(2L), idsOnDisk("1"))
        assertEquals(emptyList<String>(), copiesLeft())
    }

    // API 29: a declined recovery prompt deletes the paused copy and writes nothing.
    @Test
    fun declineRecovery_deletesThePausedCopy() = runTest {
        val song = song("1", mp3Carrying(tagIds(2L)))
        refusePersist(song)
        val rewriter = newRewriter()
        rewriter.rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = true)

        rewriter.declineRecovery(song)

        assertEquals(tagIds(2L), idsOnDisk("1"))
        assertEquals(emptyList<String>(), copiesLeft())
        assertSame(RewriteOutcome.Failed, rewriter.retryAfterRecovery(song))
    }

    // Teardown (the ViewModel's onCleared) deletes a copy still held, here one paused for recovery, synchronously.
    @Test
    fun discardCopyInFlight_deletesThePausedCopy() = runTest {
        val song = song("1", mp3Carrying(tagIds(2L)))
        refusePersist(song)
        val rewriter = newRewriter()
        rewriter.rewrite(song, { it.minusId(CustomTagKind.TAG, 2L) }, isApi29 = true)

        rewriter.discardCopyInFlight()

        assertEquals(emptyList<String>(), copiesLeft())
    }
}
