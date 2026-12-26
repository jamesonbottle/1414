package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecInfo
import android.media.MediaCodecList

// The hardware HEVC encoder that takes this size and rate with a constant bitrate, or null. Software
// encoders are never offered. The answer is kept, as the UI asks on every recomposition.
object HevcEncoderLookup {
    private val answers = HashMap<Triple<Int, Int, Int>, String?>()

    @Synchronized
    fun find(width: Int, height: Int, fps: Int): String? {
        val key = Triple(width, height, fps)
        if (key !in answers) answers[key] = query(width, height, fps)
        return answers[key]
    }

    private fun query(width: Int, height: Int, fps: Int): String? {
        val mime = VideoCodec.HEVC.mime
        return MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { info ->
            if (!info.isEncoder || !info.isHardwareAccelerated) return@firstOrNull false
            if (info.supportedTypes.none { it.equals(mime, ignoreCase = true) }) return@firstOrNull false
            val capabilities = info.getCapabilitiesForType(mime)
            capabilities.videoCapabilities?.areSizeAndRateSupported(width, height, fps.toDouble()) == true &&
                capabilities.encoderCapabilities
                    ?.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) == true
        }?.name
    }
}
