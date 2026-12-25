package io.github.jamesonbottle.screenshare.encode

import android.media.MediaFormat

// H.264 (ITU-T H.264). The encoder keeps its own default profile and level.
object H264Codec : VideoCodec() {
    override val wireName = "h264"
    override val label = "H.264"
    override val mime = MediaFormat.MIMETYPE_VIDEO_AVC
    override val profile: Int? = null

    override val parameterSetTypes = setOf(7, 8) // SPS, PPS
    override val spsType = 7

    override fun nalType(header: Byte): Int = header.toInt() and 0x1F

    override fun isRandomAccess(nalType: Int): Boolean = nalType == 5 // IDR

    override fun level(config: EncoderConfig, advertised: List<ProfileLevel>): Int? = null

    // NAL header, profile_idc, constraint_set flags, level_idc.
    override fun describeSps(sps: ByteArray): String {
        require(sps.size >= 4) { "SPS is too short" }
        val profileIdc = sps[1].toInt() and 0xFF
        val constraints = sps[2].toInt() and 0xFF
        val levelIdc = sps[3].toInt() and 0xFF
        val name = when (profileIdc) {
            66 -> if (constraints and 0x40 != 0) "Constrained Baseline" else "Baseline"
            77 -> "Main"
            88 -> "Extended"
            100 -> "High"
            else -> "profile $profileIdc"
        }
        // Level 1b has two spellings (annex A).
        val oneB = levelIdc == 9 || (levelIdc == 11 && constraints and 0x10 != 0 && profileIdc in setOf(66, 77, 88))
        val level = when {
            oneB -> "1b"
            levelIdc % 10 == 0 -> "${levelIdc / 10}"
            else -> "${levelIdc / 10}.${levelIdc % 10}"
        }
        return "$name · level $level"
    }
}
