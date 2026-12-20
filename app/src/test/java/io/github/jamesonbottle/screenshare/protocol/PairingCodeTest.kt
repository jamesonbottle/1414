package io.github.jamesonbottle.screenshare.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PairingCodeTest {
    private fun bytes(start: Int, count: Int) = ByteArray(count) { (start + it).toByte() }

    private fun hex(text: String) = ByteArray(text.length / 2) { text.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

    @Test
    fun protocolTestVector() {
        // PROTOCOL.md: hash 8c38eba5...481d -> 540581
        assertEquals("540581", PairingCode.compute(bytes(0x00, 32), bytes(0xA0, 16)))
    }

    @Test
    fun differentCertGivesDifferentCode() {
        // What a man-in-the-middle with another cert would produce for the same nonce.
        assertEquals("277286", PairingCode.compute(bytes(0x01, 32), bytes(0xA0, 16)))
    }

    @Test
    fun codeIsZeroPaddedToSixDigits() {
        assertEquals("000870", PairingCode.compute(bytes(0x00, 32), hex("00ab0000000000000000000000000000")))
    }

    @Test
    fun wrongInputLengthThrows() {
        val lengths = listOf(31 to 16, 33 to 16, 32 to 15, 32 to 17)
        for ((certLength, nonceLength) in lengths) {
            assertThrows(IllegalArgumentException::class.java) {
                PairingCode.compute(ByteArray(certLength), ByteArray(nonceLength))
            }
        }
    }
}
