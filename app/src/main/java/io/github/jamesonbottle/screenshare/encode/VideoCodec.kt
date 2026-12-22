package io.github.jamesonbottle.screenshare.encode

// The video codecs the user can choose. wireName is the Hello `videoCodec` value.
enum class VideoCodec(val wireName: String, val label: String, val mime: String) {
    H264("h264", "H.264", "video/avc"),
    H265("h265", "H.265", "video/hevc"),
    ;

    companion object {
        fun fromWireName(name: String?): VideoCodec? = entries.firstOrNull { it.wireName == name }
    }
}
