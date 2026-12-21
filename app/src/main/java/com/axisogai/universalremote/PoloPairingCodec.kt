package com.axisogai.universalremote

import java.io.ByteArrayOutputStream

/**
 * Strict subset of the proto2 Polo schema used by Android TV Remote v2 pairing.
 * Unknown protobuf fields are skipped for forward compatibility.
 */
internal object PoloPairingCodec {
    private const val PROTOCOL_VERSION = 2
    private const val STATUS_OK = 200

    sealed interface Body {
        data object PairingRequestAck : Body
        data object Options : Body
        data object ConfigurationAck : Body
        data class SecretAck(val secret: ByteArray) : Body
        data object Unknown : Body
    }

    data class Decoded(val status: Int, val body: Body)

    fun pairingRequest(clientName: String): ByteArray {
        require(clientName.isNotBlank() && clientName.length <= 64)
        val request = message {
            stringField(1, "atvremote")
            stringField(2, clientName)
        }
        return outer(10, request)
    }

    fun inputHexOptions(): ByteArray {
        val encoding = message {
            varintField(1, 3) // ENCODING_TYPE_HEXADECIMAL
            varintField(2, 6)
        }
        val options = message {
            bytesField(1, encoding)
            varintField(3, 1) // ROLE_TYPE_INPUT
        }
        return outer(20, options)
    }

    fun inputHexConfiguration(): ByteArray {
        val encoding = message {
            varintField(1, 3)
            varintField(2, 6)
        }
        val configuration = message {
            bytesField(1, encoding)
            varintField(2, 1) // ROLE_TYPE_INPUT
        }
        return outer(30, configuration)
    }

    fun secret(secret: ByteArray): ByteArray {
        require(secret.size == 32) { "Polo pairing secret must be 32 bytes" }
        val body = message { bytesField(1, secret) }
        return outer(40, body)
    }

    fun decode(bytes: ByteArray): Decoded {
        val fields = ProtoReader(bytes)
        var version: Long? = null
        var status: Long? = null
        var body: Body = Body.Unknown
        var bodySeen = false
        while (fields.hasRemaining()) {
            val (number, wire) = fields.nextTag()
            when (number) {
                1 -> { require(wire == 0); require(version == null); version = fields.readVarint() }
                2 -> { require(wire == 0); require(status == null); status = fields.readVarint() }
                10, 30, 40, 11, 20, 31, 41 -> {
                    require(wire == 2)
                    require(!bodySeen) { "Multiple Polo oneof bodies" }
                    bodySeen = true
                    val payload = fields.readBytes()
                    when (number) {
                        11 -> body = Body.PairingRequestAck
                        20 -> body = Body.Options
                        31 -> {
                            require(payload.isEmpty()) { "ConfigurationAck must be empty" }
                            body = Body.ConfigurationAck
                        }
                        41 -> {
                    val nested = ProtoReader(payload)
                    var secret: ByteArray? = null
                    while (nested.hasRemaining()) {
                        val (n, w) = nested.nextTag()
                        if (n == 1) {
                            require(w == 2 && secret == null)
                            secret = nested.readBytes()
                        } else nested.skip(w)
                    }
                    val acknowledgedSecret = secret ?: ByteArray(0)
                    require(acknowledgedSecret.isEmpty() || acknowledgedSecret.size == 32) {
                        "Invalid Polo secret_ack.secret length"
                    }
                    body = Body.SecretAck(acknowledgedSecret)
                        }
                        else -> body = Body.Unknown
                    }
                }
                else -> fields.skip(wire)
            }
        }
        require(version == PROTOCOL_VERSION.toLong()) { "Unsupported Polo protocol version" }
        val parsedStatus = status?.toInt() ?: throw IllegalArgumentException("Missing Polo status")
        require(parsedStatus in setOf(200, 400, 401, 402)) { "Unknown Polo status" }
        return Decoded(parsedStatus, body)
    }

    private fun outer(field: Int, body: ByteArray): ByteArray = message {
        varintField(1, PROTOCOL_VERSION.toLong())
        varintField(2, STATUS_OK.toLong())
        bytesField(field, body)
    }

    private class ProtoWriter {
        private val out = ByteArrayOutputStream()
        fun varintField(field: Int, value: Long) {
            require(field > 0 && value >= 0)
            writeVarint((field.toLong() shl 3))
            writeVarint(value)
        }
        fun stringField(field: Int, value: String) = bytesField(field, value.toByteArray(Charsets.UTF_8))
        fun bytesField(field: Int, value: ByteArray) {
            require(field > 0)
            writeVarint((field.toLong() shl 3) or 2)
            writeVarint(value.size.toLong())
            out.write(value)
        }
        private fun writeVarint(value: Long) {
            var n = value
            while ((n and -128L) != 0L) {
                out.write(((n and 0x7f) or 0x80).toInt())
                n = n ushr 7
            }
            out.write(n.toInt())
        }
        fun result(): ByteArray = out.toByteArray()
    }

    private inline fun message(block: ProtoWriter.() -> Unit): ByteArray =
        ProtoWriter().apply(block).result()

    private class ProtoReader(private val data: ByteArray) {
        private var offset = 0
        fun hasRemaining() = offset < data.size
        fun nextTag(): Pair<Int, Int> {
            val tag = readVarint()
            require(tag in 1..Int.MAX_VALUE.toLong()) { "Invalid protobuf tag" }
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7).toInt()
            require(field > 0 && wire != 3 && wire != 4 && wire <= 5) { "Unsupported protobuf tag" }
            return field to wire
        }
        fun readVarint(): Long {
            var result = 0L
            for (index in 0 until 10) {
                require(offset < data.size) { "Truncated protobuf varint" }
                val b = data[offset++].toInt() and 0xff
                if (index == 9) require((b and 0xfe) == 0) { "Protobuf varint overflow" }
                result = result or ((b and 0x7f).toLong() shl (index * 7))
                if ((b and 0x80) == 0) {
                    require(index == 0 || b != 0) { "Non-canonical protobuf varint" }
                    return result
                }
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }
        fun readBytes(): ByteArray {
            val length = readVarint()
            require(length in 0..(data.size - offset).toLong()) { "Invalid protobuf length" }
            val end = offset + length.toInt()
            return data.copyOfRange(offset, end).also { offset = end }
        }
        fun skip(wire: Int) {
            when (wire) {
                0 -> readVarint()
                1 -> advance(8)
                2 -> {
                    val length = readVarint()
                    require(length <= Int.MAX_VALUE)
                    advance(length.toInt())
                }
                5 -> advance(4)
                else -> throw IllegalArgumentException("Unsupported protobuf wire type")
            }
        }
        private fun advance(count: Int) {
            require(count >= 0 && count <= data.size - offset) { "Truncated protobuf field" }
            offset += count
        }
    }
}
