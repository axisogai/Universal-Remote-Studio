package com.axisogai.universalremote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PoloPairingCodecTest {
    @Test fun encodesPairingRequestWithExpectedProtoFields() {
        // version=2, status=200, pairing_request(service_name="atvremote", client_name="Remote Studio")
        val expected = byteArrayOf(
            0x08,0x02,0x10,0xc8.toByte(),0x01,
            0x52,0x1a,0x0a,0x09,0x61,0x74,0x76,0x72,0x65,0x6d,0x6f,0x74,0x65,
            0x12,0x0d,0x52,0x65,0x6d,0x6f,0x74,0x65,0x20,0x53,0x74,0x75,0x64,0x69,0x6f
        )
        assertArrayEquals(expected, PoloPairingCodec.pairingRequest("Remote Studio"))
    }

    @Test fun encodesOptionsConfigurationAndSecret() {
        assertArrayEquals(byteArrayOf(0x08,0x02,0x10,0xc8.toByte(),0x01,0xa2.toByte(),0x01,0x08,0x0a,0x04,0x08,0x03,0x10,0x06,0x18,0x01),
            PoloPairingCodec.inputHexOptions())
        assertArrayEquals(byteArrayOf(0x08,0x02,0x10,0xc8.toByte(),0x01,0xf2.toByte(),0x01,0x08,0x0a,0x04,0x08,0x03,0x10,0x06,0x10,0x01),
            PoloPairingCodec.inputHexConfiguration())
        assertEquals(42, PoloPairingCodec.secret(ByteArray(32) { it.toByte() }).size)
    }

    @Test fun decodesPairingRequestAckAndConfigurationAck() {
        val ack = PoloPairingCodec.decode(byteArrayOf(0x08,0x02,0x10,0xc8.toByte(),0x01,0x5a,0x00))
        assertEquals(PoloPairingCodec.Body.PairingRequestAck, ack.body)
        val config = PoloPairingCodec.decode(byteArrayOf(0x08,0x02,0x10,0xc8.toByte(),0x01,0xfa.toByte(),0x01,0x00))
        assertEquals(PoloPairingCodec.Body.ConfigurationAck, config.body)
    }

    @Test fun decodesSecretAckAndStatus() {
        val secret = ByteArray(32) { it.toByte() }
        val response = byteArrayOf(0x08,0x02,0x10,0xc8.toByte(),0x01,0xca.toByte(),0x02,0x22,0x0a,0x20) + secret
        val decoded = PoloPairingCodec.decode(response)
        assertEquals(200, decoded.status)
        assertArrayEquals(secret, (decoded.body as PoloPairingCodec.Body.SecretAck).secret)
    }


    @Test fun acceptsSecretAckWithoutEchoForCompatibleImplementations() {
        val response = byteArrayOf(
            0x08,0x02,0x10,0xc8.toByte(),0x01,
            0xca.toByte(),0x02,0x00
        )
        val decoded = PoloPairingCodec.decode(response)
        assertEquals(200, decoded.status)
        assertArrayEquals(ByteArray(0), (decoded.body as PoloPairingCodec.Body.SecretAck).secret)
    }

    @Test fun rejectsWrongVersionMissingStatusAndInvalidSecret() {
        assertThrows(IllegalArgumentException::class.java) {
            PoloPairingCodec.decode(byteArrayOf(0x08,0x01,0x10,0xc8.toByte(),0x01))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PoloPairingCodec.decode(byteArrayOf(0x08,0x02))
        }
        assertThrows(IllegalArgumentException::class.java) { PoloPairingCodec.secret(ByteArray(31)) }
    }

    @Test fun rejectsDuplicateOneofBodiesAndInvalidSecretAck() {
        val header = byteArrayOf(0x08,0x02,0x10,0xc8.toByte(),0x01)
        assertThrows(IllegalArgumentException::class.java) {
            PoloPairingCodec.decode(header + byteArrayOf(0x5a,0x00,0x5a,0x00))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PoloPairingCodec.decode(header + byteArrayOf(0xca.toByte(),0x02,0x02,0x0a,0x00))
        }
    }

    @Test fun rejectsTruncatedAndMalformedFields() {
        assertThrows(IllegalArgumentException::class.java) {
            PoloPairingCodec.decode(byteArrayOf(0x08,0x02,0x10,0xc8.toByte(),0x01,0x5a,0x02,0x0a))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PoloPairingCodec.decode(byteArrayOf(0x08,0x02,0x10,0xc8.toByte(),0x01,0x5a,0x80.toByte(),0x00))
        }
    }
}
