package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Test

class RokuEcpKeyTest {
    @Test
    fun exposesOnlyTheApprovedEcpEndpoints() {
        assertEquals(
            listOf("Up", "Down", "Left", "Right", "Select", "Back", "Home", "Info", "Play", "Rev", "Fwd", "InstantReplay"),
            RokuEcpKey.entries.map { it.endpoint }
        )
    }
}
