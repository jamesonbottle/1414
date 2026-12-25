package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface

// The chosen encoder, fed by an input Surface. After the constructor, every codec call happens on the
// encoder's own thread, so callbacks, keyframe requests and release cannot race.
// onAccessUnit, onError and onInfo run there.
class ScreenEncoder(
    private val chosen: ChosenEncoder,
    originUs: Long,
    onAccessUnit: (AccessUnit) -> Unit,
    private val onError: (String) -> Unit,
    private val onInfo: (EncoderInfo) -> Unit,
) {
    private val thread = HandlerThread("ScreenEncoder").apply { start() }
    private val handler = Handler(thread.looper)
    private val units = AccessUnits(chosen.config.codec, originUs, ::reportStream, onAccessUnit)
    private val codec: MediaCodec
    private var released = false // encoder thread only
    private var width = chosen.config.width // encoder thread only
    private var height = chosen.config.height // encoder thread only

    val surface: Surface

    init {
        var created: MediaCodec? = null
        try {
            created = MediaCodec.createByCodecName(chosen.name)
            created.setCallback(Output(), handler)
            created.configure(chosen.format(), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = created.createInputSurface()
            codec = created
        } catch (e: Exception) {
            created?.release()
            thread.quitSafely()
            val config = chosen.config
            throw IllegalStateException(
                "${chosen.name} refused ${config.codec.label} ${config.width}x${config.height} at ${config.fps} fps",
                e,
            )
        }
    }

    // Any thread. Failures arrive at onError.
    fun start() = onCodecThread { codec.start() }

    // Any thread.
    fun requestKeyframe() = onCodecThread {
        codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
    }

    // Any thread, safe to call twice. Returns at once; the codec is freed on its own thread.
    fun release() {
        handler.post {
            if (released) return@post
            released = true
            try {
                codec.stop()
            } catch (e: IllegalStateException) {
                // Never started or already failed; release() below still frees it.
            }
            codec.release()
            surface.release()
            thread.quitSafely()
        }
    }

    private fun onCodecThread(action: () -> Unit) {
        handler.post {
            if (released) return@post
            try {
                action()
            } catch (e: IllegalStateException) {
                // Includes MediaCodec.CodecException.
                onError("Video encoder failed: ${e.message}")
            }
        }
    }

    // Encoder thread, called by AccessUnits when the SPS first appears or changes.
    private fun reportStream(sps: ByteArray) {
        val config = chosen.config
        val info = codec.codecInfo
        onInfo(
            EncoderInfo(
                name = info.name,
                hardware = info.isHardwareAccelerated,
                stream = "${config.codec.label} ${config.codec.describeSps(sps)}",
                width = width,
                height = height,
                targetBitrate = config.bitrate,
            ),
        )
    }

    private inner class Output : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit // input is the Surface

        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
            width = format.getInteger(MediaFormat.KEY_WIDTH, width)
            height = format.getInteger(MediaFormat.KEY_HEIGHT, height)
        }

        override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
            if (released) return
            try {
                val buffer = codec.getOutputBuffer(index) ?: return
                buffer.position(info.offset).limit(info.offset + info.size)
                val data = ByteArray(info.size).also { buffer.get(it) }
                codec.releaseOutputBuffer(index, false)
                units.add(data, info.presentationTimeUs, info.flags)
            } catch (e: IllegalStateException) {
                onError("Video encoder failed: ${e.message}")
            } catch (e: IllegalArgumentException) {
                onError("Video encoder failed: ${e.message}")
            }
        }

        override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
            if (!released) onError("Video encoder failed: ${e.diagnosticInfo}")
        }
    }
}
