package io.github.jamesonbottle.screenshare.ui

import io.github.jamesonbottle.screenshare.encode.SizeChoice
import io.github.jamesonbottle.screenshare.encode.VideoChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFormTest {
    @Test
    fun defaultsAndTypedValuesBecomeAChoice() {
        assertEquals(VideoChoice(30, SizeChoice.LongSide(1920), null), VideoForm().choice())
        val typed = VideoForm(fps = 60, size = SizeOption.CUSTOM, width = " 1280 ", height = "720", bitrate = "2,5")
        assertEquals(VideoChoice(60, SizeChoice.Exact(1280, 720), 2_500_000), typed.choice())
        assertEquals(SizeChoice.Native, VideoForm(size = SizeOption.NATIVE).choice()?.size)
    }

    @Test
    fun wrongBitrateGivesNoChoice() {
        listOf("x", "0", "0.4", "51", "-3", "NaN", "Infinity").forEach {
            val form = VideoForm(bitrate = it)
            assertTrue(it, form.bitrateError)
            assertNull(it, form.choice())
        }
    }

    @Test
    fun wrongSizeMattersOnlyForCustom() {
        listOf("", "x", "127", "4097").forEach {
            assertNull(it, VideoForm(size = SizeOption.CUSTOM, width = it).choice())
            assertNull(it, VideoForm(size = SizeOption.CUSTOM, height = it).choice())
            assertEquals(SizeChoice.LongSide(960), VideoForm(size = SizeOption.P960, width = it).choice()?.size)
        }
    }
}
