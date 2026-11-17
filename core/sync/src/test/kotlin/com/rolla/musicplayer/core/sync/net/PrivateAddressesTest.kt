package com.rolla.musicplayer.core.sync.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class PrivateAddressesTest {

    // Literals only: InetAddress.getByName parses them without a DNS lookup.
    private fun allowed(literal: String) = PrivateAddresses.isAllowed(InetAddress.getByName(literal))

    private fun assertAllAllowed(vararg literals: String) =
        literals.forEach { assertTrue("$it should be allowed", allowed(it)) }

    private fun assertAllRefused(vararg literals: String) =
        literals.forEach { assertFalse("$it should be refused", allowed(it)) }

    @Test
    fun isAllowed_privateIpv4Ranges() = assertAllAllowed("10.0.0.1", "172.16.0.1", "172.31.255.255", "192.168.1.20")

    @Test
    fun isAllowed_linkLocalIpv4() = assertAllAllowed("169.254.1.1")

    @Test
    fun isAllowed_loopback() = assertAllAllowed("127.0.0.1", "::1")

    @Test
    fun isAllowed_linkLocalIpv6() = assertAllAllowed("fe80::1")

    @Test
    fun isAllowed_uniqueLocalIpv6() = assertAllAllowed("fd12::1")

    @Test
    fun isAllowed_publicSharedMulticastAndUnspecified_areRefused() =
        assertAllRefused("172.32.0.1", "8.8.8.8", "100.64.0.1", "224.0.0.1", "2001:4860::8888", "0.0.0.0")

    // Boundaries next to each allowed range: one step outside must be refused.
    @Test
    fun isAllowed_ipv4RangeNeighbours_areRefused() =
        assertAllRefused(
            "9.255.255.255",
            "11.0.0.1",
            "172.15.255.255",
            "192.167.255.255",
            "192.169.0.1",
            "169.253.1.1",
            "169.255.1.1",
            "126.255.255.255",
            "128.0.0.1",
        )

    @Test
    fun isAllowed_ipv6RangeEdges() {
        assertAllAllowed("febf::1", "fc00::1", "fdff::1")
        assertAllRefused("fe7f::1", "fec0::1", "fbff::1", "fe00::1", "::", "::2")
    }
}
