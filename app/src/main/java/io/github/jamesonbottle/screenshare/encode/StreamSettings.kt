package io.github.jamesonbottle.screenshare.encode

// What the user chose, as typed. An empty field means automatic.
data class StreamSettings(
    val longSide: String = "",
    val bitrateMbps: String = "",
    val fps: Int = FPS_CHOICES.first(),
) {
    companion object {
        val FPS_CHOICES = listOf(30, 60)
    }
}
