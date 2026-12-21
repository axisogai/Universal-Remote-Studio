package com.axisogai.universalremote

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets

/**
 * Minimal SSDP M-SEARCH discovery.
 *
 * Responses are treated as untrusted announcements. This class records only the
 * sender address and advertised service identifiers; it does not fetch LOCATION
 * URLs or send control commands.
 */
class SsdpDiscovery {
    @Volatile
    private var activeSocket: DatagramSocket? = null

    suspend fun discover(onDevice: (DiscoveredDevice) -> Unit) = withContext(Dispatchers.IO) {
        val socket = DatagramSocket()
        activeSocket = socket

        try {
            socket.soTimeout = RECEIVE_TIMEOUT_MS
            socket.broadcast = true
            val destination = InetAddress.getByName(SSDP_ADDRESS)
            listOf("ssdp:all", "roku:ecp").forEach { searchTarget ->
                val request = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: 239.255.255.250:1900\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 2\r\n")
                    append("ST: $searchTarget\r\n")
                    append("USER-AGENT: Android/1.0 UniversalRemoteStudio/0.1\r\n")
                    append("\r\n")
                }.toByteArray(StandardCharsets.US_ASCII)
                socket.send(DatagramPacket(request, request.size, destination, SSDP_PORT))
            }

            val deadline = System.nanoTime() + DISCOVERY_WINDOW_MS * 1_000_000L
            val buffer = ByteArray(MAX_RESPONSE_BYTES)
            while (System.nanoTime() < deadline) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val source = packet.address ?: continue
                    if (!isPrivateOrLocalAddress(source)) continue

                    val response = String(
                        packet.data, packet.offset, packet.length, StandardCharsets.ISO_8859_1
                    )
                    val device = parseSsdpDevice(response, source.hostAddress ?: continue) ?: continue
                    onDevice(device)
                } catch (_: SocketTimeoutException) {
                    // Recheck the bounded discovery deadline.
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "SSDP discovery failed", error)
        } finally {
            if (activeSocket === socket) activeSocket = null
            socket.close()
        }
    }

    fun stop() {
        activeSocket?.close()
        activeSocket = null
    }

    private fun isPrivateOrLocalAddress(address: InetAddress): Boolean =
        address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress

    companion object {
        private const val TAG = "RemoteSSDP"
        private const val SSDP_ADDRESS = "239.255.255.250"
        private const val SSDP_PORT = 1900
        private const val RECEIVE_TIMEOUT_MS = 500
        private const val DISCOVERY_WINDOW_MS = 7_000L
        private const val MAX_RESPONSE_BYTES = 8 * 1024
    }
}

/** Parses one SSDP response without trusting it as a device identity. */
internal fun parseSsdpDevice(response: String, sourceAddress: String): DiscoveredDevice? {
    if (!response.lineSequence().firstOrNull().orEmpty().startsWith("HTTP/1.1 200")) return null

    val headers = response.lineSequence()
        .drop(1)
        .mapNotNull { line ->
            val separator = line.indexOf(':')
            if (separator <= 0) null
            else line.substring(0, separator).trim().lowercase() to
                line.substring(separator + 1).trim()
        }
        .toMap()

    val serviceType = headers["st"] ?: return null
    val uniqueServiceName = headers["usn"] ?: "$sourceAddress|$serviceType"
    return DiscoveredDevice(
        id = "ssdp:$uniqueServiceName",
        name = headers["server"].orEmpty().ifBlank { "Dispositivo UPnP" },
        serviceType = "SSDP • $serviceType",
        host = sourceAddress
    )
}
