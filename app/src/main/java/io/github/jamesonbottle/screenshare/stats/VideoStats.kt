package io.github.jamesonbottle.screenshare.stats

import io.github.jamesonbottle.screenshare.encode.EncoderInfo
import io.github.jamesonbottle.screenshare.net.SenderCounters

// What the phone shows while streaming: rates over the last interval, totals since the start.
data class VideoStats(
    val encoder: EncoderInfo?,
    val encodedFps: Int,
    val sentFps: Int,
    val actualBitrate: Long,
    val dropped: Long,
    val keyframeRequests: Long,
    val queued: Int,
) {
    companion object {
        fun between(before: SenderCounters, now: SenderCounters, elapsedNanos: Long, encoder: EncoderInfo?): VideoStats {
            val seconds = elapsedNanos / 1e9
            fun rate(delta: Long) = if (seconds > 0) Math.round(delta / seconds) else 0L
            return VideoStats(
                encoder = encoder,
                encodedFps = rate(now.offered - before.offered).toInt(),
                sentFps = rate(now.sent - before.sent).toInt(),
                actualBitrate = rate((now.sentBytes - before.sentBytes) * 8),
                dropped = now.dropped,
                keyframeRequests = now.keyframeRequests,
                queued = now.queued,
            )
        }
    }
}
