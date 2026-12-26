package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface

// Video from an input Surface, in the session's codec. After the constructor, every codec call happens on
// the encoder's own thread, so callbacks, keyframe requests and release cannot race. onAccessUnit and
// onError run there.
class ScreenEncoder(
    private val config: EncoderConfig,
    private val encoding: VideoEncoding,
    originUs: Long,
    onAccessUnit: (ptsUs: Long, accessUnit: ByteArray) -> Unit,
    private val onError: (String) -> Unit,
    private val onInfo: (EncoderInfo) -> Unit,
) {
    private val label = encoding.codec.label
    private val mime = encoding.codec.mime
    private val units = AccessUnits(originUs, encoding.codec, onAccessUnit)
    private var released = false // encoder thread only
    private var targetBitrate = config.bitrate // set in init, before any callback

    private val thread: HandlerThread
    private val handler: Handler
    private val codec: MediaCodec
    val surface: Surface

    init {
        val started = HandlerThread("ScreenEncoder").apply { start() }
        var created: MediaCodec? = null
        try {
            val encoder = encoding.encoderName?.let { MediaCodec.createByCodecName(it) }
                ?: MediaCodec.createEncoderByType(mime)
            created = encoder
            val callbacks = Handler(started.looper)
            encoder.setCallback(Output(), callbacks)
            val capabilities = encoder.codecInfo.getCapabilitiesForType(mime).videoCapabilities
            capabilities?.let { targetBitrate = it.bitrateRange.clamp(config.bitrate) }
            encoder.configure(format(), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = encoder.createInputSurface()
            codec = encoder
            handler = callbacks
            thread = started
        } catch (e: Exception) {
            // Creating can fail too; neither the codec nor the thread may stay behind.
            created?.release()
            started.quitSafely()
            val advice = if (encoding.codec == VideoCodec.HEVC) ". Choose H.264 and try again" else ""
            throw IllegalStateException(
                "The $label encoder refused ${config.width}x${config.height} at ${config.fps} fps$advice",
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
                onError("$label encoder failed: ${e.message}")
            }
        }
    }

    private fun format() =
        MediaFormat.createVideoFormat(mime, config.width, config.height).apply {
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
            // The PC decodes 8-bit Main only.
            if (encoding.codec == VideoCodec.HEVC) {
                setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain)
                setInteger(MediaFormat.KEY_LEVEL, HevcLevel.of(config.width, config.height, config.fps, targetBitrate))
            }
        }

    private inner class Output : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit // input is the Surface

        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
            if (released) return
            try {
                val info = codec.codecInfo
                onInfo(
                    EncoderInfo(
                        codec = encoding.codec,
                        name = info.name,
                        hardware = info.isHardwareAccelerated,
                        width = format.getInteger(MediaFormat.KEY_WIDTH, config.width),
                        height = format.getInteger(MediaFormat.KEY_HEIGHT, config.height),
                        targetBitrate = targetBitrate,
                    ),
                )
            } catch (e: IllegalStateException) {
                onError("$label encoder failed: ${e.message}")
            }
        }

        override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
            if (released) return
            try {
                val buffer = codec.getOutputBuffer(index) ?: return
                buffer.position(info.offset).limit(info.offset + info.size)
                val data = ByteArray(info.size).also { buffer.get(it) }
                codec.releaseOutputBuffer(index, false)
                units.add(
                    data,
                    info.presentationTimeUs,
                    codecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0,
                    keyframe = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0,
                )
            } catch (e: IllegalStateException) {
                onError("$label encoder failed: ${e.message}")
            }
        }

        override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
            if (!released) onError("$label encoder failed: ${e.diagnosticInfo}")
        }
    }

    private companion object {
        // MediaFormat.KEY_MAX_FPS_TO_ENCODER as a literal; codecs that do not know it ignore it.
        const val KEY_MAX_FPS_TO_ENCODER = "max-fps-to-encoder"
    }
}
