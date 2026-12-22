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
    fun googleCastReportsImplementedMediaControlsWithoutClaimingGenericTvControl() {
        val device = DiscoveredDevice("c", "Cast", "_googlecast._tcp.", "192.168.1.11")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED, summary.stage)
        assertTrue(summary.availableNow.any { it.contains("receptores Google Cast") })
        assertTrue(summary.availableNow.any { it.contains("reprodução") })
        assertTrue(summary.availableNow.any { it.contains("Volume e mudo") })
        assertTrue(summary.limitations.any { it.contains("menus genéricos") })
        assertTrue(summary.limitations.any { it.contains("não validada") })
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

    @Test
    fun fireTvExposesAdbOnlyForAmazonSpecificDiscovery() {
        val device = DiscoveredDevice("f", "Living Room", "mDNS • _amzn-wplay._tcp.", "192.168.1.13")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED, summary.stage)
        assertTrue(summary.availableNow.any { it.contains("Conexão ADB autorizada") })
        assertTrue(summary.requirements.any { it.contains("aprovação da chave RSA") })
        assertTrue(summary.limitations.any { it.contains("Fire TV físico") })
    }

    @Test
    fun genericDialDoesNotExposeFireTvAdbControls() {
        val device = DiscoveredDevice("d", "Generic DIAL", "SSDP • urn:dial-multiscreen-org:service:dial:1", "192.168.1.14")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.IDENTIFIED, summary.stage)
        assertTrue(summary.availableNow.none { it.contains("ADB") })
        assertTrue(summary.limitations.any { it.contains("não confirma que o dispositivo é Amazon Fire TV") })
    }
    @Test
    fun genericDialInstanceNamedFireTvDoesNotExposeAdb() {
        val device = DiscoveredDevice("n", "Fire TV Stick sala", "SSDP • urn:dial-multiscreen-org:service:dial:1", "192.168.1.15")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.IDENTIFIED, summary.stage)
        assertTrue(summary.availableNow.none { it.contains("ADB") })
    }

    @Test
    fun whisperplayInstanceNameAloneDoesNotExposeFireTvAdb() {
        val device = DiscoveredDevice("w", "Whisperplay", "SSDP • urn:dial-multiscreen-org:service:dial:1", "192.168.1.16")
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.IDENTIFIED, summary.stage)
        assertTrue(summary.availableNow.none { it.contains("ADB") })
    }

    @Test
    fun fireTvReportedByDialDescriptionExposesAuthorizedAdbPath() {
        val device = DiscoveredDevice(
            "fd", "Receiver", "SSDP • urn:dial-multiscreen-org:service:dial:1", "192.168.1.17",
            dialDescription = DialDeviceDescription("Living Room", "Amazon", "Fire TV Stick 4K", "AFTMM", null)
        )
        val summary = CapabilityRegistry.describe(device, DeviceClassifier.assess(device))
        assertEquals(CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED, summary.stage)
        assertTrue(summary.availableNow.any { it.contains("Conexão ADB autorizada") })
    }

}
