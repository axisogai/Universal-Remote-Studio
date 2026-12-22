package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceIdentityDetailsTest {
    @Test
    fun usesReportedManufacturerAndModelName() {
        val details = DeviceIdentityDetails.from(
            DialDeviceDescription("Fire TV", "Amazon", "Fire TV Stick 4K", "AFTMM", null)
        )

        assertEquals("Amazon", details.manufacturer)
        assertEquals("Fire TV Stick 4K", details.model)
        assertEquals("AFTMM", details.modelCode)
        assertTrue(details.hasReportedIdentity)
    }

    @Test
    fun fallsBackToModelNumberWhenModelNameIsMissing() {
        val details = DeviceIdentityDetails.from(
            DialDeviceDescription("Fire TV", "Amazon", null, "AFTMM", null)
        )

        assertEquals("AFTMM", details.model)
        assertEquals(null, details.modelCode)
    }

    @Test
    fun doesNotRepeatModelNumberWhenItMatchesModelName() {
        val details = DeviceIdentityDetails.from(
            DialDeviceDescription("Device", "Maker", "Model-X", "model-x", null)
        )

        assertEquals("Model-X", details.model)
        assertEquals(null, details.modelCode)
    }

    @Test
    fun leavesIdentityUnknownWhenDescriptionOrFieldsAreMissing() {
        assertFalse(DeviceIdentityDetails.from(null).hasReportedIdentity)

        val details = DeviceIdentityDetails.from(
            DialDeviceDescription("Unknown device", null, "  ", null, null)
        )
        assertEquals(null, details.manufacturer)
        assertEquals(null, details.model)
        assertEquals(null, details.modelCode)
        assertFalse(details.hasReportedIdentity)
    }
}
