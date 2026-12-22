package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceClassifierTest {
    @Test
    fun identifiesGoogleCastAsStreamingWithoutClaimingModel() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("1", "Living Room", "mDNS • _googlecast._tcp.", "192.168.1.2")
        )
        assertEquals(DeviceCategory.STREAMING, result.category)
        assertEquals("Google Cast", result.ecosystem)
        assertEquals("Não verificada", result.compatibility)
    }

    @Test
    fun identifiesAndroidTvPlatformButNotManufacturer() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("2", "TV sala", "mDNS • _androidtvremote2._tcp.", "192.168.1.3")
        )
        assertEquals(DeviceCategory.TELEVISION, result.category)
        assertEquals("Android TV / Google TV", result.ecosystem)
    }

    @Test
    fun identifiesRokuFromItsSpecificUpnpDeviceType() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("3", "Player", "SSDP • urn:roku-com:device:player:1", "192.168.1.4")
        )
        assertEquals(DeviceCategory.STREAMING, result.category)
        assertEquals("Roku", result.ecosystem)
    }

    @Test
    fun identifiesAmazonFireTvFromItsSpecificMdnsService() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("7", "Living Room", "mDNS • _amzn-wplay._tcp.", "192.168.1.8")
        )
        assertEquals(DeviceCategory.STREAMING, result.category)
        assertEquals("Amazon Fire TV", result.ecosystem)
    }

    @Test
    fun doesNotInferFireTvFromWhisperplayInstanceNameAlone() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("5", "Whisperplay", "SSDP • urn:dial-multiscreen-org:service:dial:1", "192.168.1.6")
        )
        assertEquals(DeviceCategory.STREAMING, result.category)
        assertEquals("DIAL (Fire TV possível)", result.ecosystem)
        assertEquals("Protocolo de descoberta identificado; fabricante não confirmado", result.identityConfidence)
    }

    @Test
    fun keepsGenericDialFromBeingMisidentifiedAsFireTv() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("6", "UPnP/1.0", "SSDP • urn:dial-multiscreen-org:service:dial:1", "192.168.1.7")
        )
        assertEquals(DeviceCategory.STREAMING, result.category)
        assertEquals("DIAL (Fire TV possível)", result.ecosystem)
        assertEquals("Não verificada", result.compatibility)
    }

    @Test
    fun doesNotInferFireTvFromGenericDialInstanceName() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("8", "Fire TV Stick sala", "SSDP • urn:dial-multiscreen-org:service:dial:1", "192.168.1.9")
        )
        assertEquals("DIAL (Fire TV possível)", result.ecosystem)
    }

    @Test
    fun identifiesFireTvFromReportedDialManufacturerAndModel() {
        val device = DiscoveredDevice(
            "9", "Receiver", "SSDP • urn:dial-multiscreen-org:service:dial:1", "192.168.1.10",
            dialDescription = DialDeviceDescription("Living Room", "Amazon", "Fire TV Stick 4K", "AFTMM", null)
        )
        val result = DeviceClassifier.assess(device)
        assertEquals("Amazon Fire TV", result.ecosystem)
    }


    @Test
    fun identifiesSamsungTizenRemoteServiceAsTelevision() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("10", "Samsung TV", "mDNS • _samsungmsf._tcp.", "192.168.1.11")
        )
        assertEquals(DeviceCategory.TELEVISION, result.category)
        assertEquals("Samsung Smart TV", result.ecosystem)
    }

    @Test
    fun unknownServiceDoesNotGuessBrandOrCategory() {
        val result = DeviceClassifier.assess(
            DiscoveredDevice("4", "Unknown", "SSDP • ssdp:all", "192.168.1.5")
        )
        assertEquals(DeviceCategory.UNKNOWN, result.category)
        assertNull(result.ecosystem)
    }
}
