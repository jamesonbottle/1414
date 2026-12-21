package io.github.jamesonbottle.screenshare.session

import io.github.jamesonbottle.screenshare.net.StreamSender
import io.github.jamesonbottle.screenshare.net.TlsConnector
import io.github.jamesonbottle.screenshare.protocol.HelloMessage
import io.github.jamesonbottle.screenshare.protocol.PairingCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Socket
import kotlin.coroutines.coroutineContext

// Runs one session at a time. start and stop must be called from the same (main) thread.
class SessionController(
    private val scope: CoroutineScope,
    private val newHello: () -> HelloMessage,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private class Session {
        val socket = Socket()
        @Volatile var sender: StreamSender? = null
        @Volatile var stopped = false
    }

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val state: StateFlow<SessionState> = _state.asStateFlow()
    private var current: Session? = null

    fun start(host: String, port: Int) {
        stop()
        val session = Session()
        current = session
        _state.value = SessionState.Connecting
        scope.launch { run(session, host, port) }
    }

    fun stop() {
        val session = current ?: return
        current = null
        session.stopped = true
        _state.value = SessionState.Idle
        scope.launch(io) {
            session.sender?.let { sender ->
                // A blocked write must not delay the close for long; closing the socket releases it.
                val bye = launch { runCatching { sender.sayBye() } }
                withTimeoutOrNull(BYE_TIMEOUT_MS) { bye.join() }
            }
            runCatching { session.socket.close() }
        }
    }

    private suspend fun run(session: Session, host: String, port: Int) {
        val end = try {
            stream(session, host, port)
        } catch (e: Exception) {
            coroutineContext.job.ensureActive()
            SessionState.Error(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { session.socket.close() }
        }
        // A stopped or replaced session must not overwrite the state of the current one.
        if (current === session && !session.stopped) {
            current = null
            _state.value = end
        }
    }

    private suspend fun stream(session: Session, host: String, port: Int): SessionState {
        val link = withContext(io) { TlsConnector.connect(session.socket, host, port) }
        val sender = StreamSender(link.socket.inputStream, link.socket.outputStream, io)
        val hello = newHello()
        sender.sendHello(hello)
        session.sender = sender
        show(session, SessionState.ConfirmCode(PairingCode.compute(link.certSha256, hello.nonce)))
        if (!sender.awaitDecision()) return SessionState.Error("The PC declined the connection")
        show(session, SessionState.Streaming(encrypted = true))
        // M4 starts the capture service and the encoder here.
        sender.run(onKeyframeRequest = {})
        return SessionState.Idle
    }

    private fun show(session: Session, state: SessionState) {
        if (current === session) _state.value = state
    }

    private companion object {
        const val BYE_TIMEOUT_MS = 1_000L
    }
}
