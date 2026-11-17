package com.rolla.musicplayer.core.sync.api

import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.sync.di.SyncModule
import com.rolla.musicplayer.core.sync.net.Fingerprint
import com.rolla.musicplayer.core.sync.net.HttpExchange
import com.rolla.musicplayer.core.sync.net.PinMismatchException
import com.rolla.musicplayer.core.sync.net.PinnedHttps
import com.rolla.musicplayer.core.sync.net.TestCertificates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLHandshakeException

class YpsSyncApiTest {

    // keytool's value for yps-test.p12, normalised: the oracle is keytool, not Fingerprint.of.
    private val ypsPin = requireNotNull(Fingerprint.normalize(TestCertificates.ypsKeytoolSha256))
    private val otherPin = Fingerprint.of(TestCertificates.other)

    private val servers = mutableListOf<TestHttpsServer>()

    private val revisionAnswer = """{"revision":5,"localFileOpsPending":false}"""

    private val syncAnswer =
        """{"revision":7,"tags":[{"id":1,"name":"Techno"},{"id":14,"name":"House"}],""" +
            """"subTags":[{"id":2,"name":"set"}],""" +
            """"counters":{"tag":15,"subTag":3},""" +
            """"fileOps":[{"kind":"tag","op":"remap","from":3,"to":14},{"kind":"subTag","op":"strip","from":2}]}"""

    private val request = SyncRequest(
        clientId = "c1",
        baseRevision = 0,
        lists = CustomTagListFile(
            tags = listOf(CustomTag(CustomTagKind.TAG, 1, "Techno")),
            subTags = listOf(CustomTag(CustomTagKind.SUBTAG, 2, "set")),
        ),
    )

    @After
    fun closeServers() = servers.forEach { it.close() }

    private fun server(keyStoreName: String = "yps-test.p12", reply: TestHttpsServer.Reply? = null) =
        TestHttpsServer(keyStoreName).also { server ->
            servers += server
            reply?.let { server.reply = it }
        }

    private fun transport(
        readTimeoutMillis: Int = 5_000,
        resolve: (String) -> InetAddress = { InetAddress.getByName(it) },
        open: (URL) -> HttpsURLConnection = { PinnedHttps.openDirect(it) },
    ) = PinnedHttps(
        resolve = resolve,
        open = open,
        connectTimeoutMillis = 3_000,
        readTimeoutMillis = readTimeoutMillis,
        dispatcher = Dispatchers.IO,
    )

    private fun api(transport: PinnedHttps = transport()) = YpsSyncApi(transport)

    private fun endpoint(server: TestHttpsServer, pin: String = ypsPin) = SyncEndpoint("127.0.0.1", server.port, pin)

    private suspend fun revisionWith(reply: TestHttpsServer.Reply): ApiResult<RevisionResponse> {
        val server = server(reply = reply)
        return api().revision(endpoint(server), "tok")
    }

    // --- requests and answers ---

    @Test
    fun revision_sendsBearerAndParses() = runTest {
        val server = server(reply = TestHttpsServer.Reply(200, revisionAnswer))

        val result = api().revision(endpoint(server), "tok")

        assertEquals(ApiResult.Ok(RevisionResponse(5, false)), result)
        val recorded = server.requests.single()
        assertEquals("GET", recorded.method)
        assertEquals("/api/v1/tags/revision", recorded.path)
        assertEquals("Bearer tok", recorded.authorization)
    }

    @Test
    fun sync_postsJsonBody() = runTest {
        val server = server(reply = TestHttpsServer.Reply(200, syncAnswer))

        val result = api().sync(endpoint(server), "tok", request)

        assertEquals(ApiResult.Ok(SyncWire.decodeSyncResponse(syncAnswer)), result)
        assertTrue((result as ApiResult.Ok).value.fileOps.isNotEmpty())
        val recorded = server.requests.single()
        assertEquals("POST", recorded.method)
        assertEquals("/api/v1/tags/sync", recorded.path)
        assertEquals("application/json", recorded.contentType)
        assertEquals("Bearer tok", recorded.authorization)
        assertEquals(SyncWire.encodeSyncRequest(request), recorded.body)
    }

    @Test
    fun completePairing_sendsKindRolla() = runTest {
        val server = server(reply = TestHttpsServer.Reply(200, """{"clientId":"c9","token":"tok-9"}"""))

        val result = api().completePairing(endpoint(server), "123456", "Motorola edge 70")

        assertEquals(ApiResult.Ok(PairingResponse("c9", "tok-9")), result)
        val recorded = server.requests.single()
        assertEquals("POST", recorded.method)
        assertEquals("/api/v1/pairing/complete", recorded.path)
        assertEquals("application/json", recorded.contentType)
        assertEquals(null, recorded.authorization)
        // Exactly these three keys, nothing else.
        val expected = """{"code":"123456","deviceName":"Motorola edge 70","kind":"rolla"}"""
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(recorded.body))
    }

    // --- pairing input, checked before connecting ---

    /** The result of [YpsSyncApi.completePairing] through a transport whose opener only records that it ran. */
    private suspend fun pairingWithoutServer(
        code: String,
        deviceName: String,
    ): Pair<ApiResult<PairingResponse>, Boolean> {
        var opened = false
        val transport = transport(open = {
            opened = true
            throw ConnectException()
        })
        val result = api(transport).completePairing(SyncEndpoint("127.0.0.1", 47321, ypsPin), code, deviceName)
        return result to opened
    }

    @Test
    fun completePairing_emptyDeviceName_isRejectedWithoutConnecting() = runTest {
        assertEquals(ApiResult.Rejected(400, null) to false, pairingWithoutServer("123456", ""))
    }

    @Test
    fun completePairing_65CharacterDeviceName_isRejectedWithoutConnecting() = runTest {
        assertEquals(ApiResult.Rejected(400, null) to false, pairingWithoutServer("123456", "a".repeat(65)))
    }

    @Test
    fun completePairing_deviceNameWithLineBreak_isRejectedWithoutConnecting() = runTest {
        assertEquals(ApiResult.Rejected(400, null) to false, pairingWithoutServer("123456", "Moto\nrola"))
    }

    @Test
    fun completePairing_deviceNameWithDelete_isRejectedWithoutConnecting() = runTest {
        assertEquals(ApiResult.Rejected(400, null) to false, pairingWithoutServer("123456", "Moto\u007Frola"))
    }

    @Test
    fun completePairing_fiveDigitCode_isRejectedWithoutConnecting() = runTest {
        assertEquals(ApiResult.Rejected(400, null) to false, pairingWithoutServer("12345", "Phone"))
    }

    @Test
    fun completePairing_sevenDigitCode_isRejectedWithoutConnecting() = runTest {
        assertEquals(ApiResult.Rejected(400, null) to false, pairingWithoutServer("1234567", "Phone"))
    }

    @Test
    fun completePairing_codeWithALetter_isRejectedWithoutConnecting() = runTest {
        assertEquals(ApiResult.Rejected(400, null) to false, pairingWithoutServer("12345a", "Phone"))
    }

    // Non-ASCII digits (here Arabic-Indic) are digits to Char.isDigit, but not a YPS code.
    @Test
    fun completePairing_nonAsciiDigits_isRejectedWithoutConnecting() = runTest {
        val arabicIndicDigits = "\u0661\u0662\u0663\u0664\u0665\u0666"
        assertEquals(ApiResult.Rejected(400, null) to false, pairingWithoutServer(arabicIndicDigits, "Phone"))
    }

    // The name is sent as given (YPS trims it): a 64-character name, edge spaces included, reaches the server.
    @Test
    fun completePairing_64CharacterDeviceName_isSentAsGiven() = runTest {
        val server = server(reply = TestHttpsServer.Reply(200, """{"clientId":"c9","token":"tok-9"}"""))
        val name = " " + "n".repeat(62) + " "

        val result = api().completePairing(endpoint(server), "123456", name)

        assertEquals(ApiResult.Ok(PairingResponse("c9", "tok-9")), result)
        assertTrue(server.requests.single().body.contains(""""deviceName":"$name""""))
    }

    // --- request size, checked before connecting ---

    private fun requestWithNameOf(length: Int) = SyncRequest(
        clientId = "c1",
        baseRevision = 0,
        lists = CustomTagListFile(
            tags = listOf(CustomTag(CustomTagKind.TAG, 1, "n".repeat(length))),
            subTags = emptyList(),
        ),
    )

    /** A request whose encoded body is exactly [bytes] bytes of UTF-8 (the name is ASCII). */
    private fun requestOfBodySize(bytes: Int): SyncRequest {
        val overhead = SyncWire.encodeSyncRequest(requestWithNameOf(0)).toByteArray(Charsets.UTF_8).size
        return requestWithNameOf(bytes - overhead)
    }

    @Test
    fun sync_bodyOver4MiB_isRejected413WithoutConnecting() = runTest {
        var opened = false
        val transport = transport(open = {
            opened = true
            throw ConnectException()
        })
        val request = requestOfBodySize(MAX_BODY_BYTES + 1)

        val result = api(transport).sync(SyncEndpoint("127.0.0.1", 47321, ypsPin), "tok", request)

        assertEquals(ApiResult.Rejected(413, null), result)
        assertFalse(opened)
    }

    // Exactly 4 MiB is allowed: the transport is asked to send it.
    @Test
    fun sync_bodyOfExactly4MiB_isSent() = runTest {
        var opened = false
        val transport = transport(open = {
            opened = true
            throw ConnectException()
        })
        val request = requestOfBodySize(MAX_BODY_BYTES)
        assertEquals(MAX_BODY_BYTES, SyncWire.encodeSyncRequest(request).toByteArray(Charsets.UTF_8).size)

        val result = api(transport).sync(SyncEndpoint("127.0.0.1", 47321, ypsPin), "tok", request)

        assertEquals(ApiResult.Unreachable("ConnectException"), result)
        assertTrue(opened)
    }

    // The cap counts UTF-8 bytes, not characters: 2 MiB + 1 two-byte characters are over it.
    @Test
    fun sync_bodyOver4MiBInUtf8Bytes_isRejected413() = runTest {
        val request = SyncRequest(
            clientId = "c1",
            baseRevision = 0,
            lists = CustomTagListFile(
                tags = listOf(CustomTag(CustomTagKind.TAG, 1, "\u00e9".repeat(MAX_BODY_BYTES / 2 + 1))),
                subTags = emptyList(),
            ),
        )
        val transport = transport(open = { throw ConnectException() })

        val result = api(transport).sync(SyncEndpoint("127.0.0.1", 47321, ypsPin), "tok", request)

        assertEquals(ApiResult.Rejected(413, null), result)
    }

    // --- status mapping ---

    @Test
    fun status401_isUnauthorized() = runTest {
        val reply = TestHttpsServer.Reply(401, """{"error":"unauthorized"}""", mapOf("WWW-Authenticate" to "Bearer"))
        assertEquals(ApiResult.Unauthorized, revisionWith(reply))
    }

    // A POST answered 401 must not turn into an exception (the JDK's streaming-mode retry trap).
    @Test
    fun sync_status401_isUnauthorized() = runTest {
        val server = server(
            reply = TestHttpsServer.Reply(401, """{"error":"unauthorized"}""", mapOf("WWW-Authenticate" to "Bearer")),
        )
        assertEquals(ApiResult.Unauthorized, api().sync(endpoint(server), "tok", request))
    }

    @Test
    fun status403_isForbiddenWithTheError() = runTest {
        val server = server(reply = TestHttpsServer.Reply(403, """{"error":"wrong code"}"""))
        assertEquals(ApiResult.Forbidden("wrong code"), api().completePairing(endpoint(server), "000000", "Phone"))
    }

    @Test
    fun status409_isNotSeeded() = runTest {
        val reply = TestHttpsServer.Reply(409, """{"error":"registry not seeded"}""")
        assertEquals(ApiResult.NotSeeded, revisionWith(reply))
    }

    @Test
    fun status410_isPairingExpired() = runTest {
        val server = server(reply = TestHttpsServer.Reply(410, """{"error":"code expired"}"""))
        assertEquals(ApiResult.PairingExpired, api().completePairing(endpoint(server), "123456", "Phone"))
    }

    @Test
    fun status400_isRejectedWithTheError() = runTest {
        val server = server(reply = TestHttpsServer.Reply(400, """{"error":"bad list"}"""))
        assertEquals(ApiResult.Rejected(400, "bad list"), api().sync(endpoint(server), "tok", request))
    }

    @Test
    fun status413_isRejected() = runTest {
        val server = server(reply = TestHttpsServer.Reply(413, """{"error":"too large"}"""))
        assertEquals(ApiResult.Rejected(413, "too large"), api().sync(endpoint(server), "tok", request))
    }

    @Test
    fun status415_isRejected() = runTest {
        val server = server(reply = TestHttpsServer.Reply(415, """{"error":"not json"}"""))
        assertEquals(ApiResult.Rejected(415, "not json"), api().sync(endpoint(server), "tok", request))
    }

    @Test
    fun otherClientError_isRejectedWithoutAnErrorWhenTheBodyHasNone() = runTest {
        assertEquals(ApiResult.Rejected(404, null), revisionWith(TestHttpsServer.Reply(404, "not found")))
    }

    @Test
    fun status429_isRateLimitedWithRetryAfter() = runTest {
        val server = server(
            reply = TestHttpsServer.Reply(429, """{"error":"too many attempts"}""", mapOf("Retry-After" to "120")),
        )
        assertEquals(ApiResult.RateLimited(120), api().completePairing(endpoint(server), "123456", "Phone"))
    }

    @Test
    fun status429_withoutRetryAfter_isRateLimitedWithNull() = runTest {
        assertEquals(ApiResult.RateLimited(null), revisionWith(TestHttpsServer.Reply(429, """{"error":"x"}""")))
    }

    @Test
    fun status429_withAnHttpDateRetryAfter_isRateLimitedWithNull() = runTest {
        val reply = TestHttpsServer.Reply(429, "{}", mapOf("Retry-After" to "Wed, 21 Oct 2026 07:28:00 GMT"))
        assertEquals(ApiResult.RateLimited(null), revisionWith(reply))
    }

    @Test
    fun status500_isServerError() = runTest {
        assertEquals(ApiResult.ServerError, revisionWith(TestHttpsServer.Reply(500, """{"error":"internal error"}""")))
    }

    @Test
    fun status503_isServerError() = runTest {
        assertEquals(ApiResult.ServerError, revisionWith(TestHttpsServer.Reply(503, "")))
    }

    // A redirect is never followed: it could lead to an address the private-address check never saw.
    @Test
    fun redirect_isNotFollowed() = runTest {
        val target = server(reply = TestHttpsServer.Reply(200, revisionAnswer))
        val server = server(
            reply = TestHttpsServer.Reply(
                302,
                "",
                mapOf("Location" to "https://127.0.0.1:${target.port}/api/v1/tags/revision"),
            ),
        )

        val result = api().revision(endpoint(server), "tok")

        assertEquals(ApiResult.Rejected(302, null), result)
        assertTrue(target.requests.isEmpty())
    }

    // --- bodies ---

    @Test
    fun htmlBody_isMalformed() = runTest {
        assertEquals(ApiResult.Malformed, revisionWith(TestHttpsServer.Reply(200, "<html><body>Hi</body></html>")))
    }

    @Test
    fun emptySuccessBody_isMalformed() = runTest {
        assertEquals(ApiResult.Malformed, revisionWith(TestHttpsServer.Reply(204, "")))
    }

    @Test
    fun bodyOfExactly4MiB_isRead() = runTest {
        val padded = revisionAnswer.padEnd(MAX_BODY_BYTES, ' ')
        assertEquals(ApiResult.Ok(RevisionResponse(5, false)), revisionWith(TestHttpsServer.Reply(200, padded)))
    }

    @Test
    fun bodyOverThe4MiBCap_isUnreachable() = runTest {
        val padded = revisionAnswer.padEnd(MAX_BODY_BYTES + 1, ' ')
        val result = revisionWith(TestHttpsServer.Reply(200, padded))
        assertEquals(ApiResult.Unreachable("ResponseTooLargeException"), result)
    }

    // --- the pin ---

    @Test
    fun wrongCertificate_isPinMismatch() = runTest {
        val server = server(keyStoreName = "other-test.p12", reply = TestHttpsServer.Reply(200, revisionAnswer))

        val result = api().revision(endpoint(server), "tok")

        assertEquals(ApiResult.PinMismatch, result)
        assertTrue(server.requests.isEmpty())
    }

    // A fresh SSLContext per exchange: a session or context left over from the first pin must not let the second in.
    @Test
    fun pinChange_againstTheSameServer_isPinMismatch() = runTest {
        val server = server(reply = TestHttpsServer.Reply(200, revisionAnswer))
        val api = api()

        val first = api.revision(endpoint(server, ypsPin), "tok")
        val second = api.revision(endpoint(server, otherPin), "tok")

        assertEquals(ApiResult.Ok(RevisionResponse(5, false)), first)
        assertEquals(ApiResult.PinMismatch, second)
        assertEquals(1, server.requests.size)
    }

    // --- addresses and transport failures ---

    @Test
    fun publicHost_isRefusedWithoutConnecting() = runTest {
        var opened = false
        val transport = transport(open = {
            opened = true
            throw ConnectException()
        })

        val result = api(transport).revision(SyncEndpoint("8.8.8.8", 47321, ypsPin), "tok")

        assertEquals(ApiResult.RefusedAddress, result)
        assertFalse(opened)
    }

    @Test
    fun hostnameResolvingToAPublicAddress_isRefusedWithoutConnecting() = runTest {
        var opened = false
        val transport = transport(
            resolve = { InetAddress.getByName("8.8.8.8") },
            open = {
                opened = true
                throw ConnectException()
            },
        )

        val result = api(transport).revision(SyncEndpoint("yps-pc.lan", 47321, ypsPin), "tok")

        assertEquals(ApiResult.RefusedAddress, result)
        assertFalse(opened)
    }

    // The URL carries the address that was checked, so the connection cannot resolve the name a second time.
    @Test
    fun hostname_connectsToTheResolvedLiteral() = runTest {
        val server = server(reply = TestHttpsServer.Reply(200, revisionAnswer))
        val opened = mutableListOf<URL>()
        val transport = transport(
            resolve = { InetAddress.getByName("127.0.0.1") },
            open = { url ->
                opened += url
                PinnedHttps.openDirect(url)
            },
        )

        val result = api(transport).revision(SyncEndpoint("yps-pc.lan", server.port, ypsPin), "tok")

        assertEquals("127.0.0.1", opened.single().host)
        assertEquals(ApiResult.Ok(RevisionResponse(5, false)), result)
    }

    @Test
    fun ipv6Literal_isBracketedInTheUrl() = runTest {
        val opened = mutableListOf<URL>()
        val transport = transport(open = { url ->
            opened += url
            throw ConnectException()
        })

        api(transport).revision(SyncEndpoint("::1", 47321, ypsPin), "tok")

        assertEquals("https://[0:0:0:0:0:0:0:1]:47321/api/v1/tags/revision", opened.single().toString())
    }

    @Test
    fun silentServer_isUnreachableAfterTimeout() = runTest {
        val server = server(reply = TestHttpsServer.Reply(200, revisionAnswer, silent = true))
        val started = System.nanoTime()

        val result = api(transport(readTimeoutMillis = 500)).revision(endpoint(server), "tok")

        val elapsedMillis = (System.nanoTime() - started) / 1_000_000
        assertEquals(ApiResult.Unreachable("SocketTimeoutException"), result)
        assertTrue("took $elapsedMillis ms", elapsedMillis < 5_000)
    }

    @Test
    fun closedPort_isUnreachable() = runTest {
        val port = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }

        val result = api().revision(SyncEndpoint("127.0.0.1", port, ypsPin), "tok")

        // The reason is the exception's class name only, never its message (which names the address).
        assertEquals(ApiResult.Unreachable("ConnectException"), result)
    }

    @Test
    fun dnsFailure_isUnreachable() = runTest {
        val transport = transport(resolve = { throw UnknownHostException("yps-pc.lan") })
        val result = api(transport).revision(SyncEndpoint("yps-pc.lan", 47321, ypsPin), "tok")
        assertEquals(ApiResult.Unreachable("UnknownHostException"), result)
    }

    // A token that cannot be an Authorization header value is never sent.
    @Test
    fun tokenWithLineBreak_isUnauthorizedWithoutConnecting() = runTest {
        var opened = false
        val transport = transport(open = {
            opened = true
            throw ConnectException()
        })

        val result = api(transport).revision(SyncEndpoint("127.0.0.1", 47321, ypsPin), "tok\r\nX-Evil: 1")

        assertEquals(ApiResult.Unauthorized, result)
        assertFalse(opened)
    }

    // --- wiring ---

    @Test
    fun syncModule_transportUsesThreeAndTenSecondTimeouts() {
        val transport = SyncModule.providePinnedHttps(Dispatchers.IO)
        assertEquals(3_000, transport.connectTimeoutMillis)
        assertEquals(10_000, transport.readTimeoutMillis)
    }

    // --- platform runtime exceptions ---

    @Test
    fun platformRuntimeException_isUnreachableWithItsClassName() = runTest {
        val transport = transport(open = { throw IllegalStateException("192.168.1.20 refused") })
        val result = api(transport).revision(SyncEndpoint("127.0.0.1", 47321, ypsPin), "tok")
        assertEquals(ApiResult.Unreachable("IllegalStateException"), result)
    }

    @Test
    fun securityException_isUnreachable() = runTest {
        val transport = transport(open = { throw SecurityException("no network permission") })
        val result = api(transport).revision(SyncEndpoint("127.0.0.1", 47321, ypsPin), "tok")
        assertEquals(ApiResult.Unreachable("SecurityException"), result)
    }

    // Cancellation is not a failure to map: it must reach the caller.
    @Test
    fun cancellation_isRethrown() = runTest {
        val transport = transport(open = { throw CancellationException("cancelled") })

        val thrown = try {
            val result = api(transport).revision(SyncEndpoint("127.0.0.1", 47321, ypsPin), "tok")
            throw AssertionError("expected a CancellationException, got $result")
        } catch (expected: CancellationException) {
            expected
        }

        assertNotNull(thrown)
    }

    // --- only the send is guarded ---

    // A decoder bug is not "PC not reachable": it must throw, not read as Unreachable. RED when the map runs inside the
    // catch (the result is Unreachable("IllegalStateException")). Control: the next test, where send throws the same
    // kind of exception and the guard maps it.
    @Test
    fun sendGuarded_aMapperBugThrows() = runTest {
        val bug = IllegalStateException("decoder bug")

        val outcome = runCatching { sendGuarded<Unit>({ HttpExchange(200, "{}", null) }) { throw bug } }

        assertSame("the mapper's exception reaches the caller", bug, outcome.exceptionOrNull())
    }

    @Test
    fun sendGuarded_aSendRuntimeFailureIsUnreachable() = runTest {
        val result = sendGuarded<Unit>({ throw IllegalStateException("192.168.1.20 refused") }) { error("not sent") }

        assertEquals(ApiResult.Unreachable("IllegalStateException"), result)
    }

    // --- failure classification ---

    @Test
    fun failure_pinMismatchInTheCauseChain_isPinMismatch() {
        val error = SSLHandshakeException("handshake").apply { initCause(PinMismatchException()) }
        assertEquals(ApiResult.PinMismatch, failureOf(error))
    }

    // PinnedTrustManager's empty-chain refusal is a plain CertificateException: still a certificate refusal.
    @Test
    fun failure_otherCertificateRefusal_isPinMismatch() {
        val error = SSLHandshakeException("handshake").apply { initCause(CertificateException("no certificate")) }
        assertEquals(ApiResult.PinMismatch, failureOf(error))
    }

    @Test
    fun failure_handshakeWithoutACertificateCause_isUnreachable() =
        assertEquals(ApiResult.Unreachable("SSLHandshakeException"), failureOf(SSLHandshakeException("reset")))

    @Test
    fun failure_reasonIsTheClassNameNeverTheMessage() {
        val result = failureOf(SocketTimeoutException("connect timed out to 192.168.1.20:47321"))
        assertEquals(ApiResult.Unreachable("SocketTimeoutException"), result)
    }

    @Test
    fun failure_plainIoException_isUnreachable() =
        assertEquals(ApiResult.Unreachable("IOException"), failureOf(IOException("192.168.1.20")))

    private companion object {
        const val MAX_BODY_BYTES = 4 * 1024 * 1024
    }
}
