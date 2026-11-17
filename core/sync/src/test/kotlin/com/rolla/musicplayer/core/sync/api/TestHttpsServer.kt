package com.rolla.musicplayer.core.sync.api

import com.rolla.musicplayer.core.sync.net.TestCertificates
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import kotlin.concurrent.thread

/**
 * A minimal HTTPS/1.1 server for the client tests: an [SSLServerSocket] on `127.0.0.1` and a free port, presenting the
 * certificate of the fixture [keyStoreName] (`yps-test.p12` or `other-test.p12`). Every connection reads one request,
 * records it in [requests] and answers with the current [reply] (`Content-Length`, `Connection: close`), or with
 * nothing at all when the reply is [Reply.silent]. A connection whose TLS handshake fails records nothing.
 *
 * Test code only: the accept loop and each connection run on daemon threads; [close] stops them.
 */
internal class TestHttpsServer(keyStoreName: String = "yps-test.p12") : Closeable {

    /** The canned answer: [status], [body] (sent as JSON) and extra [headers]; [silent] accepts and never answers. */
    data class Reply(
        val status: Int,
        val body: String = "",
        val headers: Map<String, String> = emptyMap(),
        val silent: Boolean = false,
    )

    /** One request as the server read it; header lookups ignore case. */
    data class RecordedRequest(
        val method: String,
        val path: String,
        val authorization: String?,
        val contentType: String?,
        val body: String,
    ) {
        // A test failure prints this: show whether a token came, never its value.
        override fun toString(): String =
            "RecordedRequest($method $path, authorization=${if (authorization == null) "none" else "***"}, " +
                "contentType=$contentType, body=${body.length} chars)"
    }

    @Volatile
    var reply: Reply = Reply(status = 200, body = "{}")

    val requests: MutableList<RecordedRequest> = CopyOnWriteArrayList()

    private val serverSocket: SSLServerSocket
    private val connections = CopyOnWriteArrayList<Socket>()

    val port: Int
        get() = serverSocket.localPort

    init {
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keys.init(TestCertificates.keyStore(keyStoreName), TestCertificates.PASSWORD.toCharArray())
        val context = SSLContext.getInstance("TLS")
        context.init(keys.keyManagers, null, null)
        serverSocket = context.serverSocketFactory
            .createServerSocket(0, BACKLOG, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        thread(isDaemon = true, name = "TestHttpsServer-accept") { acceptLoop() }
    }

    override fun close() {
        serverSocket.close()
        connections.forEach { runCatching { it.close() } }
    }

    private fun acceptLoop() {
        while (!serverSocket.isClosed) {
            val socket = try {
                serverSocket.accept()
            } catch (_: IOException) {
                return
            }
            connections += socket
            thread(isDaemon = true, name = "TestHttpsServer-connection") { serve(socket) }
        }
    }

    private fun serve(socket: Socket) {
        try {
            socket.use { answer(it) }
        } catch (_: IOException) {
            // A failed handshake, a client that gave up, or close(): nothing to record.
        }
    }

    private fun answer(socket: Socket) {
        val input = BufferedInputStream(socket.getInputStream())
        val request = readRequest(input)
        val current = reply
        requests += request
        if (current.silent) {
            // Hold the connection open, answering nothing, until the client or close() ends it.
            while (input.read() != -1) Unit
        } else {
            socket.getOutputStream().apply {
                write(responseBytes(current))
                flush()
            }
        }
    }

    /** Reads one request; a stream that ends early throws [EOFException]. */
    private fun readRequest(input: InputStream): RecordedRequest {
        val requestLine = readLine(input)
        val headers = generateSequence { readLine(input) }
            .takeWhile { it.isNotEmpty() }
            .filter { it.indexOf(':') > 0 }
            .associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
        val length = headers["content-length"]?.toInt() ?: 0
        val body = input.readNBytes(length)
        if (body.size < length) throw EOFException()
        val parts = requestLine.split(" ")
        return RecordedRequest(
            method = parts[0],
            path = parts.getOrElse(1) { "" },
            authorization = headers["authorization"],
            contentType = headers["content-type"],
            body = String(body, Charsets.UTF_8),
        )
    }

    /** One CRLF-terminated line in ISO-8859-1, without the terminator; the end of the stream throws [EOFException]. */
    private fun readLine(input: InputStream): String {
        val line = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) throw EOFException()
            if (b == LF) break
            if (b != CR) line.write(b)
        }
        return line.toString(Charsets.ISO_8859_1.name())
    }

    private fun responseBytes(reply: Reply): ByteArray {
        val body = reply.body.toByteArray(Charsets.UTF_8)
        val head = buildString {
            append("HTTP/1.1 ${reply.status} Test\r\n")
            append("Content-Type: application/json\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n")
            reply.headers.forEach { (name, value) -> append("$name: $value\r\n") }
            append("\r\n")
        }
        return head.toByteArray(Charsets.ISO_8859_1) + body
    }

    private companion object {
        const val BACKLOG = 16
        const val CR = 13
        const val LF = 10
    }
}
