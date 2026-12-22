package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Test

class RokuEcpKeyTest {
    @Test
    fun exposesApprovedNavigationMediaTvAndInputEndpoints() {
        assertEquals(
            listOf(
                "Up", "Down", "Left", "Right", "Select", "Back", "Home", "Info",
                "Play", "Rev", "Fwd", "InstantReplay", "Backspace", "Search", "Enter",
                "VolumeUp", "VolumeDown", "VolumeMute", "PowerOff", "PowerOn",
                "ChannelUp", "ChannelDown", "Guide", "InputTuner", "InputHDMI1",
                "InputHDMI2", "InputHDMI3", "InputHDMI4"
            ),
            RokuEcpKey.entries.map { it.endpoint }
        )
    }
}
