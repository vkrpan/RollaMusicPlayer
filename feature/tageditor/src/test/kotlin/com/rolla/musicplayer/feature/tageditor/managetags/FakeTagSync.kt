package com.rolla.musicplayer.feature.tageditor.managetags

import com.rolla.musicplayer.core.data.repository.TagSyncRepository
import com.rolla.musicplayer.core.model.TagSyncState
import com.rolla.musicplayer.core.sync.SyncOutcome
import com.rolla.musicplayer.core.sync.TagSyncEngine
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Tag sync as Manage tags sees it: a mockk [TagSyncEngine] whose [TagSyncEngine.observePaired],
 * [TagSyncEngine.isSyncing] and [TagSyncEngine.lastOutcome] are [paired], [syncing] and [last], and a mockk
 * [TagSyncRepository] whose [TagSyncRepository.observeState] is [state]. [TagSyncEngine.syncNow] answers from
 * [syncAnswer] (it may suspend, to hold a sync in flight); [TagSyncEngine.unpair] does nothing. The repository's
 * [TagSyncRepository.clearSyncState] runs [onClearSyncState] (it may read what the lists hold at that moment). Calls
 * are verified on [engine] and [repository] with mockk.
 */
internal class FakeTagSync(isPaired: Boolean = false) {
    val paired = MutableStateFlow(isPaired)
    val syncing = MutableStateFlow(false)
    val last = MutableStateFlow<SyncOutcome?>(null)
    val state = MutableStateFlow<TagSyncState?>(null)
    var syncAnswer: suspend () -> SyncOutcome = { SyncOutcome.Synced(newCount = 0, at = 0L) }
    var onClearSyncState: suspend () -> Unit = {}

    val engine: TagSyncEngine = mockk {
        every { observePaired() } returns paired
        every { isSyncing } returns syncing
        every { lastOutcome } returns last
        coEvery { syncNow() } coAnswers { syncAnswer() }
        coEvery { unpair() } just Runs
    }

    val repository: TagSyncRepository = mockk {
        every { observeState() } returns state
        coEvery { clearSyncState() } coAnswers { onClearSyncState() }
    }
}
