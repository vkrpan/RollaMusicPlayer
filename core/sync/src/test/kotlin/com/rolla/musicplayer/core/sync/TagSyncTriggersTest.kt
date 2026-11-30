package com.rolla.musicplayer.core.sync

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Tag sync phase D, Task 3: the automatic triggers over fakes, in virtual time. App start and a list change (5 s after
 * the last one) request a check; checks run one at a time and only on Wi-Fi; the periodic check follows the pairing.
 */
class TagSyncTriggersTest {

    private val paired = MutableSharedFlow<Boolean>(extraBufferCapacity = 16)
    private val lists = MutableSharedFlow<Any>(extraBufferCapacity = 16)
    private var onWifi = true
    private var checks = 0
    private val logs = mutableListOf<String>()
    private val periodicCalls = mutableListOf<String>()
    private val uncaught = mutableListOf<Throwable>()
    private var failNextSchedule = false

    private val periodic = object : PeriodicSyncCheck {
        override fun schedule() {
            periodicCalls += "schedule"
            if (failNextSchedule) {
                failNextSchedule = false
                error("192.168.1.20 full disk") // An IllegalStateException.
            }
        }

        override fun cancel() {
            periodicCalls += "cancel"
        }
    }

    /** Like the app's SyncScope: a supervisor and a handler, so an uncaught failure shows here, not as a crash. */
    private fun TestScope.syncScope() = CoroutineScope(
        backgroundScope.coroutineContext + SupervisorJob(backgroundScope.coroutineContext.job) +
            CoroutineExceptionHandler { _, error -> uncaught += error },
    )

    private fun TestScope.started(
        lists: Flow<Any> = this@TagSyncTriggersTest.lists,
        check: suspend () -> Unit = { checks++ },
        hasUnsyncedListChanges: suspend () -> Boolean = { true },
    ): TagSyncTriggers = TagSyncTriggers(
        paired = paired,
        lists = lists,
        check = check,
        hasUnsyncedListChanges = hasUnsyncedListChanges,
        isOnWifi = { onWifi },
        periodic = periodic,
        scope = syncScope(),
        log = { logs += it },
    ).also {
        it.start()
        runCurrent()
    }

    @Test
    fun appStarted_onWifi_checksOnce() = runTest {
        val triggers = started()

        triggers.onAppStarted()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(1, checks)
    }

    // Mutation: no Wi-Fi gate → one check → RED.
    @Test
    fun appStarted_offWifi_checksNothing() = runTest {
        onWifi = false
        val triggers = started()

        triggers.onAppStarted()
        runCurrent()

        assertEquals(0, checks)
    }

    @Test
    fun offWifi_thenOnWifi_checksOnTheNextTrigger() = runTest {
        onWifi = false
        val triggers = started()
        triggers.onAppStarted()
        runCurrent()

        onWifi = true
        runCurrent()
        assertEquals("joining Wi-Fi alone is no trigger", 0, checks)

        triggers.onAppStarted()
        runCurrent()
        assertEquals(1, checks)
    }

    @Test
    fun listChange_checksAfter5s() = runTest {
        started()
        lists.tryEmit(listOf("A"))
        runCurrent()

        lists.tryEmit(listOf("A", "B"))
        runCurrent()
        advanceTimeBy(4_999)
        runCurrent()
        assertEquals("nothing before 5 s", 0, checks)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, checks)
    }

    // A sync's own apply changes the lists too; once applied they are synced, so no follow-up poll (walk fix W1).
    // Mutation: always request → one check → RED.
    @Test
    fun listChange_whenListsAreSynced_requestsNoCheck() = runTest {
        started(hasUnsyncedListChanges = { false })
        lists.tryEmit(listOf("A"))
        lists.tryEmit(listOf("B"))
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(0, checks)
    }

    @Test
    fun listChange_whenListsAreUnsynced_requestsOneCheck() = runTest {
        started(hasUnsyncedListChanges = { true })
        lists.tryEmit(listOf("A"))
        lists.tryEmit(listOf("B"))
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(1, checks)
    }

    // Unsure counts as unsynced, as in syncIfNeeded.
    @Test
    fun listChange_whenTheCompareThrows_stillRequestsACheck() = runTest {
        started(hasUnsyncedListChanges = { throw IllegalStateException("192.168.1.20") })
        lists.tryEmit(listOf("A"))
        lists.tryEmit(listOf("B"))
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(1, checks)
        assertFalse(logs.toString(), logs.any { "192.168" in it })
        assertEquals(emptyList<Throwable>(), uncaught)
    }

    // Mutation: no debounce → three checks → RED.
    @Test
    fun burstOfChanges_checksOnce() = runTest {
        started()
        lists.tryEmit(listOf("A"))
        runCurrent()

        for (next in listOf("B", "C", "D")) {
            lists.tryEmit(listOf(next))
            runCurrent()
            advanceTimeBy(1_000)
            runCurrent()
        }
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(1, checks)
    }

    // Room's first emission is the current lists, not a change. Mutation: no drop(1) → one check → RED.
    @Test
    fun firstListEmission_checksNothing() = runTest {
        started()

        lists.tryEmit(listOf("A"))
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(0, checks)
    }

    // Mutation: no distinctUntilChanged → a second check for the same lists → RED.
    @Test
    fun identicalListsAgain_checkNothing() = runTest {
        started()
        lists.tryEmit(listOf("A"))
        lists.tryEmit(listOf("B"))
        runCurrent()
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals("a real change checks (control)", 1, checks)

        lists.tryEmit(listOf("B"))
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(1, checks)
    }

    // Mutations: a rendezvous channel drops both requests (one check in all); an unbounded one runs two more → RED.
    @Test
    fun requestsDuringACheck_runOneMoreCheck() = runTest {
        val gates = Channel<Unit>(Channel.UNLIMITED)
        var running = 0
        var mostAtOnce = 0
        val triggers = started(
            check = {
                checks++
                running++
                mostAtOnce = maxOf(mostAtOnce, running)
                gates.receive()
                running--
            },
        )
        triggers.onAppStarted()
        runCurrent()
        assertEquals("the first check runs", 1, checks)

        triggers.onAppStarted()
        triggers.onAppStarted()
        runCurrent()
        assertEquals("nothing overlaps the running check", 1, checks)

        gates.trySend(Unit)
        runCurrent()
        gates.trySend(Unit)
        runCurrent()

        assertEquals(2, checks)
        assertEquals(1, mostAtOnce)
    }

    @Test
    fun checkFailure_isLogged_laterChecksRun() = runTest {
        val triggers = started(
            check = {
                checks++
                if (checks == 1) error("192.168.1.20 tok-SECRET") // An IllegalStateException.
            },
        )

        triggers.onAppStarted()
        runCurrent()
        triggers.onAppStarted()
        runCurrent()

        assertEquals(2, checks)
        assertTrue(logs.toString(), logs.any { "IllegalStateException" in it })
        assertFalse(logs.toString(), logs.any { "SECRET" in it || "192.168" in it })
        assertEquals(emptyList<Throwable>(), uncaught)
    }

    // Mutation: no catch on the lists flow → nothing logged (the failure escapes to the scope) → RED.
    @Test
    fun listFlowFailure_isLogged_appStartStillChecks() = runTest {
        val triggers = started(lists = flow { throw IOException("192.168.1.20") })

        assertTrue(logs.toString(), logs.any { "IOException" in it })
        assertFalse(logs.toString(), logs.any { "192.168" in it })

        triggers.onAppStarted()
        runCurrent()
        assertEquals(1, checks)
    }

    @Test
    fun paired_schedules_unpaired_cancels() = runTest {
        started()

        paired.tryEmit(true)
        runCurrent()
        paired.tryEmit(true)
        runCurrent()
        paired.tryEmit(false)
        runCurrent()

        assertEquals(listOf("schedule", "cancel"), periodicCalls)
    }

    // Mutation: no catch around schedule/cancel → the pairing collector ends, cancel never runs → RED.
    @Test
    fun scheduleFailure_isLogged_laterUnpairStillCancels() = runTest {
        failNextSchedule = true
        started()

        paired.tryEmit(true)
        runCurrent()
        paired.tryEmit(false)
        runCurrent()

        assertEquals(listOf("schedule", "cancel"), periodicCalls)
        assertTrue(logs.toString(), logs.any { "IllegalStateException" in it })
        assertFalse(logs.toString(), logs.any { "192.168" in it })
        assertEquals(emptyList<Throwable>(), uncaught)
    }
}
