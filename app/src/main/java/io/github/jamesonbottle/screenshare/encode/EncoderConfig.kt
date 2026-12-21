package io.github.jamesonbottle.screenshare.encode

// Fixed for the whole session; the same size and fps go into Hello.
data class EncoderConfig(val width: Int, val height: Int, val fps: Int, val bitrate: Int) {
    companion object {
        private const val FPS = 30
        private const val MAX_LONG_SIDE = 1920
        private const val ALIGNMENT = 16 // accepted by every hardware H.264 encoder
        private const val BITS_PER_PIXEL = 0.15
        private const val MIN_BITRATE = 2_000_000
        private const val MAX_BITRATE = 12_000_000

        // Keeps the display's shape, scales the long side down to 1920 at most.
        fun forDisplay(width: Int, height: Int): EncoderConfig {
            val scale = minOf(1.0, MAX_LONG_SIDE.toDouble() / maxOf(width, height))
            fun side(pixels: Int) = maxOf(ALIGNMENT, (pixels * scale).toInt() / ALIGNMENT * ALIGNMENT)
            val w = side(width)
            val h = side(height)
            val bitrate = (w * h * FPS * BITS_PER_PIXEL).toInt().coerceIn(MIN_BITRATE, MAX_BITRATE)
            return EncoderConfig(w, h, FPS, bitrate)
        }
    }
}
