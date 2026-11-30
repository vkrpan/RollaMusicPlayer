package com.rolla.musicplayer.core.sync

import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagIds
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.FileOpKind
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.sync.api.ApiResult
import com.rolla.musicplayer.core.sync.api.PairingResponse
import com.rolla.musicplayer.core.sync.api.RevisionResponse
import com.rolla.musicplayer.core.sync.api.SyncCounters
import com.rolla.musicplayer.core.sync.api.SyncEndpoint
import com.rolla.musicplayer.core.sync.api.SyncResponse
import com.rolla.musicplayer.core.sync.net.DiscoveredPc
import com.rolla.musicplayer.core.sync.pairing.SyncPairing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Tag sync phase B, Task 4: the engine over fakes (no network, no device), in virtual time. Synthetic values only:
 * never the real PC's address, fingerprint or a real token.
 */
@Suppress("LargeClass")
class TagSyncEngineTest {

    private val host = "192.168.1.20"
    private val newHost = "192.168.1.31"
    private val fingerprint = "ab".repeat(32)
    private val otherFingerprint = "cd".repeat(32)
    private val token = "tok-SECRET-0123456789"
    private val code = "482915"
    private val epoch = 1_800_000_000_000L

    private val pairing = SyncPairing(
        host = host,
        port = 47321,
        fingerprint = fingerprint,
        clientId = "client-1",
        token = token,
        deviceName = "Pixel 8",
    )

    private val phoneTag = CustomTag(CustomTagKind.TAG, 1, "Chill")
    private val phoneSubTag = CustomTag(CustomTagKind.SUBTAG, 1, "Live")
    private val serverTag = CustomTag(CustomTagKind.TAG, 3, "Workout")
    private val newPhoneTag = CustomTag(CustomTagKind.TAG, 2, "Made during the sync")
    private val ops = listOf(FileOp(CustomTagKind.TAG, FileOpKind.REMAP, 4, 3))

    private val events = EventLog()
    private val phone = FakePhoneLists(CustomTagListFile(tags = listOf(phoneTag), subTags = listOf(phoneSubTag)))
    private val tags = FakeCustomTagRepository(phone)
    private val sync = FakeTagSyncRepository(phone, events)
    private val store = FakePairingStore(pairing, events)
    private val discovery = FakeDiscovery()
    private val api = FakeTagSyncApi()
    private val logs = mutableListOf<String>()

    private fun TestScope.engine(
        deviceModel: String? = "Pixel 8",
        onSyncEnded: (SyncOutcome, Int) -> Unit = { _, _ -> },
    ) = TagSyncEngine(
        api = api,
        discovery = discovery,
        store = store,
        tags = tags,
        sync = sync,
        clock = { epoch + testScheduler.currentTime },
        scope = backgroundScope,
        deviceModel = deviceModel,
        log = { logs += it },
        onSyncEnded = onSyncEnded,
    )

    /** YPS's merge as far as these tests need it: what was sent plus [serverTag], at [revision]. */
    private fun merged(call: SyncCall, revision: Long = 8): ApiResult<SyncResponse> {
        val lists = call.request.lists
        return ApiResult.Ok(
            SyncResponse(
                revision = revision,
                lists = lists.copy(tags = (lists.tags + serverTag).sortedBy { it.id }),
                counters = SyncCounters(tag = 3, subTag = 1),
                fileOps = ops,
            ),
        )
    }

    private fun assertNoSecretsLogged() {
        val secrets = listOf(host, newHost, fingerprint, otherFingerprint, token, code)
        logs.forEach { line -> secrets.forEach { assertFalse("logged a secret: $line", line.contains(it)) } }
    }

    // ---------------------------------------------------------------------------------------------- syncNow, mapping

    @Test
    fun syncNow_notPaired_isNotPairedAndCallsNothing() = runTest {
        store.pairing = null
        val engine = engine()

        assertEquals(SyncOutcome.NotPaired, engine.syncNow())
        assertEquals(SyncOutcome.NotPaired, engine.lastOutcome.value)
        assertTrue(api.syncCalls.isEmpty())
        assertEquals(0, tags.exports)
    }

    @Test
    fun syncNow_ok_sendsTheExportFromTheStoredBaseAndAppliesTheAnswer() = runTest {
        sync.setState(TagSyncState(revision = 7, lastSyncedAt = epoch - 1, lastNewCount = 0))
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()

        val outcome = engine.syncNow()

        val sent = CustomTagListFile(tags = listOf(phoneTag), subTags = listOf(phoneSubTag))
        val call = api.syncCalls.single()
        assertEquals(pairing.endpoint, call.endpoint)
        assertEquals(token, call.token)
        assertEquals("client-1", call.request.clientId)
        assertEquals(7L, call.request.baseRevision)
        assertEquals(sent, call.request.lists)
        val apply = sync.applyCalls.single()
        assertEquals(sent, apply.sent)
        assertEquals(listOf(phoneTag, serverTag), apply.merged.tags)
        assertEquals(CustomTagIds(tagIds = setOf(3L), subTagIds = setOf(1L)), apply.counters)
        assertEquals(8L, apply.revision)
        assertEquals(ops, apply.ops)
        assertEquals(SyncOutcome.Synced(newCount = 1, at = apply.now), outcome)
        assertEquals(epoch, apply.now)
        assertEquals(outcome, engine.lastOutcome.value)
        assertFalse(engine.isSyncing.value)
    }

    @Test
    fun syncNow_beforeTheFirstSync_sendsBaseZero() = runTest {
        api.onSync = { call, _ -> merged(call) }

        engine().syncNow()

        assertEquals(0L, api.syncCalls.single().request.baseRevision)
    }

    @Test
    fun syncNow_mapsEveryRefusalOfTheApi() = runTest {
        val cases = listOf(
            ApiResult.Unauthorized to SyncOutcome.PairingInvalid,
            ApiResult.Forbidden("clientId mismatch") to SyncOutcome.PairingInvalid,
            ApiResult.PinMismatch to SyncOutcome.PairingInvalid,
            ApiResult.NotSeeded to SyncOutcome.PcNotSetUp,
            ApiResult.RateLimited(5) to SyncOutcome.PcBusy,
            ApiResult.ServerError to SyncOutcome.PcBusy,
            ApiResult.Rejected(400, "bad request") to SyncOutcome.Rejected,
            ApiResult.Rejected(413, null) to SyncOutcome.Rejected,
            ApiResult.Rejected(415, null) to SyncOutcome.Rejected,
            ApiResult.Malformed to SyncOutcome.Rejected,
            ApiResult.PairingExpired to SyncOutcome.Rejected,
        )
        val engine = engine()
        cases.forEach { (result, expected) ->
            api.onSync = { _, _ -> result }
            assertEquals("for $result", expected, engine.syncNow())
            assertEquals(expected, engine.lastOutcome.value)
        }
        assertTrue("nothing applied", sync.applyCalls.isEmpty())
        assertTrue("no discovery for an answer", discovery.calls.isEmpty())
        assertEquals(cases.size, api.syncCalls.size)
    }

    @Test
    fun syncNow_invalidMergedLists_isRejected() = runTest {
        sync.invalid = true
        api.onSync = { call, _ -> merged(call) }

        assertEquals(SyncOutcome.Rejected, engine().syncNow())
        assertEquals(1, api.syncCalls.size)
    }

    @Test
    fun syncNow_applyThrows_isRejectedAndLogsOnlyTheClassName() = runTest {
        sync.applyFailure = IllegalStateException("damaged pending row for song $host")
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()

        assertEquals(SyncOutcome.Rejected, engine.syncNow())
        assertEquals(SyncOutcome.Rejected, engine.lastOutcome.value)
        assertFalse(engine.isSyncing.value)
        assertTrue(logs.any { it.contains("IllegalStateException") })
        assertFalse(logs.any { it.contains("damaged pending row") })
        assertNoSecretsLogged()
    }

    @Test
    fun syncNow_exportOrStateThrows_isRejected() = runTest {
        val engine = engine()
        api.onSync = { call, _ -> merged(call) }

        tags.exportFailure = IllegalStateException("export")
        assertEquals(SyncOutcome.Rejected, engine.syncNow())
        tags.exportFailure = null
        sync.stateFailure = IllegalStateException("state")
        assertEquals(SyncOutcome.Rejected, engine.syncNow())
        assertTrue(api.syncCalls.isEmpty())
    }

    // --------------------------------------------------------------------------- Review Focus 1: compare-and-swap

    @Test
    fun localChangeDuringSync_retriesAndKeepsTheNewTag() = runTest {
        sync.setState(TagSyncState(revision = 7, lastSyncedAt = epoch - 1, lastNewCount = 0))
        // The PC answers at revision 8, then 9: its revision moves on with every merge.
        api.onSync = { call, n -> merged(call, revision = 7L + n) }
        // The user creates a tag after the first request left and before its answer is applied.
        sync.beforeApply = { n -> if (n == 1) phone.lists = phone.lists.copy(tags = phone.lists.tags + newPhoneTag) }
        val engine = engine()

        val outcome = engine.syncNow()

        assertEquals(2, api.syncCalls.size)
        assertEquals("the retry keeps the old base", listOf(7L, 7L), api.syncCalls.map { it.request.baseRevision })
        assertTrue(newPhoneTag in api.syncCalls[1].request.lists.tags)
        assertEquals(listOf(phoneTag, newPhoneTag, serverTag), phone.lists.tags)
        assertEquals(9L, sync.applyCalls.last().revision)
        assertTrue(outcome is SyncOutcome.Synced)
    }

    @Test
    fun listsChangedThreeTimes_isPcBusy() = runTest {
        sync.setState(TagSyncState(revision = 7, lastSyncedAt = epoch - 1, lastNewCount = 0))
        api.onSync = { call, n -> merged(call, revision = 7L + n) }
        var next = 10L
        sync.beforeApply = { _ ->
            phone.lists = phone.lists.copy(tags = phone.lists.tags + CustomTag(CustomTagKind.TAG, next, "T$next"))
            next++
        }

        assertEquals(SyncOutcome.PcBusy, engine().syncNow())
        assertEquals(3, api.syncCalls.size)
        assertEquals(listOf(7L, 7L, 7L), api.syncCalls.map { it.request.baseRevision })
    }

    // ------------------------------------------------------------------------ Review Focus 3: the PC moved (DHCP)

    @Test
    fun unreachable_rediscoversByPinnedFingerprint() = runTest {
        // An impostor answers first; the genuine PC (pinned fingerprint) answers from its new address and port.
        discovery.replies = listOf(
            DiscoveredPc(host = "192.168.1.66", port = 47321, fingerprint = otherFingerprint),
            DiscoveredPc(host = newHost, port = 47322, fingerprint = fingerprint),
        )
        api.onSync = { call, _ ->
            if (call.endpoint.host == host) ApiResult.Unreachable("SocketTimeoutException") else merged(call)
        }
        val engine = engine()

        val outcome = engine.syncNow()

        assertTrue(outcome is SyncOutcome.Synced)
        assertEquals("discovery on the paired port", pairing.port, discovery.calls.single().port)
        assertEquals(2, api.syncCalls.size)
        assertEquals(SyncEndpoint(newHost, 47322, fingerprint), api.syncCalls[1].endpoint)
        assertEquals(pairing.copy(host = newHost, port = 47322), store.pairing)
        assertEquals(1, store.saved.size)
        assertNoSecretsLogged()
    }

    @Test
    fun unreachable_onlyAnotherFingerprintAnswers_isPcNotReachable() = runTest {
        discovery.replies = listOf(DiscoveredPc(host = newHost, port = 47321, fingerprint = otherFingerprint))
        api.onSync = { _, _ -> ApiResult.Unreachable("ConnectException") }
        val engine = engine()

        assertEquals(SyncOutcome.PcNotReachable, engine.syncNow())
        assertEquals("never sent to the impostor", 1, api.syncCalls.size)
        assertEquals(pairing, store.pairing)
        assertNoSecretsLogged()
    }

    @Test
    fun unreachable_retryAtTheNewAddressFails_isPcNotReachableAndKeepsTheOldHost() = runTest {
        discovery.replies = listOf(DiscoveredPc(host = newHost, port = 47321, fingerprint = fingerprint))
        listOf(ApiResult.Unreachable("ConnectException"), ApiResult.PinMismatch, ApiResult.RefusedAddress)
            .forEach { retry ->
                api.syncCalls.clear()
                discovery.calls.clear()
                api.onSync = { _, n -> if (n == 1) ApiResult.Unreachable("ConnectException") else retry }

                assertEquals("retry $retry", SyncOutcome.PcNotReachable, engine().syncNow())
                assertEquals("retried once", 2, api.syncCalls.size)
                assertEquals("discovered once", 1, discovery.calls.size)
                assertEquals(pairing, store.pairing)
            }
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun refusedAddress_rediscoversToo() = runTest {
        discovery.replies = listOf(DiscoveredPc(host = newHost, port = 47321, fingerprint = fingerprint))
        api.onSync = { call, n -> if (n == 1) ApiResult.RefusedAddress else merged(call) }

        assertTrue(engine().syncNow() is SyncOutcome.Synced)
        assertEquals(newHost, store.pairing?.host)
    }

    @Test
    fun unreachable_discoveryCannotSend_isPcNotReachable() = runTest {
        discovery.failure = IOException("Network is unreachable")
        api.onSync = { _, _ -> ApiResult.Unreachable("ConnectException") }
        val engine = engine()

        assertEquals(SyncOutcome.PcNotReachable, engine.syncNow())
        assertTrue(logs.none { it.contains("Network is unreachable") })
    }

    @Test
    fun unreachable_newHostCannotBeSaved_stillSyncs() = runTest {
        discovery.replies = listOf(DiscoveredPc(host = newHost, port = 47321, fingerprint = fingerprint))
        store.saveFailure = IOException("disk full")
        api.onSync = { call, n -> if (n == 1) ApiResult.Unreachable("ConnectException") else merged(call) }

        assertTrue(engine().syncNow() is SyncOutcome.Synced)
        assertEquals(pairing, store.pairing)
        assertTrue(logs.any { it.contains("IOException") })
        assertNoSecretsLogged()
    }

    // ------------------------------------------------------------------- Review Focus 5: single flight and unpair

    @Test
    fun syncTwice_runsOnce() = runTest {
        val gate = CompletableDeferred<Unit>()
        api.onSync = { call, _ ->
            gate.await()
            merged(call)
        }
        val engine = engine()

        val first = async { engine.syncNow() }
        runCurrent()
        assertTrue(engine.isSyncing.value)
        val second = async { engine.syncNow() }
        runCurrent()
        gate.complete(Unit)

        val outcomes = listOf(first.await(), second.await())
        assertEquals(1, api.syncCalls.size)
        assertEquals(outcomes[0], outcomes[1])
        assertTrue(outcomes[0] is SyncOutcome.Synced)
        assertFalse(engine.isSyncing.value)

        // A tap after the run ended starts a new one.
        engine.syncNow()
        assertEquals(2, api.syncCalls.size)
    }

    @Test
    fun syncNow_applied_carriesTheQueuedSongCount() = runTest {
        sync.queuedSongs = 4
        api.onSync = { call, _ -> merged(call) }

        val outcome = engine().syncNow()

        assertEquals(SyncOutcome.Synced(newCount = 1, at = epoch, queuedSongs = 4), outcome)
    }

    @Test
    fun syncTwice_tellsTheRunsOutcomeOnce() = runTest {
        val gate = CompletableDeferred<Unit>()
        api.onSync = { call, _ ->
            gate.await()
            merged(call)
        }
        val ended = mutableListOf<SyncOutcome>()
        val engine = engine(onSyncEnded = { outcome, _ -> ended += outcome })

        val first = async { engine.syncNow() }
        runCurrent()
        val second = async { engine.syncNow() }
        runCurrent()
        gate.complete(Unit)

        assertEquals(listOf(first.await()), ended)
        assertEquals(first.await(), second.await())
    }

    // Final review M2 (ruling): the notification's N is the whole queue after the sync, the banner's N, not the rows
    // this sync queued; with nothing queued the count is not read and 0 is passed. Mutation: pass queuedSongs → 1 →
    // RED.
    @Test
    fun syncEnded_queuedFileUpdates_tellsTheWholeQueuesCount() = runTest {
        sync.queuedSongs = 1
        sync.pendingCount.value = 15
        api.onSync = { call, _ -> merged(call) }
        val ended = mutableListOf<Pair<SyncOutcome, Int>>()
        val engine = engine(onSyncEnded = { outcome, pending -> ended += outcome to pending })

        val outcome = engine.syncNow()
        sync.queuedSongs = 0
        val second = engine.syncNow()

        assertEquals(listOf(outcome to 15, second to 0), ended)
    }

    // Final review M1: the notifier failing never makes syncNow throw (nor any joined caller): the outcome is returned
    // and only the exception's class name is logged. Mutation: call onSyncEnded without the catch → syncNow throws →
    // RED.
    @Test
    fun syncEnded_notifierThrows_syncNowStillReturnsTheOutcome() = runTest {
        api.onSync = { call, _ -> merged(call) }
        val engine = engine(onSyncEnded = { _, _ -> throw IllegalStateException("channel at $host") })

        val outcome = runCatching { engine.syncNow() }.getOrElse { it }

        assertTrue("syncNow returns the outcome, never throws: $outcome", outcome is SyncOutcome.Synced)
        assertEquals(1, sync.applyCalls.size)
        assertEquals(listOf("notifying failed: IllegalStateException"), logs)
    }

    @Test
    fun firstCallerCancelled_theJoinedRunStillFinishes() = runTest {
        val gate = CompletableDeferred<Unit>()
        api.onSync = { call, _ ->
            gate.await()
            merged(call)
        }
        val engine = engine()

        val first = launch { engine.syncNow() }
        runCurrent()
        val second = async { engine.syncNow() }
        runCurrent()
        first.cancel()
        runCurrent()
        gate.complete(Unit)

        assertTrue(second.await() is SyncOutcome.Synced)
        assertEquals(1, sync.applyCalls.size)
    }

    @Test
    fun unpairDuringSync_clearsAfterIt() = runTest {
        val gate = CompletableDeferred<Unit>()
        api.onSync = { call, _ ->
            gate.await()
            merged(call)
        }
        val engine = engine()

        val running = async { engine.syncNow() }
        runCurrent()
        val unpair = launch { engine.unpair() }
        runCurrent()
        assertEquals("unpair waits for the sync", pairing, store.pairing)
        assertTrue(events.events.isEmpty())

        gate.complete(Unit)
        assertTrue(running.await() is SyncOutcome.Synced)
        unpair.join()

        assertEquals(listOf("apply", "clearPairing", "clearSyncState"), events.events)
        assertNull(store.pairing)
        assertNull(engine.lastOutcome.value)
        assertFalse(engine.observePaired().first())
        assertEquals(SyncOutcome.NotPaired, engine.syncNow())
    }

    @Test
    fun pairDuringSync_waitsForIt() = runTest {
        val gate = CompletableDeferred<Unit>()
        api.onSync = { call, n ->
            if (n == 1) gate.await()
            merged(call)
        }
        api.onPair = { ApiResult.Ok(PairingResponse(clientId = "client-2", token = "tok-NEW")) }
        val engine = engine()

        val running = async { engine.syncNow() }
        runCurrent()
        val pairs = async { engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code) }
        runCurrent()
        assertTrue("pairing waits for the running sync", api.pairCalls.isEmpty())

        gate.complete(Unit)
        running.await()
        assertEquals(PairOutcome.Paired, pairs.await())
        assertEquals(listOf("apply", "save", "clearSyncState", "apply"), events.events)
    }

    // Phase C, Task 4 fix: Apply writes a file and its links inside runExclusive, so no sync plans between the two.
    // Mutation: run the block without the mutex → it runs while the sync is held → RED.
    @Test
    fun runExclusive_waitsForARunningSync() = runTest {
        val gate = CompletableDeferred<Unit>()
        api.onSync = { call, _ ->
            gate.await()
            merged(call)
        }
        val engine = engine()

        val running = async { engine.syncNow() }
        runCurrent()
        val exclusive = async {
            engine.runExclusive {
                events.add("exclusive")
                "the block's result"
            }
        }
        runCurrent()
        assertTrue("the block waits for the running sync", events.events.isEmpty())

        gate.complete(Unit)
        assertTrue(running.await() is SyncOutcome.Synced)

        assertEquals("the block's result", exclusive.await())
        assertEquals(listOf("apply", "exclusive"), events.events)
    }

    // The other way round: a sync requested while a block holds the engine is sent only once the block ends.
    // Mutation: run the block without the mutex → the sync is sent while the block runs → RED.
    @Test
    fun syncDuringRunExclusive_waitsForTheBlock() = runTest {
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()
        val release = CompletableDeferred<Unit>()

        val exclusive = async {
            engine.runExclusive {
                events.add("exclusive")
                release.await()
            }
        }
        runCurrent()
        val sync = async { engine.syncNow() }
        runCurrent()
        assertTrue("the sync waits for the block", api.syncCalls.isEmpty())

        release.complete(Unit)
        exclusive.await()

        assertTrue(sync.await() is SyncOutcome.Synced)
        assertEquals(listOf("exclusive", "apply"), events.events)
    }

    // ------------------------------------------------------------------------------------------------------- pair

    @Test
    fun pair_ok_savesThePairingClearsTheStateAndSyncsFromBaseZero() = runTest {
        store.pairing = null
        sync.setState(TagSyncState(revision = 7, lastSyncedAt = epoch - 1, lastNewCount = 0))
        api.onPair = { ApiResult.Ok(PairingResponse(clientId = "client-2", token = "tok-NEW")) }
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()
        val pc = DiscoveredPc(newHost, 47322, fingerprint)

        assertEquals(PairOutcome.Paired, engine.pair(pc, code))

        assertEquals(PairCall(SyncEndpoint(newHost, 47322, fingerprint), code, "Pixel 8"), api.pairCalls.single())
        val expected = SyncPairing(newHost, 47322, fingerprint, "client-2", "tok-NEW", "Pixel 8")
        assertEquals(expected, store.pairing)
        assertEquals(listOf("save", "clearSyncState", "apply"), events.events)
        val first = api.syncCalls.single()
        assertEquals(0L, first.request.baseRevision)
        assertEquals("tok-NEW", first.token)
        assertEquals("client-2", first.request.clientId)
        assertTrue(engine.lastOutcome.value is SyncOutcome.Synced)
        assertTrue(engine.observePaired().first())
        assertNoSecretsLogged()
    }

    @Test
    fun pair_firstSyncFails_isStillPaired() = runTest {
        api.onPair = { ApiResult.Ok(PairingResponse(clientId = "client-2", token = "tok-NEW")) }
        api.onSync = { _, _ -> ApiResult.ServerError }
        val engine = engine()

        assertEquals(PairOutcome.Paired, engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code))
        assertEquals(SyncOutcome.PcBusy, engine.lastOutcome.value)
    }

    @Test
    fun pair_mapsEveryRefusal_andSavesNothing() = runTest {
        val cases = listOf(
            ApiResult.Forbidden("wrong code") to PairOutcome.WrongCode,
            ApiResult.PairingExpired to PairOutcome.CodeExpired,
            ApiResult.RateLimited(30) to PairOutcome.TooManyAttempts,
            ApiResult.NotSeeded to PairOutcome.PcNotSetUp,
            ApiResult.Unreachable("ConnectException") to PairOutcome.PcNotReachable,
            ApiResult.RefusedAddress to PairOutcome.PcNotReachable,
            ApiResult.PinMismatch to PairOutcome.Failed,
            ApiResult.Unauthorized to PairOutcome.Failed,
            ApiResult.Rejected(400, null) to PairOutcome.Failed,
            ApiResult.ServerError to PairOutcome.Failed,
            ApiResult.Malformed to PairOutcome.Failed,
        )
        store.pairing = null
        val engine = engine()
        cases.forEach { (result, expected) ->
            api.onPair = { result }
            assertEquals("for $result", expected, engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code))
        }
        assertNull(store.pairing)
        assertEquals(0, sync.clears)
        assertTrue(api.syncCalls.isEmpty())
        assertNull(engine.lastOutcome.value)
        assertNoSecretsLogged()
    }

    @Test
    fun pair_saveFails_isFailedAndDoesNotSync() = runTest {
        store.pairing = null
        store.saveFailure = IOException("disk full")
        api.onPair = { ApiResult.Ok(PairingResponse(clientId = "client-2", token = "tok-NEW")) }
        val engine = engine()

        assertEquals(PairOutcome.Failed, engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code))
        assertEquals(0, sync.clears)
        assertTrue(api.syncCalls.isEmpty())
        assertFalse(engine.observePaired().first())
    }

    @Test
    fun pair_clearingTheOldStateFails_isFailedAndLeavesNoPairing() = runTest {
        sync.clearFailure = IllegalStateException("db")
        api.onPair = { ApiResult.Ok(PairingResponse(clientId = "client-2", token = "tok-NEW")) }
        val engine = engine()

        assertEquals(PairOutcome.Failed, engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code))
        assertNull("no new pairing on an old base", store.pairing)
        assertTrue(api.syncCalls.isEmpty())
    }

    @Test
    fun pair_withoutAModelName_sendsAndroidPhone() = runTest {
        api.onPair = { ApiResult.Rejected(400, null) }

        engine(deviceModel = null).pair(DiscoveredPc(newHost, 47321, fingerprint), code)

        assertEquals("Android phone", api.pairCalls.single().deviceName)
    }

    // ----------------------------------------------------------------------------------------------- observePaired

    @Test
    fun observePaired_followsTheStorePairAndUnpair() = runTest {
        store.pairing = null
        api.onPair = { ApiResult.Ok(PairingResponse(clientId = "client-2", token = "tok-NEW")) }
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch { engine.observePaired().collect { seen += it } }
        runCurrent()

        engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code)
        runCurrent()
        engine.unpair()
        runCurrent()

        assertEquals(listOf(false, true, false), seen)
    }

    @Test
    fun observePaired_readsAnExistingPairing() = runTest {
        assertTrue(engine().observePaired().first())
    }

    @Test
    fun unpair_keepsNothingButThePendingFileUpdates() = runTest {
        api.onSync = { _, _ -> ApiResult.ServerError }
        val engine = engine()
        engine.syncNow()
        assertEquals(SyncOutcome.PcBusy, engine.lastOutcome.value)

        engine.unpair()
        advanceUntilIdle()

        assertNull(store.pairing)
        assertEquals(1, sync.clears)
        assertNull(engine.lastOutcome.value)
    }

    // ------------------------------------------------------------------------------------------ fix round 1

    @Test
    fun pair_callerCancelledAfterOk_stillSavesClearsAndShowsPaired() = runTest {
        store.pairing = null
        sync.setState(TagSyncState(revision = 7, lastSyncedAt = epoch - 1, lastNewCount = 0))
        val saveGate = CompletableDeferred<Unit>()
        store.saveGate = saveGate
        api.onPair = { ApiResult.Ok(PairingResponse(clientId = "client-2", token = "tok-NEW")) }
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()

        val caller = launch { engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code) }
        runCurrent()
        assertEquals("the API answered Ok and the save is in progress", 1, api.pairCalls.size)
        caller.cancel()
        runCurrent()
        saveGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(caller.isCancelled)
        assertEquals(SyncPairing(newHost, 47321, fingerprint, "client-2", "tok-NEW", "Pixel 8"), store.pairing)
        assertEquals(1, sync.clears)
        assertNull("the old base is gone", sync.state())
        assertTrue(engine.observePaired().first())
    }

    @Test
    fun syncNow_unexpectedFailureInTheRun_isRejectedForEveryJoinedCaller() = runTest {
        val gate = CompletableDeferred<Unit>()
        tags.exportFailure = IllegalStateException("export of $host")
        val engine = engine()
        // Hold the run behind the mutex (a pairing in progress) so the second caller joins it.
        api.onPair = {
            gate.await()
            ApiResult.Rejected(400, null)
        }
        val pairing = launch { engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code) }
        runCurrent()

        val first = async { engine.syncNow() }
        runCurrent()
        val second = async { engine.syncNow() }
        runCurrent()
        gate.complete(Unit)
        pairing.join()

        assertEquals(SyncOutcome.Rejected, first.await())
        assertEquals(SyncOutcome.Rejected, second.await())
        assertEquals("one run", 1, tags.exports)
        assertTrue(api.syncCalls.isEmpty())
        assertEquals(SyncOutcome.Rejected, engine.lastOutcome.value)
        assertTrue(logs.any { it.contains("IllegalStateException") })
        assertFalse(logs.any { it.contains("export of") })
        assertNoSecretsLogged()
    }

    @Test
    fun syncNow_storeBreaksItsContract_isRejectedForEveryJoinedCaller() = runTest {
        val gate = CompletableDeferred<Unit>()
        store.loadFailure = IllegalStateException("pairing file at $host")
        val engine = engine()
        // Hold the run behind the mutex (a pairing in progress) so the second caller joins it.
        api.onPair = {
            gate.await()
            ApiResult.Rejected(400, null)
        }
        val pairing = launch { engine.pair(DiscoveredPc(newHost, 47321, fingerprint), code) }
        runCurrent()

        val first = async { engine.syncNow() }
        runCurrent()
        val second = async { engine.syncNow() }
        runCurrent()
        gate.complete(Unit)
        pairing.join()

        assertEquals(SyncOutcome.Rejected, first.await())
        assertEquals(SyncOutcome.Rejected, second.await())
        assertEquals(SyncOutcome.Rejected, engine.lastOutcome.value)
        assertFalse(engine.isSyncing.value)
        assertTrue(logs.any { it.contains("IllegalStateException") })
        assertFalse(logs.any { it.contains("pairing file at") })
        assertNoSecretsLogged()
    }

    // ------------------------------------------------------------------------------------- syncIfNeeded (phase D)

    private val synced7 = TagSyncState(revision = 7, lastSyncedAt = epoch - 1, lastNewCount = 0)

    private fun revisionOk(revision: Long) = ApiResult.Ok(RevisionResponse(revision, localFileOpsPending = false))

    @Test
    fun syncIfNeeded_notPaired_returnsNullAndCallsNothing() = runTest {
        store.pairing = null
        sync.unsyncedListChanges = true
        val engine = engine()

        assertNull(engine.syncIfNeeded())

        assertTrue(api.revisionCalls.isEmpty())
        assertTrue(api.syncCalls.isEmpty())
        assertTrue(discovery.calls.isEmpty())
        assertEquals(0, tags.exports)
        assertNull(engine.lastOutcome.value)
    }

    @Test
    fun syncIfNeeded_noState_syncsWithoutPoll() = runTest {
        api.revisionResult = revisionOk(0)
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()

        val outcome = engine.syncIfNeeded()

        assertTrue(api.revisionCalls.isEmpty())
        assertEquals(0L, api.syncCalls.single().request.baseRevision)
        assertTrue(outcome is SyncOutcome.Synced)
        assertEquals(outcome, engine.lastOutcome.value)
    }

    @Test
    fun syncIfNeeded_localChanges_syncsWithoutPoll() = runTest {
        sync.setState(synced7)
        sync.unsyncedListChanges = true
        api.revisionResult = revisionOk(7)
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()

        val outcome = engine.syncIfNeeded()

        assertTrue(api.revisionCalls.isEmpty())
        assertEquals(7L, api.syncCalls.single().request.baseRevision)
        assertTrue(outcome is SyncOutcome.Synced)
    }

    @Test
    fun syncIfNeeded_sameRevision_returnsNullAndSendsNothing() = runTest {
        sync.setState(synced7)
        api.revisionResult = revisionOk(7)
        val engine = engine()

        assertNull(engine.syncIfNeeded())

        assertEquals(pairing.endpoint to token, api.revisionCalls.single())
        assertTrue(api.syncCalls.isEmpty())
        assertEquals(0, tags.exports)
        assertNull(engine.lastOutcome.value)
        assertNoSecretsLogged()
    }

    @Test
    fun syncIfNeeded_revisionMoved_syncs() = runTest {
        sync.setState(synced7)
        api.revisionResult = revisionOk(9)
        api.onSync = { call, _ -> merged(call, revision = 9) }
        val engine = engine()

        val outcome = engine.syncIfNeeded()

        assertEquals(1, api.revisionCalls.size)
        assertEquals(7L, api.syncCalls.single().request.baseRevision)
        assertTrue(outcome is SyncOutcome.Synced)
        assertEquals(9L, sync.state()?.revision)
    }

    @Test
    fun syncIfNeeded_pollUnreachable_endsAsSyncNowDoes() = runTest {
        sync.setState(synced7)
        api.revisionResult = ApiResult.Unreachable("ConnectException")
        api.onSync = { _, _ -> ApiResult.Unreachable("ConnectException") }
        val engine = engine()

        assertEquals(SyncOutcome.PcNotReachable, engine.syncIfNeeded())

        assertEquals(1, api.revisionCalls.size)
        assertEquals(1, discovery.calls.size)
        assertEquals(SyncOutcome.PcNotReachable, engine.lastOutcome.value)
        assertNoSecretsLogged()
    }

    // Mutation: the poll outside guarded → the RuntimeException escapes syncIfNeeded → RED.
    @Test
    fun syncIfNeeded_pollThrows_runsSyncNowInsteadOfThrowing() = runTest {
        sync.setState(synced7)
        api.revisionFailure = RuntimeException("poll of $host")
        api.onSync = { call, _ -> merged(call, revision = 9) }
        val engine = engine()

        val outcome = runCatching { engine.syncIfNeeded() }

        assertTrue("syncIfNeeded threw: $outcome", outcome.getOrNull() is SyncOutcome.Synced)
        assertEquals(1, api.revisionCalls.size)
        assertEquals(1, api.syncCalls.size)
        assertTrue(logs.any { it.contains("RuntimeException") })
        assertFalse(logs.any { it.contains("poll of") })
        assertNoSecretsLogged()
    }

    @Test
    fun syncIfNeeded_upToDate_clearsAShownFailure() = runTest {
        sync.setState(synced7)
        api.onSync = { _, _ -> ApiResult.Unreachable("ConnectException") }
        val engine = engine()
        engine.syncNow()
        assertEquals(SyncOutcome.PcNotReachable, engine.lastOutcome.value)
        api.revisionResult = revisionOk(7)

        assertNull(engine.syncIfNeeded())

        assertNull(engine.lastOutcome.value)
        assertEquals("no second sync", 1, api.syncCalls.size)
    }

    @Test
    fun syncIfNeeded_upToDate_keepsANewerOutcome() = runTest {
        sync.setState(synced7)
        api.onSync = { _, _ -> ApiResult.Unreachable("ConnectException") }
        val engine = engine()
        engine.syncNow()
        val gate = CompletableDeferred<Unit>()
        api.revisionGate = gate
        api.revisionResult = revisionOk(7)

        val check = async { engine.syncIfNeeded() }
        runCurrent()
        assertEquals("the poll is in flight", 1, api.revisionCalls.size)
        api.onSync = { _, _ -> ApiResult.ServerError }
        assertEquals(SyncOutcome.PcBusy, engine.syncNow())
        gate.complete(Unit)

        assertNull(check.await())
        assertEquals(SyncOutcome.PcBusy, engine.lastOutcome.value)
    }

    @Test
    fun syncIfNeeded_storeOrRepositoryFailure_runsSyncNowInsteadOfThrowing() = runTest {
        sync.setState(synced7)
        api.revisionResult = revisionOk(7)
        api.onSync = { call, _ -> merged(call) }
        val engine = engine()

        store.loadFailure = IllegalStateException("pairing file at $host")
        assertEquals(SyncOutcome.Rejected, engine.syncIfNeeded())
        store.loadFailure = null

        sync.stateFailure = IllegalStateException("db")
        assertEquals(SyncOutcome.Rejected, engine.syncIfNeeded())
        sync.stateFailure = null

        sync.unsyncedFailure = IllegalStateException("db")
        assertTrue(engine.syncIfNeeded() is SyncOutcome.Synced)
        assertEquals("the failing list check still synced", 1, api.syncCalls.size)

        assertTrue("never polled on a failed read", api.revisionCalls.isEmpty())
        assertFalse(logs.any { it.contains("pairing file at") })
        assertNoSecretsLogged()
    }
}
