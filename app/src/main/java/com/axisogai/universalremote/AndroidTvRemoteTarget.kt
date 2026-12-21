package com.axisogai.universalremote

/**
 * A candidate endpoint for Android TV Remote v2.
 *
 * Discovery is not authorization: this value only records a narrowly
 * validated endpoint. It does not open sockets or initiate pairing.
 */
internal data class AndroidTvRemoteTarget(
    val host: String,
    val remotePort: Int,
    val pairingPort: Int = PAIRING_PORT
) {
    companion object {
        const val REMOTE_PORT = 6466
        const val PAIRING_PORT = 6467
    }
}

internal object AndroidTvRemoteTargetPolicy {
    fun fromDiscovered(device: DiscoveredDevice): AndroidTvRemoteTarget? {
        if (!device.serviceType.contains("_androidtvremote2._tcp", ignoreCase = true)) return null
        val host = device.host ?: return null
        if (!isPrivateIpv4(host)) return null
        if (device.servicePort != AndroidTvRemoteTarget.REMOTE_PORT) return null
        return AndroidTvRemoteTarget(host, device.servicePort)
    }

    internal fun isAllowedHost(value: String): Boolean {
        if (!value.matches(Regex("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}"))) return false
        val octets = value.split('.').map {
            it.toIntOrNull()?.takeIf { number -> number in 0..255 } ?: return false
        }
        return octets[0] == 10 ||
            (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168)
    }
}
