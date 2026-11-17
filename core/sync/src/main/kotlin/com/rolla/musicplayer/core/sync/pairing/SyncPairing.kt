package com.rolla.musicplayer.core.sync.pairing

import com.rolla.musicplayer.core.sync.api.SyncEndpoint
import com.rolla.musicplayer.core.sync.api.SyncWire

/**
 * This phone's pairing with YoutubePlaylistService: where the PC listens ([host], [port], the pinned [fingerprint],
 * already normalised), the [clientId] and bearer [token] YPS issued, and the [deviceName] the phone paired under.
 *
 * A pairing that breaks a rule throws [IllegalArgumentException] when built, and the message never carries a value:
 * the [endpoint]'s rules (non-blank host, port 1..65535, 64 lowercase hex fingerprint), a non-empty [clientId] (as
 * [SyncWire.decodePairing] requires), a header-safe [token] ([SyncWire.isHeaderSafeToken]) and a [deviceName] YPS
 * accepts ([SyncWire.isValidDeviceName]).
 */
data class SyncPairing(
    val host: String,
    val port: Int,
    val fingerprint: String,
    val clientId: String,
    val token: String,
    val deviceName: String,
) {
    /** The API endpoint this pairing talks to. */
    val endpoint: SyncEndpoint = SyncEndpoint(host, port, fingerprint)

    init {
        require(clientId.isNotEmpty()) { "The client ID must not be empty" }
        require(SyncWire.isHeaderSafeToken(token)) { "The token must be printable ASCII without spaces" }
        require(SyncWire.isValidDeviceName(deviceName)) {
            "The device name must be 1 to 64 characters without control characters"
        }
    }

    /** Never the token, the PC's address or its fingerprint: a pairing may end up in a log line or a test failure. */
    override fun toString(): String =
        "SyncPairing(host=***, port=$port, fingerprint=***, clientId=$clientId, token=***, deviceName=$deviceName)"
}
