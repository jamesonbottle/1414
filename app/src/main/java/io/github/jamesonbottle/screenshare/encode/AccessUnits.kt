package io.github.jamesonbottle.screenshare.encode

import java.io.ByteArrayOutputStream

// Turns raw encoder output into what the PC needs: one unit per picture with every slice of it, parameter
// sets (SPS and PPS; with H.265 also VPS) before the first slice of a keyframe, timestamps counted from
// originUs, the zero the audio stream shares. Not thread-safe; the encoder thread owns it.
//
// An output buffer is not always a whole picture. H.265 encoders may split a large picture (two tiles side
// by side) over buffers that share a timestamp, flagged partial or not. A decoder given one of them as a
// frame shows that part only, and parameter sets between the parts start a new picture in H.265.
class AccessUnits(
    private val originUs: Long,
    private val codec: VideoCodec = VideoCodec.H264,
    private val deliver: (ptsUs: Long, accessUnit: ByteArray) -> Unit,
) {
    private var parameterSets = ByteArray(0)
    private val picture = ByteArrayOutputStream()
    private var pictureUs = 0L
    private var keyframe = false
    private var flagged = false // the encoder marked a part of this picture partial

    // A picture is held and nothing but time can tell that it is whole: flush() it when no more output comes.
    val pending: Boolean get() = picture.size() > 0 && !flagged

    fun add(data: ByteArray, ptsUs: Long, codecConfig: Boolean, keyframe: Boolean, partial: Boolean = false) {
        if (codecConfig) {
            parameterSets = data
            return
        }
        if (picture.size() > 0 && ptsUs != pictureUs) flush()
        if (data.isNotEmpty()) {
            pictureUs = ptsUs
            this.keyframe = this.keyframe || keyframe
            picture.write(data)
        }
        if (partial) {
            flagged = true
        } else if (flagged || codec == VideoCodec.H264) {
            // The last part of a flagged picture; H.264 buffers are whole pictures.
            flush()
        }
    }

    fun flush() {
        if (picture.size() == 0) return
        val data = picture.toByteArray()
        // Some encoders ignore KEY_PREPEND_HEADER_TO_SYNC_FRAMES.
        val unit = if (keyframe && !codec.hasParameterSets(data)) parameterSets + data else data
        picture.reset()
        keyframe = false
        flagged = false
        deliver(maxOf(0, pictureUs - originUs), unit)
    }
}
