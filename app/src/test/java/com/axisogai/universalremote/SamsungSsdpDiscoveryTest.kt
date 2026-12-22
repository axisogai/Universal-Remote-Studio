package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SamsungSsdpDiscoveryTest {
    @Test
    fun identifiesSamsungRemoteControlReceiverFromSsdp() {
        val response = """
            HTTP/1.1 200 OK
            ST: urn:samsung.com:device:RemoteControlReceiver:1
            USN: uuid:12345678::urn:samsung.com:device:RemoteControlReceiver:1

        """.trimIndent().replace("\n", "\r\n")

        val device = parseSsdpDevice(response, "192.168.1.50")
        requireNotNull(device)

        val assessment = DeviceClassifier.assess(device)
        val capabilities = CapabilityRegistry.describe(device, assessment)

        assertEquals("Samsung Smart TV", assessment.ecosystem)
        assertEquals(DeviceCategory.TELEVISION, assessment.category)
        assertEquals(CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED, capabilities.stage)
        assertTrue(capabilities.availableNow.any { it.contains("Samsung", ignoreCase = true) })
    }
}
