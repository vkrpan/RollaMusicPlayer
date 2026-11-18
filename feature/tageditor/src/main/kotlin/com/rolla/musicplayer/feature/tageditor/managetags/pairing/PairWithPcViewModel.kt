package com.rolla.musicplayer.feature.tageditor.managetags.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rolla.musicplayer.core.sync.PairOutcome
import com.rolla.musicplayer.core.sync.TagSyncEngine
import com.rolla.musicplayer.core.sync.net.DiscoveredPc
import com.rolla.musicplayer.core.sync.net.PcDiscovery
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * "Pair with PC" (tag sync phase B): finds YoutubePlaylistService on the home network and pairs with the PC the owner
 * chooses.
 *
 * - **Search:** opening the screen runs a broadcast [PcDiscovery.discover]; each PC that answered is a row.
 *   [onSearchAgain] repeats it once the last search ended. A search that cannot be sent (no network) reads as nothing
 *   found.
 * - **Enter address:** [onFind] asks the typed address or name through [PcDiscovery.discoverAt], which resolves it
 *   inside `:core:sync` and asks private addresses only; the reply is a row, no reply says "No PC answered at that
 *   address".
 * - **Spacing:** nothing here holds Search or Find back: the one app-wide discovery spaces every request (this
 *   screen's, a reopened screen's and the engine's rediscovery) at least 1 s apart, by waiting.
 * - **Confirm and pair:** [onPcClick] opens the confirm step; the code keeps ASCII digits only, at most 6, and [onPair]
 *   runs `TagSyncEngine.pair` for exactly 6. [PairOutcome.Paired] sets the one-shot [PairWithPcUiState.isPaired];
 *   every other outcome stays on the step with its line ([message]). [onConfirmDismiss] returns to the list but never
 *   abandons a pairing in flight: the list shows it running, rows cannot be chosen until it ends, and its outcome still
 *   arrives (Paired → back to Manage tags; anything else → its line on the list).
 *
 * Everything runs in [viewModelScope], so leaving the screen cancels a search, a Find or a pairing call (the engine
 * still saves a pairing the PC already granted); nothing here blocks the rest of the app. Nothing is logged: the rows
 * are the PC's address and fingerprint, and the code is a secret.
 */
@HiltViewModel
class PairWithPcViewModel @Inject constructor(
    private val discovery: PcDiscovery,
    private val engine: TagSyncEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PairWithPcUiState())
    val uiState: StateFlow<PairWithPcUiState> = _uiState.asStateFlow()

    private var pairJob: Job? = null

    init {
        search()
    }

    /** "Search again": a new broadcast search, once [PairWithPcUiState.canSearchAgain]. */
    fun onSearchAgain() {
        if (_uiState.value.canSearchAgain) search()
    }

    /** "Enter address": opens the address field. */
    fun onEnterAddressClick() {
        _uiState.update { it.copy(isAddressOpen = true) }
    }

    /** The address field changed; an old "No PC answered" line goes. */
    fun onAddressChange(text: String) {
        _uiState.update { it.copy(address = text, addressMessage = null) }
    }

    /** "Find": asks the typed address, once [PairWithPcUiState.canFind]. */
    fun onFind() {
        val state = _uiState.value
        if (!state.canFind) return
        val host = state.address.trim()
        _uiState.update { it.copy(isFinding = true, addressMessage = null) }
        viewModelScope.launch {
            val found = foundOrEmpty { discovery.discoverAt(host) }
            _uiState.update {
                it.copy(
                    isFinding = false,
                    addressResults = found,
                    addressMessage = if (found.isEmpty()) NO_PC_AT_ADDRESS else null,
                )
            }
        }
    }

    /**
     * A PC row: opens the confirm step for [pc] and clears an earlier pairing's line. Ignored while a pairing whose
     * step was closed still runs ([PairWithPcUiState.isPairingInBackground]).
     */
    fun onPcClick(pc: DiscoveredPc) {
        if (_uiState.value.isPairingInBackground) return
        _uiState.update { it.copy(confirm = PairConfirm(pc), pairingMessage = null) }
    }

    /** The code field changed: keeps ASCII digits only, at most [PAIRING_CODE_LENGTH]; an old error line goes. */
    fun onCodeChange(text: String) {
        val code = text.filter { it in '0'..'9' }.take(PAIRING_CODE_LENGTH)
        _uiState.update { state -> state.copy(confirm = state.confirm?.copy(code = code, error = null)) }
    }

    /** "Pair": pairs with the confirm step's PC using its code, once [PairConfirm.canPair]. */
    fun onPair() {
        val confirm = _uiState.value.confirm ?: return
        if (!confirm.canPair) return
        _uiState.update { it.copy(confirm = confirm.copy(isPairing = true, error = null)) }
        pairJob = viewModelScope.launch {
            val outcome = pairOrFailed(confirm.pc, confirm.code)
            _uiState.update { state -> state.withOutcome(outcome) }
        }
    }

    /**
     * Back from the confirm step: the list again. A pairing in flight keeps running (the PC may already have granted
     * it): the list shows it running, and its outcome still arrives ([withOutcome]).
     */
    fun onConfirmDismiss() {
        _uiState.update { it.copy(confirm = null, isPairingInBackground = pairJob?.isActive == true) }
    }

    /** The route has acted on [PairWithPcUiState.isPaired]. */
    fun onPairedHandled() {
        _uiState.update { it.copy(isPaired = false) }
    }

    /**
     * A pairing's [outcome], wherever the owner is on the screen. Paired → [PairWithPcUiState.isPaired], with the step
     * (if open) left busy so Pair cannot re-send the consumed code before the route leaves. Otherwise the line goes to
     * the open step, or, when the owner closed it meanwhile, to the list ([PairWithPcUiState.pairingMessage]).
     */
    private fun PairWithPcUiState.withOutcome(outcome: PairOutcome): PairWithPcUiState {
        val step = confirm
        return when {
            outcome == PairOutcome.Paired -> copy(isPaired = true, isPairingInBackground = false)
            step != null -> copy(confirm = step.copy(isPairing = false, error = outcome.message()))
            else -> copy(isPairingInBackground = false, pairingMessage = outcome.message())
        }
    }

    private fun search() {
        _uiState.update { it.copy(isSearching = true) }
        viewModelScope.launch {
            val found = foundOrEmpty { discovery.discover() }
            _uiState.update { it.copy(isSearching = false, hasSearched = true, searchResults = found) }
        }
    }

    /**
     * `TagSyncEngine.pair`, which maps every failure to a [PairOutcome]; anything it throws anyway (a bug) is
     * [PairOutcome.Failed] rather than a crash.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun pairOrFailed(pc: DiscoveredPc, code: String): PairOutcome = try {
        engine.pair(pc, code)
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        PairOutcome.Failed
    }
}

/** [block]'s PCs, or none when it throws anything but cancellation (the request could not be sent, no network). */
@Suppress("TooGenericExceptionCaught")
private suspend fun foundOrEmpty(block: suspend () -> List<DiscoveredPc>): List<DiscoveredPc> = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (ignored: Exception) {
    emptyList()
}
