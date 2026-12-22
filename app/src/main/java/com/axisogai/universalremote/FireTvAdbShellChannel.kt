package com.axisogai.universalremote

import java.io.InputStream
import java.io.OutputStream

/**
 * Persistent ADB shell transport for a closed set of remote keys.
 *
 * A single non-interactive shell process is kept open for the lifetime of the ADB connection.
 * Commands are written to its stdin, avoiding a new process and OPEN/CLSE round-trip per key.
 */
internal class FireTvAdbShellChannel(
    private val input: InputStream,
    private val output: OutputStream,
    private val peerMaxDataBytes: Int,
    private val validateChecksum: Boolean = true
) {
    private val localId = 1
    private var remoteId: Int? = null

    init {
        require(peerMaxDataBytes in 1..FireTvAdbPacketCodec.MAX_DATA_BYTES)
    }

    @Synchronized
    fun sendKey(key: FireTvRemoteKey) {
        ensureShellOpen()
        val peerId = checkNotNull(remoteId)
        val command = (FireTvAdbCommandPolicy.commandFor(key) + "\n")
            .toByteArray(Charsets.US_ASCII)
        require(command.size <= peerMaxDataBytes) { "ADB command exceeds peer payload limit." }

        FireTvAdbPacketCodec.write(
            output,
            FireTvAdbPacket(FireTvAdbPacketCodec.WRTE, localId, peerId, command)
        )

        // Wait for the device to accept this stdin packet. Any shell output is drained and ACKed.
        while (true) {
            val packet = FireTvAdbPacketCodec.read(input, validateChecksum)
            when (packet.command) {
                FireTvAdbPacketCodec.OKAY -> {
                    require(packet.arg0 == peerId && packet.arg1 == localId) {
                        "Unexpected ADB shell acknowledgement."
                    }
                    return
                }
                FireTvAdbPacketCodec.WRTE -> {
                    require(packet.arg0 == peerId && packet.arg1 == localId) {
                        "ADB shell output has invalid channel identifiers."
                    }
                    FireTvAdbPacketCodec.write(
                        output,
                        FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, localId, peerId, byteArrayOf())
                    )
                }
                FireTvAdbPacketCodec.CLSE -> {
                    throw IllegalStateException("Fire TV closed the persistent ADB shell.")
                }
                else -> throw IllegalStateException("Unexpected packet on persistent ADB shell.")
            }
        }
    }

    private fun ensureShellOpen() {
        if (remoteId != null) return
        val service = "shell:sh\u0000".toByteArray(Charsets.US_ASCII)
        require(service.size <= peerMaxDataBytes) { "ADB shell service exceeds peer payload limit." }
        FireTvAdbPacketCodec.write(
            output,
            FireTvAdbPacket(FireTvAdbPacketCodec.OPEN, localId, 0, service)
        )
        while (true) {
            val packet = FireTvAdbPacketCodec.read(input, validateChecksum)
            when (packet.command) {
                FireTvAdbPacketCodec.OKAY -> {
                    require(packet.arg0 > 0 && packet.arg1 == localId) {
                        "Unexpected ADB shell-open acknowledgement."
                    }
                    remoteId = packet.arg0
                    return
                }
                FireTvAdbPacketCodec.WRTE -> {
                    throw IllegalStateException("Fire TV sent shell output before the shell was opened.")
                }
                FireTvAdbPacketCodec.CLSE -> {
                    throw IllegalStateException("Fire TV rejected the persistent ADB shell.")
                }
                else -> throw IllegalStateException("Unexpected packet while opening persistent ADB shell.")
            }
        }
    }
}
