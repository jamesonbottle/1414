package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat

// What the phone's default H.264 encoder (the one ScreenEncoder creates) says about itself.
object DeviceEncoder {
    private const val FALLBACK_STEP = 16 // accepted by every hardware H.264 encoder

    private val video: MediaCodecInfo.VideoCapabilities? by lazy {
        val type = MediaFormat.MIMETYPE_VIDEO_AVC
        runCatching {
            val codec = MediaCodec.createEncoderByType(type)
            try {
                codec.codecInfo.getCapabilitiesForType(type).videoCapabilities
            } finally {
                codec.release()
            }
        }.getOrNull()
    }

    // At least 2: H.264 4:2:0 has no odd sizes.
    val sizeStep: SizeStep by lazy {
        val caps = video
        if (caps == null) {
            SizeStep(FALLBACK_STEP, FALLBACK_STEP)
        } else {
            SizeStep(maxOf(2, caps.widthAlignment), maxOf(2, caps.heightAlignment))
        }
    }

    // A hint for the UI only: declared limits can differ from what works, so the choice is still tried.
    fun lists(config: EncoderConfig): Boolean {
        val caps = video ?: return false
        return caps.areSizeAndRateSupported(config.width, config.height, config.fps.toDouble()) &&
            caps.bitrateRange.contains(config.bitrate)
    }
}
