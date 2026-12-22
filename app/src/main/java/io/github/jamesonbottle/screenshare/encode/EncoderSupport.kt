package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecList
import android.media.MediaFormat

// Whether the first H.264 encoder (the one createEncoderByType normally gives) lists this configuration.
// A hint for the UI only: the choice is still tried.
fun encoderLists(config: EncoderConfig): Boolean {
    val type = MediaFormat.MIMETYPE_VIDEO_AVC
    val video = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .firstOrNull { info -> info.isEncoder && info.supportedTypes.any { it.equals(type, ignoreCase = true) } }
        ?.getCapabilitiesForType(type)?.videoCapabilities
        ?: return false
    return video.areSizeAndRateSupported(config.width, config.height, config.fps.toDouble()) &&
        video.bitrateRange.contains(config.bitrate)
}
