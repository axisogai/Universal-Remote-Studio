package com.axisogai.universalremote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the Fire TV ADB RSA identity encrypted with an AES key held by Android Keystore.
 *
 * ADB's legacy RSA challenge signer requires a software PrivateKey object, so the encrypted
 * PKCS#8 bytes are decrypted only when requested and reconstructed in memory. The private
 * key is never written to preferences or files in plaintext.
 */
internal class FireTvAdbIdentityStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )
    private val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    @Synchronized
    fun getOrCreateKeyPair(): KeyPair {
        val encryptedPrivateKey = preferences.getString(PRIVATE_KEY_CIPHERTEXT, null)
        val ivEncoded = preferences.getString(PRIVATE_KEY_IV, null)
        val publicKeyEncoded = preferences.getString(PUBLIC_KEY, null)

        if (encryptedPrivateKey == null && ivEncoded == null && publicKeyEncoded == null) {
            return createAndPersistKeyPair()
        }

        check(!encryptedPrivateKey.isNullOrBlank() && !ivEncoded.isNullOrBlank() &&
            !publicKeyEncoded.isNullOrBlank()) {
            "ADB identity storage is incomplete; forget the identity and pair again."
        }

        val secretKey = loadEncryptionKey()
            ?: throw IllegalStateException("ADB identity encryption key is missing; forget the identity and pair again.")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = Base64.decode(ivEncoded, Base64.NO_WRAP)
        val ciphertext = Base64.decode(encryptedPrivateKey, Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val privateBytes = cipher.doFinal(ciphertext)
        val publicBytes = Base64.decode(publicKeyEncoded, Base64.NO_WRAP)

        val keyFactory = KeyFactory.getInstance("RSA")
        val privateKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(privateBytes))
        val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(publicBytes))
        privateBytes.fill(0)
        return KeyPair(publicKey, privateKey)
    }

    @Synchronized
    fun forgetIdentity() {
        check(preferences.edit().clear().commit()) { "Could not clear the saved ADB identity." }
        if (keyStore.containsAlias(ENCRYPTION_KEY_ALIAS)) {
            keyStore.deleteEntry(ENCRYPTION_KEY_ALIAS)
        }
    }

    private fun createAndPersistKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(RSA_KEY_SIZE)
        val keyPair = generator.generateKeyPair()
        val secretKey = getOrCreateEncryptionKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val encryptedPrivateKey = cipher.doFinal(keyPair.private.encoded)
        val iv = cipher.iv
        val publicBytes = keyPair.public.encoded

        val saved = preferences.edit()
            .putString(PRIVATE_KEY_CIPHERTEXT, Base64.encodeToString(encryptedPrivateKey, Base64.NO_WRAP))
            .putString(PRIVATE_KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(PUBLIC_KEY, Base64.encodeToString(publicBytes, Base64.NO_WRAP))
            .commit()
        encryptedPrivateKey.fill(0)
        check(saved) { "Could not persist the encrypted ADB identity." }
        return keyPair
    }

    private fun getOrCreateEncryptionKey(): SecretKey {
        loadEncryptionKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ENCRYPTION_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(AES_KEY_SIZE)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun loadEncryptionKey(): SecretKey? {
        val key = keyStore.getKey(ENCRYPTION_KEY_ALIAS, null) ?: return null
        return key as? SecretKey
            ?: throw IllegalStateException("Stored ADB encryption key has an unexpected type.")
    }

    private companion object {
        const val PREFERENCES_NAME = "fire_tv_adb_identity"
        const val PRIVATE_KEY_CIPHERTEXT = "private_key_ciphertext"
        const val PRIVATE_KEY_IV = "private_key_iv"
        const val PUBLIC_KEY = "public_key"
        const val ENCRYPTION_KEY_ALIAS = "universal_remote_fire_tv_adb_aes"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val RSA_KEY_SIZE = 2048
        const val AES_KEY_SIZE = 256
        const val GCM_TAG_LENGTH_BITS = 128
    }
}
