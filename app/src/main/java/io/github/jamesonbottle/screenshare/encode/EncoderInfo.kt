package io.github.jamesonbottle.screenshare.encode

// The encoder actually running: what MediaCodec reports, and the codec and bitrate it was asked for.
data class EncoderInfo(
    val codec: VideoCodec,
    val name: String,
    val hardware: Boolean,
    val width: Int,
    val height: Int,
    val targetBitrate: Int,
)
