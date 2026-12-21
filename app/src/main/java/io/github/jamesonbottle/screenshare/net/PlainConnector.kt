package io.github.jamesonbottle.screenshare.net

import java.net.InetSocketAddress
import java.net.Socket

// Plaintext link, used only after the ConfirmUnencrypted screen (docs/PROTOCOL.md "Encryption toggle").
object PlainConnector {
    private const val CONNECT_TIMEOUT_MS = 10_000

    // Blocking. `socket` is created by the caller so that closing it from another thread aborts the attempt.
    fun connect(socket: Socket, host: String, port: Int): Socket {
        socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        socket.tcpNoDelay = true
        return socket
    }
}
