package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FireTvAdbCommandPolicyTest {
    @Test
    fun acceptsOnlyCanonicalPrivateIpv4AndDocumentedAdbPorts() {
        assertEquals(FireTvAdbTarget("192.168.1.25", 5555),
            FireTvAdbCommandPolicy.validateTarget("192.168.1.25", 5555))
        assertEquals(FireTvAdbTarget("10.0.0.8", 5585),
            FireTvAdbCommandPolicy.validateTarget("10.0.0.8", 5585))
        assertEquals(FireTvAdbTarget("172.16.0.4", 5560),
            FireTvAdbCommandPolicy.validateTarget("172.16.0.4", 5560))
    }

    @Test
    fun rejectsPublicLoopbackLinkLocalAndAmbiguousIpv4Addresses() {
        listOf(
            "8.8.8.8",
            "127.0.0.1",
            "169.254.1.2",
            "172.15.0.1",
            "172.32.0.1",
            "192.169.1.1",
            "192.168.001.010",
            "192.168.1",
            "host.local"
        ).forEach { host ->
            assertNull("Expected $host to be rejected",
                FireTvAdbCommandPolicy.validateTarget(host, 5555))
        }
    }

    @Test
    fun rejectsPortsOutsideDocumentedRange() {
        assertNull(FireTvAdbCommandPolicy.validateTarget("192.168.1.25", 5554))
        assertNull(FireTvAdbCommandPolicy.validateTarget("192.168.1.25", 5586))
    }

    @Test
    fun mapsOnlyClosedRemoteKeyEnumToFixedKeyEvents() {
        assertEquals("input keyevent 19", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.DPAD_UP))
        assertEquals("input keyevent 3", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.HOME))
        assertEquals("input keyevent 164", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.MUTE))
        assertEquals("input keyevent 26", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.POWER))
        assertEquals("input keyevent 176", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.SETTINGS))
        assertEquals("input keyevent 166", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.CHANNEL_UP))
    }
}
