package io.github.jamesonbottle.screenshare.encode

// The 7-byte header that makes an AAC-LC frame self-describing (48 kHz stereo), as SPS and PPS do for video.
object Adts {
    private const val HEADER_SIZE = 7
    private const val PROFILE_LC = 1 // audio object type 2, minus one
    private const val RATE_INDEX_48000 = 3

    fun wrap(aac: ByteArray): ByteArray {
        val length = HEADER_SIZE + aac.size
        require(length < 1 shl 13) { "AAC frame too long for ADTS" }
        val channels = AudioConfig.CHANNELS
        val out = ByteArray(length)
        out[0] = 0xFF.toByte()
        out[1] = 0xF1.toByte() // MPEG-4, no CRC
        out[2] = ((PROFILE_LC shl 6) or (RATE_INDEX_48000 shl 2) or (channels shr 2)).toByte()
        out[3] = (((channels and 3) shl 6) or (length shr 11)).toByte()
        out[4] = (length shr 3).toByte()
        out[5] = (((length and 7) shl 5) or 0x1F).toByte()
        out[6] = 0xFC.toByte()
        aac.copyInto(out, HEADER_SIZE)
        return out
    }
}
