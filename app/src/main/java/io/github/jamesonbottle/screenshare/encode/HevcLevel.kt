package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecInfo.CodecProfileLevel

// The lowest HEVC main tier level whose limits hold this picture, rate and bitrate. MediaCodec wants a
// level next to the profile. Above every limit the highest level is returned and the encoder decides.
object HevcLevel {
    private class Limit(val level: Int, val pictureSamples: Long, val samplesPerSecond: Long, val bitrate: Int)

    private val limits = listOf(
        Limit(CodecProfileLevel.HEVCMainTierLevel3, 552_960, 16_588_800, 6_000_000),
        Limit(CodecProfileLevel.HEVCMainTierLevel31, 983_040, 33_177_600, 10_000_000),
        Limit(CodecProfileLevel.HEVCMainTierLevel4, 2_228_224, 66_846_720, 12_000_000),
        Limit(CodecProfileLevel.HEVCMainTierLevel41, 2_228_224, 133_693_440, 20_000_000),
        Limit(CodecProfileLevel.HEVCMainTierLevel5, 8_912_896, 267_386_880, 25_000_000),
        Limit(CodecProfileLevel.HEVCMainTierLevel51, 8_912_896, 534_773_760, 40_000_000),
        Limit(CodecProfileLevel.HEVCMainTierLevel52, 8_912_896, 1_069_547_520, 60_000_000),
    )

    fun of(width: Int, height: Int, fps: Int, bitrate: Int): Int {
        val samples = width.toLong() * height
        val longSide = maxOf(width, height).toLong()
        return limits.firstOrNull {
            samples <= it.pictureSamples && longSide * longSide <= it.pictureSamples * 8 &&
                samples * fps <= it.samplesPerSecond && bitrate <= it.bitrate
        }?.level ?: limits.last().level
    }
}
