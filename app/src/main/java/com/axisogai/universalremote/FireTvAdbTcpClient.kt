package com.axisogai.universalremote

import java.io.Closeable
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyPair

/**
 * Opens a narrowly scoped ADB TCP transport to a user-selected, previously discovered Fire TV.
 *
 * The connection is intentionally handshake-only: this class exposes no shell or arbitrary
 * packet API. ADB legacy transport is not encrypted, so it must be used only on a trusted LAN.
 */
internal object FireTvAdbTcpClient {
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 12_000

    fun connect(target: FireTvAdbTarget, identity: KeyPair): FireTvAdbConnection {
        val validated = FireTvAdbCommandPolicy.validateTarget(target.host, target.port)
            ?: throw IllegalArgumentException("ADB target must be a private IPv4 address on port 5555–5585.")
        val socket = Socket()
        try {
            // validateTarget accepts numeric RFC1918 IPv4 only; no hostname lookup is performed.
            socket.connect(InetSocketAddress(validated.host, validated.port), CONNECT_TIMEOUT_MS)
            socket.soTimeout = READ_TIMEOUT_MS
            socket.tcpNoDelay = true
            // Ask the OS to detect an idle/dead peer; every failed command still closes the socket.
            socket.keepAlive = true
            val result = FireTvAdbHandshake(identity).negotiate(socket.getInputStream(), socket.getOutputStream())
            return FireTvAdbConnection(socket, result.peerMaxDataBytes, result.peerBanner)
        } catch (failure: Exception) {
            runCatching { socket.close() }
            throw failure
        }
    }
}

internal class FireTvAdbConnection internal constructor(
    private val socket: Socket,
    val peerMaxDataBytes: Int,
    val peerBanner: String
) : Closeable {
    private val shellChannel = FireTvAdbShellChannel(
        socket.getInputStream(),
        socket.getOutputStream(),
        peerMaxDataBytes,
        validateChecksum = false
    )

    @Volatile
    private var closed = false

    val isConnected: Boolean
        get() = !closed && socket.isConnected && !socket.isClosed

    /** Sends one key from the closed remote-key enum; no arbitrary shell text is accepted. */
    @Synchronized
    fun sendKey(key: FireTvRemoteKey) {
        check(isConnected) { "ADB connection is closed." }
        try {
            shellChannel.sendKey(key)
        } catch (failure: Exception) {
            // A failed protocol exchange leaves stream state uncertain; never reuse this socket.
            runCatching { close() }
            throw failure
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        socket.close()
    }
}
