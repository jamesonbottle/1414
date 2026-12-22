package io.github.jamesonbottle.screenshare.net

// Cumulative counts of one connection. offered = access units from the encoder; queued = waiting now.
data class SenderCounters(
    val offered: Long = 0,
    val sent: Long = 0,
    val sentBytes: Long = 0,
    val dropped: Long = 0,
    val keyframeRequests: Long = 0,
    val queued: Int = 0,
)
