package io.github.jamesonbottle.screenshare.protocol

import io.github.jamesonbottle.screenshare.encode.AudioCodec
import io.github.jamesonbottle.screenshare.encode.AudioConfig
import io.github.jamesonbottle.screenshare.encode.VideoCodec
import org.json.JSONObject
import org.junit.Assert.assertNull
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
            "proto" to "1",
            "name" to "\"Pixel 9\"",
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

    @Test
    fun parseSpecShape() {
        val json = """{"proto":1,"name":"Pixel 9","width":1920,"height":1080,"fps":30,"input":false,"nonce":"$nonceHex"}"""

        val hello = HelloMessage.parse(json.toByteArray(Charsets.UTF_8))

        assertEquals("Pixel 9", hello.name)
        assertEquals(1920, hello.width)
        assertEquals(1080, hello.height)
        assertEquals(30, hello.fps)
        assertFalse(hello.input)
        assertArrayEquals(nonceBytes, hello.nonce)
    }

    @Test
    fun videoCodecIsH264WhenAbsentAndRoundTripsH265() {
        assertEquals(VideoCodec.H264, HelloMessage.parse(withField("videoCodec", null)).videoCodec)

        val hello = HelloMessage("P", 288, 640, 30, false, nonceBytes, videoCodec = VideoCodec.H265)

        assertEquals(VideoCodec.H265, HelloMessage.parse(hello.toJson()).videoCodec)
    }

    @Test
    fun unknownVideoCodecIsRejected() {
        for (value in listOf("\"vp9\"", "1", "null")) assertRejected(withField("videoCodec", value), value)
    }

    @Test
    fun serializeThenParseRoundTrips() {
        val highBytes = ByteArray(16) { (it * 17).toByte() } // 00 11 22 ... ee ff, sign bit set in the upper half
        val original = HelloMessage("Galaxy S25", 2340, 1080, 60, true, highBytes)

        val parsed = HelloMessage.parse(original.toJson())

        assertEquals(original.name, parsed.name)
        assertEquals(original.width, parsed.width)
        assertEquals(original.height, parsed.height)
        assertEquals(original.fps, parsed.fps)
        assertEquals(original.input, parsed.input)
        assertArrayEquals(original.nonce, parsed.nonce)
    }

    @Test
    fun serializeWritesLowercaseNonceAndProto() {
        val nonce = ByteArray(16) { (it * 17).toByte() }

        val json = JSONObject(String(HelloMessage("Pixel 9", 1920, 1080, 30, false, nonce).toJson(), Charsets.UTF_8))

        assertEquals(1, json.get("proto"))
        assertEquals("00112233445566778899aabbccddeeff", json.get("nonce"))
        assertEquals(false, json.get("input"))
    }

    @Test
    fun inputAbsentMeansFalse() {
        assertFalse(HelloMessage.parse(withField("input", null)).input)
    }

    @Test
    fun inputTrue() {
        assertTrue(HelloMessage.parse(withField("input", "true")).input)
    }

    @Test
    fun unknownFieldsAreIgnored() {
        val hello = HelloMessage.parse(withField("extra", """{"a":[1,2]}"""))

        assertEquals("Pixel 9", hello.name)
    }

    @Test
    fun uppercaseNonceIsAccepted() {
        val hello = HelloMessage.parse(withField("nonce", "\"${nonceHex.uppercase()}\""))

        assertArrayEquals(nonceBytes, hello.nonce)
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
        val hello = HelloMessage.parse(withField("name", "\"${"a".repeat(64)}\""))

        assertEquals(64, hello.name.length)
    }

    @Test
    fun nameOf65CharactersIsRejected() {
        assertRejected(withField("name", "\"${"a".repeat(65)}\""), "name of 65 characters")
    }

    @Test
    fun invalidFieldsAreRejected() {
        val bad = listOf(
            "proto" to null, "proto" to "2", "proto" to "0", "proto" to "\"1\"",
            "name" to null, "name" to "\"\"", "name" to "\"   \"",
            "name" to "\"a\\u0007b\"", "name" to "\"a\\nb\"", "name" to "123",
            "width" to null, "width" to "0", "width" to "-1", "width" to "8193",
            "width" to "1920.5", "width" to "\"1920\"",
            "width" to "4294967297", // wraps to 1 if truncated to Int
            "height" to null, "height" to "0", "height" to "8193",
            "fps" to null, "fps" to "0", "fps" to "121",
            "input" to "1", "input" to "null", "input" to "\"true\"",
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
        val bad = listOf("", "not json", "null", "42", "[]", """{"proto":1""")
        for (text in bad) {
            assertRejected(text.toByteArray(Charsets.UTF_8), "text '$text'")
        }
    }

    @Test
    fun constructorEnforcesLimits() {
        assertThrows(IllegalArgumentException::class.java) { HelloMessage("  ", 1920, 1080, 30, false, nonceBytes) }
        assertThrows(IllegalArgumentException::class.java) { HelloMessage("x", 0, 1080, 30, false, nonceBytes) }
        assertThrows(IllegalArgumentException::class.java) { HelloMessage("x", 1920, 8193, 30, false, nonceBytes) }
        assertThrows(IllegalArgumentException::class.java) { HelloMessage("x", 1920, 1080, 121, false, nonceBytes) }
        assertThrows(IllegalArgumentException::class.java) { HelloMessage("x", 1920, 1080, 30, false, ByteArray(15)) }
    }

    @Test
    fun createUsesAFreshSixteenByteNonce() {
        val first = HelloMessage.create("Pixel 9", 1920, 1080, 30, false)
        val second = HelloMessage.create("Pixel 9", 1920, 1080, 30, false)

        assertEquals(16, first.nonce.size)
        assertFalse(first.nonce.contentEquals(second.nonce))
    }

    @Test
    fun audioIsOptionalAndRoundTrips() {
        val sent = HelloMessage.create("Pixel", 1080, 1920, 30, input = false, audio = AudioConfig(192_000))

        assertEquals(AudioConfig(192_000), HelloMessage.parse(sent.toJson()).audio)
        val silent = HelloMessage.create("Pixel", 1080, 1920, 30, input = false)
        assertNull(HelloMessage.parse(silent.toJson()).audio)
    }

    @Test
    fun audioCodecRoundTripsAndDefaultsToAac() {
        val opus = AudioConfig(128_000, AudioCodec.OPUS)
        val sent = HelloMessage.create("Pixel", 1080, 1920, 30, input = false, audio = opus)

        assertEquals(opus, HelloMessage.parse(sent.toJson()).audio)
        val unnamed = String(sent.toJson()).replace(Regex(",\\s*\"codec\":\"opus\"|\"codec\":\"opus\"\\s*,"), "")
        assertEquals(AudioCodec.AAC, HelloMessage.parse(unnamed.toByteArray()).audio?.codec)
    }
}
