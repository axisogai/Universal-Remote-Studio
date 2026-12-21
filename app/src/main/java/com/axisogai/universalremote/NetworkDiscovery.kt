package com.axisogai.universalremote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class DiscoveredDevice(
    val id: String,
    val name: String,
    val serviceType: String,
    val host: String?
)

/**
 * First discovery layer: DNS-SD/mDNS service browsing.
 * A discovered service is not automatically considered controllable.
 */
class NetworkDiscovery(context: Context) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val serviceTypes = listOf(
        "_googlecast._tcp.",
        "_androidtvremote2._tcp.",
        "_amzn-wplay._tcp.",
        "_airplay._tcp.",
        "_raop._tcp.",
        "_roku-ecp._tcp.",
        "_http._tcp."
    )

    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val resolved = mutableSetOf<String>()

    suspend fun startDiscovery() {
        stopDiscovery()
        _devices.value = emptyList()
        resolved.clear()
        _scanning.value = true

        serviceTypes.forEach { type ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    val key = "${serviceInfo.serviceName}|${serviceInfo.serviceType}"
                    synchronized(resolved) {
                        if (!resolved.add(key)) return
                    }
                    try {
                        nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                                Log.d(TAG, "Resolve failed: ${info.serviceName} ($errorCode)")
                            }

                            override fun onServiceResolved(info: NsdServiceInfo) {
                                val device = DiscoveredDevice(
                                    id = "${info.serviceName}|${info.serviceType}",
                                    name = info.serviceName,
                                    serviceType = info.serviceType,
                                    host = info.host?.hostAddress
                                )
                                _devices.value = (_devices.value + device).distinctBy { it.id }
                            }
                        })
                    } catch (error: IllegalArgumentException) {
                        Log.w(TAG, "Unable to resolve service", error)
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    val id = "${serviceInfo.serviceName}|${serviceInfo.serviceType}"
                    _devices.value = _devices.value.filterNot { it.id == id }
                }

                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "Discovery start failed for $serviceType: $errorCode")
                    try { nsd.stopServiceDiscovery(this) } catch (_: Exception) { }
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "Discovery stop failed for $serviceType: $errorCode")
                }
            }
            listeners += listener
            try {
                nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (error: Exception) {
                Log.w(TAG, "Could not start discovery for $type", error)
            }
        }
    }

    fun stopDiscovery() {
        listeners.toList().forEach { listener ->
            try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) { }
        }
        listeners.clear()
        _scanning.value = false
    }

    companion object {
        private const val TAG = "RemoteDiscovery"
    }
}
