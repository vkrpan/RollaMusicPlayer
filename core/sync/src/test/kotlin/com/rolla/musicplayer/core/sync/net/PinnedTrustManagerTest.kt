package com.rolla.musicplayer.core.sync.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.cert.CertificateException
import java.security.cert.X509Certificate

class PinnedTrustManagerTest {

    // keytool's value for yps-test.p12, normalised: the oracle is keytool, not Fingerprint.of.
    private val ypsPin = requireNotNull(Fingerprint.normalize(TestCertificates.ypsKeytoolSha256))

    private val manager = PinnedTrustManager(ypsPin)

    @Test
    fun checkServerTrusted_pinnedLeaf_passes() = manager.checkServerTrusted(arrayOf(TestCertificates.yps), "EC")

    @Test
    fun checkServerTrusted_otherLeaf_isPinMismatch() {
        assertThrows(PinMismatchException::class.java) {
            manager.checkServerTrusted(arrayOf(TestCertificates.other), "EC")
        }
    }

    // Only chain[0] is pinned: a pinned certificate further down the chain does not rescue a wrong leaf.
    @Test
    fun checkServerTrusted_pinnedCertificateBehindOtherLeaf_isPinMismatch() {
        assertThrows(PinMismatchException::class.java) {
            manager.checkServerTrusted(arrayOf(TestCertificates.other, TestCertificates.yps), "EC")
        }
    }

    @Test
    fun checkServerTrusted_pinnedLeafWithExtraChainAndAnyAuthType_passes() =
        manager.checkServerTrusted(arrayOf(TestCertificates.yps, TestCertificates.other), "RSA")

    @Test
    fun checkServerTrusted_emptyChain_throws() {
        assertThrows(CertificateException::class.java) {
            manager.checkServerTrusted(emptyArray<X509Certificate>(), "EC")
        }
    }

    @Test
    fun checkClientTrusted_alwaysThrows() {
        assertThrows(CertificateException::class.java) {
            manager.checkClientTrusted(arrayOf(TestCertificates.yps), "EC")
        }
    }

    @Test
    fun getAcceptedIssuers_isEmpty() = assertEquals(0, manager.acceptedIssuers.size)

    @Test
    fun pinMismatch_isACertificateException() =
        assertTrue(CertificateException::class.java.isAssignableFrom(PinMismatchException::class.java))

    @Test
    fun constructor_colonForm_isRejected() {
        assertThrows(IllegalArgumentException::class.java) { PinnedTrustManager(TestCertificates.ypsKeytoolSha256) }
    }

    @Test
    fun constructor_uppercaseHex_isRejected() {
        assertThrows(IllegalArgumentException::class.java) { PinnedTrustManager(ypsPin.uppercase()) }
    }

    @Test
    fun constructor_shortHex_isRejected() {
        assertThrows(IllegalArgumentException::class.java) { PinnedTrustManager(ypsPin.dropLast(1)) }
    }
}
