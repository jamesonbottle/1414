package io.github.jamesonbottle.screenshare.protocol

// Why a side ended the session (PROTOCOL.md Bye payload). The PC sends NORMAL or DECODER_FAILED,
// the phone NORMAL or CAPTURE_FAILED.
enum class ByeReason(val code: Int) {
    NORMAL(0),
    DECODER_FAILED(1),
    CAPTURE_FAILED(2),
    ;

    companion object {
        fun fromCode(code: Int): ByeReason? = entries.firstOrNull { it.code == code }
    }
}
