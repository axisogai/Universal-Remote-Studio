package com.axisogai.universalremote

import java.math.BigInteger
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AndroidTvPairingSecretTest {
    private fun rsaKey(seed: Int): RSAPublicKey {
        val modulus = BigInteger.ONE.shiftLeft(2047)
            .add(BigInteger.valueOf(seed.toLong() * 2L + 1L))
        return KeyFactory.getInstance("RSA")
            .generatePublic(RSAPublicKeySpec(modulus, BigInteger.valueOf(65537))) as RSAPublicKey
    }

    @Test fun calculatesSecretUsingUnsignedMinimalRsaComponents() {
        val client = rsaKey(17)
        val server = rsaKey(29)
        val suffix = byteArrayOf(0xA1.toByte(), 0xB2.toByte())

        val digest = MessageDigest.getInstance("SHA-256")
        fun unsigned(value: BigInteger): ByteArray {
            val bytes = value.toByteArray()
            return if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
        }
        digest.update(unsigned(client.modulus))
        digest.update(unsigned(client.publicExponent))
        digest.update(unsigned(server.modulus))
        digest.update(unsigned(server.publicExponent))
        digest.update(suffix)
        val expected = digest.digest()
        val code = "%02X%02X%02X".format(
            expected[0].toInt() and 0xff,
            suffix[0].toInt() and 0xff,
            suffix[1].toInt() and 0xff
        )

        assertArrayEquals(expected, AndroidTvPairingSecret.calculateAndVerify(client, server, code))
    }

    @Test fun rejectsMalformedAndIncorrectPairingCodes() {
        val client = rsaKey(17)
        val server = rsaKey(29)
        assertThrows(IllegalArgumentException::class.java) {
            AndroidTvPairingSecret.calculateAndVerify(client, server, "12345")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AndroidTvPairingSecret.calculateAndVerify(client, server, "GG0000")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AndroidTvPairingSecret.calculateAndVerify(client, server, "000000")
        }
    }
}
