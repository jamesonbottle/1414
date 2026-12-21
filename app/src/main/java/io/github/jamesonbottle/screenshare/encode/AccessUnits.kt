package io.github.jamesonbottle.screenshare.encode

// Turns raw encoder output into what the PC needs: SPS and PPS in-band before every keyframe,
// timestamps starting at zero. Not thread-safe; the encoder thread owns it.
class AccessUnits(private val deliver: (ptsUs: Long, accessUnit: ByteArray) -> Unit) {
    private var parameterSets = ByteArray(0)
    private var originUs: Long? = null

    fun add(data: ByteArray, ptsUs: Long, codecConfig: Boolean, keyframe: Boolean) {
        if (codecConfig) {
            parameterSets = data
            return
        }
        if (data.isEmpty()) return
        // Some encoders ignore KEY_PREPEND_HEADER_TO_SYNC_FRAMES.
        val unit = if (keyframe && !hasSps(data)) parameterSets + data else data
        val origin = originUs ?: ptsUs.also { originUs = it }
        deliver(maxOf(0, ptsUs - origin), unit)
    }

    // Annex B: a 00 00 01 start code followed by NAL type 7.
    private fun hasSps(data: ByteArray): Boolean = (0..data.size - 4).any { i ->
        data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte() &&
            data[i + 3].toInt() and 0x1F == 7
    }
}
