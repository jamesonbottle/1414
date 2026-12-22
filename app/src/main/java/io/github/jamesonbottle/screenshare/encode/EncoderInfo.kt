package io.github.jamesonbottle.screenshare.encode

// The encoder actually running: what MediaCodec reports, and the bitrate it was asked for.
data class EncoderInfo(
    val name: String,
    val hardware: Boolean,
    val width: Int,
    val height: Int,
    val targetBitrate: Int,
    val codec: VideoCodec = VideoCodec.H264,
)
