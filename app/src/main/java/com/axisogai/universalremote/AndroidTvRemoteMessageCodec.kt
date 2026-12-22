package com.axisogai.universalremote

import java.io.ByteArrayOutputStream

internal enum class AndroidTvRemoteKey(val code: Int) {
    HOME(3), BACK(4), DPAD_UP(19), DPAD_DOWN(20), DPAD_LEFT(21), DPAD_RIGHT(22),
    DPAD_CENTER(23), POWER(26), MENU(82), PLAY_PAUSE(85), REWIND(89),
    FAST_FORWARD(90), MUTE(164), INFO(165), VOLUME_UP(24), VOLUME_DOWN(25),
    CHANNEL_UP(166), CHANNEL_DOWN(167), GUIDE(172), TV(170), SETTINGS(176),
    CAPTIONS(175), DIGIT_0(7), DIGIT_1(8), DIGIT_2(9), DIGIT_3(10), DIGIT_4(11),
    DIGIT_5(12), DIGIT_6(13), DIGIT_7(14), DIGIT_8(15), DIGIT_9(16),
    RED(183), GREEN(184), YELLOW(185), BLUE(186)
}

internal enum class AndroidTvKeyDirection(val code: Int) {
    START_LONG(1), END_LONG(2), SHORT(3)
}

/** Strict, deliberately small RemoteMessage codec for startup, keepalive and key injection. */
internal object AndroidTvRemoteMessageCodec {
    const val FEATURE_PING = 1L
    const val FEATURE_KEY = 2L
    const val FEATURE_POWER = 32L
    const val FEATURE_VOLUME = 64L
    const val FEATURE_APP_LINK = 512L
    const val CLIENT_FEATURES = FEATURE_PING or FEATURE_KEY or FEATURE_POWER or FEATURE_VOLUME

    sealed interface Incoming {
        data class Configure(val features: Long) : Incoming
        data object SetActive : Incoming
        data class Start(val started: Boolean) : Incoming
        data class PingRequest(val value: Long) : Incoming
        data object Other : Incoming
    }

    fun decode(bytes: ByteArray): Incoming {
        val reader = Reader(bytes)
        var result: Incoming? = null
        while (reader.hasRemaining()) {
            val (field, wire) = reader.tag()
            val incoming = when (field) {
                1 -> {
                    require(wire == 2)
                    val nested = Reader(reader.bytes())
                    var features: Long? = null
                    while (nested.hasRemaining()) {
                        val (n, w) = nested.tag()
                        if (n == 1) {
                            require(w == 0 && features == null)
                            features = nested.varint()
                        } else nested.skip(w)
                    }
                    Incoming.Configure(features ?: throw IllegalArgumentException("RemoteConfigure is missing code1"))
                }
                2 -> {
                    require(wire == 2)
                    reader.bytes()
                    Incoming.SetActive
                }
                3 -> {
                    require(wire == 2)
                    reader.bytes()
                    throw IllegalStateException("Android TV reported a remote protocol error")
                }
                8 -> {
                    require(wire == 2)
                    val nested = Reader(reader.bytes())
                    var value: Long? = null
                    while (nested.hasRemaining()) {
                        val (n, w) = nested.tag()
                        if (n == 1) {
                            require(w == 0 && value == null)
                            value = nested.varint()
                        } else nested.skip(w)
                    }
                    Incoming.PingRequest(value ?: throw IllegalArgumentException("Ping request is missing val1"))
                }
                40 -> {
                    require(wire == 2)
                    val nested = Reader(reader.bytes())
                    var started: Boolean? = null
                    while (nested.hasRemaining()) {
                        val (n, w) = nested.tag()
                        if (n == 1) {
                            require(w == 0 && started == null)
                            started = nested.varint().also { require(it == 0L || it == 1L) } == 1L
                        } else nested.skip(w)
                    }
                    Incoming.Start(started ?: throw IllegalArgumentException("RemoteStart is missing started"))
                }
                else -> {
                    reader.skip(wire)
                    Incoming.Other
                }
            }
            if (incoming !is Incoming.Other) {
                require(result == null) { "RemoteMessage contains multiple recognized bodies" }
                result = incoming
            }
        }
        return result ?: Incoming.Other
    }

    fun configureResponse(activeFeatures: Long): ByteArray {
        val deviceInfo = message {
            varint(1, 1)
            string(2, "1")
            string(5, "atvremote")
            string(6, "1.0.0")
        }
        val configure = message {
            varint(1, activeFeatures)
            bytes(2, deviceInfo)
        }
        return message { bytes(1, configure) }
    }

    fun setActiveResponse(activeFeatures: Long): ByteArray {
        val body = message { varint(1, activeFeatures) }
        return message { bytes(2, body) }
    }

    fun pingResponse(value: Long): ByteArray {
        val body = message { varint(1, value) }
        return message { bytes(9, body) }
    }

    fun keyInject(key: AndroidTvRemoteKey, direction: AndroidTvKeyDirection): ByteArray {
        val body = message {
            varint(1, key.code.toLong())
            varint(2, direction.code.toLong())
        }
        return message { bytes(10, body) }
    }

    private class Writer {
        private val output = ByteArrayOutputStream()
        fun varint(field: Int, value: Long) {
            require(field > 0)
            writeVarint(field.toLong() shl 3)
            writeVarint(value)
        }
        fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))
        fun bytes(field: Int, value: ByteArray) {
            require(field > 0)
            writeVarint((field.toLong() shl 3) or 2)
            writeVarint(value.size.toLong())
            output.write(value)
        }
        private fun writeVarint(value: Long) {
            var current = value
            while ((current and -128L) != 0L) {
                output.write(((current and 0x7f) or 0x80).toInt())
                current = current ushr 7
            }
            output.write(current.toInt())
        }
        fun result() = output.toByteArray()
    }

    private inline fun message(block: Writer.() -> Unit): ByteArray = Writer().apply(block).result()

    private class Reader(private val data: ByteArray) {
        private var offset = 0
        fun hasRemaining() = offset < data.size
        fun tag(): Pair<Int, Int> {
            val value = varint()
            require(value in 1..Int.MAX_VALUE.toLong())
            val field = (value ushr 3).toInt()
            val wire = (value and 7).toInt()
            require(field > 0 && wire != 3 && wire != 4 && wire <= 5)
            return field to wire
        }
        fun varint(): Long {
            var value = 0L
            for (index in 0 until 10) {
                require(offset < data.size) { "Truncated remote protobuf varint" }
                val byte = data[offset++].toInt() and 0xff
                if (index == 9) require((byte and 0xfe) == 0) { "Remote protobuf varint overflow" }
                value = value or ((byte and 0x7f).toLong() shl (index * 7))
                if ((byte and 0x80) == 0) {
                    require(index == 0 || byte != 0) { "Non-canonical remote protobuf varint" }
                    return value
                }
            }
            throw IllegalArgumentException("Malformed remote protobuf varint")
        }
        fun bytes(): ByteArray {
            val length = varint()
            require(length in 0..(data.size - offset).toLong()) { "Invalid remote protobuf length" }
            val end = offset + length.toInt()
            return data.copyOfRange(offset, end).also { offset = end }
        }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> advance(8)
                2 -> {
                    val length = varint()
                    require(length <= Int.MAX_VALUE)
                    advance(length.toInt())
                }
                5 -> advance(4)
                else -> throw IllegalArgumentException("Unsupported remote protobuf wire type")
            }
        }
        private fun advance(count: Int) {
            require(count >= 0 && count <= data.size - offset) { "Truncated remote protobuf field" }
            offset += count
        }
    }
}
