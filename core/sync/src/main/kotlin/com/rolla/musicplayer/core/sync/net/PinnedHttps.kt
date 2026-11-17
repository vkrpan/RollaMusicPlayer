package com.rolla.musicplayer.core.sync.net

import com.rolla.musicplayer.core.sync.api.SyncEndpoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.ProtocolException
import java.net.Proxy
import java.net.URL
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext

/** One HTTP answer: its [status], its [body] (the error body for a non-2xx status) and its raw `Retry-After`. */
data class HttpExchange(val status: Int, val body: String, val retryAfter: String?) {

    /**
     * The status, the body's length and `Retry-After` only as a number (`***` otherwise): never the body, which on
     * `/pairing/complete` is the client's token.
     */
    override fun toString(): String {
        val shownRetryAfter = retryAfter?.let { it.trim().toLongOrNull()?.toString() ?: "***" }
        return "HttpExchange(status=$status, body=${body.length} chars, retryAfter=$shownRetryAfter)"
    }
}

/** The endpoint's host resolved to an address outside [PrivateAddresses]: nothing was sent. */
internal class RefusedAddressException : IOException("The host is not on a private network") {
    private companion object {
        private const val serialVersionUID = 1L
    }
}

/** A response body over [PinnedHttps.MAX_BODY_BYTES]: it was not read to the end. */
internal class ResponseTooLargeException : IOException("The response body is too large") {
    private companion object {
        private const val serialVersionUID = 1L
    }
}

/**
 * HTTPS to YoutubePlaylistService on the LAN, trusting exactly the certificate the phone paired with.
 *
 * Each [exchange] resolves the host once with [resolve], refuses an address outside [PrivateAddresses] before any
 * connection exists, and connects to the resolved literal, so the address that was checked is the one used. It builds
 * a fresh [SSLContext] with a [PinnedTrustManager] for that exchange's fingerprint (never cached: a shared context
 * could resume a TLS session negotiated under an old pin and skip the check), never follows a redirect and never uses
 * a proxy (see [openDirect]).
 *
 * The seams ([resolve], [open], the timeouts, [dispatcher]) are plain constructor parameters; `SyncModule` provides
 * the real ones.
 */
class PinnedHttps(
    private val resolve: (String) -> InetAddress,
    private val open: (URL) -> HttpsURLConnection,
    val connectTimeoutMillis: Int,
    val readTimeoutMillis: Int,
    private val dispatcher: CoroutineDispatcher,
) {

    /**
     * Sends [method] [path] to [endpoint], with `Authorization: Bearer` [token] when it is not null and [body] as
     * `application/json` when it is not null, and returns the answer. Throws [IOException] for everything that is not
     * an HTTP answer: [RefusedAddressException] for a public address; for a wrong certificate an
     * `SSLHandshakeException` whose cause chain holds the [PinnedTrustManager]'s `CertificateException`;
     * [ResponseTooLargeException] for a body over [MAX_BODY_BYTES]; and the platform's exceptions for DNS, connect,
     * timeout and reset failures.
     */
    suspend fun exchange(
        endpoint: SyncEndpoint,
        method: String,
        path: String,
        token: String?,
        body: String?,
    ): HttpExchange =
        withContext(dispatcher) {
            val address = resolve(endpoint.host)
            if (!PrivateAddresses.isAllowed(address)) throw RefusedAddressException()
            val connection = open(URL("https", literalOf(address), endpoint.port, path))
            try {
                connection.configure(endpoint.fingerprint, method, token, body != null)
                if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                if (status !in VALID_STATUS) throw ProtocolException("Not an HTTP answer")
                val stream = if (status in SUCCESS) connection.inputStream else connection.errorStream
                val text = stream?.use { readCapped(it) }.orEmpty()
                HttpExchange(status, text, connection.getHeaderField("Retry-After"))
            } finally {
                connection.disconnect()
            }
        }

    private fun HttpsURLConnection.configure(fingerprint: String, method: String, token: String?, hasBody: Boolean) {
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf(PinnedTrustManager(fingerprint)), null)
        sslSocketFactory = context.socketFactory
        // The trust manager has already pinned the leaf certificate by its SHA-256, and the PC has no host name a
        // certificate could carry (it is reached by its address literal), so there is no name left to verify.
        hostnameVerifier = HostnameVerifier { _, _ -> true }
        connectTimeout = connectTimeoutMillis
        readTimeout = readTimeoutMillis
        instanceFollowRedirects = false
        useCaches = false
        requestMethod = method
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Connection", "close")
        if (token != null) setRequestProperty("Authorization", "Bearer $token")
        if (hasBody) {
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
    }

    /** [input] as UTF-8 text; more than [MAX_BODY_BYTES] throws [ResponseTooLargeException]. */
    private fun readCapped(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_BYTES)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            if (out.size() + read > MAX_BODY_BYTES) throw ResponseTooLargeException()
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        /** The largest response body read, the same cap YPS puts on request bodies: 4 MiB. */
        const val MAX_BODY_BYTES = 4 * 1024 * 1024

        private const val BUFFER_BYTES = 8 * 1024
        private val VALID_STATUS = 100..599
        private val SUCCESS = 200..299

        /** The real opener: a direct connection, never through a proxy (the PC is on the LAN). */
        fun openDirect(url: URL): HttpsURLConnection = url.openConnection(Proxy.NO_PROXY) as HttpsURLConnection

        /** [address] as a URL host: the literal, IPv6 in brackets. */
        private fun literalOf(address: InetAddress): String =
            if (address is Inet6Address) "[${address.hostAddress}]" else address.hostAddress.orEmpty()
    }
}
