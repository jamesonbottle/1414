package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec
import android.media.MediaCodecList

// Which codecs this phone can encode, and the encoder for each.
object VideoEncoders {
    // H.265 in hardware only: a software encoder cannot keep up with a screen. null = none.
    private val hevcName: String? by lazy {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { info ->
            info.isEncoder && info.isHardwareAccelerated &&
                info.supportedTypes.any { it.equals(VideoCodec.H265.mime, ignoreCase = true) }
        }?.name
    }

    val available: List<VideoCodec> by lazy {
        VideoCodec.entries.filter { it != VideoCodec.H265 || hevcName != null }
    }

    fun create(codec: VideoCodec): MediaCodec = when (codec) {
        VideoCodec.H264 -> MediaCodec.createEncoderByType(codec.mime)
        VideoCodec.H265 -> MediaCodec.createByCodecName(checkNotNull(hevcName) { "No H.265 encoder" })
    }
}
