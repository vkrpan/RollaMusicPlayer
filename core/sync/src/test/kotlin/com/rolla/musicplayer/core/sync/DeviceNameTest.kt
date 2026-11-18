package com.rolla.musicplayer.core.sync

import com.rolla.musicplayer.core.sync.api.SyncWire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The name a phone pairs under (constraints: `Build.MODEL` trimmed, control characters removed, at most 64). */
class DeviceNameTest {

    @Test
    fun aModel_isTrimmed() {
        assertEquals("moto g84 5G", deviceName("  moto g84 5G \t"))
    }

    @Test
    fun noModel_orABlankOne_isAndroidPhone() {
        assertEquals("Android phone", deviceName(null))
        assertEquals("Android phone", deviceName(""))
        assertEquals("Android phone", deviceName("   "))
    }

    @Test
    fun controlCharacters_areRemoved() {
        assertEquals("motog84", deviceName("moto\u0007g84"))
        assertEquals("Pixel 8", deviceName("\u0000Pixel\u009F 8\n"))
        assertEquals("Android phone", deviceName("\u0001\u001B\u007F"))
    }

    @Test
    fun seventyCharacters_areCutTo64() {
        val name = deviceName("A".repeat(70))

        assertEquals("A".repeat(64), name)
    }

    @Test
    fun aCutBeforeASpace_isTrimmedAgain() {
        assertEquals("A".repeat(63), deviceName("A".repeat(63) + " B" + "C".repeat(10)))
    }

    @Test
    fun aCutNeverSplitsASurrogatePair() {
        val emoji = "🎵" // one code point, two UTF-16 units
        val name = deviceName("A".repeat(63) + emoji + "B")

        assertEquals("A".repeat(63), name)
    }

    @Test
    fun everyResult_isANameYpsAccepts() {
        listOf(null, "", " x ", "A".repeat(200), "\u0000", "A".repeat(63) + "🎵", "Ünïcödé 名前")
            .forEach { assertTrue("for $it", SyncWire.isValidDeviceName(deviceName(it))) }
    }
}
