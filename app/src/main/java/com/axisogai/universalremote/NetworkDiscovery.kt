package com.axisogai.universalremote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.ext.SdkExtensions
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiscoveredDevice(
    val id: String,
    val name: String,
    val serviceType: String,
    val host: String?,
    val dialLocation: String? = null,
    val dialDescription: DialDeviceDescription? = null,
    val servicePort: Int? = null,
    val castMetadata: CastDnsSdMetadata? = null
)

/**
 * Coordinates DNS-SD/mDNS and SSDP discovery.
 * A discovered service is not automatically considered controllable.
 */
class NetworkDiscovery(context: Context) {
    private val appContext = context.applicationContext
    private val nsd = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val ssdp = SsdpDiscovery()
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var ssdpJob: Job? = null
    private var samsungScanJob: Job? = null

    private val serviceTypes = listOf(
        "_googlecast._tcp.",
        "_androidtvremote2._tcp.",
        "_airplay._tcp.",
        "_raop._tcp.",
        "_amzn-wplay._tcp.",
        "_samsungmsf._tcp."
    )

    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val resolved = mutableSetOf<String>()
    private val dialDescriptionRequests = mutableSetOf<String>()

    fun startDiscovery() {
        if (_scanning.value) return
        _devices.value = emptyList()
        synchronized(resolved) { resolved.clear() }
        synchronized(dialDescriptionRequests) { dialDescriptionRequests.clear() }
        acquireMulticastLockIfNeeded()
        _scanning.value = true

        ssdpJob = scope.launch {
            ssdp.discover { device ->
                _devices.update { current ->
                    if (current.any { it.id == device.id }) current else current + device
                }
                val location = device.dialLocation
                val host = device.host
                if (location != null && host != null) {
                    val shouldFetch = synchronized(dialDescriptionRequests) { dialDescriptionRequests.add(device.id) }
                    if (shouldFetch) {
                        launch {
                            val description = DialDescriptionClient.fetch(host, location)
                            if (description != null) {
                                _devices.update { current -> current.map { existing ->
                                    if (existing.id == device.id) existing.copy(
                                        name = description.friendlyName ?: existing.name,
                                        dialDescription = description
                                    ) else existing
                                } }
                            }
                        }
                    }
                }
            }
        }

        // Some Samsung models do not answer SSDP M-SEARCH and routers may block mDNS.
        // Probe the current Wi-Fi subnet in parallel and verify each candidate through /api/v2/.
        samsungScanJob = scope.launch {
            SamsungNetworkScanner.discover(appContext) { device ->
                _devices.update { current ->
                    val alreadyKnown = current.any { existing ->
                        existing.host == device.host &&
                            DeviceClassifier.assess(existing).ecosystem == "Samsung Smart TV"
                    }
                    if (alreadyKnown) current else current + device
                }
            }
        }

        serviceTypes.forEach { type ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    val key = "${serviceInfo.serviceName}|${serviceInfo.serviceType}"
                    synchronized(resolved) {
                        if (!resolved.add(key)) return
                    }
                    try {
                        @Suppress("DEPRECATION")
                        nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                                Log.d(TAG, "Resolve failed: ${info.serviceName} ($errorCode)")
                            }

                            override fun onServiceResolved(info: NsdServiceInfo) {
                                val castMetadata = if (info.serviceType.contains("_googlecast._tcp", ignoreCase = true)) {
                                    CastDnsSdMetadataParser.parse(info.attributes)
                                } else {
                                    null
                                }
                                val device = DiscoveredDevice(
                                    id = "mdns:${info.serviceName}|${info.serviceType}",
                                    name = info.serviceName,
                                    serviceType = "mDNS • ${info.serviceType}",
                                    host = info.host?.hostAddress,
                                    servicePort = info.port,
                                    castMetadata = castMetadata
                                )
                                _devices.update { current ->
                                    if (current.any { it.id == device.id }) current else current + device
                                }
                            }
                        })
                    } catch (error: Exception) {
                        Log.w(TAG, "Unable to resolve service", error)
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    val id = "mdns:${serviceInfo.serviceName}|${serviceInfo.serviceType}"
                    _devices.update { current -> current.filterNot { it.id == id } }
                }

                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "Discovery start failed for $serviceType: $errorCode")
                    synchronized(listeners) { listeners.remove(this) }
                    try { nsd.stopServiceDiscovery(this) } catch (_: Exception) { }
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "Discovery stop failed for $serviceType: $errorCode")
                }
            }
            synchronized(listeners) { listeners.add(listener) }
            try {
                nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (error: Exception) {
                Log.w(TAG, "Could not start discovery for $type", error)
                synchronized(listeners) { listeners.remove(listener) }
            }
        }
    }

    fun stopDiscovery() {
        synchronized(listeners) {
            listeners.toList().forEach { listener ->
                try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) { }
            }
            listeners.clear()
        }
        ssdpJob?.cancel()
        ssdpJob = null
        samsungScanJob?.cancel()
        samsungScanJob = null
        ssdp.stop()
        releaseMulticastLock()
        _scanning.value = false
    }

    fun close() {
        stopDiscovery()
        scope.cancel()
    }

    private fun acquireMulticastLockIfNeeded() {
        val needsManualLock = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> true
            Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU ->
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.TIRAMISU) < 7
            else -> false
        }
        if (!needsManualLock) return
        if (multicastLock?.isHeld == true) return
        try {
            multicastLock = wifiManager.createMulticastLock("UniversalRemoteStudio:mDNS").apply {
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

    companion object {
        private const val TAG = "RemoteDiscovery"
    }
}
