package io.github.jamesonbottle.screenshare.encode

// What the phone user asked for, already checked.
data class VideoChoice(
    val fps: Int = 30,
    val size: SizeChoice = SizeChoice.LongSide(1920),
    val bitrate: Int? = null, // bits per second; null = automatic
)

sealed interface SizeChoice {
    // The display's own size.
    data object Native : SizeChoice

    // The display's shape, scaled down (never up) to this long side.
    data class LongSide(val pixels: Int) : SizeChoice

    // Any shape; the screen is fitted inside and the bars are part of the video.
    data class Exact(val width: Int, val height: Int) : SizeChoice
}
