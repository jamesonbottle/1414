package io.github.jamesonbottle.screenshare.protocol

import io.github.jamesonbottle.screenshare.encode.AudioCodec
import io.github.jamesonbottle.screenshare.encode.AudioConfig
import io.github.jamesonbottle.screenshare.encode.H264Codec
import io.github.jamesonbottle.screenshare.encode.H265Codec
import io.github.jamesonbottle.screenshare.encode.VideoCodec
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

// Mirrors the Windows HelloMessageTests case for case; both sides must agree on what a Hello is.
class HelloMessageTest {
    private val nonceHex = "000102030405060708090a0b0c0d0e0f"
    private val nonceBytes = ByteArray(16) { it.toByte() }

    // Valid Hello with one field replaced by raw JSON text; null removes the field.
    private fun withField(field: String, rawJson: String?): ByteArray {
        val fields = linkedMapOf(
            "proto" to "2",
            "name" to "\"Pixel 9\"",
            "videoCodec" to "\"h264\"",
            "width" to "1920",
            "height" to "1080",
            "fps" to "30",
            "input" to "false",
            "nonce" to "\"$nonceHex\"",
        )
        if (rawJson == null) fields.remove(field) else fields[field] = rawJson
        val body = fields.entries.joinToString(",") { "\"${it.key}\":${it.value}" }
        return "{$body}".toByteArray(Charsets.UTF_8)
    }

    private fun assertRejected(json: ByteArray, label: String) {
        assertThrows("accepted: $label", IllegalArgumentException::class.java) { HelloMessage.parse(json) }
    }

    private fun hello(
        name: String = "Pixel 9",
        codec: VideoCodec = H264Codec,
        width: Int = 1920,
        height: Int = 1080,
        fps: Int = 30,
        input: Boolean = false,
        nonce: ByteArray = nonceBytes,
        audio: AudioConfig? = null,
    ) = HelloMessage(name, codec, width, height, fps, input, nonce, audio)

    @Test
    fun parseSpecShape() {
        val json = """{"proto":2,"name":"Pixel 9","videoCodec":"h265","width":1920,"height":1080,"fps":30,""" +
            """"input":false,"nonce":"$nonceHex"}"""

        val parsed = HelloMessage.parse(json.toByteArray(Charsets.UTF_8))

        assertEquals("Pixel 9", parsed.name)
        assertEquals(H265Codec, parsed.videoCodec)
        assertEquals(1920, parsed.width)
        assertEquals(1080, parsed.height)
        assertEquals(30, parsed.fps)
        assertFalse(parsed.input)
        assertArrayEquals(nonceBytes, parsed.nonce)
    }

    @Test
    fun serializeThenParseRoundTripsBothCodecs() {
        val highBytes = ByteArray(16) { (it * 17).toByte() } // 00 11 22 ... ee ff, sign bit set in the upper half
        for (codec in VideoCodec.entries) {
            val original = hello("Galaxy S25", codec, 2340, 1080, 60, true, highBytes)

            val parsed = HelloMessage.parse(original.toJson())

            assertEquals(original.name, parsed.name)
            assertEquals(codec, parsed.videoCodec)
            assertEquals(original.width, parsed.width)
            assertEquals(original.height, parsed.height)
            assertEquals(original.fps, parsed.fps)
            assertEquals(original.input, parsed.input)
            assertArrayEquals(original.nonce, parsed.nonce)
        }
    }

    @Test
    fun serializeWritesProtoCodecAndLowercaseNonce() {
        val nonce = ByteArray(16) { (it * 17).toByte() }

        val json = JSONObject(String(hello(codec = H265Codec, nonce = nonce).toJson(), Charsets.UTF_8))

        assertEquals(2, json.get("proto"))
        assertEquals("h265", json.get("videoCodec"))
        assertEquals("00112233445566778899aabbccddeeff", json.get("nonce"))
        assertEquals(false, json.get("input"))
    }

    @Test
    fun inputTrue() {
        assertTrue(HelloMessage.parse(withField("input", "true")).input)
    }

    @Test
    fun unknownFieldsAreIgnored() {
        val parsed = HelloMessage.parse(withField("extra", """{"a":[1,2]}"""))

        assertEquals("Pixel 9", parsed.name)
    }

    @Test
    fun uppercaseNonceIsAccepted() {
        val parsed = HelloMessage.parse(withField("nonce", "\"${nonceHex.uppercase()}\""))

        assertArrayEquals(nonceBytes, parsed.nonce)
    }

    @Test
    fun limitsAreAccepted() {
        val limits = listOf(
            "width" to "1", "width" to "8192",
            "height" to "1", "height" to "8192",
            "fps" to "1", "fps" to "120",
        )
        for ((field, value) in limits) {
            assertNotNull("$field=$value", HelloMessage.parse(withField(field, value)))
        }
    }

    @Test
    fun nameOf64CharactersIsAccepted() {
        val parsed = HelloMessage.parse(withField("name", "\"${"a".repeat(64)}\""))

        assertEquals(64, parsed.name.length)
    }

    @Test
    fun nameOf65CharactersIsRejected() {
        assertRejected(withField("name", "\"${"a".repeat(65)}\""), "name of 65 characters")
    }

    @Test
    fun invalidFieldsAreRejected() {
        val bad = listOf(
            "proto" to null, "proto" to "1", "proto" to "3", "proto" to "\"2\"",
            "name" to null, "name" to "\"\"", "name" to "\"   \"",
            "name" to "\"a\\u0007b\"", "name" to "\"a\\nb\"", "name" to "123",
            "videoCodec" to null, "videoCodec" to "\"hevc\"", "videoCodec" to "\"H264\"", "videoCodec" to "264",
            "width" to null, "width" to "0", "width" to "-1", "width" to "8193",
            "width" to "1920.5", "width" to "\"1920\"",
            "width" to "4294967297", // wraps to 1 if truncated to Int
            "height" to null, "height" to "0", "height" to "8193",
            "fps" to null, "fps" to "0", "fps" to "121",
            "input" to null, "input" to "1", "input" to "null", "input" to "\"true\"",
            "nonce" to null, "nonce" to "\"\"", "nonce" to "\"0001\"",
            "nonce" to "\"${nonceHex}00\"",
            "nonce" to "\"zz${nonceHex.substring(2)}\"",
            "nonce" to "12345",
            "nonce" to "\"${"\uFF10".repeat(32)}\"", // full-width digits are not hex
        )
        for ((field, raw) in bad) {
            assertRejected(withField(field, raw), "$field=$raw")
        }
    }

    @Test
    fun nonObjectOrBrokenJsonIsRejected() {
        val bad = listOf("", "not json", "null", "42", "[]", """{"proto":2""")
        for (text in bad) {
            assertRejected(text.toByteArray(Charsets.UTF_8), "text '$text'")
        }
    }

    @Test
    fun constructorEnforcesLimits() {
        assertThrows(IllegalArgumentException::class.java) { hello(name = "  ") }
        assertThrows(IllegalArgumentException::class.java) { hello(width = 0) }
        assertThrows(IllegalArgumentException::class.java) { hello(height = 8193) }
        assertThrows(IllegalArgumentException::class.java) { hello(fps = 121) }
        assertThrows(IllegalArgumentException::class.java) { hello(nonce = ByteArray(15)) }
    }

    @Test
    fun createUsesAFreshSixteenByteNonce() {
        val first = HelloMessage.create("Pixel 9", H264Codec, 1920, 1080, 30, false, null)
        val second = HelloMessage.create("Pixel 9", H264Codec, 1920, 1080, 30, false, null)

        assertEquals(16, first.nonce.size)
        assertFalse(first.nonce.contentEquals(second.nonce))
    }

    @Test
    fun audioIsOptionalAndRoundTrips() {
        for (codec in AudioCodec.entries) {
            val audio = AudioConfig(192_000, codec)

            assertEquals(audio, HelloMessage.parse(hello(audio = audio).toJson()).audio)
        }
        assertNull(HelloMessage.parse(hello().toJson()).audio)
    }

    @Test
    fun audioWithoutItsCodecIsRejected() {
        val sent = String(hello(audio = AudioConfig(128_000, AudioCodec.OPUS)).toJson(), Charsets.UTF_8)
        val unnamed = sent.replace(Regex(",\\s*\"codec\":\"opus\"|\"codec\":\"opus\"\\s*,"), "")

        assertRejected(unnamed.toByteArray(Charsets.UTF_8), "audio without codec")
    }
}
