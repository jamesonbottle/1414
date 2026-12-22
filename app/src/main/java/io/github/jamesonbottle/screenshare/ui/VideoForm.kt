package io.github.jamesonbottle.screenshare.ui

import io.github.jamesonbottle.screenshare.encode.SizeChoice
import io.github.jamesonbottle.screenshare.encode.VideoChoice

enum class SizeOption(val longSide: Int?) { NATIVE(null), P1920(1920), P1280(1280), P960(960), CUSTOM(null) }

// The video fields as the user left them. Not persisted.
data class VideoForm(
    val fps: Int = 30,
    val size: SizeOption = SizeOption.P1920,
    val width: String = "1920", // CUSTOM only
    val height: String = "1080",
    val bitrate: String = "", // Mbit/s; blank = automatic
) {
    // CUSTOM with a field that is not a number in range; other options ignore both fields.
    val sizeError: Boolean get() = size == SizeOption.CUSTOM && (side(width) == null || side(height) == null)

    val bitrateError: Boolean get() = bitrate.isNotBlank() && bitsPerSecond() == null

    // null while a field in use is wrong: no session starts with something the user did not type.
    fun choice(): VideoChoice? {
        if (sizeError || bitrateError) return null
        val picked = when (size) {
            SizeOption.NATIVE -> SizeChoice.Native
            SizeOption.CUSTOM -> SizeChoice.Exact(side(width)!!, side(height)!!)
            else -> SizeChoice.LongSide(size.longSide!!)
        }
        return VideoChoice(fps, picked, bitsPerSecond())
    }

    private fun side(text: String) = text.trim().toIntOrNull()?.takeIf { it in MIN_SIDE..MAX_SIDE }

    private fun bitsPerSecond(): Int? = bitrate.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it in MIN_MBIT..MAX_MBIT }
        ?.let { (it * 1_000_000).toInt() }

    companion object {
        val FPS_CHOICES = listOf(30, 60)
        const val MIN_MBIT = 0.5
        const val MAX_MBIT = 50.0
        const val MIN_SIDE = 128
        const val MAX_SIDE = 4096
    }
}
