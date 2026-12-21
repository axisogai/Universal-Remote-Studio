package com.axisogai.universalremote

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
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
class SsdpDiscovery(context: Context) {
    private val appContext = context.applicationContext
    private val wifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    @Volatile
    private var activeSocket: DatagramSocket? = null

    private var multicastLock: WifiManager.MulticastLock? = null

    suspend fun discover(onDevice: (DiscoveredDevice) -> Unit) = withContext(Dispatchers.IO) {
        acquireMulticastLockIfNeeded()
        val socket = DatagramSocket()
        activeSocket = socket

        try {
            socket.soTimeout = RECEIVE_TIMEOUT_MS
            socket.broadcast = true
            val request = buildString {
                append("M-SEARCH * HTTP/1.1\r\n")
                append("HOST: 239.255.255.250:1900\r\n")
                append("MAN: \"ssdp:discover\"\r\n")
                append("MX: 2\r\n")
                append("ST: ssdp:all\r\n")
                append("USER-AGENT: Android/1.0 UniversalRemoteStudio/0.1\r\n")
                append("\r\n")
            }.toByteArray(StandardCharsets.US_ASCII)

            val destination = InetAddress.getByName(SSDP_ADDRESS)
            socket.send(DatagramPacket(request, request.size, destination, SSDP_PORT))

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
                    if (!response.lineSequence().firstOrNull().orEmpty().startsWith("HTTP/1.1 200")) continue
                    val headers = parseHeaders(response)
                    val st = headers["st"] ?: continue
                    val usn = headers["usn"] ?: "${source.hostAddress}|$st"
                    val server = headers["server"].orEmpty()
                    onDevice(
                        DiscoveredDevice(
                            id = "ssdp:$usn",
                            name = server.ifBlank { "Dispositivo UPnP" },
                            serviceType = "SSDP • $st",
                            host = source.hostAddress
                        )
                    )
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
            releaseMulticastLock()
        }
    }

    fun stop() {
        activeSocket?.close()
        activeSocket = null
        releaseMulticastLock()
    }

    private fun acquireMulticastLockIfNeeded() {
        // Android 13+ automatically handles foreground multicast reception.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        if (multicastLock?.isHeld == true) return
        try {
            multicastLock = wifiManager.createMulticastLock("UniversalRemoteStudio:SSDP").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (error: Exception) {
            Log.w(TAG, "Could not acquire Wi-Fi multicast lock", error)
        }
    }

    private fun releaseMulticastLock() {
        try {
            multicastLock?.takeIf { it.isHeld }?.release()
        } catch (error: Exception) {
            Log.w(TAG, "Could not release Wi-Fi multicast lock", error)
        } finally {
            multicastLock = null
        }
    }

    private fun parseHeaders(response: String): Map<String, String> =
        response.lineSequence()
            .drop(1)
            .mapNotNull { line ->
                val separator = line.indexOf(':')
                if (separator <= 0) null
                else line.substring(0, separator).trim().lowercase() to
                    line.substring(separator + 1).trim()
            }
            .toMap()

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
