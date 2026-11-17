package com.rolla.musicplayer.core.sync

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * Tag sync phase A, Task 0 (spec § 13): proves that an app process targeting SDK 34 reaches YPS on the LAN, by UDP
 * discovery and by HTTPS, before anything else is built. It needs the instrumentation arguments `ypsHost` and
 * `ypsFingerprint` (from `--pairing-code` on the PC); without them every test is skipped, so CI runs it as a no-op.
 * Neither value is ever logged or put in a failure message.
 */
@RunWith(AndroidJUnit4::class)
class LanProbeTest {

    private lateinit var host: String
    private lateinit var fingerprint: String

    @Before
    fun readArguments() {
        val arguments = InstrumentationRegistry.getArguments()
        host = arguments.getString(ARG_HOST).orEmpty().trim()
        fingerprint = arguments.getString(ARG_FINGERPRINT).orEmpty().trim().lowercase()
        assumeTrue("instrumentation argument $ARG_HOST not set", host.isNotEmpty())
        assumeTrue("instrumentation argument $ARG_FINGERPRINT not set", fingerprint.isNotEmpty())
    }

    @Test
    fun udpDiscovery_isAnswered() {
        val unicast = discoveryAnswered(InetAddress.getByName(host), broadcast = false)
        val broadcast = discoveryAnswered(InetAddress.getByName(BROADCAST_ADDRESS), broadcast = true)
        Log.i(LOG_TAG, "PROBE udp unicast=$unicast broadcast=$broadcast")
        assertTrue("no yps-tags discovery reply with the expected fingerprint within 3 s", unicast || broadcast)
    }

    @Test
    fun https_reachesYps_andCertMatches() {
        val trustManager = RecordingTrustManager()
        val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), SecureRandom()) }
        val url = URI("https", null, host, SYNC_PORT, REVISION_PATH, null, null).toURL()
        val connection = url.openConnection() as HttpsURLConnection
        val status =
            try {
                connection.sslSocketFactory = tls.socketFactory
                // The fingerprint is the identity check (no CA, no host name), as in the real client.
                connection.hostnameVerifier = HostnameVerifier { _, _ -> true }
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.responseCode
            } finally {
                connection.disconnect()
            }
        assertEquals("GET $REVISION_PATH without a token", HTTP_UNAUTHORIZED, status)
        val leaf = checkNotNull(trustManager.leaf) { "the server presented no certificate" }
        assertTrue("leaf certificate SHA-256 does not match ypsFingerprint", sha256Hex(leaf.encoded) == fingerprint)
    }

    /**
     * Sends one discovery datagram to [target] from its own socket, so a reply tells which target answered, and waits
     * the whole [WINDOW_MS] for a valid reply. Sleeping out the window spaces the two probes beyond YPS's
     * one-reply-per-second-per-sender limit; both windows together are the 3 s budget.
     */
    private fun discoveryAnswered(target: InetAddress, broadcast: Boolean): Boolean =
        DatagramSocket().use { socket ->
            socket.broadcast = broadcast
            val deadline = SystemClock.elapsedRealtime() + WINDOW_MS
            val request = DISCOVER_REQUEST.toByteArray(Charsets.US_ASCII)
            socket.send(DatagramPacket(request, request.size, target, SYNC_PORT))
            var answered = false
            while (!answered) {
                val reply = receiveUntil(socket, deadline) ?: break
                answered = isExpectedReply(reply)
            }
            val left = deadline - SystemClock.elapsedRealtime()
            if (left > 0) Thread.sleep(left)
            answered
        }

    /** The next datagram's text, or null when [deadline] passes first. */
    private fun receiveUntil(socket: DatagramSocket, deadline: Long): String? {
        val remaining = deadline - SystemClock.elapsedRealtime()
        if (remaining <= 0) return null
        socket.soTimeout = remaining.toInt()
        val packet = DatagramPacket(ByteArray(RECEIVE_BUFFER_BYTES), RECEIVE_BUFFER_BYTES)
        return try {
            socket.receive(packet)
            String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
        } catch (timeout: SocketTimeoutException) {
            Log.d(LOG_TAG, "PROBE udp window closed: ${timeout.javaClass.simpleName}")
            null
        }
    }

    /** True for `{"service":"yps-tags",...,"fingerprint":<expected>}`; anything unparsable is not a reply. */
    private fun isExpectedReply(text: String): Boolean =
        runCatching {
            val reply = Json.parseToJsonElement(text).jsonObject
            reply["service"]?.jsonPrimitive?.content == SERVICE_NAME &&
                reply["fingerprint"]?.jsonPrimitive?.content?.lowercase() == fingerprint
        }.getOrDefault(false)

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Probe only: accepts any server certificate and records the leaf, which the test then pins by SHA-256. */
    private class RecordingTrustManager : X509TrustManager {
        @Volatile
        var leaf: X509Certificate? = null
            private set

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            leaf = chain?.firstOrNull()
        }

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            throw CertificateException("the probe never accepts client certificates")
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private companion object {
        const val ARG_HOST = "ypsHost"
        const val ARG_FINGERPRINT = "ypsFingerprint"
        const val LOG_TAG = "LanProbeTest"
        const val SYNC_PORT = 47321
        const val BROADCAST_ADDRESS = "255.255.255.255"
        const val DISCOVER_REQUEST = "NTK-YPS-DISCOVER 1"
        const val SERVICE_NAME = "yps-tags"
        const val REVISION_PATH = "/api/v1/tags/revision"
        const val HTTP_UNAUTHORIZED = 401
        const val WINDOW_MS = 1_500L
        const val TIMEOUT_MS = 5_000
        const val RECEIVE_BUFFER_BYTES = 1_024
    }
}
