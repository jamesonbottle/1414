package io.github.jamesonbottle.screenshare.debug

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import io.github.jamesonbottle.screenshare.encode.EncoderConfig
import kotlin.concurrent.thread

// Debug branch only: records the first seconds of a session's encoder output and saves them to Downloads.
// Not thread-safe; the encoder thread owns it.
class EncoderDump(context: Context, private val config: EncoderConfig) {
    private val app = context.applicationContext
    private var recording: EncoderRecording? = EncoderRecording().apply {
        text("${Build.MANUFACTURER} ${Build.MODEL}, ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}, Android ${Build.VERSION.SDK_INT}")
        text(config.toString())
    }
    private var startUs: Long? = null

    fun text(line: String) {
        recording?.text(line)
    }

    fun buffer(data: ByteArray, ptsUs: Long, flags: Int) {
        val current = recording ?: return
        current.buffer(data, ptsUs, flags)
        if (data.isEmpty()) return
        // The codec config buffer carries no meaningful timestamp.
        if (ptsUs > 0 && startUs == null) startUs = ptsUs
        val start = startUs ?: return
        if (ptsUs - start >= DURATION_US || current.size >= MAX_BYTES) save()
    }

    // Once; also called when a session ends early.
    fun save() {
        val bytes = recording?.toByteArray() ?: return
        recording = null
        thread(name = "EncoderDump") {
            val name = "screenshare-encoder-${config.width}x${config.height}-${System.currentTimeMillis()}.bin"
            val message = try {
                write(name, bytes)
                "Saved Downloads/$name"
            } catch (e: Exception) {
                Log.e("EncoderDump", "not saved", e)
                "Recording not saved: ${e.message}"
            }
            Handler(Looper.getMainLooper()).post { Toast.makeText(app, message, Toast.LENGTH_LONG).show() }
        }
    }

    private fun write(name: String, bytes: ByteArray) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val resolver = app.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)) { "no file" }
        checkNotNull(resolver.openOutputStream(uri)) { "no stream" }.use { it.write(bytes) }
    }

    private companion object {
        const val DURATION_US = 10_000_000L
        const val MAX_BYTES = 24 * 1024 * 1024
    }
}
