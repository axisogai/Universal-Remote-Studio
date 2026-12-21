package com.axisogai.universalremote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class AndroidTvRemoteMessageCodecTest {
    @Test fun encodesShortDpadKeyWithRemoteMessageTags() {
        assertArrayEquals(
            byteArrayOf(0x52,0x04,0x08,0x13,0x10,0x03),
            AndroidTvRemoteMessageCodec.keyInject(
                AndroidTvRemoteKey.DPAD_UP,
                AndroidTvKeyDirection.SHORT
            )
        )
    }

    @Test fun encodesLongPressDirection() {
        assertArrayEquals(
            byteArrayOf(0x52,0x04,0x08,0x55,0x10,0x01),
            AndroidTvRemoteMessageCodec.keyInject(
                AndroidTvRemoteKey.PLAY_PAUSE,
                AndroidTvKeyDirection.START_LONG
            )
        )
    }

    @Test fun decodesRemoteConfigureFeatureFlags() {
        val bytes = byteArrayOf(0x0a,0x02,0x08,0x22)
        val decoded = AndroidTvRemoteMessageCodec.decode(bytes)
        assertEquals(
            AndroidTvRemoteMessageCodec.Incoming.Configure(34),
            decoded
        )
    }

    @Test fun decodesSetActiveStartAndPing() {
        assertEquals(
            AndroidTvRemoteMessageCodec.Incoming.SetActive,
            AndroidTvRemoteMessageCodec.decode(byteArrayOf(0x12,0x00))
        )
        assertEquals(
            AndroidTvRemoteMessageCodec.Incoming.Start(true),
            AndroidTvRemoteMessageCodec.decode(byteArrayOf(0xc2.toByte(),0x02,0x02,0x08,0x01))
        )
        assertEquals(
            AndroidTvRemoteMessageCodec.Incoming.PingRequest(123),
            AndroidTvRemoteMessageCodec.decode(byteArrayOf(0x42,0x04,0x08,0x7b,0x10,0x01))
        )
    }


    @Test fun decodesNegativeSignedPingTokenWithoutLosingItsBits() {
        val negativeOne = ByteArray(10) { 0xff.toByte() }.also { it[9] = 0x01 }
        val nested = byteArrayOf(0x08) + negativeOne
        val outer = byteArrayOf(0x42, nested.size.toByte()) + nested
        assertEquals(
            AndroidTvRemoteMessageCodec.Incoming.PingRequest(-1L),
            AndroidTvRemoteMessageCodec.decode(outer)
        )
    }

    @Test fun configureResponseAdvertisesOnlyImplementedFeatures() {
        val encoded = AndroidTvRemoteMessageCodec.configureResponse(
            AndroidTvRemoteMessageCodec.CLIENT_FEATURES
        )
        assertTrue(encoded.isNotEmpty())
        assertEquals(
            AndroidTvRemoteMessageCodec.Incoming.Configure(AndroidTvRemoteMessageCodec.CLIENT_FEATURES),
            AndroidTvRemoteMessageCodec.decode(encoded)
        )
        assertTrue(
            (AndroidTvRemoteMessageCodec.CLIENT_FEATURES and AndroidTvRemoteMessageCodec.FEATURE_APP_LINK) == 0L
        )
    }

    @Test fun rejectsMalformedRemoteMessages() {
        assertThrows(IllegalArgumentException::class.java) {
            AndroidTvRemoteMessageCodec.decode(byteArrayOf(0x0a,0x02,0x08))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AndroidTvRemoteMessageCodec.decode(byteArrayOf(0x0a,0x02,0x08,0x80.toByte()))
        }
    }
}
