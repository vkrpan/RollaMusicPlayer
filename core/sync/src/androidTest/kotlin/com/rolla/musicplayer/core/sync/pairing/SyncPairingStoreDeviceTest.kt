package com.rolla.musicplayer.core.sync.pairing

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * The pairing store on the phone's own file system (tag sync phase A, Task 5 fix 1): there `AtomicFile`'s rename
 * replaces the old file, the path the JVM tests on Windows cannot take. The file sits in the test APK's
 * `noBackupFilesDir` under a unique name and is deleted afterwards. Sample values only: a reserved `.test` host and a
 * made-up fingerprint.
 */
@RunWith(AndroidJUnit4::class)
class SyncPairingStoreDeviceTest {

    private lateinit var file: File
    private lateinit var store: SyncPairingStore

    private val first = SyncPairing(
        host = "yps-host.test",
        port = 47321,
        fingerprint = "0123456789abcdef".repeat(4),
        clientId = "client-1",
        token = "tok-SAMPLE-0123456789",
        deviceName = "Rolla phone",
    )
    private val second = first.copy(port = 47322, clientId = "client-2", token = "tok-OTHER-9876543210")

    @Before
    fun createStore() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        file = File(context.noBackupFilesDir, "tag-sync-pairing-test-${UUID.randomUUID()}.json")
        store = SyncPairingStore(file, Dispatchers.IO)
    }

    @After
    fun deleteFiles() {
        runBlocking { store.clear() }
        file.parentFile?.listFiles { candidate -> candidate.name.startsWith(file.name) }?.forEach { it.delete() }
    }

    @Test
    fun saveTwice_loadsExactlyTheSecond() = runBlocking {
        store.save(first)
        store.save(second)
        // Listed before load(): AtomicFile.openRead itself deletes a stale new file next to an existing one.
        val files = file.parentFile!!.list()!!.filter { it.startsWith(file.name) }
        assertEquals("only the pairing file, no companion", listOf(file.name), files)
        assertFalse("the first token is gone from the file", file.readText().contains(first.token))
        assertEquals(second, store.load())
    }

    @Test
    fun corruptFile_loadsAsNull() = runBlocking {
        store.save(first)
        file.writeText("{\"version\":1,\"host\":")
        assertNull(store.load())
    }
}
