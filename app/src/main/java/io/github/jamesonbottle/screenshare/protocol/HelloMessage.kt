package io.github.jamesonbottle.screenshare.protocol

import org.json.JSONException
import org.json.JSONObject
import java.security.SecureRandom

// Limits are the PROTOCOL.md ones; violating them throws IllegalArgumentException.
class HelloMessage(
    val name: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val input: Boolean,
    val nonce: ByteArray,
) {
    init {
        require(name.isNotBlank() && name.length <= MAX_NAME_LENGTH && name.none { it.isISOControl() }) {
            "name must be 1 to 64 printable characters"
        }
        require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION) { "size out of range" }
        require(fps in 1..MAX_FPS) { "fps out of range" }
        require(nonce.size == NONCE_SIZE) { "nonce must be 16 bytes" }
    }

    fun toJson(): ByteArray = JSONObject()
        .put("proto", PROTO_VERSION)
        .put("name", name)
        .put("width", width)
        .put("height", height)
        .put("fps", fps)
        .put("input", input)
        .put("nonce", nonce.joinToString("") { "%02x".format(it) })
        .toString()
        .toByteArray(Charsets.UTF_8)

    companion object {
        const val PROTO_VERSION = 1
        const val NONCE_SIZE = 16
        const val MAX_NAME_LENGTH = 64
        const val MAX_DIMENSION = 8192
        const val MAX_FPS = 120

        fun create(name: String, width: Int, height: Int, fps: Int, input: Boolean): HelloMessage {
            val nonce = ByteArray(NONCE_SIZE).also { SecureRandom().nextBytes(it) }
            return HelloMessage(name, width, height, fps, input, nonce)
        }

        fun parse(utf8Json: ByteArray): HelloMessage {
            try {
                val root = JSONObject(String(utf8Json, Charsets.UTF_8))
                require(root.int("proto") == PROTO_VERSION) { "unsupported protocol version" }
                val input = if (root.has("input")) {
                    root.opt("input") as? Boolean ?: throw IllegalArgumentException("input must be a boolean")
                } else {
                    false
                }
                return HelloMessage(
                    name = root.string("name"),
                    width = root.int("width"),
                    height = root.int("height"),
                    fps = root.int("fps"),
                    input = input,
                    nonce = parseNonce(root.string("nonce")),
                )
            } catch (e: JSONException) {
                throw IllegalArgumentException("Hello is not valid JSON", e)
            }
        }

        // Types are checked here because the platform JSONObject coerces (getInt("1920") = 1920,
        // getString(5) = "5") and the protocol does not; the PC rejects both.
        private fun JSONObject.int(key: String): Int =
            opt(key) as? Int ?: throw IllegalArgumentException("$key must be an integer")

        private fun JSONObject.string(key: String): String =
            opt(key) as? String ?: throw IllegalArgumentException("$key must be a string")

        private fun parseNonce(hex: String): ByteArray {
            require(hex.length == NONCE_SIZE * 2) { "nonce must be 32 hex characters" }
            return ByteArray(NONCE_SIZE) { i ->
                val high = hexValue(hex[2 * i])
                val low = hexValue(hex[2 * i + 1])
                require(high >= 0 && low >= 0) { "nonce is not hex" }
                ((high shl 4) or low).toByte()
            }
        }

        // ASCII only; Character.digit would also accept full-width digits.
        private fun hexValue(c: Char): Int = when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + 10
            in 'A'..'F' -> c - 'A' + 10
            else -> -1
        }
    }
}
