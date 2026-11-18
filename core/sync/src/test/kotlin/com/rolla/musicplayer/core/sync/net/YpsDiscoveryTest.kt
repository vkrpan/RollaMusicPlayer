package com.rolla.musicplayer.core.sync.net

import com.rolla.musicplayer.core.sync.api.SyncEndpoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Singleton

class YpsDiscoveryTest {

    // Synthetic values only: never the real PC's address or fingerprint (constraints).
    private val fingerprint = "ab".repeat(32)
    private val otherFingerprint = "cd".repeat(32)
    private val lan: InetAddress = InetAddress.getByName("192.168.1.20")
    private val loopback: InetAddress = InetAddress.getByName("127.0.0.1")

    private fun reply(
        service: String = "\"yps-tags\"",
        version: String = "1",
        port: String = "47321",
        fingerprint: String = "\"${this.fingerprint}\"",
    ) = """{"service":$service,"version":$version,"port":$port,"fingerprint":$fingerprint}"""

    private fun parse(text: String, sender: InetAddress = lan): DiscoveredPc? {
        val bytes = text.toByteArray(Charsets.US_ASCII)
        return parseDiscoveryReply(bytes, bytes.size, sender)
    }

    private val sockets = mutableListOf<DatagramSocket>()
    private val threads = mutableListOf<Thread>()

    @After
    fun closeSockets() {
        sockets.forEach { it.close() }
        threads.forEach { it.join(JOIN_MILLIS) }
    }

    // --- parse ---

    @Test
    fun parse_validReply() {
        val pc = parse(reply())
        assertEquals(DiscoveredPc("192.168.1.20", 47321, fingerprint), pc)
        // What discovery finds can address the PC: SyncEndpoint's init accepts it as it is.
        val endpoint = SyncEndpoint(pc!!.host, pc.port, pc.fingerprint)
        assertEquals(47321, endpoint.port)
    }

    @Test
    fun parse_onlyTheGivenLength_isRead() {
        val bytes = (reply() + "garbage").toByteArray(Charsets.US_ASCII)
        assertEquals(DiscoveredPc("192.168.1.20", 47321, fingerprint), parseDiscoveryReply(bytes, reply().length, lan))
    }

    @Test
    fun parse_version2_isNull() = assertNull(parse(reply(version = "2")))

    @Test
    fun parse_versionAsString_isNull() = assertNull(parse(reply(version = "\"1\"")))

    @Test
    fun parse_otherService_isNull() = assertNull(parse(reply(service = "\"other\"")))

    @Test
    fun parse_port0_isNull() = assertNull(parse(reply(port = "0")))

    @Test
    fun parse_port65536_isNull() = assertNull(parse(reply(port = "65536")))

    @Test
    fun parse_portBounds_areAccepted() {
        assertEquals(1, parse(reply(port = "1"))?.port)
        assertEquals(65535, parse(reply(port = "65535"))?.port)
    }

    @Test
    fun parse_fingerprint63Chars_isNull() = assertNull(parse(reply(fingerprint = "\"${fingerprint.drop(1)}\"")))

    @Test
    fun parse_missingFingerprint_isNull() =
        assertNull(parse("""{"service":"yps-tags","version":1,"port":47321}"""))

    @Test
    fun parse_nonJson_isNull() = assertNull(parse("not json at all"))

    @Test
    fun parse_jsonThatIsNotAnObject_isNull() = assertNull(parse("[1,2,3]"))

    // A broadcast can come back to the sender: our own request is not a reply.
    @Test
    fun parse_ownRequestEcho_isNull() = assertNull(parse(DISCOVERY_REQUEST))

    @Test
    fun parse_validReplyFromPublicSender_isNull() = assertNull(parse(reply(), InetAddress.getByName("8.8.8.8")))

    @Test
    fun parse_lengthOutsideTheBuffer_isNull() {
        val bytes = reply().toByteArray(Charsets.US_ASCII)
        assertNull(parseDiscoveryReply(bytes, bytes.size + 1, lan))
        assertNull(parseDiscoveryReply(bytes, -1, lan))
    }

    @Test
    fun parse_uppercaseFingerprint_isNormalised() =
        assertEquals(fingerprint, parse(reply(fingerprint = "\"${fingerprint.uppercase()}\""))?.fingerprint)

    // --- redaction ---

    @Test
    fun discoveredPc_toString_hidesHostAndFingerprint() {
        val text = DiscoveredPc("192.168.1.20", 47321, fingerprint).toString()
        assertFalse(text, text.contains("192.168.1.20"))
        assertFalse(text, text.contains(fingerprint))
        assertEquals("DiscoveredPc(host=***, port=47321, fingerprint=***)", text)
    }

    // --- discover over loopback ---

    @Test
    fun discover_collectsLoopbackReply_sameReplyTwiceIsOne() = runTest {
        val responder = responder(reply(), reply())

        val found = YpsDiscovery(Dispatchers.IO).discover(target = loopback, port = responder, timeoutMillis = 500)

        assertEquals(listOf(DiscoveredPc("127.0.0.1", 47321, fingerprint)), found)
    }

    // A forged reply from the PC's address must not hide the genuine one: every distinct claim is kept, in arrival
    // order, and a datagram that does not parse does not end the wait.
    @Test
    fun discover_sameHostDifferentClaims_areAllReturnedInArrivalOrder() = runTest {
        val replyB = reply(fingerprint = "\"$otherFingerprint\"")
        val replyC = reply(port = "47322")
        val responder = responder("garbage", reply(), replyB, reply(), replyC)

        val found = YpsDiscovery(Dispatchers.IO).discover(target = loopback, port = responder, timeoutMillis = 500)

        val expected = listOf(
            DiscoveredPc("127.0.0.1", 47321, fingerprint),
            DiscoveredPc("127.0.0.1", 47321, otherFingerprint),
            DiscoveredPc("127.0.0.1", 47322, fingerprint),
        )
        assertEquals(expected, found)
    }

    @Test
    fun discover_nothingAnswers_returnsEmptyAfterTimeout() = runTest {
        // A bound socket that never answers: the client must wait for its deadline, then give up.
        val silent = silentSocket()

        val started = System.nanoTime()
        val found =
            YpsDiscovery(Dispatchers.IO).discover(target = loopback, port = silent.localPort, timeoutMillis = 500)
        val elapsedMillis = (System.nanoTime() - started) / 1_000_000

        assertEquals(emptyList<DiscoveredPc>(), found)
        assertTrue("returned after $elapsedMillis ms", elapsedMillis in 400..1_999)
    }

    @Test
    fun discover_receiveError_returnsWhatWasCollected() = runTest {
        val responder = responder(reply())
        var receives = 0
        val failsOnSecondReceive = object : DatagramSocket(0, loopback) {
            override fun receive(p: DatagramPacket) {
                receives++
                if (receives > 1) throw SocketException("receive failed")
                super.receive(p)
            }
        }

        val started = System.nanoTime()
        val found = YpsDiscovery(Dispatchers.IO) { failsOnSecondReceive.also { sockets += it } }
            .discover(target = loopback, port = responder, timeoutMillis = 3_000)
        val elapsedMillis = (System.nanoTime() - started) / 1_000_000

        assertEquals(listOf(DiscoveredPc("127.0.0.1", 47321, fingerprint)), found)
        assertTrue("returned after $elapsedMillis ms", elapsedMillis < 1_500)
    }

    // "Could not send" (no network) is not "nothing answered": the caller gets the IOException.
    @Test
    fun discover_sendFails_throwsIOException() {
        val refusesToSend = object : DatagramSocket(0, loopback) {
            override fun send(p: DatagramPacket): Unit = throw SocketException("send refused")
        }
        val discovery = YpsDiscovery(Dispatchers.IO) { refusesToSend.also { sockets += it } }

        val error = assertThrows(IOException::class.java) {
            runBlocking { discovery.discover(target = loopback, port = 9, timeoutMillis = 500) }
        }
        assertEquals("send refused", error.message)
        assertTrue("socket left open", refusesToSend.isClosed)
    }

    @Test
    fun discover_socketCannotBeOpened_throwsIOException() {
        val discovery = YpsDiscovery(Dispatchers.IO) { throw SocketException("no socket") }

        val error = assertThrows(IOException::class.java) {
            runBlocking { discovery.discover(target = loopback, port = 9, timeoutMillis = 500) }
        }
        assertEquals("no socket", error.message)
    }

    // Cancelling frees the blocked thread at once (the socket is closed) and ends in cancellation, not an empty list.
    @Test
    fun discover_cancelled_endsAtOnceAsCancellation() = runBlocking {
        val silent = silentSocket()
        val discovery = YpsDiscovery(Dispatchers.IO)
        // Started normally: an undispatched start on the same dispatcher would run the blocking call on this thread.
        val call = async(Dispatchers.IO) {
            discovery.discover(target = loopback, port = silent.localPort, timeoutMillis = 5_000)
        }
        Thread.sleep(CANCEL_AFTER_MILLIS) // Long enough for the IO thread to block in receive.
        assertTrue("finished before the cancel", call.isActive)

        val started = System.nanoTime()
        call.cancel()
        val outcome = runCatching { call.await() }
        call.join()
        val elapsedMillis = (System.nanoTime() - started) / 1_000_000

        assertTrue("outcome $outcome", outcome.exceptionOrNull() is CancellationException)
        assertTrue("ended $elapsedMillis ms after cancel", elapsedMillis < 1_000)
    }

    @Test
    fun discover_nonPositiveTimeout_isRefused() {
        val discovery = YpsDiscovery(Dispatchers.IO)
        listOf(0, -1).forEach { timeout ->
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { discovery.discover(target = loopback, port = 9, timeoutMillis = timeout) }
            }
        }
    }

    @Test
    fun discover_portOutside1To65535_isRefused() {
        val discovery = YpsDiscovery(Dispatchers.IO)
        listOf(0, 65_536).forEach { port ->
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { discovery.discover(target = loopback, port = port, timeoutMillis = 500) }
            }
        }
    }

    // --- discoverAt (the pairing screen's "Enter address") ---

    // A typed address literal gets a unicast request and its reply. Stub (returns nothing) → empty list → RED.
    @Test
    fun discoverAt_loopbackLiteral_findsTheResponder() = runTest {
        val responder = responder(reply())

        val found = YpsDiscovery(Dispatchers.IO).discoverAt("127.0.0.1", port = responder)

        assertEquals(listOf(DiscoveredPc("127.0.0.1", 47321, fingerprint)), found)
    }

    // A typed name is trimmed and resolved here, in :core:sync, off the caller's thread (a DNS lookup on Android's main
    // thread throws), then asked. Mutation: resolve before withContext → the lookup runs on the test thread → RED.
    @Test
    fun discoverAt_name_isTrimmedAndResolvedOnTheIoDispatcher() = runTest {
        val responder = responder(reply())
        val lookups = mutableListOf<Pair<String, String>>()
        val discovery = YpsDiscovery(
            Dispatchers.IO,
            resolve = { name ->
                lookups += name to Thread.currentThread().name
                loopback
            },
        ) { DatagramSocket().also { sockets += it } }

        val found = discovery.discoverAt("  my-pc.lan  ", port = responder)

        assertEquals(listOf(DiscoveredPc("127.0.0.1", 47321, fingerprint)), found)
        assertEquals("my-pc.lan", lookups.single().first)
        assertTrue("resolved on ${lookups.single().second}", lookups.single().second.startsWith("DefaultDispatcher"))
    }

    // A public address is refused before anything is sent: no socket is even opened. Mutation: drop the
    // PrivateAddresses check → a socket is opened → RED.
    @Test
    fun discoverAt_publicAddress_isRefusedWithoutSending() = runTest {
        var opened = 0
        val discovery = YpsDiscovery(Dispatchers.IO) {
            opened++
            DatagramSocket(0, loopback).also { sockets += it }
        }

        assertEquals(emptyList<DiscoveredPc>(), discovery.discoverAt("8.8.8.8"))
        assertEquals("sockets opened", 0, opened)
    }

    // A name that resolves to a public address is refused the same way.
    @Test
    fun discoverAt_nameResolvingToPublicAddress_isRefusedWithoutSending() = runTest {
        var opened = 0
        val discovery = YpsDiscovery(Dispatchers.IO, resolve = { InetAddress.getByName("8.8.4.4") }) {
            opened++
            DatagramSocket(0, loopback).also { sockets += it }
        }

        assertEquals(emptyList<DiscoveredPc>(), discovery.discoverAt("somewhere.example"))
        assertEquals("sockets opened", 0, opened)
    }

    // A name that does not resolve is "nothing answered", not an exception, and sends nothing.
    @Test
    fun discoverAt_unresolvableName_isEmptyWithoutSending() = runTest {
        var opened = 0
        val discovery = YpsDiscovery(Dispatchers.IO, resolve = { throw UnknownHostException("no such host") }) {
            opened++
            DatagramSocket(0, loopback).also { sockets += it }
        }

        assertEquals(emptyList<DiscoveredPc>(), discovery.discoverAt("nowhere.lan"))
        assertEquals("sockets opened", 0, opened)
    }

    // InetAddress.getByName("") is the loopback address: a blank field must never be asked, nor resolved.
    @Test
    fun discoverAt_blank_isEmptyWithoutResolving() = runTest {
        var lookups = 0
        var opened = 0
        val discovery = YpsDiscovery(
            Dispatchers.IO,
            resolve = {
                lookups++
                loopback
            },
        ) {
            opened++
            DatagramSocket(0, loopback).also { sockets += it }
        }

        assertEquals(emptyList<DiscoveredPc>(), discovery.discoverAt("   "))
        assertEquals("lookups", 0, lookups)
        assertEquals("sockets opened", 0, opened)
    }

    @Test
    fun discoverAt_portOutside1To65535_isRefused() {
        val discovery = YpsDiscovery(Dispatchers.IO)
        listOf(0, 65_536).forEach { port ->
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { discovery.discoverAt("127.0.0.1", port = port) }
            }
        }
    }

    // --- spacing: one request per second, app-wide (YPS answers each sender IP at most once per second) ---

    // Back to back, from discover and then discoverAt (Search, then Find): the second request waits, and is sent no
    // sooner than 1 s after the first. Mutation: remove the guard → both sent at 0 ms → RED.
    @Test
    fun spacing_backToBackRequests_secondIsSentAtLeastOneSecondAfterTheFirst() = runTest {
        val sentAt = mutableListOf<Long>()
        val discovery = virtualTimeDiscovery(sentAt)

        discovery.discover(target = loopback, port = 9, timeoutMillis = 500)
        discovery.discoverAt("127.0.0.1", port = 9)

        assertEquals(2, sentAt.size)
        assertEquals("the first is not held", 0L, sentAt[0])
        assertTrue("second sent ${sentAt[1] - sentAt[0]} ms after the first", sentAt[1] - sentAt[0] >= 1_000L)
        assertEquals(DISCOVERY_REQUEST_SPACING_MILLIS, sentAt[1] - sentAt[0])
    }

    // Two callers at once (the pairing screen's search and the engine's rediscovery): one waits for the other's slot.
    // Mutation: remove the guard → both sent at 0 ms → RED.
    @Test
    fun spacing_concurrentCallers_areSpacedToo() = runTest {
        val sentAt = mutableListOf<Long>()
        val discovery = virtualTimeDiscovery(sentAt)

        val first = async { discovery.discover(target = loopback, port = 9, timeoutMillis = 500) }
        val second = async { discovery.discover(target = loopback, port = 9, timeoutMillis = 500) }
        first.await()
        second.await()

        assertEquals(listOf(0L, DISCOVERY_REQUEST_SPACING_MILLIS), sentAt)
    }

    // A request 2 s after the previous one is sent at once. Mutation: always wait the full spacing → sent at 2 000 +
    // the spacing → RED.
    @Test
    fun spacing_requestTwoSecondsLater_doesNotWait() = runTest {
        val sentAt = mutableListOf<Long>()
        val discovery = virtualTimeDiscovery(sentAt)

        discovery.discover(target = loopback, port = 9, timeoutMillis = 500)
        delay(2_000L)
        discovery.discoverAt("127.0.0.1", port = 9)

        assertEquals(listOf(0L, 2_000L), sentAt)
    }

    // One instance app-wide: Hilt hands every caller (the pairing screen, each new one, and the engine) the same guard.
    // Mutation: drop @Singleton → RED.
    @Test
    fun spacing_ypsDiscoveryIsASingleton() =
        assertTrue(YpsDiscovery::class.java.isAnnotationPresent(Singleton::class.java))

    /**
     * A [YpsDiscovery] on this test's virtual time: the clock and the wait are the scheduler's, and each socket records
     * when (virtual ms) it sends, then times out at once on receive (nothing answers).
     */
    private fun TestScope.virtualTimeDiscovery(sentAt: MutableList<Long>) = YpsDiscovery(
        StandardTestDispatcher(testScheduler),
        elapsedMillis = { testScheduler.currentTime },
        pause = { delay(it) },
    ) {
        object : DatagramSocket(0, loopback) {
            override fun send(p: DatagramPacket) {
                sentAt += testScheduler.currentTime
            }

            override fun receive(p: DatagramPacket): Unit = throw SocketTimeoutException("nothing answers")
        }.also { sockets += it }
    }

    // The stand-in must accept what YPS accepts, so the loopback tests above say something about the real service.
    @Test
    fun testResponder_answersRequestWithTrailingNewline() {
        val port = responder(reply())
        DatagramSocket(0, loopback).use { client ->
            client.soTimeout = 500
            val request = "$DISCOVERY_REQUEST\n".toByteArray(Charsets.US_ASCII)
            client.send(DatagramPacket(request, request.size, loopback, port))
            val packet = DatagramPacket(ByteArray(512), 512)
            client.receive(packet)
            val pc = parseDiscoveryReply(packet.data, packet.length, packet.address)
            assertEquals(DiscoveredPc("127.0.0.1", 47321, fingerprint), pc)
        }
    }

    private fun silentSocket() = DatagramSocket(0, loopback).also { sockets += it }

    /**
     * A YPS stand-in on `127.0.0.1` and an ephemeral port: it answers each datagram equal to [DISCOVERY_REQUEST] (with
     * or without a trailing `\n`) with each of [answers], in order. Returns its port.
     */
    private fun responder(vararg answers: String): Int {
        val socket = DatagramSocket(0, loopback).also { sockets += it }
        val datagrams = answers.map { it.toByteArray(Charsets.US_ASCII) }
        val thread = Thread {
            val buffer = ByteArray(64)
            try {
                while (true) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.US_ASCII).removeSuffix("\n")
                    if (text == DISCOVERY_REQUEST) {
                        datagrams.forEach { socket.send(DatagramPacket(it, it.size, packet.address, packet.port)) }
                    }
                }
            } catch (_: SocketException) {
                // Closed by @After.
            }
        }
        thread.isDaemon = true
        thread.start()
        threads += thread
        return socket.localPort
    }

    private companion object {
        const val JOIN_MILLIS = 2_000L
        const val CANCEL_AFTER_MILLIS = 300L
    }
}
