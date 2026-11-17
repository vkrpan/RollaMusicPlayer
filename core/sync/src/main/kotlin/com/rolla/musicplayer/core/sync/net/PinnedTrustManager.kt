package com.rolla.musicplayer.core.sync.net

import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

/** The server's leaf certificate is not the one paired with. The message never carries either fingerprint. */
class PinMismatchException : CertificateException("Server certificate does not match the paired fingerprint") {
    private companion object {
        private const val serialVersionUID = 1L
    }
}

/**
 * Trusts exactly one server certificate: the leaf (`chain[0]`) whose [Fingerprint.of] equals [expectedFingerprint].
 * The rest of the chain, the auth type, issuers and validity dates are ignored; there is no CA validation. Client
 * certificates are never trusted.
 *
 * @param expectedFingerprint already normalised (64 lowercase hex, see [Fingerprint.normalize]); anything else throws
 *   [IllegalArgumentException].
 */
class PinnedTrustManager(private val expectedFingerprint: String) : X509TrustManager {

    init {
        require(Fingerprint.normalize(expectedFingerprint) == expectedFingerprint) {
            "The pinned fingerprint must be 64 lowercase hex characters"
        }
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("The server sent no certificate")
        if (Fingerprint.of(leaf) != expectedFingerprint) throw PinMismatchException()
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?): Unit =
        throw CertificateException("Client certificates are not trusted")

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
