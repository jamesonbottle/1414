package io.github.jamesonbottle.screenshare.encode

// The video codecs of a session. H.264 is the default and what every PC takes; HEVC needs both ends to agree.
enum class VideoCodec(val label: String, val mime: String) {
    H264("H.264", "video/avc"),
    HEVC("HEVC", "video/hevc"),
    ;

    companion object {
        fun fromName(name: String?): VideoCodec? = entries.firstOrNull { it.name == name }
    }
}
