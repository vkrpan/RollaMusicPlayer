package com.rolla.musicplayer.core.sync.pairing

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rolla.musicplayer.core.sync.api.SyncEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/**
 * The pairing file (tag sync phase A, Task 5). Robolectric because `androidx.core.util.AtomicFile` logs through
 * `android.util.Log`. Test values only: the host is a reserved `.test` name and the fingerprint a made-up pattern.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SyncPairingStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val token = "tok-SECRET-0123456789"
    private val host = "yps-host.test"
    private val fingerprint = "0123456789abcdef".repeat(4)

    private val pairing = SyncPairing(
        host = host,
        port = 47321,
        fingerprint = fingerprint,
        clientId = "client-1",
        token = token,
        deviceName = "Rolla phone",
    )

    private val file: File get() = File(folder.root, "tag-sync-pairing.json")

    private fun TestScope.store() = SyncPairingStore(file, StandardTestDispatcher(testScheduler))

    /** The saved JSON with [key] set to [value] (or removed when [value] is null), written as the whole file. */
    private fun writeSavedWith(key: String, value: JsonPrimitive?) {
        val saved = Json.parseToJsonElement(validJson()) as JsonObject
        val changed = JsonObject(if (value == null) saved - key else saved + (key to value))
        file.writeText(changed.toString())
    }

    private fun validJson(): String = buildJsonObject {
        put("version", 1)
        put("host", host)
        put("port", 47321)
        put("fingerprint", fingerprint)
        put("clientId", "client-1")
        put("token", token)
        put("deviceName", "Rolla phone")
    }.toString()

    // --- round trip ---

    // Mutation: drop AtomicFile.finishWrite (the .new file is never moved into place) → load is null.
    @Test
    fun saveThenLoad_isTheSamePairing() = runTest {
        val store = store()
        store.save(pairing)
        assertEquals(pairing, store.load())
    }

    @Test
    fun load_handWrittenValidFile_isThePairing() = runTest {
        file.writeText(validJson())
        assertEquals(pairing, store().load())
    }

    private val second = pairing.copy(port = 47322, clientId = "client-2", token = "tok-OTHER-9876543210")

    /** True when [store] throws IOException saving [candidate]. (runBlocking would deadlock on the test dispatcher.) */
    private suspend fun saveFails(store: SyncPairingStore, candidate: SyncPairing): Boolean = try {
        store.save(candidate)
        false
    } catch (_: IOException) {
        true
    }

    /** Whether this JVM's File.renameTo replaces an existing file (Android and Linux: yes; Windows: no). */
    private fun renameReplaces(): Boolean {
        val probe = TemporaryFolder().apply { create() }
        try {
            val from = probe.newFile("from").apply { writeText("new") }
            val to = probe.newFile("to").apply { writeText("old") }
            return from.renameTo(to) && to.readText() == "new"
        } finally {
            probe.delete()
        }
    }

    // Holds on every host: a save over a pairing either replaces it, or throws and leaves the first one whole. The
    // replace itself runs on the device (SyncPairingStoreDeviceTest); a Windows JVM cannot rename over a file.
    // Mutations: skip the read-back (save "succeeds", the first stays) → RED; delete the old file before throwing
    // → RED.
    @Test
    fun saveTwice_replacesOrThrowsAndKeepsTheFirst() = runTest {
        val store = store()
        store.save(pairing)
        val replaced = try {
            store.save(second)
            true
        } catch (_: IOException) {
            false
        }
        // Listed before load(): AtomicFile.openRead itself deletes a stale new file next to an existing one.
        assertEquals("no companion file is left", listOf(file.name), folder.root.list()!!.toList())
        assertEquals(if (replaced) second else pairing, store.load())
        if (replaced) assertFalse("the first token is gone from the file", file.readText().contains(token))
    }

    // Where a rename cannot replace a file, save must fail rather than take a non-atomic path (delete, then rename).
    // Mutation: re-add the delete-and-rewrite fallback → the save succeeds → RED. Skipped where rename replaces.
    @Test
    fun saveTwice_whereRenameCannotReplace_throwsAndKeepsTheFirst() = runTest {
        assumeFalse("this JVM's rename replaces files", renameReplaces())
        val store = store()
        store.save(pairing)
        assertTrue("the save fails", saveFails(store, second))
        assertEquals(pairing, store.load())
    }

    // The write fails half-way: save throws, the first pairing stays and AtomicFile's new file is gone.
    // Mutation: drop failWrite → the .new file (holding the new token) stays → RED.
    @Test
    fun save_writeFailsHalfWay_throwsKeepsTheFirstAndLeavesNoCompanion() = runTest {
        store().save(pairing)
        val failing = SyncPairingStore(file, StandardTestDispatcher(testScheduler)) { out, bytes ->
            out.write(bytes, 0, bytes.size / 2)
            throw IOException("disk full")
        }
        assertTrue("the save fails", saveFails(failing, second))
        // Listed before load(): AtomicFile.openRead itself deletes a stale new file next to an existing one.
        assertEquals(listOf(file.name), folder.root.list()!!.toList())
        assertEquals(pairing, store().load())
    }

    // The file holds one compact JSON object and nothing else: no second line, no leftover .new or .bak copy.
    @Test
    fun savedFile_isOneJsonObjectAndTheOnlyFile() = runTest {
        store().save(pairing)
        val text = file.readText(Charsets.UTF_8)
        assertFalse("one line", text.contains('\n'))
        assertEquals(Json.parseToJsonElement(validJson()), Json.parseToJsonElement(text))
        assertEquals(1, Regex(Regex.escape(token)).findAll(text).count())
        assertEquals(listOf(file.name), folder.root.list()!!.toList())
    }

    @Test
    fun save_createsAMissingParentFolder() = runTest {
        val nested = File(folder.root, "a/b/tag-sync-pairing.json")
        val store = SyncPairingStore(nested, StandardTestDispatcher(testScheduler))
        store.save(pairing)
        assertEquals(pairing, store.load())
    }

    // The parent path is a plain file, so the folder cannot be made: the save throws and says nothing secret.
    @Test
    fun save_unwritablePlace_throwsIoExceptionWithoutTheSecrets() = runTest {
        val blocker = folder.newFile("blocker")
        val store = SyncPairingStore(File(blocker, "tag-sync-pairing.json"), StandardTestDispatcher(testScheduler))
        val error = try {
            store.save(pairing)
            null
        } catch (e: IOException) {
            e
        }
        assertNotNull("the save fails", error)
        val message = error.toString()
        assertFalse(message.contains(token))
        assertFalse(message.contains(host))
        assertFalse(message.contains(fingerprint))
    }

    // Concurrent saves are serialised: each one succeeds or throws IOException (a host whose rename cannot replace a
    // file), and the file ends up as one of the successful saves, whole.
    @Test
    fun concurrentSaves_leaveOneWholePairing() = runTest {
        val store = SyncPairingStore(file, Dispatchers.IO)
        val pairings = (1..20).map { pairing.copy(clientId = "client-$it") }
        val saved = pairings.map { candidate ->
            async(Dispatchers.IO) {
                try {
                    store.save(candidate)
                    candidate
                } catch (_: IOException) {
                    null
                }
            }
        }.awaitAll().filterNotNull()
        assertTrue("at least the first save succeeds", saved.isNotEmpty())
        assertEquals(listOf(file.name), folder.root.list()!!.toList())
        assertTrue(store.load() in saved)
    }

    // --- load: anything but a valid file is null ---

    @Test
    fun load_missingFile_isNull() = runTest {
        assertNull(store().load())
    }

    @Test
    fun load_emptyObject_isNull() = runTest {
        file.writeText("{}")
        assertNull(store().load())
    }

    @Test
    fun load_emptyFile_isNull() = runTest {
        file.writeText("")
        assertNull(store().load())
    }

    @Test
    fun load_truncatedJson_isNull() = runTest {
        file.writeText(validJson().dropLast(10))
        assertNull(store().load())
    }

    @Test
    fun load_notJsonBytes_isNull() = runTest {
        file.writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x7B))
        assertNull(store().load())
    }

    @Test
    fun load_jsonArray_isNull() = runTest {
        file.writeText("[${validJson()}]")
        assertNull(store().load())
    }

    // Mutation: build the pairing without catching IllegalArgumentException → load throws instead of null.
    @Test
    fun load_fingerprintOf63Characters_isNull() = runTest {
        writeSavedWith("fingerprint", JsonPrimitive(fingerprint.dropLast(1)))
        assertNull(store().load())
    }

    @Test
    fun load_uppercaseOrColonFingerprint_isNull() = runTest {
        writeSavedWith("fingerprint", JsonPrimitive(fingerprint.uppercase()))
        assertNull(store().load())
        writeSavedWith("fingerprint", JsonPrimitive(fingerprint.chunked(2).joinToString(":")))
        assertNull(store().load())
    }

    @Test
    fun load_portZero_isNull() = runTest {
        writeSavedWith("port", JsonPrimitive(0))
        assertNull(store().load())
    }

    @Test
    fun load_port65536_isNull() = runTest {
        writeSavedWith("port", JsonPrimitive(65_536))
        assertNull(store().load())
    }

    // 2^32 + 47321 truncates to 47321 as an Int. Mutation: convert with toInt() before the range check → RED.
    @Test
    fun load_portBeyondInt_isNull() = runTest {
        writeSavedWith("port", JsonPrimitive(4_294_967_296L + 47_321L))
        assertNull(store().load())
    }

    @Test
    fun load_portAsString_isNull() = runTest {
        writeSavedWith("port", JsonPrimitive("47321"))
        assertNull(store().load())
    }

    @Test
    fun load_otherVersion_isNull() = runTest {
        writeSavedWith("version", JsonPrimitive(2))
        assertNull(store().load())
        writeSavedWith("version", null)
        assertNull(store().load())
    }

    @Test
    fun load_missingOrBlankFields_isNull() = runTest {
        for (key in listOf("host", "port", "fingerprint", "clientId", "token", "deviceName")) {
            writeSavedWith(key, null)
            assertNull("without $key", store().load())
        }
        for (key in listOf("host", "clientId", "token", "deviceName")) {
            writeSavedWith(key, JsonPrimitive(""))
            assertNull("with an empty $key", store().load())
        }
    }

    @Test
    fun load_tokenThatIsNotHeaderSafe_isNull() = runTest {
        writeSavedWith("token", JsonPrimitive("tok with space"))
        assertNull(store().load())
    }

    @Test
    fun load_invalidDeviceName_isNull() = runTest {
        writeSavedWith("deviceName", JsonPrimitive("a".repeat(65)))
        assertNull(store().load())
        writeSavedWith("deviceName", JsonPrimitive("Rolla\nphone"))
        assertNull(store().load())
    }

    // --- clear ---

    @Test
    fun clearThenLoad_isNull() = runTest {
        val store = store()
        store.save(pairing)
        store.clear()
        assertNull(store.load())
        assertFalse(file.exists())
    }

    @Test
    fun clear_withoutAFile_doesNothing() = runTest {
        store().clear()
        assertNull(store().load())
    }

    // --- SyncPairing ---

    @Test
    fun endpoint_isHostPortAndFingerprint() {
        assertEquals(SyncEndpoint(host, 47321, fingerprint), pairing.endpoint)
    }

    // Mutation: the data class's generated toString → RED here and in the two tests below.
    @Test
    fun toString_doesNotContainTheToken() {
        assertFalse(pairing.toString().contains(token))
    }

    @Test
    fun toString_doesNotContainTheHost() {
        assertFalse(pairing.toString().contains(host))
    }

    @Test
    fun toString_doesNotContainTheFingerprint() {
        assertFalse(pairing.toString().contains(fingerprint))
    }

    @Test
    fun invalidPairing_throwsWithoutTheValues() {
        val badToken = "tok bad-SECRET"
        val error = assertThrows(IllegalArgumentException::class.java) { pairing.copy(token = badToken) }
        assertFalse(error.message.orEmpty().contains(badToken))
        assertThrows(IllegalArgumentException::class.java) { pairing.copy(clientId = "") }
        assertThrows(IllegalArgumentException::class.java) { pairing.copy(deviceName = "") }
        assertThrows(IllegalArgumentException::class.java) { pairing.copy(port = 0) }
        val badFingerprint = fingerprint.dropLast(1)
        val fingerprintError =
            assertThrows(IllegalArgumentException::class.java) { pairing.copy(fingerprint = badFingerprint) }
        assertFalse(fingerprintError.message.orEmpty().contains(badFingerprint))
    }
}
