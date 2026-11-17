package com.rolla.musicplayer.core.sync.net

import java.net.InetAddress

/**
 * The peer addresses tag sync may talk to, the same rule YoutubePlaylistService applies to its callers: private IPv4
 * (`10/8`, `172.16/12`, `192.168/16`), link-local `169.254/16`, loopback `127/8`, and IPv6 `::1`, link-local
 * `fe80::/10` and unique-local `fc00::/7`. Everything else (public, shared `100.64/10`, multicast, unspecified) is
 * refused. It compares the raw address bytes; `InetAddress.isSiteLocalAddress` is not used because it misses
 * `fc00::/7`.
 */
object PrivateAddresses {

    private const val BITS_PER_BYTE = 8

    private val allowedRanges =
        listOf(
            Range("10.0.0.0", 8),
            Range("172.16.0.0", 12),
            Range("192.168.0.0", 16),
            Range("169.254.0.0", 16),
            Range("127.0.0.0", 8),
            Range("::1", 128),
            Range("fe80::", 10),
            Range("fc00::", 7),
        )

    fun isAllowed(address: InetAddress): Boolean {
        val bytes = address.address
        return allowedRanges.any { it.contains(bytes) }
    }

    /** A network given as an address literal (parsed without a DNS lookup) and its prefix length in bits. */
    private class Range(networkLiteral: String, private val prefixBits: Int) {
        private val network: ByteArray = InetAddress.getByName(networkLiteral).address

        /** Compares the first [prefixBits] bits; an address of the other family never matches. */
        fun contains(address: ByteArray): Boolean =
            address.size == network.size &&
                (0 until prefixBits).all { bit -> bitAt(address, bit) == bitAt(network, bit) }

        private fun bitAt(bytes: ByteArray, bit: Int): Int =
            (bytes[bit / BITS_PER_BYTE].toInt() shr (BITS_PER_BYTE - 1 - bit % BITS_PER_BYTE)) and 1
    }
}
