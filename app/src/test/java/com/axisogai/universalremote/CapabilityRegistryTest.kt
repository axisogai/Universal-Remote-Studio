package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityRegistryTest {
    @Test
    fun rokuExposesOnlyReadOnlyInformationQuery() {
        val device = DiscoveredDevice("r", "Roku", "SSDP • roku:ecp", "192.168.1.10")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.DETAILS_READ, summary.stage)
        assertTrue(summary.availableNow.any { it.contains("somente leitura") })
        assertTrue(summary.limitations.any { it.contains("ainda não implementadas") })
    }

    @Test
    fun googleCastDiscoveryDoesNotClaimRemoteControl() {
        val device = DiscoveredDevice("c", "Cast", "mDNS • _googlecast._tcp.", "192.168.1.11")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.CONTROL_NOT_IMPLEMENTED, summary.stage)
        assertTrue(summary.limitations.any { it.contains("controle genérico") })
    }

    @Test
    fun androidTvRequiresPairingBeforeAnyRemoteCommands() {
        val device = DiscoveredDevice("t", "TV", "mDNS • _androidtvremote2._tcp.", "192.168.1.12")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.PAIRING_REQUIRED, summary.stage)
        assertTrue(summary.requirements.any { it.contains("Pareamento criptográfico") })
    }
}
