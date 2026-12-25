package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecInfo.CodecProfileLevel

// ITU-T H.265 annex A, Main profile: the lowest tier and level that holds a stream and that the encoder
// advertises. Main tier first, at every level; High tier exists from level 4. No Android calls.
object HevcLevels {
    data class Choice(val constant: Int, val name: String)

    // maxBr in kbit/s (table A.9, BrVclFactor 1000); limits of picture size and sample rate from table A.8.
    private class Level(
        val number: String,
        val maxLumaPs: Long,
        val maxLumaSr: Long,
        val mainMaxBr: Int,
        val highMaxBr: Int?,
        val mainConstant: Int,
        val highConstant: Int,
    )

    private val levels = listOf(
        Level("1", 36_864, 552_960, 128, null, CodecProfileLevel.HEVCMainTierLevel1, CodecProfileLevel.HEVCHighTierLevel1),
        Level("2", 122_880, 3_686_400, 1_500, null, CodecProfileLevel.HEVCMainTierLevel2, CodecProfileLevel.HEVCHighTierLevel2),
        Level("2.1", 245_760, 7_372_800, 3_000, null, CodecProfileLevel.HEVCMainTierLevel21, CodecProfileLevel.HEVCHighTierLevel21),
        Level("3", 552_960, 16_588_800, 6_000, null, CodecProfileLevel.HEVCMainTierLevel3, CodecProfileLevel.HEVCHighTierLevel3),
        Level("3.1", 983_040, 33_177_600, 10_000, null, CodecProfileLevel.HEVCMainTierLevel31, CodecProfileLevel.HEVCHighTierLevel31),
        Level("4", 2_228_224, 66_846_720, 12_000, 30_000, CodecProfileLevel.HEVCMainTierLevel4, CodecProfileLevel.HEVCHighTierLevel4),
        Level("4.1", 2_228_224, 133_693_440, 20_000, 50_000, CodecProfileLevel.HEVCMainTierLevel41, CodecProfileLevel.HEVCHighTierLevel41),
        Level("5", 8_912_896, 267_386_880, 25_000, 100_000, CodecProfileLevel.HEVCMainTierLevel5, CodecProfileLevel.HEVCHighTierLevel5),
        Level("5.1", 8_912_896, 534_773_760, 40_000, 160_000, CodecProfileLevel.HEVCMainTierLevel51, CodecProfileLevel.HEVCHighTierLevel51),
        Level("5.2", 8_912_896, 1_069_547_520, 60_000, 240_000, CodecProfileLevel.HEVCMainTierLevel52, CodecProfileLevel.HEVCHighTierLevel52),
        Level("6", 35_651_584, 1_069_547_520, 60_000, 240_000, CodecProfileLevel.HEVCMainTierLevel6, CodecProfileLevel.HEVCHighTierLevel6),
        Level("6.1", 35_651_584, 2_139_095_040, 120_000, 480_000, CodecProfileLevel.HEVCMainTierLevel61, CodecProfileLevel.HEVCHighTierLevel61),
        Level("6.2", 35_651_584, 4_278_190_080, 240_000, 800_000, CodecProfileLevel.HEVCMainTierLevel62, CodecProfileLevel.HEVCHighTierLevel62),
    )

    private val highTierConstants = levels.map { it.highConstant }.toSet()

    private class Candidate(val choice: Choice, val high: Boolean, val level: Level, val maxBr: Int)

    private val candidates: List<Candidate> =
        levels.map { Candidate(Choice(it.mainConstant, "Main ${it.number}"), false, it, it.mainMaxBr) } +
            levels.mapNotNull { level ->
                level.highMaxBr?.let { Candidate(Choice(level.highConstant, "High ${level.number}"), true, level, it) }
            }

    fun choose(width: Int, height: Int, fps: Int, bitrate: Int, advertised: List<ProfileLevel>): Choice {
        // The level limits apply to the coded picture, which the encoder pads to whole blocks.
        val codedWidth = roundUpTo16(width)
        val codedHeight = roundUpTo16(height)
        val samples = codedWidth.toLong() * codedHeight
        val longSide = maxOf(codedWidth, codedHeight).toLong()
        val stream = "${width}x$height at $fps fps and ${bitrate / 1e6} Mbit/s"
        val fitting = candidates.filter {
            samples <= it.level.maxLumaPs &&
                longSide * longSide <= 8 * it.level.maxLumaPs &&
                samples * fps <= it.level.maxLumaSr &&
                bitrate <= it.maxBr * 1000L
        }
        check(fitting.isNotEmpty()) { "H.265 has no level for $stream" }
        val chosen = fitting.firstOrNull { offered(it, advertised) }
        checkNotNull(chosen) {
            "The H.265 encoder does not offer level ${fitting.first().choice.name} or above, needed for $stream"
        }
        return chosen.choice
    }

    // The constants are ordered Main L, High L, Main L+1, so a larger one covers a smaller one,
    // except that a Main tier entry never covers High tier.
    private fun offered(candidate: Candidate, advertised: List<ProfileLevel>): Boolean = advertised.any {
        it.profile == CodecProfileLevel.HEVCProfileMain &&
            it.level >= candidate.choice.constant &&
            (!candidate.high || it.level in highTierConstants)
    }

    private fun roundUpTo16(pixels: Int): Int = (pixels + 15) / 16 * 16
}
