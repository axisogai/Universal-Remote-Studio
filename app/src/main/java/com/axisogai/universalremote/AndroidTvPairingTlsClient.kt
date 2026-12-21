package com.axisogai.universalremote

import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.Principal
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager

/**
 * Android TV Remote v2 TLS/Polo pairing transport.
 *
 * The server certificate is accepted provisionally only on this pairing channel.
 * The six-character code displayed by the TV authenticates the two certificate
 * public keys before the certificate fingerprint is persisted. Normal remote
 * sessions must use the persisted pin instead of this provisional trust manager.
 */
internal class AndroidTvPairingTlsClient(
    private val identityStore: AndroidTvIdentityStore
) {
    fun beginPairing(
        target: AndroidTvRemoteTarget,
        clientName: String
    ): PendingPairing {
        require(AndroidTvRemoteTargetPolicy.isAllowedHost(target.host)) {
            "Android TV pairing is restricted to private IPv4 addresses"
        }
        require(target.remotePort == AndroidTvRemoteTarget.REMOTE_PORT)
        require(target.pairingPort == AndroidTvRemoteTarget.PAIRING_PORT)
        require(clientName.isNotBlank() && clientName.length <= 64)

        identityStore.getOrCreateClientKeyPair(target)
        val clientCertificate = identityStore.clientCertificate(target)
        require(clientCertificate.publicKey is RSAPublicKey) {
            "Android TV Remote v2 requires an RSA client certificate"
        }

        val existingPin = identityStore.pinnedServerFingerprint(target)
        val trustManager = PairingTrustManager()
        val sslContext = createPairingSslContext(target, trustManager)
        val rawSocket = Socket()
        var tlsSocket: SSLSocket? = null

        try {
            rawSocket.connect(
                InetSocketAddress(target.host, target.pairingPort),
                CONNECT_TIMEOUT_MILLIS
            )
            rawSocket.tcpNoDelay = true
            rawSocket.soTimeout = PAIRING_READ_TIMEOUT_MILLIS

            tlsSocket = sslContext.socketFactory.createSocket(
                rawSocket,
                target.host,
                target.pairingPort,
                true
            ) as SSLSocket
            tlsSocket.useClientMode = true
            tlsSocket.enabledProtocols = tlsSocket.supportedProtocols.filter {
                it == "TLSv1.3" || it == "TLSv1.2"
            }.toTypedArray()
            require(tlsSocket.enabledProtocols.isNotEmpty()) {
                "No supported TLS 1.2+ protocol is available"
            }
            tlsSocket.startHandshake()

            val serverCertificate = trustManager.peerCertificate
                ?: throw CertificateException("TV did not present a server certificate")
            require(serverCertificate.publicKey is RSAPublicKey) {
                "TV server certificate does not contain an RSA public key"
            }
            if (existingPin != null &&
                !identityStore.isPinnedServerCertificate(target, serverCertificate)
            ) {
                throw CertificateException(
                    "TV certificate changed. Forget this device identity before pairing again."
                )
            }

            val pending = PendingPairing(
                target = target,
                socket = tlsSocket,
                serverCertificate = serverCertificate,
                clientCertificate = clientCertificate,
                identityStore = identityStore
            )
            tlsSocket = null
            pending.send(PoloPairingCodec.pairingRequest(clientName))
            pending.expect(PoloPairingCodec.Body.PairingRequestAck::class.java)
            pending.send(PoloPairingCodec.inputHexOptions())
            pending.expect(PoloPairingCodec.Body.Options::class.java)
            pending.send(PoloPairingCodec.inputHexConfiguration())
            pending.expect(PoloPairingCodec.Body.ConfigurationAck::class.java)
            return pending
        } catch (failure: Throwable) {
            try {
                tlsSocket?.close()
            } catch (_: Exception) {
                // Preserve the original failure.
            }
            try {
                rawSocket.close()
            } catch (_: Exception) {
                // Preserve the original failure.
            }
            throw failure
        }
    }

    private fun createPairingSslContext(
        target: AndroidTvRemoteTarget,
        trustManager: PairingTrustManager
    ): SSLContext {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        factory.init(keyStore, null)
        val delegate = factory.keyManagers.filterIsInstance<X509KeyManager>().firstOrNull()
            ?: throw IllegalStateException("No X.509 Android Keystore key manager is available")
        val scoped = DeviceKeyManager(delegate, identityStore.keyAlias(target))
        return SSLContext.getInstance("TLS").apply {
            init(arrayOf(scoped), arrayOf(trustManager), SecureRandom())
        }
    }

    internal class PendingPairing internal constructor(
        private val target: AndroidTvRemoteTarget,
        private val socket: SSLSocket,
        private val serverCertificate: X509Certificate,
        private val clientCertificate: X509Certificate,
        private val identityStore: AndroidTvIdentityStore
    ) : AutoCloseable {
        private var completed = false
        private var closed = false

        /** The TV displays its six-character hexadecimal code after configuration ACK. */
        @Synchronized
        fun complete(pairingCode: String) {
            check(!closed && !completed) { "Pairing session is no longer active" }
            var secret: ByteArray? = null
            try {
                val clientKey = clientCertificate.publicKey as? RSAPublicKey
                    ?: throw IllegalStateException("Client certificate is not RSA")
                val serverKey = serverCertificate.publicKey as? RSAPublicKey
                    ?: throw IllegalStateException("TV certificate is not RSA")
                val generatedSecret = AndroidTvPairingSecret.calculateAndVerify(
                    clientKey,
                    serverKey,
                    pairingCode
                )
                secret = generatedSecret
                send(PoloPairingCodec.secret(generatedSecret))
                val acknowledgement = expect(PoloPairingCodec.Body.SecretAck::class.java)
                require(acknowledgement.secret.isEmpty() ||
                    java.security.MessageDigest.isEqual(generatedSecret, acknowledgement.secret)
                ) {
                    "TV secret acknowledgement does not match the generated secret"
                }
                identityStore.storeServerCertificateAfterSuccessfulPairing(
                    target,
                    serverCertificate
                )
                completed = true
            } finally {
                secret?.fill(0)
                close()
            }
        }

        internal fun send(message: ByteArray) {
            check(!closed) { "Pairing socket is closed" }
            val framed = DelimitedProtobufFrameCodec.encode(message)
            socket.outputStream.write(framed)
            socket.outputStream.flush()
        }

        internal fun <T : PoloPairingCodec.Body> expect(expected: Class<T>): T {
            check(!closed) { "Pairing socket is closed" }
            val decoded = PoloPairingCodec.decode(
                DelimitedProtobufFrameCodec.read(socket.inputStream)
            )
            require(decoded.status == 200) {
                "TV rejected pairing with Polo status ${decoded.status}"
            }
            require(expected.isInstance(decoded.body)) {
                "Unexpected Polo response: expected ${expected.simpleName}, received ${decoded.body.javaClass.simpleName}"
            }
            return expected.cast(decoded.body)
        }

        @Synchronized
        override fun close() {
            if (closed) return
            closed = true
            try {
                socket.close()
            } catch (_: Exception) {
                // Closing is best-effort; the session is already marked closed.
            }
        }
    }

    private class PairingTrustManager : X509TrustManager {
        @Volatile
        var peerCertificate: X509Certificate? = null
            private set

        override fun checkClientTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?
        ) {
            throw CertificateException("Client certificate validation is not used by this client")
        }

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?
        ) {
            if (chain == null || chain.isEmpty()) {
                throw CertificateException("TV did not provide a certificate chain")
            }
            if (authType.isNullOrBlank()) {
                throw CertificateException("TLS server authentication type is missing")
            }
            if (peerCertificate != null) {
                throw CertificateException("TV presented multiple server certificate chains")
            }
            peerCertificate = chain[0]
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private class DeviceKeyManager(
        private val delegate: X509KeyManager,
        private val requiredAlias: String
    ) : X509KeyManager {
        override fun getClientAliases(
            keyType: String?,
            issuers: Array<out Principal>?
        ): Array<String>? {
            val aliases = if (keyType == null) null else delegate.getClientAliases(keyType, issuers)
            return aliases?.filter { it == requiredAlias }?.toTypedArray()
        }

        override fun chooseClientAlias(
            keyType: Array<out String>?,
            issuers: Array<out Principal>?,
            socket: Socket?
        ): String? {
            val rsaRequested = keyType?.any { it.contains("RSA", ignoreCase = true) } == true
            if (!rsaRequested) return null
            if (delegate.getPrivateKey(requiredAlias) == null) return null
            if (delegate.getCertificateChain(requiredAlias).isNullOrEmpty()) return null
            return requiredAlias
        }

        override fun getServerAliases(
            keyType: String?,
            issuers: Array<out Principal>?
        ): Array<String>? = if (keyType == null) null else delegate.getServerAliases(keyType, issuers)

        override fun chooseServerAlias(
            keyType: String?,
            issuers: Array<out Principal>?,
            socket: Socket?
        ): String? = delegate.chooseServerAlias(keyType, issuers, socket)

        override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
            if (alias == requiredAlias) delegate.getCertificateChain(alias) else null

        override fun getPrivateKey(alias: String?): java.security.PrivateKey? =
            if (alias == requiredAlias) delegate.getPrivateKey(alias) else null
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val CONNECT_TIMEOUT_MILLIS = 4_000
        const val PAIRING_READ_TIMEOUT_MILLIS = 60_000
    }
}
