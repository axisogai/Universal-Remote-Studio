package com.axisogai.universalremote

import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream

/** One ADB transport packet; command is the four-character ASCII command encoded little-endian. */
internal data class FireTvAdbPacket(
    val command: Int,
    val arg0: Int,
    val arg1: Int,
    val payload: ByteArray
)

internal object FireTvAdbPacketCodec {
    const val HEADER_BYTES = 24
    const val MAX_DATA_BYTES = 1024 * 1024

    const val CNXN = 0x4e584e43
    const val AUTH = 0x48545541
    const val OPEN = 0x4e45504f
    const val OKAY = 0x59414b4f
    const val WRTE = 0x45545257
    const val CLSE = 0x45534c43

    fun encode(packet: FireTvAdbPacket): ByteArray {
        require(packet.payload.size <= MAX_DATA_BYTES) { "ADB packet payload exceeds the configured limit." }
        val output = ByteArray(HEADER_BYTES + packet.payload.size)
        putIntLe(output, 0, packet.command)
        putIntLe(output, 4, packet.arg0)
        putIntLe(output, 8, packet.arg1)
        putIntLe(output, 12, packet.payload.size)
        putIntLe(output, 16, checksum(packet.payload))
        putIntLe(output, 20, packet.command.inv())
        packet.payload.copyInto(output, HEADER_BYTES)
        return output
    }

    fun decode(frame: ByteArray, validateChecksum: Boolean = true): FireTvAdbPacket {
        require(frame.size >= HEADER_BYTES) { "ADB frame is shorter than its header." }
        val command = getIntLe(frame, 0)
        val arg0 = getIntLe(frame, 4)
        val arg1 = getIntLe(frame, 8)
        val dataLength = getIntLe(frame, 12)
        val dataChecksum = getIntLe(frame, 16)
        val magic = getIntLe(frame, 20)

        require(magic == command.inv()) { "ADB packet magic does not match its command." }
        require(dataLength in 0..MAX_DATA_BYTES) { "ADB packet payload length is outside the allowed range." }
        require(frame.size == HEADER_BYTES + dataLength) { "ADB frame length does not match its header." }

        val payload = frame.copyOfRange(HEADER_BYTES, frame.size)
        if (validateChecksum) {
            require(checksum(payload) == dataChecksum) { "ADB packet checksum is invalid." }
        }
        return FireTvAdbPacket(command, arg0, arg1, payload)
    }

    /** Reads exactly one frame and validates its header before allocating the payload buffer. */
    fun read(input: InputStream, validateChecksum: Boolean = true): FireTvAdbPacket {
        val header = ByteArray(HEADER_BYTES)
        readFully(input, header)
        val command = getIntLe(header, 0)
        val length = getIntLe(header, 12)
        require(getIntLe(header, 20) == command.inv()) { "ADB packet magic does not match its command." }
        require(length in 0..MAX_DATA_BYTES) { "ADB packet payload length is outside the allowed range." }
        val frame = ByteArray(HEADER_BYTES + length)
        header.copyInto(frame)
        if (length > 0) readFully(input, frame, HEADER_BYTES, length)
        return decode(frame, validateChecksum)
    }

    fun write(output: OutputStream, packet: FireTvAdbPacket) {
        output.write(encode(packet))
        output.flush()
    }

    fun command(text: String): Int {
        require(text.length == 4 && text.all { it.code in 0x20..0x7e }) {
            "ADB command must be exactly four printable ASCII characters."
        }
        return text[0].code or (text[1].code shl 8) or
            (text[2].code shl 16) or (text[3].code shl 24)
    }

    private fun readFully(input: InputStream, target: ByteArray, offset: Int = 0, length: Int = target.size) {
        var position = offset
        val end = offset + length
        while (position < end) {
            val count = input.read(target, position, end - position)
            if (count < 0) throw EOFException("Unexpected end of ADB packet.")
            if (count == 0) {
                val single = input.read()
                if (single < 0) throw EOFException("Unexpected end of ADB packet.")
                target[position++] = single.toByte()
            } else {
                position += count
            }
        }
    }

    private fun checksum(bytes: ByteArray): Int {
        var sum = 0
        bytes.forEach { sum += it.toInt() and 0xff }
        return sum
    }

    private fun getIntLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8) or
            ((bytes[offset + 2].toInt() and 0xff) shl 16) or
            ((bytes[offset + 3].toInt() and 0xff) shl 24)

    private fun putIntLe(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value ushr 8).toByte()
        bytes[offset + 2] = (value ushr 16).toByte()
        bytes[offset + 3] = (value ushr 24).toByte()
    }
}
