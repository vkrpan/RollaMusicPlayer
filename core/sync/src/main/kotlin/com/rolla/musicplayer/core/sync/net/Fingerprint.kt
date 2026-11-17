package com.rolla.musicplayer.core.sync.net

import java.security.MessageDigest
import java.security.cert.X509Certificate

/**
 * A certificate fingerprint as tag sync pins it: SHA-256 of the certificate's DER bytes, 64 lowercase hex characters.
 * Never CA validation.
 */
object Fingerprint {

    private val plainHex = Regex("[0-9a-fA-F]{64}")

    // keytool's form: 32 hex pairs separated by single colons.
    private val colonPairs = Regex("[0-9a-fA-F]{2}(:[0-9a-fA-F]{2}){31}")

    /**
     * Returns [text] as 64 lowercase hex characters, or null when it is not a SHA-256 fingerprint. Accepts plain hex or
     * colon-separated pairs, in either case, with surrounding whitespace (typed or copied from `keytool`).
     */
    fun normalize(text: String): String? {
        val trimmed = text.trim()
        val hex =
            when {
                plainHex.matches(trimmed) -> trimmed
                colonPairs.matches(trimmed) -> trimmed.replace(":", "")
                else -> return null
            }
        return hex.lowercase()
    }

    /** SHA-256 of [certificate]'s DER encoding, as 64 lowercase hex characters. */
    fun of(certificate: X509Certificate): String =
        MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString("") { "%02x".format(it) }
}
