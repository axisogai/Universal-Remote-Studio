package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DialDeviceDescriptionParserTest {
    @Test
    fun acceptsLocationOnlyWhenItTargetsTheSsdpSender() {
        val target = DialDeviceDescriptionParser.validateLocation(
            "http://192.168.1.141:60000/upnp/dev/device/desc",
            "192.168.1.141"
        )
        assertEquals("192.168.1.141", target?.host)
        assertEquals(60000, target?.port)
        assertEquals("/upnp/dev/device/desc", target?.path)
    }

    @Test
    fun rejectsLocationPointingAtAnotherHost() {
        assertNull(
            DialDeviceDescriptionParser.validateLocation(
                "http://192.168.1.99:60000/desc",
                "192.168.1.141"
            )
        )
    }

    @Test
    fun rejectsNonHttpAndHostnames() {
        assertNull(DialDeviceDescriptionParser.validateLocation("https://192.168.1.141:60000/desc", "192.168.1.141"))
        assertNull(DialDeviceDescriptionParser.validateLocation("http://example.com:60000/desc", "192.168.1.141"))
    }

    @Test
    fun rejectsUserInfoQueryFragmentAndInvalidPort() {
        assertNull(DialDeviceDescriptionParser.validateLocation("http://user@192.168.1.141:60000/desc", "192.168.1.141"))
        assertNull(DialDeviceDescriptionParser.validateLocation("http://192.168.1.141:60000/desc?x=1", "192.168.1.141"))
        assertNull(DialDeviceDescriptionParser.validateLocation("http://192.168.1.141:60000/desc#frag", "192.168.1.141"))
        assertNull(DialDeviceDescriptionParser.validateLocation("http://192.168.1.141:99999/desc", "192.168.1.141"))
    }

    @Test
    fun parsesDeviceDescriptionAndIdentifiesFireTv() {
        val xml = """
            <?xml version="1.0"?>
            <root><device>
              <friendlyName>Living Room Fire TV</friendlyName>
              <manufacturer>Amazon</manufacturer>
              <modelName>Fire TV Stick 4K</modelName>
              <modelNumber>AFTMM</modelNumber>
              <UDN>uuid:example</UDN>
            </device></root>
        """.trimIndent().toByteArray()
        val result = DialDeviceDescriptionParser.parse(xml)
        assertEquals("Amazon", result?.manufacturer)
        assertEquals("Fire TV Stick 4K", result?.modelName)
        assertTrue(result?.isAmazonFireTv == true)
    }

    @Test
    fun doesNotIdentifyGenericDialDeviceAsFireTv() {
        val xml = """
            <root><device><friendlyName>Living Room</friendlyName>
            <manufacturer>LG Electronics</manufacturer><modelName>OLED TV</modelName></device></root>
        """.trimIndent().toByteArray()
        val result = DialDeviceDescriptionParser.parse(xml)
        assertFalse(result?.isAmazonFireTv ?: true)
    }

    @Test
    fun rejectsDoctypeAndExternalEntityPayloads() {
        val xml = """<!DOCTYPE root [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><root>&xxe;</root>"""
        assertNull(DialDeviceDescriptionParser.parse(xml.toByteArray()))
    }

    @Test
    fun rejectsOversizedDescription() {
        assertNull(DialDeviceDescriptionParser.parse(ByteArray(17 * 1024) { 65 }))
    }
}
