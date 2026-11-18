package com.rolla.musicplayer.core.sync.api

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rolla.musicplayer.core.sync.di.SyncModule
import com.rolla.musicplayer.core.sync.net.Fingerprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tag sync phase B, Task 7 (phase A n3): the real client, built exactly as Hilt builds it ([SyncModule]'s resolver,
 * direct opener and 3 s / 10 s timeouts), refuses the real PC when the pinned fingerprint is wrong by one hex digit.
 * The control test sends the same call with the right fingerprint and gets 401 for the made-up token, which proves
 * the PC was reachable, so the first test's [ApiResult.PinMismatch] is the pin and not the network.
 *
 * It needs the instrumentation arguments `ypsHost` and `ypsFingerprint` (from `--pairing-code` on the PC); without
 * them every test is skipped. Neither value is ever logged or put in a failure message ([SyncEndpoint] and every
 * [ApiResult] redact or omit them).
 */
@RunWith(AndroidJUnit4::class)
class PinMismatchOnDeviceTest {

    private lateinit var host: String
    private lateinit var fingerprint: String

    private val api = YpsSyncApi(SyncModule.providePinnedHttps(Dispatchers.IO))

    @Before
    fun readArguments() {
        val arguments = InstrumentationRegistry.getArguments()
        host = arguments.getString(ARG_HOST).orEmpty().trim()
        val normalized = Fingerprint.normalize(arguments.getString(ARG_FINGERPRINT).orEmpty())
        assumeTrue("instrumentation argument $ARG_HOST not set", host.isNotEmpty())
        assumeTrue("instrumentation argument $ARG_FINGERPRINT not a SHA-256 fingerprint", normalized != null)
        fingerprint = checkNotNull(normalized)
    }

    @Test
    fun revision_withAWrongPinnedFingerprint_isPinMismatch() = runBlocking {
        val wrong = fingerprint.dropLast(1) + otherHexDigit(fingerprint.last())

        val result = api.revision(SyncEndpoint(host, SYNC_PORT, wrong), TOKEN)

        assertEquals("revision with the last fingerprint digit changed", ApiResult.PinMismatch, result)
    }

    @Test
    fun revision_withTheRightFingerprint_isUnauthorized() = runBlocking {
        val result = api.revision(SyncEndpoint(host, SYNC_PORT, fingerprint), TOKEN)

        assertEquals("revision with the right fingerprint and a made-up token", ApiResult.Unauthorized, result)
    }

    private companion object {
        const val ARG_HOST = "ypsHost"
        const val ARG_FINGERPRINT = "ypsFingerprint"
        const val SYNC_PORT = 47321

        /** Header-safe and never issued by YPS, so the PC answers 401 once the TLS handshake passes. */
        val TOKEN = "x".repeat(43)

        /** A lowercase hex digit other than [digit]. */
        fun otherHexDigit(digit: Char): Char = if (digit == '0') '1' else '0'
    }
}
