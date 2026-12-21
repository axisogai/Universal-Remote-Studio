package com.axisogai.universalremote

import java.math.BigInteger
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey

/**
 * Computes the Android TV Remote v2 Polo secret from the two TLS RSA
 * certificates and the six-character hexadecimal code shown by the TV.
 *
 * The PIN is used only for this calculation and is never retained.
 */
internal object AndroidTvPairingSecret {
    fun calculateAndVerify(
        clientPublicKey: RSAPublicKey,
        serverPublicKey: RSAPublicKey,
        pairingCode: String
    ): ByteArray {
        require(pairingCode.matches(Regex("[0-9A-Fa-f]{6}"))) {
            "Pairing code must contain exactly six hexadecimal characters"
        }
        require(clientPublicKey.modulus.bitLength() >= 2048) {
            "Client RSA key is too small"
        }
        require(serverPublicKey.modulus.bitLength() >= 2048) {
            "Server RSA key is too small"
        }

        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(unsignedMinimalBytes(clientPublicKey.modulus))
        digest.update(unsignedMinimalBytes(clientPublicKey.publicExponent))
        digest.update(unsignedMinimalBytes(serverPublicKey.modulus))
        digest.update(unsignedMinimalBytes(serverPublicKey.publicExponent))
        digest.update(pairingCode.substring(2).uppercase().chunked(2).map {
            it.toInt(16).toByte()
        }.toByteArray())

        val secret = digest.digest()
        val expectedCheckByte = pairingCode.substring(0, 2).toInt(16)
        require((secret[0].toInt() and 0xff) == expectedCheckByte) {
            "Pairing code does not match the TLS certificates"
        }
        return secret
    }

    private fun unsignedMinimalBytes(value: BigInteger): ByteArray {
        require(value.signum() > 0) { "RSA public key component must be positive" }
        val encoded = value.toByteArray()
        return if (encoded.size > 1 && encoded[0] == 0.toByte()) {
            encoded.copyOfRange(1, encoded.size)
        } else {
            encoded
        }
    }
}
