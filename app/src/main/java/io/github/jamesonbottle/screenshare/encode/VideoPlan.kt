package io.github.jamesonbottle.screenshare.encode

// The multiples the encoder needs for width and height.
data class SizeStep(val width: Int, val height: Int)

private const val BITS_PER_PIXEL = 0.15
private const val MIN_BITRATE = 2_000_000L
private const val MAX_BITRATE_30 = 12_000_000L
private const val MAX_BITRATE_60 = 20_000_000L

// A choice on a display → what the encoder is asked for. Sizes are rounded down to the encoder's step.
fun planVideo(screenWidth: Int, screenHeight: Int, choice: VideoChoice, step: SizeStep): EncoderConfig {
    val screenLong = maxOf(screenWidth, screenHeight)
    // Whole-number arithmetic: a side that scales exactly must not lose a step to rounding.
    fun scaled(pixels: Int, longSide: Int) = (pixels.toLong() * minOf(longSide, screenLong) / screenLong).toInt()
    fun aligned(pixels: Int, multiple: Int) = maxOf(multiple, pixels / multiple * multiple)

    val (width, height) = when (val size = choice.size) {
        SizeChoice.Native -> screenWidth to screenHeight
        is SizeChoice.LongSide -> scaled(screenWidth, size.pixels) to scaled(screenHeight, size.pixels)
        is SizeChoice.Exact -> size.width to size.height
    }
    val w = aligned(width, step.width)
    val h = aligned(height, step.height)
    val ceiling = if (choice.fps > 30) MAX_BITRATE_60 else MAX_BITRATE_30
    val automatic = (w.toLong() * h * choice.fps * BITS_PER_PIXEL).toLong().coerceIn(MIN_BITRATE, ceiling).toInt()
    return EncoderConfig(w, h, choice.fps, choice.bitrate ?: automatic)
}
