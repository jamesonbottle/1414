package io.github.jamesonbottle.screenshare.debug

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

// The recording's bytes: the magic, then records of type u8, ptsUs i64, flags i32, length i32, data (big-endian).
// Type 1 is UTF-8 text about the encoder, type 2 one encoder output buffer exactly as MediaCodec gave it.
class EncoderRecording {
    private val bytes = ByteArrayOutputStream()
    private val out = DataOutputStream(bytes).apply { write(MAGIC.toByteArray()) }

    val size: Int get() = bytes.size()

    fun text(line: String) = record(TEXT, 0, 0, line.toByteArray())

    fun buffer(data: ByteArray, ptsUs: Long, flags: Int) = record(BUFFER, ptsUs, flags, data)

    fun toByteArray(): ByteArray = bytes.toByteArray()

    private fun record(type: Int, ptsUs: Long, flags: Int, data: ByteArray) {
        out.writeByte(type)
        out.writeLong(ptsUs)
        out.writeInt(flags)
        out.writeInt(data.size)
        out.write(data)
    }

    companion object {
        const val MAGIC = "SSDUMP1\n"
        const val TEXT = 1
        const val BUFFER = 2
    }
}
