package com.rolla.musicplayer.core.sync.net

import com.rolla.musicplayer.core.sync.di.SyncIoDispatcher
import com.rolla.musicplayer.core.sync.long
import com.rolla.musicplayer.core.sync.parseJsonObject
import com.rolla.musicplayer.core.sync.string
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A YoutubePlaylistService that answered discovery: the sender's address as [host] (an address literal), the HTTPS
 * [port] of its tag sync API, and its certificate [fingerprint], normalised (64 lowercase hex). The values can build a
 * `SyncEndpoint` as they are. The reply is not authentication: the owner must still confirm the fingerprint.
 */
data class DiscoveredPc(val host: String, val port: Int, val fingerprint: String) {
    /** Never the PC's address or its fingerprint: a result may end up in a log line or a test failure. */
    override fun toString(): String = "DiscoveredPc(host=***, port=$port, fingerprint=***)"
}

/** The discovery datagram, sent as ASCII to the sync port (YPS also accepts it with a trailing `\n`). */
const val DISCOVERY_REQUEST = "NTK-YPS-DISCOVER 1"

/** YPS's default `SyncPort`: HTTPS and UDP discovery share the number. */
const val DEFAULT_SYNC_PORT = 47321

private const val SERVICE_NAME = "yps-tags"
private const val PROTOCOL_VERSION = 1L
private const val MAX_PORT = 65_535
private const val KEY_SERVICE = "service"
private const val KEY_VERSION = "version"
private const val KEY_PORT = "port"
private const val KEY_FINGERPRINT = "fingerprint"
private val portRange = 1L..MAX_PORT.toLong()

/**
 * The PC described by the first [length] bytes of [data], a datagram from [sender]: YPS's discovery reply
 * `{"service":"yps-tags","version":1,"port":<int>,"fingerprint":"<hex>"}` (YoutubePlaylistService's
 * `04 API/Endpoints/Tag Sync API.md`). Null for a sender outside [PrivateAddresses], anything that is not that JSON
 * object (our own request echoed back included), another service or version, a port outside 1..65535, or a fingerprint
 * that [Fingerprint.normalize] refuses. Unknown keys are ignored.
 */
internal fun parseDiscoveryReply(data: ByteArray, length: Int, sender: InetAddress): DiscoveredPc? {
    val host: String? = sender.hostAddress // Android's stub types it nullable; a literal address always has one.
    val json =
        if (length in 0..data.size && PrivateAddresses.isAllowed(sender)) {
            parseJsonObject(data.decodeToString(0, length))
        } else {
            null
        }
    return if (json == null || host == null) null else json.toDiscoveredPc(host)
}

private fun JsonObject.toDiscoveredPc(host: String): DiscoveredPc? {
    val service = string(KEY_SERVICE)
    val version = long(KEY_VERSION)
    val port = long(KEY_PORT)?.takeIf { it in portRange }
    val fingerprint = string(KEY_FINGERPRINT)?.let { Fingerprint.normalize(it) }
    return when {
        service != SERVICE_NAME || version != PROTOCOL_VERSION -> null
        port == null || fingerprint == null -> null
        else -> DiscoveredPc(host, port.toInt(), fingerprint)
    }
}

/** How long [PcDiscovery.discover] collects replies by default. */
const val DEFAULT_DISCOVERY_TIMEOUT_MILLIS = 1500

/**
 * The least time between the starts of two discovery requests from this app (phase B: "Discovery retries at least 1 s
 * apart"). YPS answers each sender IP at most once per second, timed when a request arrives; the 200 ms above that
 * second absorb Wi-Fi delivery jitter (a first request held back by power save would otherwise make the second arrive
 * less than a second after it, and its reply would be dropped).
 */
internal const val DISCOVERY_REQUEST_SPACING_MILLIS = 1_200L

/**
 * Finds YoutubePlaylistService on the home network. [YpsDiscovery] is the real one (Hilt binds it); the engine's tests
 * use a fake.
 */
interface PcDiscovery {

    /**
     * Sends [DISCOVERY_REQUEST] to [target]:[port] (the IPv4 broadcast address by default) and collects the valid
     * replies for [timeoutMillis]. Returns them deduplicated by value (host, port and fingerprint), in arrival order:
     * two different claims from one host are both returned, so the caller can pick the one whose fingerprint it pinned.
     * Nothing found is an empty list. Cancelling the caller ends in cancellation.
     *
     * @throws IllegalArgumentException when [timeoutMillis] is not positive or [port] is outside 1..65535.
     * @throws IOException when the request could not be sent (no socket, or the send failed, e.g. no network). The
     *   message is the platform's and does not name the target.
     */
    suspend fun discover(
        target: InetAddress = InetAddress.getByName("255.255.255.255"),
        port: Int = DEFAULT_SYNC_PORT,
        timeoutMillis: Int = DEFAULT_DISCOVERY_TIMEOUT_MILLIS,
    ): List<DiscoveredPc>

    /**
     * Asks the one PC the owner typed: [host] (an address literal or a name, trimmed) is resolved here, so callers
     * outside `:core:sync` never touch `java.net`, then [discover] sends a unicast [DISCOVERY_REQUEST] to it on [port].
     * A blank [host], a name that does not resolve, or an address outside [PrivateAddresses] returns an empty list and
     * sends nothing.
     *
     * @throws IllegalArgumentException when [port] is outside 1..65535.
     * @throws IOException when the request could not be sent, as for [discover].
     */
    suspend fun discoverAt(host: String, port: Int = DEFAULT_SYNC_PORT): List<DiscoveredPc>
}

/**
 * Finds YoutubePlaylistService on the home network: one UDP datagram [DISCOVERY_REQUEST] to the sync port, then every
 * valid reply until the deadline. Socket work runs on the [SyncIoDispatcher] dispatcher. Nothing is logged: a reply's
 * sender is the PC's address.
 *
 * One instance serves the whole app, so one guard spaces every request (the pairing screen's search and Find, a
 * reopened pairing screen, the engine's rediscovery): a request starts no sooner than
 * [DISCOVERY_REQUEST_SPACING_MILLIS] after the previous one started, by waiting, never by failing. The time is
 * monotonic ([elapsedMillis]); [pause] is the wait. Both are test seams.
 */
@Singleton
class YpsDiscovery internal constructor(
    private val dispatcher: CoroutineDispatcher,
    private val resolve: (String) -> InetAddress = InetAddress::getByName,
    private val elapsedMillis: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val openSocket: () -> DatagramSocket,
) : PcDiscovery {

    @Inject
    constructor(@SyncIoDispatcher dispatcher: CoroutineDispatcher) :
        this(dispatcher, InetAddress::getByName, openSocket = { DatagramSocket() })

    /** Serialises [awaitRequestSlot]: one caller at a time takes the next slot. */
    private val spacing = Mutex()

    /** When the last request was allowed to start ([elapsedMillis]); null before the first. Guarded by [spacing]. */
    private var lastRequestAt: Long? = null

    /**
     * Resolves the trimmed [host] with [resolve] on the [SyncIoDispatcher] dispatcher (a name lookup is network IO),
     * refuses an empty, unresolvable or non-private result with an empty list and nothing sent, and otherwise runs
     * [discover] unicast to that address. Nothing is logged: [host] is the PC's address.
     */
    override suspend fun discoverAt(host: String, port: Int): List<DiscoveredPc> {
        require(port in 1..MAX_PORT) { "The port must be from 1 to 65535" }
        val name = host.trim()
        if (name.isEmpty()) return emptyList() // InetAddress.getByName("") is the loopback address.
        val address = withContext(dispatcher) {
            try {
                resolve(name)
            } catch (_: UnknownHostException) {
                null
            }
        }
        return if (address != null && PrivateAddresses.isAllowed(address)) {
            discover(target = address, port = port)
        } else {
            emptyList()
        }
    }

    /**
     * Sends [DISCOVERY_REQUEST] to [target]:[port] (the IPv4 broadcast address by default) and collects the replies
     * that [parseDiscoveryReply] accepts for [timeoutMillis]. Returns them deduplicated by value (host, port and
     * fingerprint), in arrival order: two different claims from one host are both returned, so the caller can pick the
     * one whose fingerprint it pinned. An error while receiving ends the wait early and returns what was collected;
     * nothing found is an empty list. Cancelling the caller closes the socket at once and ends in cancellation. The
     * request first waits for its slot ([DISCOVERY_REQUEST_SPACING_MILLIS] after the previous request's start).
     *
     * @throws IllegalArgumentException when [timeoutMillis] is not positive or [port] is outside 1..65535.
     * @throws IOException when the request could not be sent (no socket, or the send failed, e.g. no network). The
     *   message is the platform's and does not name the target.
     */
    override suspend fun discover(target: InetAddress, port: Int, timeoutMillis: Int): List<DiscoveredPc> {
        require(timeoutMillis > 0) { "The timeout must be positive" }
        require(port in 1..MAX_PORT) { "The port must be from 1 to 65535" }
        awaitRequestSlot()
        return withContext(dispatcher) {
            openSocket().use { socket ->
                // A plain child Job completes as soon as the caller is cancelled; closing the socket then ends a
                // blocking send or receive at once instead of at the deadline.
                val cancelWatch = Job(coroutineContext.job)
                cancelWatch.invokeOnCompletion { socket.close() }
                try {
                    send(socket, target, port)
                    collect(socket, timeoutMillis)
                } finally {
                    cancelWatch.complete()
                }
            }
        }
    }

    /**
     * Waits until [DISCOVERY_REQUEST_SPACING_MILLIS] after the previous request's start, then claims this moment as the
     * last start. A caller cancelled while it waits claims nothing.
     */
    private suspend fun awaitRequestSlot() = spacing.withLock {
        val last = lastRequestAt
        if (last != null) {
            val wait = last + DISCOVERY_REQUEST_SPACING_MILLIS - elapsedMillis()
            if (wait > 0) pause(wait)
        }
        lastRequestAt = elapsedMillis()
    }

    private fun CoroutineScope.send(socket: DatagramSocket, target: InetAddress, port: Int) {
        val request = DISCOVERY_REQUEST.toByteArray(Charsets.US_ASCII)
        try {
            socket.broadcast = true
            socket.send(DatagramPacket(request, request.size, target, port))
        } catch (e: IOException) {
            ensureActive() // A socket closed by cancellation is cancellation, not a send failure.
            throw e
        }
    }

    private fun CoroutineScope.collect(socket: DatagramSocket, timeoutMillis: Int): List<DiscoveredPc> {
        val found = LinkedHashSet<DiscoveredPc>()
        val deadline = System.nanoTime() + timeoutMillis * NANOS_PER_MILLI
        val buffer = ByteArray(RECEIVE_BUFFER_BYTES)
        var remaining = timeoutMillis.toLong()
        try {
            while (remaining > 0) {
                socket.soTimeout = remaining.toInt()
                val packet = DatagramPacket(buffer, buffer.size)
                socket.receive(packet)
                parseDiscoveryReply(packet.data, packet.length, packet.address)?.let { found.add(it) }
                remaining = (deadline - System.nanoTime()) / NANOS_PER_MILLI
            }
        } catch (_: IOException) {
            // A SocketTimeoutException is the deadline; any other receive error ends the wait with what was collected.
            ensureActive() // ...unless the socket was closed because the caller was cancelled.
        }
        return found.toList()
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L

        // A reply is about 130 bytes; a longer datagram is truncated, fails to parse and is dropped.
        const val RECEIVE_BUFFER_BYTES = 512
    }
}
