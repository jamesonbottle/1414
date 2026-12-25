package io.github.jamesonbottle.screenshare.encode

// Annex B test data for both codecs.
internal object Samples {
    fun bytes(hex: String): ByteArray = hex.filterNot { it == ' ' }.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    // Parameter sets, a random access slice and an ordinary slice. The SPS is one a real encoder wrote.
    class Stream(val sps: ByteArray, val parameterSets: ByteArray, val randomSlice: ByteArray, val delta: ByteArray)

    private val startCode = bytes("00000001")

    // Constrained Baseline, level 4.
    val h264: Stream = bytes("6742c028da048146c044").let { sps ->
        Stream(
            sps = sps,
            parameterSets = startCode + sps + startCode + bytes("68ce3c80"),
            randomSlice = startCode + bytes("658884"),
            delta = startCode + bytes("419a02"),
        )
    }

    // Main profile, Main tier, level 4.1.
    val h265: Stream = bytes("42010101600000030090000003000003007ba006").let { sps ->
        Stream(
            sps = sps,
            parameterSets = startCode + bytes("40010c01ffff") + startCode + sps + startCode + bytes("4401c172b46240"),
            randomSlice = startCode + bytes("2801af09"),
            delta = startCode + bytes("0201d009"),
        )
    }

    val all = listOf(H264Codec to h264, H265Codec to h265)
}
