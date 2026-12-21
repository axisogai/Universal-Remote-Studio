package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityRegistryTest {
    @Test
    fun rokuExposesPredefinedRemoteKeysOnlyAfterExplicitActivation() {
        val device = DiscoveredDevice("r", "Roku", "SSDP • roku:ecp", "192.168.1.10")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED, summary.stage)
        assertTrue(summary.availableNow.any { it.contains("teclas ECP predefinidas") })
        assertTrue(summary.limitations.any { it.contains("não validado em aparelho físico") })
    }

    @Test
    fun googleCastDiscoveryDoesNotClaimRemoteControl() {
        val device = DiscoveredDevice("c", "Cast", "mDNS • _googlecast._tcp.", "192.168.1.11")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.CONTROL_NOT_IMPLEMENTED, summary.stage)
        assertTrue(summary.limitations.any { it.contains("controle genérico") })
    }

    @Test
    fun androidTvRemoteIsImplementedButStillRequiresPhysicalValidation() {
        val device = DiscoveredDevice("t", "TV", "mDNS • _androidtvremote2._tcp.", "192.168.1.12")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED, summary.stage)
        assertTrue(summary.availableNow.any { it.contains("Pareamento Android TV Remote v2") })
        assertTrue(summary.requirements.any { it.contains("Pareamento explícito") })
        assertTrue(summary.limitations.any { it.contains("não validado") })
    }
}
