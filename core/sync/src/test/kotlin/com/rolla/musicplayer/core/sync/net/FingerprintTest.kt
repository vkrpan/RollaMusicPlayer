package com.rolla.musicplayer.core.sync.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FingerprintTest {

    // The test-only yps-test.p12 certificate's SHA-256, written out by hand from keytool's colon form.
    private val ypsHex = "b5249d3590a58ebdf303f4fb73b35560f3cdf50dc3969ded767d5150aa8dceb7"

    @Test
    fun normalize_keytoolColonForm_isLowercaseHexWithoutColons() =
        assertEquals(ypsHex, Fingerprint.normalize(TestCertificates.ypsKeytoolSha256))

    @Test
    fun normalize_lowercaseHex_isUnchanged() = assertEquals(ypsHex, Fingerprint.normalize(ypsHex))

    @Test
    fun normalize_uppercaseHex_isLowercased() = assertEquals(ypsHex, Fingerprint.normalize(ypsHex.uppercase()))

    @Test
    fun normalize_63Characters_isNull() = assertNull(Fingerprint.normalize(ypsHex.dropLast(1)))

    @Test
    fun normalize_65Characters_isNull() = assertNull(Fingerprint.normalize(ypsHex + "0"))

    @Test
    fun normalize_nonHex_isNull() = assertNull(Fingerprint.normalize(ypsHex.dropLast(1) + "g"))

    @Test
    fun normalize_empty_isNull() = assertNull(Fingerprint.normalize(""))

    @Test
    fun normalize_lowercaseColonForm_isAccepted() =
        assertEquals(ypsHex, Fingerprint.normalize(ypsHex.chunked(2).joinToString(":")))

    @Test
    fun normalize_surroundingWhitespace_isTrimmed() = assertEquals(ypsHex, Fingerprint.normalize("  $ypsHex\n"))

    @Test
    fun normalize_colonsInTheWrongPlaces_isNull() =
        assertNull(Fingerprint.normalize(ypsHex.chunked(4).joinToString(":")))

    @Test
    fun normalize_trailingColon_isNull() = assertNull(Fingerprint.normalize(ypsHex.chunked(2).joinToString(":") + ":"))

    @Test
    fun of_ypsCertificate_matchesKeytool() =
        assertEquals(Fingerprint.normalize(TestCertificates.ypsKeytoolSha256), Fingerprint.of(TestCertificates.yps))

    @Test
    fun of_otherCertificate_differs() =
        assertNotEquals(Fingerprint.of(TestCertificates.yps), Fingerprint.of(TestCertificates.other))
}
