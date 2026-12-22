package io.github.jamesonbottle.screenshare.encode

// Turns raw encoder output into what the PC needs: the codec's parameter sets (its config buffer: SPS and
// PPS, with H.265 also VPS) in front of every keyframe, and timestamps counted from originUs, the zero the
// audio stream shares. Never looks inside the video, so it is the same for every codec.
// Not thread-safe; the encoder thread owns it.
class AccessUnits(
    private val originUs: Long,
    private val deliver: (ptsUs: Long, accessUnit: ByteArray, keyframe: Boolean) -> Unit,
) {
    private var parameterSets = ByteArray(0)

    fun add(data: ByteArray, ptsUs: Long, codecConfig: Boolean, keyframe: Boolean) {
        if (codecConfig) {
            parameterSets = data
            return
        }
        if (data.isEmpty()) return
        // A keyframe that already carries them gets a second copy, which decoders accept.
        deliver(maxOf(0, ptsUs - originUs), if (keyframe) parameterSets + data else data, keyframe)
    }
}
