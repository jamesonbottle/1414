package io.github.jamesonbottle.screenshare.encode

// The encoder actually running: what MediaCodec reports, what its SPS says, and the bitrate asked for.
data class EncoderInfo(
    val name: String,
    val hardware: Boolean,
    // Profile, tier and level as written in the SPS, after the codec's label.
    val stream: String,
    val width: Int,
    val height: Int,
    val targetBitrate: Int,
)
