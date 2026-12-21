package io.github.jamesonbottle.screenshare.session

sealed interface SessionState {
    data object Idle : SessionState
    data object Connecting : SessionState
    data class ConfirmCode(val code: String) : SessionState
    data class Streaming(val encrypted: Boolean) : SessionState
    data class Error(val message: String) : SessionState
}
