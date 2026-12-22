package com.axisogai.universalremote

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FireTvAdbPacketCodecTest {
    @Test
    fun encodesAndDecodesPacketWithLittleEndianHeaderAndChecksum() {
        val packet = FireTvAdbPacket(
            FireTvAdbPacketCodec.CNXN,
            0x01000001,
            1024 * 1024,
            "host::features=shell_v2".toByteArray()
        )
        val encoded = FireTvAdbPacketCodec.encode(packet)
        assertEquals('C'.code, encoded[0].toInt() and 0xff)
        assertEquals('N'.code, encoded[1].toInt() and 0xff)
        val decoded = FireTvAdbPacketCodec.decode(encoded)
        assertEquals(packet.command, decoded.command)
        assertEquals(packet.arg0, decoded.arg0)
        assertEquals(packet.arg1, decoded.arg1)
        assertArrayEquals(byteArrayOf(9, 2, 3), decoded.payload)
    }

    @Test
    fun readsPacketFromStreamAndWritesExactFrame() {
        val packet = FireTvAdbPacket(FireTvAdbPacketCodec.AUTH, 1, 0, ByteArray(20) { it.toByte() })
        val encoded = FireTvAdbPacketCodec.encode(packet)
        assertArrayEquals(encoded, FireTvAdbPacketCodec.encode(FireTvAdbPacketCodec.read(ByteArrayInputStream(encoded))))
        val output = ByteArrayOutputStream()
        FireTvAdbPacketCodec.write(output, packet)
        assertArrayEquals(encoded, output.toByteArray())
    }

    @Test
    fun rejectsInvalidMagicChecksumAndLength() {
        val packet = FireTvAdbPacket(FireTvAdbPacketCodec.AUTH, 1, 0, byteArrayOf(1, 2, 3))
        val valid = FireTvAdbPacketCodec.encode(packet)

        val badMagic = valid.copyOf().also { it[20] = 0 }
        assertThrows(IllegalArgumentException::class.java) { FireTvAdbPacketCodec.decode(badMagic) }

        val badChecksum = valid.copyOf().also { it[24] = 9 }
        assertThrows(IllegalArgumentException::class.java) { FireTvAdbPacketCodec.decode(badChecksum) }

        val badLength = valid.copyOf().also { it[12] = 0xff.toByte(); it[13] = 0xff.toByte(); it[14] = 0xff.toByte(); it[15] = 0x7f }
        assertThrows(IllegalArgumentException::class.java) { FireTvAdbPacketCodec.decode(badLength) }
    }

    @Test
    fun rejectsTruncatedAndTrailingData() {
        val encoded = FireTvAdbPacketCodec.encode(
            FireTvAdbPacket(FireTvAdbPacketCodec.CNXN, 1, 2, byteArrayOf(1, 2))
        )
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbPacketCodec.decode(encoded.copyOf(encoded.size - 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbPacketCodec.decode(encoded + byteArrayOf(0))
        }
        assertThrows(EOFException::class.java) {
            FireTvAdbPacketCodec.read(ByteArrayInputStream(encoded.copyOf(encoded.size - 1)))
        }
    }

    @Test
    fun acceptsOmittedChecksumWhenProtocolNegotiatesSkipChecksum() {
        val packet = FireTvAdbPacket(
            FireTvAdbPacketCodec.AUTH,
            1,
            0,
            byteArrayOf(1, 2, 3)
        )
        val encoded = FireTvAdbPacketCodec.encode(packet).also { it[24] = 9 }

        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbPacketCodec.decode(encoded)
        }
        val decoded = FireTvAdbPacketCodec.read(ByteArrayInputStream(encoded), validateChecksum = false)
        assertEquals(packet.command, decoded.command)
        assertArrayEquals(packet.payload, decoded.payload)
    }

    @Test
    fun acceptsOnlyFourPrintableAsciiCharactersAsCommands() {
        assertEquals(FireTvAdbPacketCodec.CNXN, FireTvAdbPacketCodec.command("CNXN"))
        assertThrows(IllegalArgumentException::class.java) { FireTvAdbPacketCodec.command("CN") }
        assertThrows(IllegalArgumentException::class.java) { FireTvAdbPacketCodec.command("AB\nD") }
    }
}
