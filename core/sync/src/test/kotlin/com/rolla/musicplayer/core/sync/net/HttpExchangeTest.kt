package com.rolla.musicplayer.core.sync.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** [HttpExchange.toString] never prints the body: on `/pairing/complete` the body is the client's token. */
class HttpExchangeTest {

    private val token = "tok-Zq81-not-a-real-token"
    private val pairingBody = """{"clientId":"c9","token":"$token"}"""

    // RED on the data class's default toString, which prints the body. Mutation: print `body=$body` → RED on both
    // absence checks. Control: the exact expected string shows the status and the body's length do print.
    @Test
    fun toString_showsStatusAndBodyLengthOnly() {
        val text = HttpExchange(200, pairingBody, "30").toString()

        assertFalse("toString never shows the token", text.contains(token))
        assertFalse("toString never shows the body", text.contains("clientId"))
        assertEquals("HttpExchange(status=200, body=${pairingBody.length} chars, retryAfter=30)", text)
    }

    // RED on the default toString. Mutation: print the raw `retryAfter` → RED on the absence check. Control: no
    // header prints as null, and a number prints as the number (above).
    @Test
    fun toString_showsRetryAfterOnlyAsANumber() {
        val text = HttpExchange(429, "", "Wed, 21 Oct 2026 07:28:00 GMT $token").toString()

        assertFalse("a non-numeric Retry-After never prints", text.contains(token))
        assertEquals("HttpExchange(status=429, body=0 chars, retryAfter=***)", text)
        assertEquals("HttpExchange(status=500, body=0 chars, retryAfter=null)", HttpExchange(500, "", null).toString())
    }
}
