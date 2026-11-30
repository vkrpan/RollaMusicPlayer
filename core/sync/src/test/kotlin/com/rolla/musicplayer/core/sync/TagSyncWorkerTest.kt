package com.rolla.musicplayer.core.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * The periodic worker's check ([runPeriodicCheck], tag sync phase D, Task 4 fix round 1): Wi-Fi only, and nothing but
 * cancellation escapes, so the worker always returns success. The worker's entry-point call is exercised on the phone.
 */
class TagSyncWorkerTest {

    private val logs = mutableListOf<String>()

    @Test
    fun offWifi_runsNoCheck() = runTest {
        var checks = 0

        runPeriodicCheck(isOnWifi = { false }, check = { checks++ }, log = logs::add)

        assertEquals(0, checks)
    }

    @Test
    fun onWifi_runsOneCheck() = runTest {
        var checks = 0

        runPeriodicCheck(isOnWifi = { true }, check = { checks++ }, log = logs::add)

        assertEquals(1, checks)
    }

    @Test
    fun aFailingCheck_doesNotThrowAndIsLoggedByClassNameOnly() = runTest {
        val thrown = runCatching {
            runPeriodicCheck(
                isOnWifi = { true },
                check = { throw IllegalStateException("host.test") },
                log = logs::add,
            )
        }.exceptionOrNull()

        assertNull(thrown)
        assertEquals(listOf("periodic check failed: IllegalStateException"), logs)
    }

    @Test
    fun cancellation_propagates() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                runPeriodicCheck(isOnWifi = { true }, check = { throw CancellationException() }, log = logs::add)
            }
        }
    }
}
