package io.github.jamesonbottle.screenshare.encode

// Turns raw encoder output into what the PC needs: the parameter sets (SPS and PPS; with H.265 also VPS) in-band before every keyframe,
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
        // Some encoders ignore KEY_PREPEND_HEADER_TO_SYNC_FRAMES.
        val unit = if (keyframe && !NalUnits.hasParameterSets(data, codec)) parameterSets + data else data
        deliver(maxOf(0, ptsUs - originUs), unit)
    }
}
