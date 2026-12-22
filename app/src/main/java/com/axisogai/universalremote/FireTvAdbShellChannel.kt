package com.axisogai.universalremote

import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * ADB legacy shell transport for a closed set of remote keys.
 * The caller supplies only enum values; service text is never accepted from UI or network data.
 */
internal class FireTvAdbShellChannel(
    private val input: InputStream,
    private val output: OutputStream,
    private val peerMaxDataBytes: Int,
    private val validateChecksum: Boolean = true
) {
    private val nextLocalId = AtomicInteger(1)

    init {
        require(peerMaxDataBytes in 1..FireTvAdbPacketCodec.MAX_DATA_BYTES)
    }

    @Synchronized
    fun sendKey(key: FireTvRemoteKey) {
        val localId = nextLocalId.getAndUpdate { current -> if (current == Int.MAX_VALUE) 1 else current + 1 }
        // ADB OPEN expects a service selector; a bare command is not a valid shell service.\n        val service = ("shell:" + FireTvAdbCommandPolicy.commandFor(key) + "\u0000").toByteArray(Charsets.US_ASCII)
        require(service.size <= peerMaxDataBytes) { "ADB service request exceeds peer payload limit." }

        FireTvAdbPacketCodec.write(
            output,
            FireTvAdbPacket(FireTvAdbPacketCodec.OPEN, localId, 0, service)
        )

        var remoteId: Int? = null
        var opened = false
        var receivedBytes = 0
        while (true) {
            val packet = FireTvAdbPacketCodec.read(input, validateChecksum)
            when (packet.command) {
                FireTvAdbPacketCodec.OKAY -> {
                    require(!opened && packet.arg0 > 0 && packet.arg1 == localId) {
                        "Unexpected ADB stream acknowledgement."
                    }
                    remoteId = packet.arg0
                    opened = true
                }
                FireTvAdbPacketCodec.WRTE -> {
                    val peerId = remoteId
                    require(opened && peerId != null && packet.arg0 == peerId && packet.arg1 == localId) {
                        "ADB stream data has invalid channel identifiers."
                    }
                    receivedBytes += packet.payload.size
                    require(receivedBytes <= MAX_DRAINED_OUTPUT_BYTES) { "ADB shell output exceeded the discard limit." }
                    // Output is intentionally discarded: key commands have no user-facing shell output.
                    FireTvAdbPacketCodec.write(
                        output,
                        FireTvAdbPacket(FireTvAdbPacketCodec.OKAY, localId, peerId, byteArrayOf())
                    )
                }
                FireTvAdbPacketCodec.CLSE -> {
                    val peerId = remoteId
                    require(opened && peerId != null && packet.arg0 == peerId && packet.arg1 == localId) {
                        "ADB stream closed with invalid channel identifiers."
                    }
                    FireTvAdbPacketCodec.write(
                        output,
                        FireTvAdbPacket(FireTvAdbPacketCodec.CLSE, localId, peerId, byteArrayOf())
                    )
                    return
                }
                else -> throw IllegalStateException("Unexpected ADB shell stream packet.")
            }
        }
    }

    private companion object {
        const val MAX_DRAINED_OUTPUT_BYTES = 16 * 1024
    }
}
