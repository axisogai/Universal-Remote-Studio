package com.axisogai.universalremote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Date
import javax.security.auth.x500.X500Principal

/**
 * Per-TV Android TV Remote identity. The private key is generated and retained by
 * Android Keystore; only its certificate and a server-certificate fingerprint are exposed.
 */
internal class AndroidTvIdentityStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "android_tv_remote_identity", Context.MODE_PRIVATE
    )

    @Synchronized
    fun getOrCreateClientKeyPair(target: AndroidTvRemoteTarget): KeyPair {
        val alias = keyAlias(target)
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        if (!keyStore.containsAlias(alias)) {
            val generator = java.security.KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEY_STORE
            )
            generator.initialize(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .setCertificateSubject(X500Principal("CN=Universal Remote Studio"))
                    .setCertificateSerialNumber(BigInteger.valueOf(System.currentTimeMillis().coerceAtLeast(1)))
                    .setCertificateNotBefore(Date(System.currentTimeMillis() - DAY_MILLIS))
                    .setCertificateNotAfter(Date(System.currentTimeMillis() + CERTIFICATE_VALIDITY_MILLIS))
                    .build()
            )
            generator.generateKeyPair()
            keyStore.load(null)
        }

        val certificate = keyStore.getCertificate(alias) as? X509Certificate
            ?: throw IllegalStateException("Android Keystore did not return the client certificate")
        val privateKey = keyStore.getKey(alias, null) as? java.security.PrivateKey
            ?: throw IllegalStateException("Android Keystore did not return the client private key")
        return KeyPair(certificate.publicKey, privateKey)
    }

    @Synchronized
    fun clientCertificate(target: AndroidTvRemoteTarget): X509Certificate {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        return keyStore.getCertificate(keyAlias(target)) as? X509Certificate
            ?: throw IllegalStateException("Client identity has not been created")
    }

    fun pinnedServerFingerprint(target: AndroidTvRemoteTarget): ByteArray? =
        preferences.getString(pinKey(target), null)?.let(::decodeFingerprint)

    fun isPinnedServerCertificate(
        target: AndroidTvRemoteTarget,
        certificate: X509Certificate
    ): Boolean {
        val expected = pinnedServerFingerprint(target) ?: return false
        return MessageDigest.isEqual(expected, sha256(certificate.encoded))
    }

    /**
     * Call only after the TV has acknowledged the Polo secret. Existing pins cannot be
     * silently replaced; a changed certificate requires the user to forget this identity.
     */
    @Synchronized
    fun storeServerCertificateAfterSuccessfulPairing(
        target: AndroidTvRemoteTarget,
        certificate: X509Certificate
    ) {
        val fingerprint = sha256(certificate.encoded)
        val key = pinKey(target)
        val existing = preferences.getString(key, null)?.let(::decodeFingerprint)
        require(existing == null || MessageDigest.isEqual(existing, fingerprint)) {
            "TV certificate changed; forget this device identity before pairing again"
        }
        check(preferences.edit().putString(key, fingerprint.joinToString("") { "%02x".format(it) }).commit()) {
            "Could not persist Android TV certificate fingerprint"
        }
    }

    @Synchronized
    fun forget(target: AndroidTvRemoteTarget) {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val alias = keyAlias(target)
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
        check(preferences.edit().remove(pinKey(target)).commit()) {
            "Could not remove Android TV identity metadata"
        }
    }

    internal fun keyAlias(target: AndroidTvRemoteTarget): String =
        "atv_remote_" + sha256(target.host.toByteArray(Charsets.US_ASCII))
            .take(12).joinToString("") { "%02x".format(it) }

    private fun pinKey(target: AndroidTvRemoteTarget) = "server_sha256_${keyAlias(target)}"

    private fun decodeFingerprint(value: String): ByteArray {
        require(value.length == 64 && value.all { it in "0123456789abcdef" }) {
            "Stored Android TV certificate fingerprint is malformed"
        }
        return ByteArray(32) { index ->
            value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val DAY_MILLIS = 86_400_000L
        const val CERTIFICATE_VALIDITY_MILLIS = 10L * 365 * DAY_MILLIS
    }
}
