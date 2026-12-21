package com.axisogai.universalremote

import java.io.EOFException
import java.io.InputStream

/** Bounded protobuf varint-length framing; independent of sockets and message schemas. */
internal object DelimitedProtobufFrameCodec {
    const val MAX_MESSAGE_BYTES = 64 * 1024
    fun encode(message: ByteArray): ByteArray {
        require(message.isNotEmpty()) { "Protobuf message must not be empty" }
        require(message.size <= MAX_MESSAGE_BYTES) { "Protobuf message exceeds the size limit" }
        val prefix = encodeLength(message.size)
        return ByteArray(prefix.size + message.size).also {
            prefix.copyInto(it)
            message.copyInto(it, prefix.size)
        }
    }
    fun read(input: InputStream): ByteArray {
        val length = readLength(input)
        require(length in 1..MAX_MESSAGE_BYTES) { "Invalid protobuf message length" }
        val message = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val count = input.read(message, offset, length - offset)
            if (count < 0) throw EOFException("Truncated protobuf message")
            if (count == 0) {
                val next = input.read()
                if (next < 0) throw EOFException("Truncated protobuf message")
                message[offset++] = next.toByte()
            } else offset += count
        }
        return message
    }
    private fun encodeLength(value: Int): ByteArray {
        var remaining = value
        val bytes = ArrayList<Byte>(5)
        while (remaining >= 0x80) {
            bytes += ((remaining and 0x7f) or 0x80).toByte()
            remaining = remaining ushr 7
        }
        bytes += remaining.toByte()
        return bytes.toByteArray()
    }
    private fun readLength(input: InputStream): Int {
        var result = 0
        for (index in 0 until 5) {
            val next = input.read()
            if (next < 0) throw EOFException("Missing protobuf frame length")
            if (index == 4 && (next and 0xf0) != 0) throw IllegalArgumentException("Protobuf frame length varint overflow")
            result = result or ((next and 0x7f) shl (index * 7))
            if ((next and 0x80) == 0) return result
        }
        throw IllegalArgumentException("Malformed protobuf frame length varint")
    }
}
