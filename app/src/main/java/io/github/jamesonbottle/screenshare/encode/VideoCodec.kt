package io.github.jamesonbottle.screenshare.encode

// A video codec the user can choose. Everything that differs between codecs is in its subclass.
// Access units are Annex B: every NAL unit follows a 00 00 01 start code, and emulation prevention
// keeps that sequence out of the units themselves.
sealed class VideoCodec {
    // The Hello `videoCodec` value.
    abstract val wireName: String
    abstract val label: String
    abstract val mime: String

    // The MediaCodecInfo.CodecProfileLevel profile to configure; null = the encoder's default.
    abstract val profile: Int?

    // The parameter set NAL types that go before every random access point.
    protected abstract val parameterSetTypes: Set<Int>
    protected abstract val spsType: Int

    // The NAL unit type in the first byte of a NAL header.
    protected abstract fun nalType(header: Byte): Int

    // Whether a decoder can start at a NAL unit of this type.
    protected abstract fun isRandomAccess(nalType: Int): Boolean

    // The level to configure together with `profile`, null when `profile` is null.
    // IllegalStateException names the limit when the encoder offers no level that holds the stream.
    abstract fun level(config: EncoderConfig, advertised: List<ProfileLevel>): Int?

    // Profile, tier and level as written in an SPS NAL unit (without its start code).
    abstract fun describeSps(sps: ByteArray): String

    fun isRandomAccessUnit(data: ByteArray): Boolean = headers(data).any { isRandomAccess(nalType(data[it])) }

    fun hasParameterSets(data: ByteArray): Boolean =
        headers(data).map { nalType(data[it]) }.toSet().containsAll(parameterSetTypes)

    // The first SPS in the buffer, from its NAL header to the next start code; null = none.
    fun sps(data: ByteArray): ByteArray? {
        val start = headers(data).firstOrNull { nalType(data[it]) == spsType } ?: return null
        val next = headers(data).firstOrNull { it > start }
        var end = if (next == null) data.size else next - START_CODE_SIZE
        // The extra zero of a four byte start code, and trailing zeros, are not part of the unit.
        while (end > start && data[end - 1] == 0.toByte()) end--
        return data.copyOfRange(start, end)
    }

    // Positions of the NAL header bytes.
    private fun headers(data: ByteArray): Sequence<Int> = sequence {
        var i = 0
        while (i + START_CODE_SIZE < data.size) {
            if (data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte()) {
                yield(i + START_CODE_SIZE)
                i += START_CODE_SIZE
            } else {
                i++
            }
        }
    }

    override fun toString(): String = label

    companion object {
        private const val START_CODE_SIZE = 3

        // Lazy: the subclasses cannot be listed while this class is still initializing.
        val entries: List<VideoCodec> by lazy { listOf(H264Codec, H265Codec) }

        fun fromWireName(name: String?): VideoCodec? = entries.firstOrNull { it.wireName == name }
    }
}
