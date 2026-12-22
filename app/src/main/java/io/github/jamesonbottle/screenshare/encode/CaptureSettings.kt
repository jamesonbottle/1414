package io.github.jamesonbottle.screenshare.encode

// longSide null = the display's own size.
enum class Resolution(val longSide: Int?) { NATIVE(null), P1920(1920), P1280(1280), P960(960) }

// The phone user's choice for the next session. Not persisted.
data class CaptureSettings(
    val fps: Int = 30,
    val resolution: Resolution = Resolution.P1920,
    val bitrateText: String = "", // Mbit/s as typed; blank = automatic
) {
    // null = automatic, also for text that is not a number in range.
    val bitrate: Int?
        get() = bitrateText.trim().replace(',', '.').toDoubleOrNull()
            ?.takeIf { it in MIN_MBIT..MAX_MBIT }
            ?.let { (it * 1_000_000).toInt() }

    val bitrateValid: Boolean get() = bitrateText.isBlank() || bitrate != null

    companion object {
        val FPS_CHOICES = listOf(30, 60)
        const val MIN_MBIT = 0.5
        const val MAX_MBIT = 50.0
    }
}
