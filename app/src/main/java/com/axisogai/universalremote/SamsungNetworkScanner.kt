package com.axisogai.universalremote

import android.content.Context
import android.net.wifi.WifiManager
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Fallback discovery for Samsung TVs whose mDNS/SSDP announcements are blocked by the router.
 * It probes only the phone's current private Wi-Fi subnet and accepts a host only when the
 * Samsung Tizen device-info endpoint returns Samsung model metadata.
 */
internal object SamsungNetworkScanner {
    suspend fun discover(context: Context, onDevice: (DiscoveredDevice) -> Unit) = withContext(Dispatchers.IO) {
        @Suppress("DEPRECATION")
        val dhcp = (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).dhcpInfo
            ?: return@withContext
        val localAddress = Integer.reverseBytes(dhcp.ipAddress)
        val subnetMask = Integer.reverseBytes(dhcp.netmask)
        if (localAddress == 0 || subnetMask == 0) return@withContext

        val network = localAddress and subnetMask
        val broadcast = network or subnetMask.inv()
        val hostCount = broadcast - network - 1
        // Avoid unexpectedly broad scans on /22, /16, VPN, or malformed network configurations.
        if (hostCount !in 1..512) return@withContext

        val client = OkHttpClient.Builder()
            .connectTimeout(350, TimeUnit.MILLISECONDS)
            .readTimeout(500, TimeUnit.MILLISECONDS)
            .callTimeout(900, TimeUnit.MILLISECONDS)
            .build()
        val semaphore = Semaphore(24)

        coroutineScope {
            (network + 1 until broadcast)
                .filter { it != localAddress }
                .map { address ->
                    async {
                        semaphore.withPermit {
                            val host = toIpv4(address)
                            val body = runCatching {
                                val request = Request.Builder()
                                    .url("http://$host:8001/api/v2/")
                                    .header("Accept", "application/json")
                                    .build()
                                client.newCall(request).execute().use { response ->
                                    if (!response.isSuccessful) null
                                    else response.body?.string()?.take(MAX_RESPONSE_CHARS)
                                }
                            }.getOrNull() ?: return@withPermit

                            val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withPermit
                            val nested = root.optJSONObject("device")
                            val signature = listOf(
                                root.optString("type"),
                                root.optString("modelName"),
                                root.optString("name"),
                                nested?.optString("type").orEmpty(),
                                nested?.optString("modelName").orEmpty(),
                                nested?.optString("name").orEmpty()
                            ).joinToString(" ").lowercase()
                            if (!signature.contains("samsung")) return@withPermit

                            val model = root.optString("modelName").ifBlank {
                                nested?.optString("modelName").orEmpty()
                            }
                            val friendlyName = root.optString("name").ifBlank {
                                nested?.optString("name").orEmpty()
                            }
                            onDevice(
                                DiscoveredDevice(
                                    id = "samsung:api:$host",
                                    name = friendlyName.ifBlank { model.ifBlank { "Samsung Smart TV" } },
                                    serviceType = "Samsung Tizen • HTTP API",
                                    host = host,
                                    servicePort = 8001
                                )
                            )
                        }
                    }
                }.awaitAll()
        }
    }

    private fun toIpv4(address: Int): String =
        listOf(
            (address ushr 24) and 0xff,
            (address ushr 16) and 0xff,
            (address ushr 8) and 0xff,
            address and 0xff
        ).joinToString(".")

    private const val MAX_RESPONSE_CHARS = 16 * 1024
}
