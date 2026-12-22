package com.axisogai.universalremote

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FireTvAdbShellChannelTest {
    @Test
    fun opensOnePersistentShellAndWritesFixedCommandsToStdin() {
        val incoming = ByteArrayOutputStream().apply {
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, 42, 1, byteArrayOf()))
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, 42, 1, byteArrayOf()))
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, 42, 1, byteArrayOf()))
        }
        val outgoing = ByteArrayOutputStream()
        val channel = FireTvAdbShellChannel(ByteArrayInputStream(incoming.toByteArray()), outgoing, 4096)

        channel.sendKey(FireTvRemoteKey.DPAD_UP)
        channel.sendKey(FireTvRemoteKey.HOME)

        val sent = ByteArrayInputStream(outgoing.toByteArray())
        val open = FireTvAdbPacketCodec.read(sent)
        val firstCommand = FireTvAdbPacketCodec.read(sent)
        val secondCommand = FireTvAdbPacketCodec.read(sent)
        assertEquals(FireTvAdbPacketCodec.OPEN, open.command)
        assertEquals("shell:sh\u0000", open.payload.toString(Charsets.US_ASCII))
        assertEquals(FireTvAdbPacketCodec.WRTE, firstCommand.command)
        assertEquals("input keyevent 19\n", firstCommand.payload.toString(Charsets.US_ASCII))
        assertEquals(FireTvAdbPacketCodec.WRTE, secondCommand.command)
        assertEquals("input keyevent 3\n", secondCommand.payload.toString(Charsets.US_ASCII))
        assertEquals(1, firstCommand.arg0)
        assertEquals(42, firstCommand.arg1)
    }

    @Test
    fun acknowledgesShellOutputWhileWaitingForCommandAcceptance() {
        val incoming = ByteArrayOutputStream().apply {
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, 7, 1, byteArrayOf()))
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.WRTE, 7, 1, "diagnostic".toByteArray()))
            FireTvAdbPacketCodec.write(this, FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, 7, 1, byteArrayOf()))
        }
        val outgoing = ByteArrayOutputStream()

        FireTvAdbShellChannel(ByteArrayInputStream(incoming.toByteArray()), outgoing, 4096)
            .sendKey(FireTvRemoteKey.HOME)

        val sent = ByteArrayInputStream(outgoing.toByteArray())
        assertEquals(FireTvAdbPacketCodec.OPEN, FireTvAdbPacketCodec.read(sent).command)
        assertEquals(FireTvAdbPacketCodec.WRTE, FireTvAdbPacketCodec.read(sent).command)
        val ack = FireTvAdbPacketCodec.read(sent)
        assertEquals(FireTvAdbPacketCodec.OKAY, ack.command)
        assertEquals(1, ack.arg0)
        assertEquals(7, ack.arg1)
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
