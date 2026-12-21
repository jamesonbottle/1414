package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface

// H.264 from an input Surface. onAccessUnit and onError run on the encoder's own thread.
class VideoEncoder(
    config: EncoderConfig,
    private val onAccessUnit: (ptsUs: Long, accessUnit: ByteArray) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val thread = HandlerThread("VideoEncoder").apply { start() }
    private val codec = MediaCodec.createEncoderByType(MIME)
    private var parameterSets = ByteArray(0)
    private var firstPtsUs = -1L

    @Volatile private var released = false

    val surface: Surface

    init {
        try {
            codec.setCallback(Output(), Handler(thread.looper))
            codec.configure(format(config), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
        } catch (e: Exception) {
            codec.release()
            thread.quitSafely()
            throw e
        }
    }

    fun start() = codec.start()

    fun requestKeyframe() {
        if (released) return
        // The codec may be released on another thread between the check and the call.
        runCatching {
            codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { codec.stop() }
        codec.release()
        surface.release()
        thread.quitSafely()
    }

    private fun format(config: EncoderConfig) =
        MediaFormat.createVideoFormat(MIME, config.width, config.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, config.bitrate)
            setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
            setInteger(MediaFormat.KEY_FRAME_RATE, config.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            setInteger(MediaFormat.KEY_PRIORITY, 0) // realtime
            setInteger(MediaFormat.KEY_PREPEND_HEADER_TO_SYNC_FRAMES, 1)
            // The display may refresh at 60 to 120 Hz and feeds every frame to the Surface; KEY_FRAME_RATE is
            // only a hint. Without a cap the PC gets 2 to 4 times too many frames and the bitrate is spread thin.
            setFloat(KEY_MAX_FPS_TO_ENCODER, config.fps.toFloat())
            // A still screen produces no new frames; repeat so keyframes keep coming.
            setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 1_000_000L / config.fps * 3)
        }

    private inner class Output : MediaCodec.Callback() {
        override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit // input is the Surface

        override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) = Unit

        override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
            if (released) return
            try {
                val buffer = codec.getOutputBuffer(index) ?: return
                buffer.position(info.offset).limit(info.offset + info.size)
                var data = ByteArray(info.size).also { buffer.get(it) }
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                    parameterSets = data
                    return
                }
                if (data.isEmpty()) return
                // Some encoders ignore KEY_PREPEND_HEADER_TO_SYNC_FRAMES; the PC needs SPS and PPS in-band.
                if (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0 && !hasSps(data)) {
                    data = parameterSets + data
                }
                if (firstPtsUs < 0) firstPtsUs = info.presentationTimeUs
                onAccessUnit(maxOf(0, info.presentationTimeUs - firstPtsUs), data)
            } catch (e: IllegalStateException) {
                if (!released) Log.w(TAG, "Encoder output failed", e)
            }
        }

        override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
            if (!released) onError("Video encoder failed: ${e.diagnosticInfo}")
        }
    }

    private fun hasSps(data: ByteArray): Boolean = (0..data.size - 4).any { i ->
        data[i] == 0.toByte() && data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte() &&
            data[i + 3].toInt() and 0x1F == 7
    }

    private companion object {
        const val TAG = "VideoEncoder"
        const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC

        // MediaFormat.KEY_MAX_FPS_TO_ENCODER; the literal keeps this building on any compileSdk and
        // codecs that do not know the key ignore it.
        const val KEY_MAX_FPS_TO_ENCODER = "max-fps-to-encoder"
    }
}
