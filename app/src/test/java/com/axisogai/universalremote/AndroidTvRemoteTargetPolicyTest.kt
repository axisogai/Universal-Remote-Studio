package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AndroidTvRemoteTargetPolicyTest {
    @Test
    fun acceptsDiscoveredAndroidTvRemoteV2EndpointOnPrivateLan() {
        val device = DiscoveredDevice(
            id = "tv",
            name = "Living room TV",
            serviceType = "mDNS • _androidtvremote2._tcp.",
            host = "192.168.1.40",
            servicePort = 6466
        )
        val target = AndroidTvRemoteTargetPolicy.fromDiscovered(device)
        assertEquals(AndroidTvRemoteTarget("192.168.1.40", 6466, 6467), target)
    }

    @Test
    fun rejectsOtherServices() {
        val device = DiscoveredDevice("tv", "TV", "mDNS • _googlecast._tcp.", "192.168.1.40", servicePort = 6466)
        assertNull(AndroidTvRemoteTargetPolicy.fromDiscovered(device))
    }

    @Test
    fun rejectsMissingOrUnexpectedRemotePort() {
        val missing = DiscoveredDevice("tv", "TV", "mDNS • _androidtvremote2._tcp.", "192.168.1.40")
        val unexpected = missing.copy(servicePort = 6467)
        assertNull(AndroidTvRemoteTargetPolicy.fromDiscovered(missing))
        assertNull(AndroidTvRemoteTargetPolicy.fromDiscovered(unexpected))
    }

    @Test
    fun rejectsPublicAndMalformedAddresses() {
        val base = DiscoveredDevice("tv", "TV", "mDNS • _androidtvremote2._tcp.", "8.8.8.8", servicePort = 6466)
        assertNull(AndroidTvRemoteTargetPolicy.fromDiscovered(base))
        assertNull(AndroidTvRemoteTargetPolicy.fromDiscovered(base.copy(host = "192.168.1.999")))
    }

    @Test
    fun rejectsNonIpv4Address() {
        val device = DiscoveredDevice("tv", "TV", "mDNS • _androidtvremote2._tcp.", "fe80::1", servicePort = 6466)
        assertNull(AndroidTvRemoteTargetPolicy.fromDiscovered(device))
    }
}
