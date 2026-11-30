package com.rolla.musicplayer.core.sync

/** How one [TagSyncEngine.syncNow] run ended. No case carries the PC's address, its fingerprint or a token. */
sealed interface SyncOutcome {

    /**
     * The PC's answer is applied: [newCount] entries of the merged lists were new here, at [at] (epoch ms), and
     * [queuedSongs] songs got a pending file update that is new or changed by this answer.
     */
    data class Synced(val newCount: Int, val at: Long, val queuedSongs: Int = 0) : SyncOutcome

    /** There is no pairing on this phone. */
    data object NotPaired : SyncOutcome

    /** The PC did not answer at its saved address, and discovery found none with the pinned fingerprint. */
    data object PcNotReachable : SyncOutcome

    /** The PC refused this phone's pairing (401, 403) or presented another certificate: pair again. */
    data object PairingInvalid : SyncOutcome

    /** 409: the PC's tag registry is not seeded yet (`--import-tags` on the PC). */
    data object PcNotSetUp : SyncOutcome

    /** 429, 5xx, or the phone's lists changed during three answers in a row: try again later. */
    data object PcBusy : SyncOutcome

    /**
     * 400, 413, 415 or another unexpected status, an answer that does not decode, merged lists that break the import
     * rules, or a failure of this phone's own store while reading or applying: nothing was applied.
     */
    data object Rejected : SyncOutcome
}

/** How one [TagSyncEngine.pair] ended. */
sealed interface PairOutcome {

    /** Paired and saved; the first sync has run (whatever its outcome). */
    data object Paired : PairOutcome

    /** 403: the code is not the one the PC shows. */
    data object WrongCode : PairOutcome

    /** 410: the code expired; get a new one on the PC. */
    data object CodeExpired : PairOutcome

    /** 429: too many failed attempts; try again later. */
    data object TooManyAttempts : PairOutcome

    /** 409: the PC's tag registry is not seeded yet. */
    data object PcNotSetUp : PairOutcome

    /** The PC did not answer. */
    data object PcNotReachable : PairOutcome

    /** Anything else: another certificate than the one shown, a refused request, a server error, or a failed save. */
    data object Failed : PairOutcome
}
