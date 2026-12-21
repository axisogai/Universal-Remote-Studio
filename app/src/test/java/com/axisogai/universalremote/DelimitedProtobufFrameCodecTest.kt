package com.axisogai.universalremote

import java.io.ByteArrayInputStream
import java.io.EOFException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DelimitedProtobufFrameCodecTest {
    @Test fun encodesAndReadsSingleByteLength() {
        val message = byteArrayOf(0x08, 0x01)
        val frame = DelimitedProtobufFrameCodec.encode(message)
        assertArrayEquals(byteArrayOf(0x02, 0x08, 0x01), frame)
        assertArrayEquals(message, DelimitedProtobufFrameCodec.read(ByteArrayInputStream(frame)))
    }
    @Test fun supportsMultiByteVarintLength() {
        val message = ByteArray(300) { (it and 0xff).toByte() }
        val frame = DelimitedProtobufFrameCodec.encode(message)
        assertEquals(0xac, frame[0].toInt() and 0xff)
        assertEquals(0x02, frame[1].toInt() and 0xff)
        assertArrayEquals(message, DelimitedProtobufFrameCodec.read(ByteArrayInputStream(frame)))
    }
    @Test fun acceptsMaximumMessageSize() {
        val message = ByteArray(DelimitedProtobufFrameCodec.MAX_MESSAGE_BYTES) { 7 }
        assertArrayEquals(message, DelimitedProtobufFrameCodec.read(ByteArrayInputStream(DelimitedProtobufFrameCodec.encode(message))))
    }
    @Test fun rejectsEmptyAndOversizedMessagesWhenEncoding() {
        assertThrows(IllegalArgumentException::class.java) { DelimitedProtobufFrameCodec.encode(byteArrayOf()) }
        assertThrows(IllegalArgumentException::class.java) { DelimitedProtobufFrameCodec.encode(ByteArray(DelimitedProtobufFrameCodec.MAX_MESSAGE_BYTES + 1)) }
    }
    @Test fun rejectsZeroAndOversizedFrameLengths() {
        assertThrows(IllegalArgumentException::class.java) { DelimitedProtobufFrameCodec.read(ByteArrayInputStream(byteArrayOf(0))) }
        assertThrows(IllegalArgumentException::class.java) { DelimitedProtobufFrameCodec.read(ByteArrayInputStream(byteArrayOf(0x81.toByte(), 0x80.toByte(), 0x04))) }
    }
    @Test fun rejectsTruncatedPrefixAndPayload() {
        assertThrows(EOFException::class.java) { DelimitedProtobufFrameCodec.read(ByteArrayInputStream(byteArrayOf())) }
        assertThrows(EOFException::class.java) { DelimitedProtobufFrameCodec.read(ByteArrayInputStream(byteArrayOf(0x03, 0x08, 0x01))) }
    }
    @Test fun rejectsMalformedAndOverflowingVarints() {
        assertThrows(IllegalArgumentException::class.java) { DelimitedProtobufFrameCodec.read(ByteArrayInputStream(byteArrayOf(0x80.toByte(),0x80.toByte(),0x80.toByte(),0x80.toByte(),0x80.toByte(),0x00))) }
        assertThrows(IllegalArgumentException::class.java) { DelimitedProtobufFrameCodec.read(ByteArrayInputStream(byteArrayOf(0x80.toByte(),0x80.toByte(),0x80.toByte(),0x80.toByte(),0x10))) }
    }
}
