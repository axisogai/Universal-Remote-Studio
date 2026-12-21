package com.axisogai.universalremote

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FireTvAdbHandshakeTest {
    private val identity = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    @Test
    fun signsChallengeAndCompletesWhenPeerSendsConnectionPacket() {
        val incoming = ByteArrayOutputStream()
        FireTvAdbPacketCodec.write(
            incoming,
            FireTvAdbPacket(FireTvAdbPacketCodec.AUTH, 1, 0, ByteArray(20) { it.toByte() })
        )
        FireTvAdbPacketCodec.write(
            incoming,
            FireTvAdbPacket(FireTvAdbPacketCodec.CNXN, 0x01000001, 4096, "device::features=shell_v2\u0000".toByteArray())
        )
        val outgoing = ByteArrayOutputStream()

        val result = FireTvAdbHandshake(identity).negotiate(ByteArrayInputStream(incoming.toByteArray()), outgoing)
        assertEquals(4096, result.peerMaxDataBytes)
        assertEquals("device::features=shell_v2", result.peerBanner)

        val sent = ByteArrayInputStream(outgoing.toByteArray())
        val cnxn = FireTvAdbPacketCodec.read(sent)
        val auth = FireTvAdbPacketCodec.read(sent)
        assertEquals(FireTvAdbPacketCodec.CNXN, cnxn.command)
        assertEquals(FireTvAdbPacketCodec.AUTH, auth.command)
        assertEquals(2, auth.arg0)
        assertEquals(256, auth.payload.size)
    }

    @Test
    fun sendsPublicKeyOnlyAfterSignatureChallengeIsRepeated() {
        val incoming = ByteArrayOutputStream()
        repeat(2) {
            FireTvAdbPacketCodec.write(
                incoming,
                FireTvAdbPacket(FireTvAdbPacketCodec.AUTH, 1, 0, ByteArray(20) { (it + 1).toByte() })
            )
        }
        FireTvAdbPacketCodec.write(
            incoming,
            FireTvAdbPacket(FireTvAdbPacketCodec.CNXN, 0x01000001, 4096, "device::\u0000".toByteArray())
        )
        val outgoing = ByteArrayOutputStream()

        FireTvAdbHandshake(identity).negotiate(ByteArrayInputStream(incoming.toByteArray()), outgoing)
        val sent = ByteArrayInputStream(outgoing.toByteArray())
        FireTvAdbPacketCodec.read(sent)
        assertEquals(2, FireTvAdbPacketCodec.read(sent).arg0)
        val publicKey = FireTvAdbPacketCodec.read(sent)
        assertEquals(FireTvAdbPacketCodec.AUTH, publicKey.command)
        assertEquals(3, publicKey.arg0)
        assertTrue(publicKey.payload.isNotEmpty())
        assertEquals(0.toByte(), publicKey.payload.last())
    }

    @Test
    fun rejectsRepeatedAuthAndUnexpectedPackets() {
        val incoming = ByteArrayOutputStream()
        repeat(3) {
            FireTvAdbPacketCodec.write(
                incoming,
                FireTvAdbPacket(FireTvAdbPacketCodec.AUTH, 1, 0, ByteArray(20))
            )
        }
        assertThrows(IllegalStateException::class.java) {
            FireTvAdbHandshake(identity).negotiate(ByteArrayInputStream(incoming.toByteArray()), ByteArrayOutputStream())
        }
    }

    @Test
    fun rejectsInvalidPeerPayloadLimit() {
        val incoming = ByteArrayOutputStream()
        FireTvAdbPacketCodec.write(
            incoming,
            FireTvAdbPacket(FireTvAdbPacketCodec.CNXN, 0x01000001, 0, "device::\u0000".toByteArray())
        )
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbHandshake(identity).negotiate(ByteArrayInputStream(incoming.toByteArray()), ByteArrayOutputStream())
        }
    }
}
