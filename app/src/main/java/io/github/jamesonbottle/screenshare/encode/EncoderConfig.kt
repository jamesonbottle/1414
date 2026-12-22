package io.github.jamesonbottle.screenshare.encode

// Fixed for the whole session; the same size and fps go into Hello.
data class EncoderConfig(val width: Int, val height: Int, val fps: Int, val bitrate: Int) {
    companion object {
        private const val AUTO_LONG_SIDE = 1920
        private const val AUTO_ALIGNMENT = 16 // accepted by every hardware H.264 encoder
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
            return EncoderConfig(w, h, settings.fps, bitrate)
        }

        private fun size(displayWidth: Int, displayHeight: Int, width: Int?, height: Int?): Pair<Int, Int> {
            if (width == null && height == null) {
                // The display's shape, never scaled up.
                val displayLong = maxOf(displayWidth, displayHeight)
                val long = minOf(AUTO_LONG_SIDE, displayLong)
                fun side(pixels: Int) = maxOf(
                    AUTO_ALIGNMENT,
                    (pixels.toLong() * long / displayLong).toInt() / AUTO_ALIGNMENT * AUTO_ALIGNMENT,
                )
                return side(displayWidth) to side(displayHeight)
            }
            // H.264 4:2:0 needs even sides.
            fun side(pixels: Long) = pixels.coerceIn(MIN_SIDE.toLong(), MAX_SIDE.toLong()).toInt() / 2 * 2
            val w = width?.let { side(it.toLong()) }
            val h = height?.let { side(it.toLong()) }
            return (w ?: side(h!!.toLong() * displayWidth / displayHeight)) to
                (h ?: side(w!!.toLong() * displayHeight / displayWidth))
        }
    }
}
