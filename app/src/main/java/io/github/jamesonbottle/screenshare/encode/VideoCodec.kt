package io.github.jamesonbottle.screenshare.encode

// The video codecs a session can use. wireName is the Hello `videoCodec` value.
// Access units are Annex B: a NAL unit follows each 00 00 01.
enum class VideoCodec(val wireName: String, val label: String, val mime: String) {
    H264("h264", "H.264", "video/avc"),
    H265("h265", "H.265", "video/hevc"),
    ;

    // A decoder can start here: H.264 IDR (type 5), H.265 IRAP (types 16 to 21).
    fun isKeyframe(accessUnit: ByteArray): Boolean = hasNalType(accessUnit) {
        if (this == H264) it == 5 else it in 16..21
    }

    // Looks for the SPS: type 7 in H.264, 33 in H.265.
    fun hasParameterSets(accessUnit: ByteArray): Boolean = hasNalType(accessUnit) {
        it == if (this == H264) 7 else 33
    }

    private fun hasNalType(data: ByteArray, matches: (Int) -> Boolean): Boolean = (0..data.size - 4).any { i ->
        data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte() &&
            matches(nalType(data[i + 3].toInt()))
    }

    // The type is in the first header byte: its low 5 bits in H.264, bits 1 to 6 in H.265.
    private fun nalType(header: Int): Int = if (this == H264) header and 0x1F else header shr 1 and 0x3F

    companion object {
        fun fromWireName(name: String?): VideoCodec? = entries.firstOrNull { it.wireName == name }
    }
}
