package com.rolla.musicplayer.core.sync.pairing

import androidx.core.util.AtomicFile
import com.rolla.musicplayer.core.sync.long
import com.rolla.musicplayer.core.sync.parseJsonObject
import com.rolla.musicplayer.core.sync.string
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Where this phone's one [SyncPairing] is kept. [SyncPairingStore] is the real store (Hilt binds it); the
 * engine's tests use a fake.
 */
interface PairingStore {

    /** The saved pairing, or null when there is none. Never throws for the stored state. */
    suspend fun load(): SyncPairing?

    /**
     * Replaces the saved pairing with [pairing] atomically. Throws [IOException] when it could not be saved; the
     * previous pairing (if any) is then kept.
     */
    suspend fun save(pairing: SyncPairing)

    /** Deletes the saved pairing; nothing happens when there is none. */
    suspend fun clear()
}

/**
 * Keeps this phone's [SyncPairing] in one JSON file (in the app, `noBackupFilesDir/tag-sync-pairing.json`, so the
 * token never leaves the phone in a backup):
 * `{"version":1,"host":"…","port":47321,"fingerprint":"…","clientId":"…","token":"…","deviceName":"…"}`.
 *
 * The file is the only place the token is written. Nothing here logs, and no exception carries the token, the host,
 * the fingerprint or the file's content. File IO runs on [dispatcher]; one store's operations run one at a time.
 */
class SyncPairingStore internal constructor(
    private val file: File,
    private val dispatcher: CoroutineDispatcher,
    // Test seam: how the bytes reach AtomicFile's new file, so a test can make the write fail half-way.
    private val writeBytes: (FileOutputStream, ByteArray) -> Unit,
) : PairingStore {

    constructor(file: File, dispatcher: CoroutineDispatcher) :
        this(file, dispatcher, { out, bytes -> out.write(bytes) })

    private val mutex = Mutex()

    /**
     * The saved pairing, or null when there is none: the file is missing or unreadable, is not one JSON object of
     * [VERSION], misses a field or has one of another JSON type, or holds a pairing that breaks [SyncPairing]'s rules
     * (the fingerprint as saved, already normalised). Never throws for the file's state.
     */
    override suspend fun load(): SyncPairing? = withContext(dispatcher) {
        mutex.withLock {
            val bytes = try {
                AtomicFile(file).readFully()
            } catch (_: IOException) {
                null
            }
            bytes?.let { decode(it.toString(Charsets.UTF_8)) }
        }
    }

    /**
     * Replaces the saved pairing with [pairing] atomically ([AtomicFile]): the new pairing is written to a companion
     * file, then moved over the old one in one rename, so a reader sees the old file or the new one, never a part.
     * Creates the folder when missing. Throws [IOException] when the write fails or reading the file back does not
     * show [pairing]. A failure never deletes or truncates the saved file: when the write or the rename failed, the
     * previous pairing (if any) stays, and the companion file holding the new one is deleted.
     */
    override suspend fun save(pairing: SyncPairing) {
        val bytes = encode(pairing).toByteArray(Charsets.UTF_8)
        withContext(dispatcher) {
            mutex.withLock {
                writeAtomically(bytes)
                // AtomicFile only logs when it cannot move the new file into place, so the result is read back.
                // Nothing is deleted then but the stranded new file, which holds the new token.
                if (!fileHolds(bytes)) {
                    File(file.path + NEW_FILE_SUFFIX).delete()
                    throw IOException("The pairing file could not be replaced")
                }
            }
        }
    }

    /** Deletes the saved pairing; nothing happens when there is none. */
    override suspend fun clear() {
        withContext(dispatcher) {
            mutex.withLock { AtomicFile(file).delete() }
        }
    }

    /** Writes [bytes] to AtomicFile's new file, then moves it into place; on any failure the new file is deleted. */
    private fun writeAtomically(bytes: ByteArray) {
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        var written = false
        try {
            writeBytes(out, bytes)
            atomic.finishWrite(out)
            written = true
        } finally {
            if (!written) atomic.failWrite(out)
        }
    }

    private fun fileHolds(bytes: ByteArray): Boolean = try {
        file.isFile && file.readBytes().contentEquals(bytes)
    } catch (_: IOException) {
        false
    }

    private fun encode(pairing: SyncPairing): String = buildJsonObject {
        put(KEY_VERSION, VERSION)
        put(KEY_HOST, pairing.host)
        put(KEY_PORT, pairing.port)
        put(KEY_FINGERPRINT, pairing.fingerprint)
        put(KEY_CLIENT_ID, pairing.clientId)
        put(KEY_TOKEN, pairing.token)
        put(KEY_DEVICE_NAME, pairing.deviceName)
    }.toString()

    // Every rule broken, here or in SyncPairing's init, is an IllegalArgumentException whose message carries no value.
    private fun decode(text: String): SyncPairing? = try {
        val json = requireNotNull(parseJsonObject(text)) { "The pairing file is not a JSON object" }
        require(json.long(KEY_VERSION) == VERSION.toLong()) { "The pairing file has another version" }
        SyncPairing(
            host = json.requiredString(KEY_HOST),
            port = requireNotNull(json.long(KEY_PORT)?.takeIf { it in 1..MAX_PORT }) { "No valid port" }.toInt(),
            fingerprint = json.requiredString(KEY_FINGERPRINT),
            clientId = json.requiredString(KEY_CLIENT_ID),
            token = json.requiredString(KEY_TOKEN),
            deviceName = json.requiredString(KEY_DEVICE_NAME),
        )
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun JsonObject.requiredString(key: String): String = requireNotNull(string(key)) { "No string $key" }

    private companion object {
        const val VERSION = 1

        // AtomicFile's companion for the file being written (androidx.core 1.13: base path + ".new").
        const val NEW_FILE_SUFFIX = ".new"
        const val MAX_PORT = 65_535L
        const val KEY_VERSION = "version"
        const val KEY_HOST = "host"
        const val KEY_PORT = "port"
        const val KEY_FINGERPRINT = "fingerprint"
        const val KEY_CLIENT_ID = "clientId"
        const val KEY_TOKEN = "token"
        const val KEY_DEVICE_NAME = "deviceName"
    }
}
