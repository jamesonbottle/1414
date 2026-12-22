package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureSettingsTest {
    @Test
    fun bitrateTextInMegabits() {
        assertEquals(8_000_000, CaptureSettings(bitrateText = " 8 ").bitrate)
        assertEquals(2_500_000, CaptureSettings(bitrateText = "2,5").bitrate)
        assertNull(CaptureSettings().bitrate)
        assertTrue(CaptureSettings().bitrateValid)
    }

    @Test
    fun junkAndOutOfRangeMeanAutomatic() {
        listOf("x", "0", "0.4", "51", "-3", "NaN", "Infinity").forEach {
            val settings = CaptureSettings(bitrateText = it)
            assertNull(it, settings.bitrate)
            assertFalse(it, settings.bitrateValid)
        }
    }
}
