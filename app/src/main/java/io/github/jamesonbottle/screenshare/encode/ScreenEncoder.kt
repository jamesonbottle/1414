package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import io.github.jamesonbottle.screenshare.debug.EncoderDump

// H.264 or H.265 from an input Surface. After the constructor, every codec call happens on the encoder's own
// thread, so callbacks, keyframe requests and release cannot race. onAccessUnit and onError run there.
class ScreenEncoder(
    private val config: EncoderConfig,
    originUs: Long,
    onAccessUnit: (ptsUs: Long, accessUnit: ByteArray) -> Unit,
    private val onError: (String) -> Unit,
    private val onInfo: (EncoderInfo) -> Unit,
    private val dump: EncoderDump? = null,
) {
    private val thread = HandlerThread("ScreenEncoder").apply { start() }
    private val handler = Handler(thread.looper)
    private val units = AccessUnits(originUs, config.codec, onAccessUnit)
    private val codec = VideoEncoders.create(config.codec)
    private var released = false // encoder thread only
    private var targetBitrate = config.bitrate // set in init, before any callback

    // The other parts of a split picture follow at once; half a frame without one ends it.
    private val flushDelayMs = 500L / config.fps
    private val flush = Runnable { if (!released) units.flush() }

    val surface: Surface

    init {
        try {
            codec.setCallback(Output(), handler)
            val capabilities = codec.codecInfo.getCapabilitiesForType(config.codec.mime).videoCapabilities
            capabilities?.let { targetBitrate = it.bitrateRange.clamp(config.bitrate) }
            codec.configure(format(config), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
        } catch (e: Exception) {
            codec.release()
            thread.quitSafely()
            throw IllegalStateException(
                "The ${config.codec.label} encoder refused ${config.width}x${config.height} at ${config.fps} fps",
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
            dump?.save()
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

    private fun format(config: EncoderConfig) =
        MediaFormat.createVideoFormat(config.codec.mime, config.width, config.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, targetBitrate)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
            setInteger(MediaFormat.KEY_FRAME_RATE, config.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            setInteger(MediaFormat.KEY_PRIORITY, 0) // realtime
            setInteger(MediaFormat.KEY_PREPEND_HEADER_TO_SYNC_FRAMES, 1)
            // The display may refresh at 60 to 120 Hz; KEY_FRAME_RATE is only a hint for Surface input.
            setFloat(KEY_MAX_FPS_TO_ENCODER, config.fps.toFloat())
            // A still screen produces no new frames.
            setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 1_000_000L / config.fps * 3)
        }

    private inner class Output : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit // input is the Surface

        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
            if (released) return
            try {
                val info = codec.codecInfo
                dump?.text("${info.name}: $format")
                onInfo(
                    EncoderInfo(
                        name = info.name,
                        hardware = info.isHardwareAccelerated,
                        width = format.getInteger(MediaFormat.KEY_WIDTH, config.width),
                        height = format.getInteger(MediaFormat.KEY_HEIGHT, config.height),
                        targetBitrate = targetBitrate,
                        codec = config.codec,
                    ),
                )
            } catch (e: IllegalStateException) {
                onError("Video encoder failed: ${e.message}")
            }
        }

        override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
            if (released) return
            try {
                val buffer = codec.getOutputBuffer(index) ?: return
                buffer.position(info.offset).limit(info.offset + info.size)
                val data = ByteArray(info.size).also { buffer.get(it) }
                codec.releaseOutputBuffer(index, false)
                dump?.buffer(data, info.presentationTimeUs, info.flags)
                units.add(
                    data,
                    info.presentationTimeUs,
                    codecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0,
                    keyframe = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0,
                    partial = info.flags and MediaCodec.BUFFER_FLAG_PARTIAL_FRAME != 0,
                )
                handler.removeCallbacks(flush)
                if (units.pending) handler.postDelayed(flush, flushDelayMs)
            } catch (e: IllegalStateException) {
                onError("Video encoder failed: ${e.message}")
            }
        }

        override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
            if (!released) onError("Video encoder failed: ${e.diagnosticInfo}")
        }
    }

    private companion object {
        // MediaFormat.KEY_MAX_FPS_TO_ENCODER as a literal; codecs that do not know it ignore it.
        const val KEY_MAX_FPS_TO_ENCODER = "max-fps-to-encoder"
    }
}
