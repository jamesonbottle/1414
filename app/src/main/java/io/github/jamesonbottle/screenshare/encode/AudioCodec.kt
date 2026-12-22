package io.github.jamesonbottle.screenshare.encode

// The audio codecs the user can choose. wireName is the Hello `audio.codec` value.
enum class AudioCodec(val wireName: String, val label: String, val mime: String, val samplesPerPacket: Int) {
    AAC("aac", "AAC", "audio/mp4a-latm", 1024),
    OPUS("opus", "Opus", "audio/opus", 960), // 20 ms
    ;

    companion object {
        fun fromWireName(name: String?): AudioCodec? = entries.firstOrNull { it.wireName == name }
    }
}
