package io.github.jamesonbottle.screenshare.encode

// The encoder a session will use, proven to take the session's format before Hello is sent.
data class ChosenEncoder(val name: String, val config: EncoderConfig, val level: Int?) {
    fun format() = encoderFormat(config, level)
}
