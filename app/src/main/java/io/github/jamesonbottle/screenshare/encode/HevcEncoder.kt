package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecList

// The phone's hardware H.265 encoder. Software ones do not count: they cannot keep up with a screen.
object HevcEncoder {
    // null = this phone cannot send H.265.
    val name: String? by lazy {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { info ->
            info.isEncoder && info.isHardwareAccelerated &&
                info.supportedTypes.any { it.equals(VideoCodec.H265.mime, ignoreCase = true) }
        }?.name
    }
}
