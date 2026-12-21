package com.axisogai.universalremote

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FireTvAdbRsaAuthTest {
    private fun keyPair() = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    @Test
    fun signsOnlyTwentyByteAdbTokensAndSignatureVerifies() {
        val pair = keyPair()
        val token = ByteArray(20) { it.toByte() }
        val signatureBytes = FireTvAdbRsaAuth.signToken(pair, token)
        val verifier = Signature.getInstance("SHA1withRSA")
        verifier.initVerify(pair.public)
        verifier.update(token)
        assertTrue(verifier.verify(signatureBytes))
        assertEquals(256, signatureBytes.size)
    }

    @Test
    fun rejectsTokensWithIncorrectLength() {
        val pair = keyPair()
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbRsaAuth.signToken(pair, ByteArray(19))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbRsaAuth.signToken(pair, ByteArray(21))
        }
    }

    @Test
    fun encodes2048BitPublicKeyInAdbMincryptFormat() {
        val bytes = FireTvAdbRsaAuth.encodePublicKey(keyPair(), "remote-test")
        assertEquals(0.toByte(), bytes.last())
        val text = String(bytes, 0, bytes.size - 1, Charsets.US_ASCII)
        val encoded = text.substringBefore(' ')
        val comment = text.substringAfter(' ')
        assertEquals("remote-test", comment)
        val blob = Base64.getDecoder().decode(encoded)
        assertEquals(524, blob.size)
        assertEquals(64, littleEndianInt(blob, 0))
        assertEquals(65537, littleEndianInt(blob, blob.size - 4))
    }

    @Test
    fun rejectsUnsafeIdentityComments() {
        val pair = keyPair()
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbRsaAuth.encodePublicKey(pair, "remote\nroot")
        }
        assertThrows(IllegalArgumentException::class.java) {
            FireTvAdbRsaAuth.encodePublicKey(pair, "x".repeat(65))
        }
        assertFalse(FireTvAdbRsaAuth.encodePublicKey(pair).isEmpty())
    }

    private fun littleEndianInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8) or
            ((bytes[offset + 2].toInt() and 0xff) shl 16) or
            ((bytes[offset + 3].toInt() and 0xff) shl 24)
}
