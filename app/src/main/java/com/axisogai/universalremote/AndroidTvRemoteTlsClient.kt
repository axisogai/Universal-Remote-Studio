package com.axisogai.universalremote

import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager

/** Pinned TLS session for Android TV Remote v2. It is available only after successful pairing. */
internal class AndroidTvRemoteTlsClient(
    private val identityStore: AndroidTvIdentityStore
) {
    fun connect(target: AndroidTvRemoteTarget): Connection {
        require(AndroidTvRemoteTargetPolicy.isAllowedHost(target.host))
        require(target.remotePort == AndroidTvRemoteTarget.REMOTE_PORT)
        require(target.pairingPort == AndroidTvRemoteTarget.PAIRING_PORT)
        val pin = identityStore.pinnedServerFingerprint(target)
            ?: throw IllegalStateException("Pair this Android TV before connecting")
        identityStore.getOrCreateClientKeyPair(target)

        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val keyFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keyFactory.init(keyStore, null)
        val delegate = keyFactory.keyManagers.filterIsInstance<X509KeyManager>().firstOrNull()
            ?: throw IllegalStateException("No Android Keystore X.509 key manager")
        val clientAlias = identityStore.keyAlias(target)
        val keyManager = ScopedKeyManager(delegate, clientAlias)
        val trustManager = PinnedTrustManager(pin)
        val context = SSLContext.getInstance("TLS").apply {
            init(arrayOf(keyManager), arrayOf(trustManager), SecureRandom())
        }

        val raw = Socket()
        var tls: SSLSocket? = null
        try {
            raw.connect(InetSocketAddress(target.host, target.remotePort), CONNECT_TIMEOUT_MS)
            raw.tcpNoDelay = true
            raw.soTimeout = HANDSHAKE_TIMEOUT_MS
            tls = context.socketFactory.createSocket(raw, target.host, target.remotePort, true) as SSLSocket
            tls.useClientMode = true
            tls.enabledProtocols = tls.supportedProtocols.filter {
                it == "TLSv1.3" || it == "TLSv1.2"
            }.toTypedArray()
            require(tls.enabledProtocols.isNotEmpty())
            tls.startHandshake()

            var activeFeatures: Long? = null
            var started = false
            while (!started) {
                val incoming = AndroidTvRemoteMessageCodec.decode(
                    DelimitedProtobufFrameCodec.read(tls.inputStream)
                )
                when (incoming) {
                    is AndroidTvRemoteMessageCodec.Incoming.Configure -> {
                        require(activeFeatures == null) { "Duplicate Android TV remote configuration" }
                        val negotiatedFeatures =
                            incoming.features and AndroidTvRemoteMessageCodec.CLIENT_FEATURES
                        activeFeatures = negotiatedFeatures
                        require((negotiatedFeatures and AndroidTvRemoteMessageCodec.FEATURE_KEY) != 0L) {
                            "This Android TV does not advertise key injection support"
                        }
                        writeFrame(tls, AndroidTvRemoteMessageCodec.configureResponse(negotiatedFeatures))
                    }
                    AndroidTvRemoteMessageCodec.Incoming.SetActive -> {
                        val features = activeFeatures
                            ?: throw IllegalStateException("TV requested activation before configuration")
                        writeFrame(tls, AndroidTvRemoteMessageCodec.setActiveResponse(features))
                    }
                    is AndroidTvRemoteMessageCodec.Incoming.PingRequest ->
                        writeFrame(tls, AndroidTvRemoteMessageCodec.pingResponse(incoming.value))
                    is AndroidTvRemoteMessageCodec.Incoming.Start -> started = true
                    AndroidTvRemoteMessageCodec.Incoming.Other -> Unit
                }
            }

            tls.soTimeout = KEEPALIVE_TIMEOUT_MS
            val connection = Connection(tls, activeFeatures ?: 0L)
            tls = null
            connection.startReader()
            return connection
        } catch (failure: Throwable) {
            try { tls?.close() } catch (_: Exception) {}
            try { raw.close() } catch (_: Exception) {}
            throw failure
        }
    }

    internal class Connection internal constructor(
        private val socket: SSLSocket,
        val activeFeatures: Long
    ) : AutoCloseable {
        private val closed = AtomicBoolean(false)
        private val outputLock = Any()
        private var reader: Thread? = null

        val isConnected: Boolean
            get() = !closed.get() && socket.isConnected && !socket.isClosed

        fun sendKey(key: AndroidTvRemoteKey, direction: AndroidTvKeyDirection = AndroidTvKeyDirection.SHORT) {
            check(isConnected) { "Android TV remote session is disconnected" }
            if (key == AndroidTvRemoteKey.POWER) {
                check((activeFeatures and AndroidTvRemoteMessageCodec.FEATURE_POWER) != 0L) {
                    "This TV does not advertise power-key support"
                }
            }
            if (key == AndroidTvRemoteKey.VOLUME_UP || key == AndroidTvRemoteKey.VOLUME_DOWN ||
                key == AndroidTvRemoteKey.MUTE
            ) {
                check((activeFeatures and AndroidTvRemoteMessageCodec.FEATURE_VOLUME) != 0L) {
                    "This TV does not advertise volume support"
                }
            }
            write(AndroidTvRemoteMessageCodec.keyInject(key, direction))
        }

        internal fun startReader() {
            reader = Thread({
                try {
                    while (isConnected) {
                        when (val incoming = AndroidTvRemoteMessageCodec.decode(
                            DelimitedProtobufFrameCodec.read(socket.inputStream)
                        )) {
                            is AndroidTvRemoteMessageCodec.Incoming.PingRequest ->
                                write(AndroidTvRemoteMessageCodec.pingResponse(incoming.value))
                            else -> Unit
                        }
                    }
                } catch (_: Exception) {
                    close()
                }
            }, "android-tv-remote-reader").apply {
                isDaemon = true
                start()
            }
        }

        private fun write(message: ByteArray) {
            check(isConnected) { "Android TV remote session is disconnected" }
            synchronized(outputLock) { writeFrame(socket, message) }
        }

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private class PinnedTrustManager(private val expectedFingerprint: ByteArray) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            throw CertificateException("Client trust is not used")
        }
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            if (chain.isNullOrEmpty()) throw CertificateException("TV certificate is missing")
            if (authType.isNullOrBlank()) throw CertificateException("TLS authentication type is missing")
            val actual = MessageDigest.getInstance("SHA-256").digest(chain[0].encoded)
            if (!MessageDigest.isEqual(expectedFingerprint, actual)) {
                throw CertificateException("Android TV certificate pin mismatch")
            }
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private class ScopedKeyManager(
        private val delegate: X509KeyManager,
        private val requiredAlias: String
    ) : X509KeyManager {
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? {
            val aliases = if (keyType == null) null else delegate.getClientAliases(keyType, issuers)
            return aliases?.filter { it == requiredAlias }?.toTypedArray()
        }
        override fun chooseClientAlias(
            keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?
        ): String? {
            if (keyType?.any { it.contains("RSA", true) } != true) return null
            if (delegate.getPrivateKey(requiredAlias) == null) return null
            if (delegate.getCertificateChain(requiredAlias).isNullOrEmpty()) return null
            return requiredAlias
        }
        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? =
            if (keyType == null) null else delegate.getServerAliases(keyType, issuers)
        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? =
            delegate.chooseServerAlias(keyType, issuers, socket)
        override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
            if (alias == requiredAlias) delegate.getCertificateChain(alias) else null
        override fun getPrivateKey(alias: String?): java.security.PrivateKey? =
            if (alias == requiredAlias) delegate.getPrivateKey(alias) else null
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 4_000
        const val HANDSHAKE_TIMEOUT_MS = 10_000
        const val KEEPALIVE_TIMEOUT_MS = 20_000
    }
}

private fun writeFrame(socket: SSLSocket, message: ByteArray) {
    socket.outputStream.write(DelimitedProtobufFrameCodec.encode(message))
    socket.outputStream.flush()
}
