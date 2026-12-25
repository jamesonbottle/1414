package io.github.jamesonbottle.screenshare.encode

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioConfigTest {
    private fun bitrate(typed: String) = AudioConfig.from(StreamSettings.INITIAL.copy(audioKbps = typed)).bitrate

    @Test
    fun emptyIsAutomaticAndTheRestIsClamped() {
        assertEquals(128_000, bitrate(""))
        assertEquals(192_000, bitrate("192"))
        assertEquals(64_000, bitrate("1"))
        assertEquals(320_000, bitrate("999"))
    }
}
