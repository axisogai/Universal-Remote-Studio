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
    @Test
    fun identifiesSamsungAliveNotifyAnnouncement() {
        val notification = """
            NOTIFY * HTTP/1.1
            HOST: 239.255.255.250:1900
            NT: upnp:rootdevice
            NTS: ssdp:alive
            SERVER: SHP, UPnP/1.0, Samsung UPnP SDK/1.0
            USN: uuid:87654321::upnp:rootdevice
            LOCATION: http://192.168.1.51:9197/dmr

        """.trimIndent().replace("\n", "\r\n")

        val device = parseSsdpDevice(notification, "192.168.1.51")
        requireNotNull(device)

        val assessment = DeviceClassifier.assess(device)
        val capabilities = CapabilityRegistry.describe(device, assessment)

        assertEquals("Samsung Smart TV", assessment.ecosystem)
        assertEquals(CapabilityStage.CONTROL_IMPLEMENTED_UNVERIFIED, capabilities.stage)
    }

}
