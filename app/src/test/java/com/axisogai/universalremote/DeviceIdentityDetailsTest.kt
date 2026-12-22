package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceIdentityDetailsTest {
    @Test fun usesReportedManufacturerAndModelNameFromDial() {
        val details = DeviceIdentityDetails.from(DialDeviceDescription("Fire TV", "Amazon", "Fire TV Stick 4K", "AFTMM", null))
        assertEquals("Fire TV", details.friendlyName)
        assertEquals("Amazon", details.manufacturer)
        assertEquals("Fire TV Stick 4K", details.model)
        assertEquals("AFTMM", details.modelCode)
        assertEquals("DIAL", details.sourceLabel)
        assertTrue(details.hasReportedIdentity)
    }

    @Test fun fallsBackToModelNumberWhenDialModelNameIsMissing() {
        val details = DeviceIdentityDetails.from(DialDeviceDescription("Fire TV", "Amazon", null, "AFTMM", null))
        assertEquals("AFTMM", details.model)
        assertNull(details.modelCode)
    }

    @Test fun doesNotRepeatModelNumberWhenItMatchesModelName() {
        val details = DeviceIdentityDetails.from(DialDeviceDescription("Device", "Maker", "Model-X", "model-x", null))
        assertEquals("Model-X", details.model)
        assertNull(details.modelCode)
    }

    @Test fun usesGoogleCastTxtFriendlyNameAndModelWhenDialIsAbsent() {
        val cast = CastDnsSdMetadataParser.parse(mapOf("fn" to "Sala".toByteArray(), "md" to "Chromecast Ultra".toByteArray()))
        val details = DeviceIdentityDetails.from(null, cast)
        assertEquals("Sala", details.friendlyName)
        assertEquals("Chromecast Ultra", details.model)
        assertNull(details.manufacturer)
        assertEquals("Google Cast DNS-SD", details.sourceLabel)
    }

    @Test fun dialModelTakesPrecedenceOverCastModel() {
        val cast = CastDnsSdMetadata("Living Room", "Chromecast")
        val dial = DialDeviceDescription("Receiver", "Maker", "Model From DIAL", null, null)
        val details = DeviceIdentityDetails.from(dial, cast)
        assertEquals("Receiver", details.friendlyName)
        assertEquals("Model From DIAL", details.model)
        assertEquals("DIAL + Google Cast DNS-SD", details.sourceLabel)
    }

    @Test fun ignoresMalformedOversizedAndControlCharacterTxtValues() {
        val malformed = CastDnsSdMetadataParser.parse(mapOf(
            "fn" to byteArrayOf(0xC3.toByte(), 0x28),
            "md" to ByteArray(129) { 65 },
            "id" to "private-id".toByteArray()
        ))
        assertNull(malformed)
        assertNull(CastDnsSdMetadataParser.parse(mapOf("fn" to byteArrayOf(0x41, 0x00, 0x42))))
    }

    @Test fun ignoresUnrelatedTxtFieldsAndEmptyIdentity() {
        assertNull(CastDnsSdMetadataParser.parse(mapOf("id" to "unique".toByteArray(), "ve" to "02".toByteArray())))
        assertNull(CastDnsSdMetadataParser.parse(emptyMap()))
    }

    @Test fun leavesIdentityUnknownWhenDescriptionAndCastMetadataAreMissing() {
        assertFalse(DeviceIdentityDetails.from(null).hasReportedIdentity)
        val details = DeviceIdentityDetails.from(DialDeviceDescription("Unknown device", null, "  ", null, null))
        assertNull(details.friendlyName)
        assertNull(details.manufacturer)
        assertNull(details.model)
        assertFalse(details.hasReportedIdentity)
    }
}
