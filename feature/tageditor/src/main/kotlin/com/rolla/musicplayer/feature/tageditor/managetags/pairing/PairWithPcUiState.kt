package com.rolla.musicplayer.feature.tageditor.managetags.pairing

import androidx.compose.runtime.Immutable
import com.rolla.musicplayer.core.sync.PairOutcome
import com.rolla.musicplayer.core.sync.net.DiscoveredPc

/**
 * The confirm step for the chosen [pc]: the owner compares its full fingerprint with the PC's and types the 6-digit
 * [code] the PC shows (`--pairing-code`). [isPairing] while `TagSyncEngine.pair` runs; [error] is the last outcome's
 * line ([message]), cleared when the code changes. [toString] never prints the code.
 */
@Immutable
data class PairConfirm(
    val pc: DiscoveredPc,
    val code: String = "",
    val isPairing: Boolean = false,
    val error: String? = null,
) {
    /** Pair is enabled for exactly [PAIRING_CODE_LENGTH] ASCII digits, and not while a pairing runs. */
    val canPair: Boolean
        get() = !isPairing && code.length == PAIRING_CODE_LENGTH && code.all { it in '0'..'9' }

    /** Never the code (a secret; phase A's `***` rule): a state may end up in a log line or a test failure. */
    override fun toString(): String = "PairConfirm(pc=$pc, code=***, isPairing=$isPairing, error=$error)"
}

/**
 * "Pair with PC" screen state ([PairWithPcViewModel]).
 *
 * - The list step (no [confirm]): [isSearching] while the broadcast search runs (the "Looking for your PC…" row);
 *   [hasSearched] once one ended (with no PC found, "No PC found on this network"); [canSearchAgain] whenever no
 *   search runs. [searchResults] are the last search's PCs, [addressResults] the last "Find"'s; [pcs] is the rows.
 * - "Enter address": [isAddressOpen] once tapped, the typed [address], [isFinding] while "Find" runs; [addressMessage]
 *   is "No PC answered at that address" after a Find with no reply.
 * - Search and Find are not held back after they end: discovery spaces every request of the app at least 1 s apart
 *   itself (`YpsDiscovery`), by waiting.
 * - [confirm]: the confirm step for the chosen row.
 * - [isPairingInBackground]: the owner closed the confirm step while its pairing still runs; the list shows "Pairing
 *   with your PC…" and no row can be chosen until it ends. [pairingMessage] is that pairing's outcome line, when it did
 *   not pair, shown on the list.
 * - [isPaired]: a one-shot, wherever the owner is on this screen; the route goes back to Manage tags with
 *   [PAIRED_MESSAGE] and calls [PairWithPcViewModel.onPairedHandled].
 *
 * [toString] never prints the typed address (constraints: never log a host); the PCs found redact themselves.
 */
@Immutable
data class PairWithPcUiState(
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val searchResults: List<DiscoveredPc> = emptyList(),
    val isAddressOpen: Boolean = false,
    val address: String = "",
    val isFinding: Boolean = false,
    val addressResults: List<DiscoveredPc> = emptyList(),
    val addressMessage: String? = null,
    val confirm: PairConfirm? = null,
    val isPairingInBackground: Boolean = false,
    val pairingMessage: String? = null,
    val isPaired: Boolean = false,
) {
    /** The rows: the search's PCs, then the Find's, each claim once. */
    val pcs: List<DiscoveredPc>
        get() = (searchResults + addressResults).distinct()

    /** "Search again" is enabled whenever no search runs. */
    val canSearchAgain: Boolean
        get() = !isSearching

    /** "Find" is enabled with an address typed, and not while a Find runs. */
    val canFind: Boolean
        get() = address.isNotBlank() && !isFinding

    /** Never the typed address or name: a state may end up in a log line or a test failure. */
    override fun toString(): String = "PairWithPcUiState(isSearching=$isSearching, hasSearched=$hasSearched, " +
        "searchResults=$searchResults, isAddressOpen=$isAddressOpen, address=***, isFinding=$isFinding, " +
        "addressResults=$addressResults, addressMessage=$addressMessage, confirm=$confirm, " +
        "isPairingInBackground=$isPairingInBackground, pairingMessage=$pairingMessage, isPaired=$isPaired)"
}

/** The pairing code's length: YPS's `--pairing-code` shows 6 digits. */
const val PAIRING_CODE_LENGTH = 6

/** What Manage tags shows once pairing succeeded: the route hands it to `onPaired` (Task 6 shows it). */
const val PAIRED_MESSAGE = "Paired with your PC"

internal const val LOOKING_FOR_PC = "Looking for your PC…"
internal const val PAIRING_IN_BACKGROUND = "Pairing with your PC…"
internal const val NO_PC_FOUND = "No PC found on this network"
internal const val NO_PC_AT_ADDRESS = "No PC answered at that address"

private const val GROUP_SIZE = 4
private const val GROUPS_PER_LINE = 4

/** The list row's short fingerprint: the first 4 groups of 4 hex characters ("0123 4567 89ab cdef"). */
fun shortFingerprint(fingerprint: String): String =
    fingerprint.chunked(GROUP_SIZE).take(GROUPS_PER_LINE).joinToString(" ")

/** The confirm step's full fingerprint: 16 groups of 4 hex characters, four groups to a line. */
fun groupedFingerprint(fingerprint: String): String =
    fingerprint.chunked(GROUP_SIZE).chunked(GROUPS_PER_LINE).joinToString("\n") { it.joinToString(" ") }

/** The confirm step's line for a pairing that did not succeed; null for [PairOutcome.Paired]. */
internal fun PairOutcome.message(): String? = when (this) {
    PairOutcome.Paired -> null
    PairOutcome.WrongCode -> "Wrong code"
    PairOutcome.CodeExpired -> "The code has expired. Get a new one on the PC"
    PairOutcome.TooManyAttempts -> "Too many attempts. Try again later"
    PairOutcome.PcNotSetUp -> "The PC's tag list is not set up yet"
    PairOutcome.PcNotReachable -> "PC not reachable"
    PairOutcome.Failed -> "Pairing failed"
}
