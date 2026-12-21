package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SsdpResponseParserTest {
    @Test
    fun parsesValidSsdpResponse() {
        val response = """
            HTTP/1.1 200 OK
            ST: urn:schemas-upnp-org:device:MediaRenderer:1
            USN: uuid:example-device::urn:schemas-upnp-org:device:MediaRenderer:1
            SERVER: ExampleOS/1.0 UPnP/1.1 ExamplePlayer/2.0

        """.trimIndent()

        val device = parseSsdpDevice(response, "192.168.1.25")

        assertEquals("ssdp:uuid:example-device::urn:schemas-upnp-org:device:MediaRenderer:1", device?.id)
        assertEquals("ExampleOS/1.0 UPnP/1.1 ExamplePlayer/2.0", device?.name)
        assertEquals("192.168.1.25", device?.host)
    }

    @Test
    fun rejectsNonSuccessResponse() {
        val response = "HTTP/1.1 404 Not Found\\r\\nST: ssdp:all\\r\\n"

        assertNull(parseSsdpDevice(response, "192.168.1.25"))
    }

    @Test
    fun rejectsResponseWithoutServiceType() {
        val response = "HTTP/1.1 200 OK\\r\\nUSN: uuid:device\\r\\n"

        assertNull(parseSsdpDevice(response, "192.168.1.25"))
    }

    @Test
    fun headerNamesAreCaseInsensitive() {
        val response = "HTTP/1.1 200 OK\\r\\nsT: ssdp:all\\r\\nuSn: uuid:device\\r\\n"

        assertEquals("ssdp:uuid:device", parseSsdpDevice(response, "192.168.1.25")?.id)
    }
}
