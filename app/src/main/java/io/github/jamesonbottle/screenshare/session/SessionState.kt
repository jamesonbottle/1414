package io.github.jamesonbottle.screenshare.session

sealed interface SessionState {
    data object Idle : SessionState
    data object Connecting : SessionState
    // Encryption is switched off: nothing connects until the user accepts the risk.
    data class ConfirmUnencrypted(val host: String, val port: Int) : SessionState
    // Plaintext only: no pairing code, waiting for Allow on the PC.
    data object WaitingForAllow : SessionState
    data class ConfirmCode(val code: String) : SessionState
    data class Streaming(val encrypted: Boolean) : SessionState
    data class Error(val message: String) : SessionState
}
