package io.github.jamesonbottle.screenshare.encode

// Turns raw encoder output into what the PC needs: parameter sets in-band before every keyframe,
// timestamps counted from originUs, the zero the audio stream shares. Not thread-safe; the encoder thread owns it.
class AccessUnits(
    private val originUs: Long,
    private val codec: VideoCodec = VideoCodec.H264,
    private val deliver: (ptsUs: Long, accessUnit: ByteArray) -> Unit,
) {
    private var parameterSets = ByteArray(0)

    fun add(data: ByteArray, ptsUs: Long, codecConfig: Boolean, keyframe: Boolean) {
        if (codecConfig) {
            parameterSets = data
            return
        }
        if (data.isEmpty()) return
        deliver(maxOf(0, ptsUs - originUs), if (keyframe) complete(data) else data)
    }

    // Some encoders ignore KEY_PREPEND_HEADER_TO_SYNC_FRAMES.
    private fun complete(keyframe: ByteArray): ByteArray {
        if (NalUnits.hasParameterSets(keyframe, codec)) return keyframe
        val head = NalUnits.delimiterLength(keyframe, codec)
        return keyframe.copyOfRange(0, head) + parameterSets + keyframe.copyOfRange(head, keyframe.size)
    }
}
