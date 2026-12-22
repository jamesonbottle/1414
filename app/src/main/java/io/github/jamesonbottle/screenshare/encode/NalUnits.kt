package io.github.jamesonbottle.screenshare.encode

// Looks through an Annex B access unit: a NAL unit follows each 00 00 01. Its type is the low 5 bits of
// the next byte in H.264, bits 1 to 6 in H.265.
object NalUnits {
    // IDR in H.264; an IRAP picture (BLA, IDR, CRA) in H.265.
    fun hasKeyframe(data: ByteArray, codec: VideoCodec): Boolean = when (codec) {
        VideoCodec.H264 -> has(data) { it and 0x1F == 5 }
        VideoCodec.H265 -> has(data) { (it shr 1) and 0x3F in 16..21 }
    }

    // SPS in H.264; VPS, the first of the three parameter sets, in H.265.
    fun hasParameterSets(data: ByteArray, codec: VideoCodec): Boolean = when (codec) {
        VideoCodec.H264 -> has(data) { it and 0x1F == 7 }
        VideoCodec.H265 -> has(data) { (it shr 1) and 0x3F == 32 }
    }

    private inline fun has(data: ByteArray, matches: (header: Int) -> Boolean): Boolean = (0..data.size - 4).any { i ->
        data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte() &&
            matches(data[i + 3].toInt() and 0xFF)
    }
}
