package io.github.jamesonbottle.screenshare.session

import io.github.jamesonbottle.screenshare.capture.Capture
import io.github.jamesonbottle.screenshare.encode.AccessUnit
import io.github.jamesonbottle.screenshare.capture.CaptureSink
import io.github.jamesonbottle.screenshare.capture.CaptureSource
import io.github.jamesonbottle.screenshare.capture.PreparedCapture
import io.github.jamesonbottle.screenshare.encode.EncoderInfo
import io.github.jamesonbottle.screenshare.input.InputSink
import io.github.jamesonbottle.screenshare.net.PlainConnector
import io.github.jamesonbottle.screenshare.net.StreamSender
import io.github.jamesonbottle.screenshare.net.TlsConnector
import io.github.jamesonbottle.screenshare.net.VideoOffer
import io.github.jamesonbottle.screenshare.protocol.ByeReason
import io.github.jamesonbottle.screenshare.protocol.InputMessage
import io.github.jamesonbottle.screenshare.protocol.PairingCode
import io.github.jamesonbottle.screenshare.stats.VideoStats
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val input: InputSink? = null,
) {
    private class Session {
        val socket = Socket()
        @Volatile var sender: StreamSender? = null
        @Volatile var capture: Capture? = null
        @Volatile var stopped = false
    }

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val state: StateFlow<SessionState> = _state.asStateFlow()
    private var current: Session? = null

    // null unless a session is streaming; refreshed once a second.
    private val _stats = MutableStateFlow<VideoStats?>(null)
    val stats: StateFlow<VideoStats?> = _stats.asStateFlow()

    // Asks before any plaintext link; only the UI's "Connect anyway" leads on to start(encrypted = false).
    fun confirmUnencrypted(host: String, port: Int) {
        stop()
        _state.value = SessionState.ConfirmUnencrypted(host, port)
    }

    fun cancelUnencrypted() {
        if (_state.value is SessionState.ConfirmUnencrypted) _state.value = SessionState.Idle
    }

    fun start(host: String, port: Int, source: CaptureSource, encrypted: Boolean = true) {
        stop()
        val session = Session()
        current = session
        _state.value = SessionState.Connecting
        scope.launch { run(session, host, port, source, encrypted) }
    }

    fun stop() {
        val session = current ?: return
        current = null
        session.stopped = true
        session.capture?.stop()
        input?.release()
        _stats.value = null
        _state.value = SessionState.Idle
        scope.launch(io) { close(session, bye = ByeReason.NORMAL) }
    }

    // Always on `io`: closing a TLS socket writes to the network.
    private suspend fun close(session: Session, bye: ByeReason?) = withContext(io + NonCancellable) {
        val sender = session.sender
        if (bye != null && sender != null) {
            // A blocked write must not delay the close for long; closing the socket releases it.
            val said = scope.launch(io) { runCatching { sender.sayBye(bye) } }
            withTimeoutOrNull(BYE_TIMEOUT_MS) { said.join() }
        }
        runCatching { session.socket.close() }
        Unit
    }

    private suspend fun run(session: Session, host: String, port: Int, source: CaptureSource, encrypted: Boolean) {
        val end = try {
            stream(session, host, port, source, encrypted)
        } catch (e: Exception) {
            coroutineContext.job.ensureActive()
            SessionState.Error(e.message ?: e.javaClass.simpleName)
        } finally {
            close(session, bye = null)
        }
        // A stopped or replaced session must not overwrite the state of the current one.
        if (current === session && !session.stopped) {
            current = null
            input?.release()
            _state.value = end
        }
    }

    private suspend fun stream(
        session: Session,
        host: String,
        port: Int,
        source: CaptureSource,
        encrypted: Boolean,
    ): SessionState {
        // Before connecting: a phone that cannot encode what was asked has nothing to say to the PC.
        val prepared = source.prepare()
        if (session.stopped) return SessionState.Idle
        var certSha256: ByteArray? = null
        val socket = withContext(io) {
            if (encrypted) {
                val link = TlsConnector.connect(session.socket, host, port)
                certSha256 = link.certSha256
                link.socket
            } else {
                PlainConnector.connect(session.socket, host, port)
            }
        }
        val sender = StreamSender(socket.getInputStream(), socket.getOutputStream(), io)
        val hello = prepared.hello
        sender.sendHello(hello)
        session.sender = sender
        val cert = certSha256
        show(
            session,
            if (cert == null) SessionState.WaitingForAllow
            else SessionState.ConfirmCode(PairingCode.compute(cert, hello.nonce)),
        )
        sender.awaitDecision()?.let { return SessionState.Error(it.message) }
        show(session, SessionState.Streaming(encrypted))
        val inputAllowed = encrypted && hello.input
        if (inputAllowed && current === session) input?.setFrame(hello.width, hello.height)
        return send(session, sender, prepared, inputAllowed)
    }

    // How the streaming ended: error is what the screen says, null for a normal end.
    private sealed class End(val error: String?) {
        // The phone's side ended it, so the PC is told why.
        class Phone(error: String?) : End(error)

        // The PC ended it, or the link did: there is nothing left to say.
        class Pc(error: String?) : End(error)
    }

    // Captures and sends until the PC leaves, the capture ends or stop() is called.
    private suspend fun send(
        session: Session,
        sender: StreamSender,
        prepared: PreparedCapture,
        inputAllowed: Boolean,
    ): SessionState {
        if (session.stopped) return SessionState.Idle
        val ended = CompletableDeferred<End>()
        val encoder = MutableStateFlow<EncoderInfo?>(null) // set on the encoder thread
        val capture = prepared.start(object : CaptureSink {
            override fun onAccessUnit(unit: AccessUnit) {
                if (sender.offerVideo(unit) == VideoOffer.BROKE_CHAIN) session.capture?.requestKeyframe()
            }

            override fun onAudioFrame(ptsUs: Long, frame: ByteArray) = sender.offerAudio(ptsUs, frame)

            override fun onEncoder(info: EncoderInfo) {
                encoder.value = info
            }

            override fun onEnded(error: String?) {
                ended.complete(End.Phone(error))
            }
        })
        session.capture = capture
        try {
            return coroutineScope {
                launch {
                    try {
                        val bye = sender.run(
                            onKeyframeRequest = capture::requestKeyframe,
                            onInput = { message -> deliver(session, inputAllowed, message) },
                        )
                        ended.complete(End.Pc(pcEndError(bye)))
                    } catch (e: Exception) {
                        coroutineContext.job.ensureActive()
                        ended.complete(End.Pc(e.message ?: e.javaClass.simpleName))
                    }
                }
                val ticker = launch { publishStats(session, sender, encoder) }
                val end = ended.await()
                ticker.cancel()
                val bye = when {
                    end !is End.Phone -> null
                    end.error == null -> ByeReason.NORMAL
                    else -> ByeReason.CAPTURE_FAILED
                }
                close(session, bye) // releases the blocked read
                end.error?.let { SessionState.Error(it) } ?: SessionState.Idle
            }
        } finally {
            capture.stop()
            if (current === session) _stats.value = null
        }
    }

    // bye is null when the PC closed without saying why.
    private fun pcEndError(bye: ByeReason?): String? = when (bye) {
        ByeReason.NORMAL -> null
        ByeReason.DECODER_FAILED -> "The PC's video decoder failed"
        ByeReason.CAPTURE_FAILED, null -> "The PC closed the connection"
    }

    // Until cancelled. A stopped or replaced session publishes nothing.
    private suspend fun publishStats(session: Session, sender: StreamSender, encoder: StateFlow<EncoderInfo?>) {
        var before = sender.counters()
        var beforeNanos = System.nanoTime()
        while (true) {
            delay(STATS_INTERVAL_MS)
            val now = sender.counters()
            val nowNanos = System.nanoTime()
            if (current !== session) return
            _stats.value = VideoStats.between(before, now, nowNanos - beforeNanos, encoder.value)
            before = now
            beforeNanos = nowNanos
        }
    }

    // Read loop thread → main thread, in order. Nothing unless Hello `input` was true; a stale session delivers nothing.
    private fun deliver(session: Session, inputAllowed: Boolean, message: InputMessage) {
        if (input == null || !inputAllowed) return
        scope.launch {
            if (current === session) input.handle(message)
        }
    }

    private fun show(session: Session, state: SessionState) {
        if (current === session) _state.value = state
    }

    private companion object {
        const val BYE_TIMEOUT_MS = 1_000L
        const val STATS_INTERVAL_MS = 1_000L
    }
}
