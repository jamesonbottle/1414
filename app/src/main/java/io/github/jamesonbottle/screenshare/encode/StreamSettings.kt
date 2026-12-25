package io.github.jamesonbottle.screenshare.encode

// What the user chose, as typed. An empty field means automatic; one of width and height follows the screen's shape.
data class StreamSettings(
    val width: String,
    val height: String,
    val bitrateMbps: String,
    val fps: Int,
    val videoCodec: VideoCodec,
    val audioKbps: String,
    val audioCodec: AudioCodec,
) {
    companion object {
        val FPS_CHOICES = listOf(30, 60)

        // What a new installation starts with.
        val INITIAL = StreamSettings(
            width = "",
            height = "",
            bitrateMbps = "",
            fps = FPS_CHOICES.first(),
            videoCodec = H264Codec,
            audioKbps = "",
            audioCodec = AudioCodec.AAC,
        )
    }
}
