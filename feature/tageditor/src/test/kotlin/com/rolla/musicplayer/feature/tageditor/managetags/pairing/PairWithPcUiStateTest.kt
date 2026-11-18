package com.rolla.musicplayer.feature.tageditor.managetags.pairing

import com.rolla.musicplayer.core.sync.net.DiscoveredPc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fingerprint text the owner compares with the PC's. The input is 32 consecutive bytes, so every group of 4 hex
 * characters is different and a repeated, dropped or reordered group changes the expected text.
 */
class PairWithPcUiStateTest {

    private val fingerprint = (0 until 32).joinToString("") { "%02x".format(it) }

    // 64 hex → 16 groups of 4, in order, four to a line. Mutations: repeat the first quarter, or reverse the groups →
    // the literal differs → RED.
    @Test
    fun groupedFingerprint_isSixteenGroupsOfFourInOrder() {
        val expected = "0001 0203 0405 0607\n" +
            "0809 0a0b 0c0d 0e0f\n" +
            "1011 1213 1415 1617\n" +
            "1819 1a1b 1c1d 1e1f"

        val grouped = groupedFingerprint(fingerprint)

        assertEquals(expected, grouped)
        assertEquals("every character, in order", fingerprint, grouped.replace(" ", "").replace("\n", ""))
        assertEquals(16, grouped.split(' ', '\n').size)
    }

    // The list row shows the first 4 groups: the confirm step's first line.
    @Test
    fun shortFingerprint_isTheFirstFourGroups() {
        assertEquals("0001 0203 0405 0607", shortFingerprint(fingerprint))
        assertEquals(groupedFingerprint(fingerprint).lines().first(), shortFingerprint(fingerprint))
    }

    // Never log or print a pairing code or an address (constraints; phase A's `***` rule): a debug log of the screen
    // state must show neither the typed code, nor the typed address or name, nor a found PC's address or fingerprint.
    // Mutation: the data class's default toString → the code and the address appear → RED.
    @Test
    fun toString_hidesTheCodeAndTheAddresses() {
        val pc = DiscoveredPc("192.168.1.20", 47321, fingerprint)
        val confirm = PairConfirm(pc, code = "493817", error = "Wrong code")
        val state = PairWithPcUiState(
            hasSearched = true,
            searchResults = listOf(pc),
            isAddressOpen = true,
            address = "my-pc.lan",
            confirm = confirm,
        )

        listOf(confirm.toString(), state.toString()).forEach { text ->
            listOf("493817", "my-pc.lan", "192.168.1.20", fingerprint).forEach { secret ->
                assertFalse("\"$secret\" in $text", text.contains(secret))
            }
        }
        assertTrue("still useful: $state", state.toString().contains("isAddressOpen=true"))
        assertTrue("still useful: $confirm", confirm.toString().contains("error=Wrong code"))
    }
}
