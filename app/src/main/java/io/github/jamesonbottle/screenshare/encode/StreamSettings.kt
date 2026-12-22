package io.github.jamesonbottle.screenshare.encode

// What the user chose, as typed. An empty field means automatic; one of width and height follows the screen's shape.
data class StreamSettings(
    val width: String = "",
    val height: String = "",
    val bitrateMbps: String = "",
    val fps: Int = FPS_CHOICES.first(),
    val audioKbps: String = "",
    val audioCodec: AudioCodec = AudioCodec.AAC,
    val videoCodec: VideoCodec = VideoCodec.H264,
) {
    companion object {
        val FPS_CHOICES = listOf(30, 60)
    }
}
