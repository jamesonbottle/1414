package io.github.jamesonbottle.screenshare.encode

import kotlin.math.roundToInt

// Fixed for the whole session; the same size and fps go into Hello.
data class EncoderConfig(
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrate: Int,
    val codec: VideoCodec = VideoCodec.H264,
) {
    companion object {
        private const val AUTO_LONG_SIDE = 1920
        private const val AUTO_ALIGNMENT = 16 // accepted by every hardware encoder
        private const val MIN_SIDE = 144
        private const val MAX_SIDE = 4096
        private const val BITS_PER_PIXEL = 0.15
        private const val MIN_AUTO_BITRATE = 2_000_000
        private const val MAX_AUTO_BITRATE = 12_000_000
        private const val MIN_MBPS = 1.0
        private const val MAX_MBPS = 50.0

        // width and height are the display's. Chosen values out of range are pulled into it.
        fun forDisplay(width: Int, height: Int, settings: StreamSettings = StreamSettings()): EncoderConfig {
            val (w, h) = size(width, height, settings.width.toIntOrNull(), settings.height.toIntOrNull())
            val chosen = settings.bitrateMbps.replace(',', '.').toDoubleOrNull()
            val bitrate = if (chosen != null) {
                (chosen.coerceIn(MIN_MBPS, MAX_MBPS) * 1_000_000).toInt()
            } else {
                (w * h * settings.fps * BITS_PER_PIXEL).toInt().coerceIn(MIN_AUTO_BITRATE, MAX_AUTO_BITRATE)
            }
            return EncoderConfig(w, h, settings.fps, bitrate, settings.videoCodec)
        }

        // Always the display's shape, so the system adds no black bars. A typed width and height are
        // limits the picture fits into; one alone limits its own side.
        private fun size(displayWidth: Int, displayHeight: Int, width: Int?, height: Int?): Pair<Int, Int> {
            if (width == null && height == null) return automaticSize(displayWidth, displayHeight)
            val wanted = minOf(
                width?.let { it.toDouble() / displayWidth } ?: Double.MAX_VALUE,
                height?.let { it.toDouble() / displayHeight } ?: Double.MAX_VALUE,
            )
            val smallest = MIN_SIDE.toDouble() / minOf(displayWidth, displayHeight)
            val largest = MAX_SIDE.toDouble() / maxOf(displayWidth, displayHeight)
            val scale = wanted.coerceAtLeast(smallest).coerceAtMost(largest)
            // 4:2:0 video needs even sides.
            fun side(pixels: Int) = (pixels * scale).roundToInt() / 2 * 2
            return side(displayWidth) to side(displayHeight)
        }

        // The long side at most 1920 and never scaled up.
        private fun automaticSize(displayWidth: Int, displayHeight: Int): Pair<Int, Int> {
            val displayLong = maxOf(displayWidth, displayHeight)
            val long = minOf(AUTO_LONG_SIDE, displayLong)
            fun side(pixels: Int) = maxOf(
                AUTO_ALIGNMENT,
                (pixels.toLong() * long / displayLong).toInt() / AUTO_ALIGNMENT * AUTO_ALIGNMENT,
            )
            return side(displayWidth) to side(displayHeight)
        }
    }
}
