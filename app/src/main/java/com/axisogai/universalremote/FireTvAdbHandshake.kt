package com.axisogai.universalremote

import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.KeyPair

/**
 * Bounded ADB legacy CNXN/AUTH negotiation.
 *
 * It never opens a socket or sends OPEN/WRTE shell streams. The caller owns the transport.
 */
internal class FireTvAdbHandshake(
    private val identity: KeyPair,
    private val identityComment: String = "universal-remote-studio"
) {
    data class Result(val peerMaxDataBytes: Int, val peerBanner: String)

    fun negotiate(input: InputStream, output: OutputStream): Result {
        FireTvAdbPacketCodec.write(
            output,
            FireTvAdbPacket(
                command = FireTvAdbPacketCodec.CNXN,
                arg0 = ADB_VERSION,
                arg1 = FireTvAdbPacketCodec.MAX_DATA_BYTES,
                payload = HOST_BANNER
            )
        )

        var authResponse = 0
        repeat(MAX_HANDSHAKE_PACKETS) {
            val packet = FireTvAdbPacketCodec.read(
                input,
                validateChecksum = ADB_VERSION < ADB_VERSION_SKIP_CHECKSUM
            )
            when (packet.command) {
                FireTvAdbPacketCodec.AUTH -> {
                    require(packet.arg0 == AUTH_TOKEN) { "Unexpected ADB AUTH message type." }
                    require(packet.payload.size == TOKEN_BYTES) { "ADB AUTH token has an invalid size." }
                    when (authResponse) {
                        0 -> {
                            FireTvAdbPacketCodec.write(
                                output,
                                FireTvAdbPacket(
                                    FireTvAdbPacketCodec.AUTH,
                                    AUTH_SIGNATURE,
                                    0,
                                    FireTvAdbRsaAuth.signToken(identity, packet.payload)
                                )
                            )
                        }
                        1 -> {
                            FireTvAdbPacketCodec.write(
                                output,
                                FireTvAdbPacket(
                                    FireTvAdbPacketCodec.AUTH,
                                    AUTH_PUBLIC_KEY,
                                    0,
                                    FireTvAdbRsaAuth.encodePublicKey(identity, identityComment)
                                )
                            )
                        }
                        else -> throw IllegalStateException("Fire TV rejected the saved ADB identity.")
                    }
                    authResponse++
                }
                FireTvAdbPacketCodec.CNXN -> {
                    require(packet.arg0 >= MIN_ADB_VERSION) { "Fire TV announced an unsupported ADB protocol version." }
                    require(packet.arg1 in 1..FireTvAdbPacketCodec.MAX_DATA_BYTES) {
                        "Fire TV announced an invalid ADB payload limit."
                    }
                    require(packet.payload.isNotEmpty() && packet.payload.size <= MAX_BANNER_BYTES) {
                        "Fire TV ADB banner is empty or too large."
                    }
                    val banner = packet.payload.toString(StandardCharsets.UTF_8).trimEnd('\u0000')
                    return Result(packet.arg1, banner)
                }
                else -> throw IllegalStateException("Unexpected ADB packet during authentication.")
            }
        }
        throw IllegalStateException("ADB authentication did not complete within the packet limit.")
    }

    private companion object {
        const val ADB_VERSION = 0x01000001
        const val ADB_VERSION_SKIP_CHECKSUM = 0x01000001
        const val MIN_ADB_VERSION = 0x01000000
        const val AUTH_TOKEN = 1
        const val AUTH_SIGNATURE = 2
        const val AUTH_PUBLIC_KEY = 3
        const val TOKEN_BYTES = 20
        const val MAX_HANDSHAKE_PACKETS = 3
        const val MAX_BANNER_BYTES = 4096
        val HOST_BANNER = "host::features=shell_v2,cmd\u0000".toByteArray(StandardCharsets.UTF_8)
    }
}
