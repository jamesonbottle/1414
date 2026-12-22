package io.github.jamesonbottle.screenshare.stats

import io.github.jamesonbottle.screenshare.net.SenderCounters
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoStatsTest {
    @Test
    fun ratesAreOverTheElapsedTimeAndTotalsAreTheNewest() {
        val before = SenderCounters(offered = 10, sent = 10, sentBytes = 1_000)
        val now = SenderCounters(
            offered = 70, sent = 68, sentBytes = 1_001_000, dropped = 2, keyframeRequests = 1, queued = 3,
        )

        assertEquals(VideoStats(null, 30, 29, 4_000_000, 2, 1, 3), VideoStats.between(before, now, 2_000_000_000, null))
    }

    @Test
    fun noElapsedTimeGivesNoRates() {
        val now = SenderCounters(offered = 5, sent = 5, sentBytes = 500)

        assertEquals(VideoStats(null, 0, 0, 0, 0, 0, 0), VideoStats.between(SenderCounters(), now, 0, null))
    }
}
