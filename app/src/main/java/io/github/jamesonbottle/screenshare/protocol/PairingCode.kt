package io.github.jamesonbottle.screenshare.protocol

import java.nio.ByteBuffer
import java.security.MessageDigest

object PairingCode {
    const val CERT_HASH_SIZE = 32

    // First 4 bytes of SHA-256(certSha256 || nonce) as u32 big-endian, mod 1,000,000, 6 digits.
    fun compute(certSha256: ByteArray, nonce: ByteArray): String {
        require(certSha256.size == CERT_HASH_SIZE) { "certSha256 must be 32 bytes" }
        require(nonce.size == HelloMessage.NONCE_SIZE) { "nonce must be 16 bytes" }
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(certSha256)
        digest.update(nonce)
        val hash = digest.digest()
        val value = ByteBuffer.wrap(hash, 0, 4).int.toLong() and 0xFFFFFFFFL
        return (value % 1_000_000).toString().padStart(6, '0')
    }
}
