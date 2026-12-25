package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaFormat

// H.265 (ITU-T H.265), Main profile.
object H265Codec : VideoCodec() {
    override val wireName = "h265"
    override val label = "H.265"
    override val mime = MediaFormat.MIMETYPE_VIDEO_HEVC
    override val profile: Int = CodecProfileLevel.HEVCProfileMain

    override val parameterSetTypes = setOf(32, 33, 34) // VPS, SPS, PPS
    override val spsType = 33

    override fun nalType(header: Byte): Int = (header.toInt() shr 1) and 0x3F

    override fun isRandomAccess(nalType: Int): Boolean = nalType in 16..21 // IRAP: BLA, IDR, CRA

    override fun level(config: EncoderConfig, advertised: List<ProfileLevel>): Int =
        HevcLevels.choose(config.width, config.height, config.fps, config.bitrate, advertised).constant

    // 2 byte NAL header, 1 byte of ids, then profile_tier_level (7.3.3): profile space, tier and
    // profile, 4 bytes of compatibility flags, 6 bytes of constraint flags, level.
    override fun describeSps(sps: ByteArray): String {
        val bytes = withoutEmulationPrevention(sps)
        require(bytes.size >= 15) { "SPS is too short" }
        val tier = if (bytes[3].toInt() and 0x20 != 0) "High tier" else "Main tier"
        val profileIdc = bytes[3].toInt() and 0x1F
        val name = when (profileIdc) {
            1 -> "Main"
            2 -> "Main 10"
            3 -> "Main Still Picture"
            else -> "profile $profileIdc"
        }
        // level_idc is 30 times the level number.
        val levelIdc = bytes[14].toInt() and 0xFF
        val level = if (levelIdc % 30 == 0) "${levelIdc / 30}" else "${levelIdc / 30}.${levelIdc % 30 / 3}"
        return "$name · $tier · level $level"
    }

    // A 03 after two zero bytes is an escape, not payload (7.4.2).
    private fun withoutEmulationPrevention(unit: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(unit.size)
        var zeros = 0
        for (byte in unit) {
            if (zeros >= 2 && byte == 3.toByte()) {
                zeros = 0
                continue
            }
            zeros = if (byte == 0.toByte()) zeros + 1 else 0
            out.write(byte.toInt())
        }
        return out.toByteArray()
    }
}
