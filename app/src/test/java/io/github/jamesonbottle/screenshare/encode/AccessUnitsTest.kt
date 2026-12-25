package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessUnitsTest {
    private class Output(codec: VideoCodec) {
        val sent = mutableListOf<AccessUnit>()
        val sps = mutableListOf<ByteArray>()
        val units = AccessUnits(codec, originUs = 1_000, onSps = { sps += it }) { sent += it }

        fun config(data: ByteArray) = units.add(data, 0, MediaCodec.BUFFER_FLAG_CODEC_CONFIG)

        fun frame(data: ByteArray, ptsUs: Long = 2_000) = units.add(data, ptsUs, 0)
    }

    @Test
    fun parameterSetsArePrependedToABareRandomAccessPicture() {
        for ((codec, stream) in Samples.all) {
            val output = Output(codec)
            output.config(stream.parameterSets)
            output.frame(stream.randomSlice)

            assertEquals(codec.label, 1, output.sent.size)
            assertTrue(codec.label, output.sent[0].randomAccess)
            assertArrayEquals(codec.label, stream.parameterSets + stream.randomSlice, output.sent[0].data)
        }
    }

    @Test
    fun aPictureThatHasItsParameterSetsIsLeftAlone() {
        for ((codec, stream) in Samples.all) {
            val output = Output(codec)
            output.config(stream.parameterSets)
            output.frame(stream.parameterSets + stream.randomSlice)
            output.frame(stream.delta)

            assertArrayEquals(codec.label, stream.parameterSets + stream.randomSlice, output.sent[0].data)
            assertArrayEquals(codec.label, stream.delta, output.sent[1].data)
            assertFalse(codec.label, output.sent[1].randomAccess)
        }
    }

    @Test
    fun theSpsIsReportedOnceWhileItStaysTheSame() {
        for ((codec, stream) in Samples.all) {
            val output = Output(codec)
            output.config(stream.parameterSets)
            output.frame(stream.randomSlice)
            output.frame(stream.randomSlice)

            assertEquals(codec.label, 1, output.sps.size)
            assertArrayEquals(codec.label, stream.sps, output.sps[0])
        }
    }

    @Test
    fun aSplitPictureIsAnError() {
        for ((codec, stream) in Samples.all) {
            val output = Output(codec)
            assertThrows(codec.label, IllegalStateException::class.java) {
                output.units.add(stream.delta, 2_000, MediaCodec.BUFFER_FLAG_PARTIAL_FRAME)
            }
            assertEquals(0, output.sent.size)
        }
    }

    @Test
    fun aRandomAccessPictureWithoutAnyParameterSetsIsAnError() {
        for ((codec, stream) in Samples.all) {
            assertThrows(codec.label, IllegalStateException::class.java) { Output(codec).frame(stream.randomSlice) }
        }
    }

    @Test
    fun timestampsCountFromTheOriginAndNeverGoNegative() {
        val output = Output(H264Codec)
        output.frame(Samples.h264.delta, 1_000)
        output.frame(Samples.h264.delta, 34_000)
        output.frame(Samples.h264.delta, 500)

        assertEquals(listOf(0L, 33_000L, 0L), output.sent.map { it.ptsUs })
    }

    @Test
    fun emptyOutputIsIgnored() {
        val output = Output(H265Codec)
        output.frame(ByteArray(0))

        assertEquals(0, output.sent.size)
    }
}
