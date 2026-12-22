package com.axisogai.universalremote

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.MulticastSocket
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
        val socket = MulticastSocket(null).apply {
            reuseAddress = true
            bind(java.net.InetSocketAddress(SSDP_PORT))
            joinGroup(InetAddress.getByName(SSDP_ADDRESS))
        }
        activeSocket = socket

        try {
            socket.soTimeout = RECEIVE_TIMEOUT_MS
            socket.broadcast = true
            val destination = InetAddress.getByName(SSDP_ADDRESS)
            listOf("ssdp:all", "roku:ecp", DIAL_SEARCH_TARGET).forEach { searchTarget ->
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
        private const val DIAL_SEARCH_TARGET = "urn:dial-multiscreen-org:service:dial:1"
    }
}

/** Parses one bounded SSDP response without trusting it as a device identity. */
internal fun parseSsdpDevice(response: String, sourceAddress: String): DiscoveredDevice? {
    if (response.length > MAX_SSDP_RESPONSE_CHARS) return null
    val lines = response.split("\r\n", "\n")
    val statusLine = lines.firstOrNull()?.trimEnd('\r').orEmpty()
    val isSearchResponse = SSDP_STATUS_LINE.matches(statusLine)
    val isNotify = SSDP_NOTIFY_LINE.matches(statusLine)
    if (!isSearchResponse && !isNotify) return null

    val headers = linkedMapOf<String, String>()
    for (line in lines.drop(1)) {
        if (line.isEmpty()) break
        if (line.startsWith(" ") || line.startsWith("\t")) return null
        val separator = line.indexOf(':')
        if (separator <= 0) return null

        val name = line.substring(0, separator).trim().lowercase()
        val value = line.substring(separator + 1).trim()
        if (!SSDP_HEADER_NAME.matches(name) || value.any { it == '\u0000' || it == '\r' || it == '\n' }) {
            return null
        }
        if (headers.putIfAbsent(name, value) != null) return null
    }

    val serviceType = (headers["st"] ?: headers["nt"])?.takeIf { it.isNotBlank() } ?: return null
    val server = headers["server"].orEmpty()
    if (isNotify && !server.contains("samsung", ignoreCase = true)) return null
    val uniqueServiceName = headers["usn"]?.takeIf { it.isNotBlank() }
        ?: "$sourceAddress|$serviceType"
    return DiscoveredDevice(
        id = "ssdp:$uniqueServiceName",
        name = server.ifBlank { "Dispositivo UPnP" },
        serviceType = "SSDP • $serviceType${if (server.contains("samsung", ignoreCase = true)) " • $server" else ""}",
        host = sourceAddress,
        dialLocation = headers["location"]?.takeIf { serviceType.equals("urn:dial-multiscreen-org:service:dial:1", true) }
    )
}

private const val MAX_SSDP_RESPONSE_CHARS = 8 * 1024
private val SSDP_STATUS_LINE = Regex("HTTP/1\\.[01] 200(?: [^\\r\\n]*)?")
private val SSDP_NOTIFY_LINE = Regex("NOTIFY \\* HTTP/1\\.[01]")
private val SSDP_HEADER_NAME = Regex("[!#$%&'*+.^_`|~0-9a-z-]+")
