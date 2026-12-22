package com.axisogai.universalremote

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FireTvAdbShellChannelTest {
    @Test
    fun opensOnlyTheFixedCommandForSelectedKeyAndClosesStream() {
        val incoming = ByteArrayOutputStream().apply {
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, 42, 1, byteArrayOf()))
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.CLSE, 42, 1, byteArrayOf()))
        }
        val outgoing = ByteArrayOutputStream()

        FireTvAdbShellChannel(ByteArrayInputStream(incoming.toByteArray()), outgoing, 4096)
            .sendKey(FireTvRemoteKey.DPAD_UP)

        val sent = ByteArrayInputStream(outgoing.toByteArray())
        val open = FireTvAdbPacketCodec.read(sent)
        val close = FireTvAdbPacketCodec.read(sent)
        assertEquals(FireTvAdbPacketCodec.OPEN, open.command)
        assertEquals(1, open.arg0)
        assertEquals(0, open.arg1)
        assertEquals("shell:input keyevent 19\u0000", open.payload.toString(Charsets.US_ASCII))
        assertEquals(FireTvAdbPacketCodec.CLSE, close.command)
        assertEquals(1, close.arg0)
        assertEquals(42, close.arg1)
    }

    @Test
    fun acknowledgesShellOutputBeforePeerCloses() {
        val incoming = ByteArrayOutputStream().apply {
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, 7, 1, byteArrayOf()))
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.WRTE, 7, 1, "ok".toByteArray()))
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.CLSE, 7, 1, byteArrayOf()))
        }
        val outgoing = ByteArrayOutputStream()

        FireTvAdbShellChannel(ByteArrayInputStream(incoming.toByteArray()), outgoing, 4096)
            .sendKey(FireTvRemoteKey.HOME)

        val sent = ByteArrayInputStream(outgoing.toByteArray())
        assertEquals(FireTvAdbPacketCodec.OPEN, FireTvAdbPacketCodec.read(sent).command)
        val ack = FireTvAdbPacketCodec.read(sent)
        assertEquals(FireTvAdbPacketCodec.OKAY, ack.command)
        assertEquals(1, ack.arg0)
        assertEquals(7, ack.arg1)
        assertEquals(FireTvAdbPacketCodec.CLSE, FireTvAdbPacketCodec.read(sent).command)
    }

    @Test
    fun rejectsInvalidStreamIdentifiersAndUnexpectedPackets() {
        val incoming = ByteArrayOutputStream().apply {
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, 7, 99, byteArrayOf()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbShellChannel(ByteArrayInputStream(incoming.toByteArray()), ByteArrayOutputStream(), 4096)
                .sendKey(FireTvRemoteKey.BACK)
        }
    }

    @Test
    fun rejectsPeerPayloadLimitTooSmall() {
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbShellChannel(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream(), 0)
        }
    }
}
