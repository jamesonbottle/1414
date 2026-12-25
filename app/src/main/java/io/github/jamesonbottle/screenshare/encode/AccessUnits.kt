package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec

// Turns encoder output buffers into what the PC needs: one buffer is one whole picture, the parameter
// sets are in-band before every random access point, and timestamps count from originUs, the zero the
// audio stream shares. Not thread-safe; the encoder thread owns it.
class AccessUnits(
    private val codec: VideoCodec,
    private val originUs: Long,
    private val onSps: (ByteArray) -> Unit,
    private val deliver: (AccessUnit) -> Unit,
) {
    private var parameterSets = ByteArray(0)
    private var sps: ByteArray? = null

    // flags: MediaCodec.BufferInfo.flags. IllegalStateException = output the PC could not decode.
    fun add(data: ByteArray, ptsUs: Long, flags: Int) {
        check(flags and MediaCodec.BUFFER_FLAG_PARTIAL_FRAME == 0) {
            "The encoder split one picture over several buffers"
        }
        if (flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
            parameterSets = data
            report(data)
            return
        }
        if (data.isEmpty()) return

        val randomAccess = codec.isRandomAccessUnit(data)
        var unit = data
        if (randomAccess && !codec.hasParameterSets(data)) {
            // Not every encoder honours KEY_PREPEND_HEADER_TO_SYNC_FRAMES.
            check(parameterSets.isNotEmpty()) { "The encoder gave no parameter sets" }
            unit = parameterSets + data
        }
        if (randomAccess) report(unit)
        deliver(AccessUnit(maxOf(0, ptsUs - originUs), unit, randomAccess))
    }

    private fun report(data: ByteArray) {
        val found = codec.sps(data) ?: return
        if (found.contentEquals(sps)) return
        sps = found
        onSps(found)
    }
}
