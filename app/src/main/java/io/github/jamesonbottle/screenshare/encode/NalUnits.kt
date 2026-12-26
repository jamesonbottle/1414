package io.github.jamesonbottle.screenshare.encode

// The only reader of Annex B NAL headers. The codec is always given, never guessed from the bytes:
// an H.264 slice read as HEVC looks like a parameter set or a keyframe.
object NalUnits {
    private const val H264_IDR = 5
    private const val H264_SPS = 7
    private val HEVC_KEYFRAMES = 16..21 // BLA, IDR and CRA pictures
    private const val HEVC_VPS = 32
    private const val HEVC_AUD = 35

    fun hasKeyframe(data: ByteArray, codec: VideoCodec): Boolean = types(data, codec).any {
        if (codec == VideoCodec.HEVC) it in HEVC_KEYFRAMES else it == H264_IDR
    }

    // The first parameter set of the codec: SPS for H.264, VPS for HEVC.
    fun hasParameterSets(data: ByteArray, codec: VideoCodec): Boolean =
        types(data, codec).any { it == if (codec == VideoCodec.HEVC) HEVC_VPS else H264_SPS }

    // Length of a leading HEVC access unit delimiter, which must stay first; 0 without one.
    fun delimiterLength(data: ByteArray, codec: VideoCodec): Int {
        if (codec != VideoCodec.HEVC) return 0
        val first = startCodes(data).firstOrNull() ?: return 0
        if (type(data[first + 3], codec) != HEVC_AUD) return 0
        val next = startCodes(data).elementAtOrNull(1) ?: return data.size
        // A 4-byte start code begins one zero earlier.
        return if (data[next - 1] == 0.toByte()) next - 1 else next
    }

    // Offsets of every 00 00 01 that has a header byte after it.
    private fun startCodes(data: ByteArray): Sequence<Int> = (0..data.size - 4).asSequence().filter { i ->
        data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte()
    }

    private fun types(data: ByteArray, codec: VideoCodec): Sequence<Int> =
        startCodes(data).map { type(data[it + 3], codec) }

    private fun type(header: Byte, codec: VideoCodec): Int =
        if (codec == VideoCodec.HEVC) (header.toInt() shr 1) and 0x3F else header.toInt() and 0x1F
}
