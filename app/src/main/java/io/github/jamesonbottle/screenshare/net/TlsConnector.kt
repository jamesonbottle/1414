package io.github.jamesonbottle.screenshare.net

import android.annotation.SuppressLint
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

class TlsLink(val socket: SSLSocket, val certSha256: ByteArray)

object TlsConnector {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val HANDSHAKE_TIMEOUT_MS = 10_000

    // Blocking. `raw` is created by the caller so that closing it from another thread aborts the attempt.
    fun connect(raw: Socket, host: String, port: Int): TlsLink {
        raw.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        raw.tcpNoDelay = true
        val context = SSLContext.getInstance("TLSv1.3")
        context.init(null, arrayOf(AcceptAnyCertificate), null)
        val socket = context.socketFactory.createSocket(raw, host, port, true) as SSLSocket
        socket.enabledProtocols = arrayOf("TLSv1.3")
        socket.soTimeout = HANDSHAKE_TIMEOUT_MS
        socket.startHandshake()
        socket.soTimeout = 0 // the PC user may take any time to tap Allow
        val leaf = socket.session.peerCertificates.first()
        return TlsLink(socket, MessageDigest.getInstance("SHA-256").digest(leaf.encoded))
    }

    // Deliberate, see docs/PROTOCOL.md "Pairing code": the PC cert is self-signed and new on every run,
    // so there is no chain to check. Trust comes from the user comparing the code derived from this cert.
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private object AcceptAnyCertificate : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
