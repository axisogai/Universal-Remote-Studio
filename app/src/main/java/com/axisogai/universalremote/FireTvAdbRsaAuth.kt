package com.axisogai.universalremote

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64

/**
 * Minimal ADB legacy RSA authentication primitives.
 *
 * This class deliberately does not open sockets, negotiate transports, or execute shell
 * commands. It only signs the 20-byte adbd challenge and serializes the public key in
 * Android's mincrypt wire format.
 */
internal object FireTvAdbRsaAuth {
    private const val RSA_WORDS = 64
    private const val RSA_BITS = RSA_WORDS * 32
    private const val ADB_TOKEN_BYTES = 20

    fun signToken(keyPair: KeyPair, token: ByteArray): ByteArray {
        require(token.size == ADB_TOKEN_BYTES) { "ADB AUTH token must contain exactly 20 bytes." }
        require(keyPair.private.algorithm.equals("RSA", ignoreCase = true)) {
            "ADB identity must use an RSA private key."
        }
        val signer = Signature.getInstance("SHA1withRSA")
        signer.initSign(keyPair.private)
        signer.update(token)
        return signer.sign()
    }

    fun encodePublicKey(keyPair: KeyPair, identityComment: String = "universal-remote-studio"): ByteArray {
        val publicKey = keyPair.public as? RSAPublicKey
            ?: throw IllegalArgumentException("ADB identity must contain an RSA public key.")
        require(publicKey.modulus.bitLength() == RSA_BITS) {
            "ADB legacy authentication requires a 2048-bit RSA key."
        }
        require(publicKey.publicExponent == BigInteger.valueOf(65537L)) {
            "ADB identity must use the standard RSA public exponent."
        }
        require(identityComment.isNotBlank() && identityComment.length <= 64 &&
            identityComment.all { it in ' '..'~' } && '\u0000' !in identityComment) {
            "ADB identity comment must be printable ASCII and at most 64 characters."
        }

        val modulus = publicKey.modulus
        val modulusWords = toLittleEndianWords(modulus, RSA_WORDS)
        val rSquared = BigInteger.ONE.shiftLeft(RSA_BITS * 2).mod(modulus)
        val rSquaredWords = toLittleEndianWords(rSquared, RSA_WORDS)
        val n0 = modulus.mod(BigInteger.ONE.shiftLeft(32))
        val n0Inverse = BigInteger.ONE.shiftLeft(32)
            .subtract(n0.modInverse(BigInteger.ONE.shiftLeft(32)))
            .mod(BigInteger.ONE.shiftLeft(32)).toLong().toInt()

        val blob = ByteArrayOutputStream(4 + 4 + RSA_WORDS * 4 * 2 + 4)
        writeLeInt(blob, RSA_WORDS)
        writeLeInt(blob, n0Inverse)
        modulusWords.forEach { writeLeInt(blob, it) }
        rSquaredWords.forEach { writeLeInt(blob, it) }
        writeLeInt(blob, publicKey.publicExponent.toInt())

        val encoded = Base64.getEncoder().encodeToString(blob.toByteArray())
        return "$encoded $identityComment\u0000".toByteArray(Charsets.US_ASCII)
    }

    private fun toLittleEndianWords(value: BigInteger, wordCount: Int): IntArray {
        val byteCount = wordCount * 4
        val unsigned = value.toByteArray().let {
            if (it.isNotEmpty() && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it
        }
        require(unsigned.size <= byteCount) { "RSA integer exceeds the expected key size." }
        val littleEndian = ByteArray(byteCount)
        for (i in unsigned.indices) {
            littleEndian[i] = unsigned[unsigned.lastIndex - i]
        }
        return IntArray(wordCount) { index ->
            val offset = index * 4
            (littleEndian[offset].toInt() and 0xff) or
                ((littleEndian[offset + 1].toInt() and 0xff) shl 8) or
                ((littleEndian[offset + 2].toInt() and 0xff) shl 16) or
                ((littleEndian[offset + 3].toInt() and 0xff) shl 24)
        }
    }

    private fun writeLeInt(output: ByteArrayOutputStream, value: Int) {
        output.write(value and 0xff)
        output.write((value ushr 8) and 0xff)
        output.write((value ushr 16) and 0xff)
        output.write((value ushr 24) and 0xff)
    }
}
