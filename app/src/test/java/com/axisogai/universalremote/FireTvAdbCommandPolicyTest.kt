package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class FireTvAdbCommandPolicyTest {
    @Test
    fun acceptsOnlyPrivateIpv4AndAmazonDocumentedAdbPortRange() {
        assertEquals(
            FireTvAdbTarget("192.168.1.20", 5555),
            FireTvAdbCommandPolicy.validateTarget("192.168.1.20", 5555)
        )
        assertNotNull(FireTvAdbCommandPolicy.validateTarget("10.0.0.8", 5585))
        assertNotNull(FireTvAdbCommandPolicy.validateTarget("172.20.1.8", 5560))
    }

    @Test
    fun rejectsPublicOrMalformedHostsAndPortsOutsideRange() {
        assertNull(FireTvAdbCommandPolicy.validateTarget("8.8.8.8", 5555))
        assertNull(FireTvAdbCommandPolicy.validateTarget("localhost", 5555))
        assertNull(FireTvAdbCommandPolicy.validateTarget("192.168.1.999", 5555))
        assertNull(FireTvAdbCommandPolicy.validateTarget("192.168.1.20", 5554))
        assertNull(FireTvAdbCommandPolicy.validateTarget("192.168.1.20", 5586))
    }

    @Test
    fun remoteKeysMapToFixedCommandsOnly() {
        assertEquals("input keyevent 19", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.DPAD_UP))
        assertEquals("input keyevent 23", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.DPAD_CENTER))
        assertEquals("input keyevent 3", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.HOME))
        assertEquals("input keyevent 85", FireTvAdbCommandPolicy.commandFor(FireTvRemoteKey.PLAY_PAUSE))
    }

    @Test
    fun everyAllowedKeyHasANonNegativeFixedKeyCode() {
        FireTvRemoteKey.entries.forEach { key ->
            assertTrueCode(key.androidKeyCode)
            assertEquals("input keyevent ${key.androidKeyCode}", FireTvAdbCommandPolicy.commandFor(key))
        }
    }

    private fun assertTrueCode(code: Int) {
        org.junit.Assert.assertTrue(code >= 0)
    }
}
