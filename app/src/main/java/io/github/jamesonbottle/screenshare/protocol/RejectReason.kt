package io.github.jamesonbottle.screenshare.protocol

// Why the PC refused (PROTOCOL.md Reject payload). message is what the phone's screen says.
enum class RejectReason(val code: Int, val message: String) {
    DENIED(1, "The PC declined the connection"),
    BUSY(2, "The PC is already receiving from a phone"),
    PROTOCOL_VERSION(3, "The two apps do not match. Update the app on the PC and on the phone"),
    NO_H265_DECODER(4, "The PC cannot play H.265. Install HEVC Video Extensions on it, or choose H.264"),
    SIZE_NOT_DECODABLE(5, "The PC cannot play H.265 at this size. Choose a smaller width or height, or H.264"),
    ;

    companion object {
        fun fromCode(code: Int): RejectReason? = entries.firstOrNull { it.code == code }
    }
}
