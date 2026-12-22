package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Test

class SamsungRemoteKeyTest {
    @Test
    fun mapsTheMainPhysicalRemoteButtonsToSamsungKeyNames() {
        assertEquals("KEY_POWER", SamsungRemoteKey.POWER.samsungKey)
        assertEquals("KEY_VOLUP", SamsungRemoteKey.VOLUME_UP.samsungKey)
        assertEquals("KEY_VOLDOWN", SamsungRemoteKey.VOLUME_DOWN.samsungKey)
        assertEquals("KEY_MUTE", SamsungRemoteKey.MUTE.samsungKey)
        assertEquals("KEY_CHUP", SamsungRemoteKey.CHANNEL_UP.samsungKey)
        assertEquals("KEY_CHDOWN", SamsungRemoteKey.CHANNEL_DOWN.samsungKey)
        assertEquals("KEY_0", SamsungRemoteKey.DIGIT_0.samsungKey)
        assertEquals("KEY_SOURCE", SamsungRemoteKey.SOURCE.samsungKey)
    }
}
