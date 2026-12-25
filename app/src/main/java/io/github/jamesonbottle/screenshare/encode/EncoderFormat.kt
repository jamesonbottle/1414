package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodecInfo
import android.media.MediaFormat

// MediaFormat.KEY_MAX_FPS_TO_ENCODER as a literal; codecs that do not know it ignore it.
private const val KEY_MAX_FPS_TO_ENCODER = "max-fps-to-encoder"

// What an encoder is configured with, both for the trial before Hello and for the session.
// level: the one for the codec's profile, null = profile and level are left to the encoder.
fun encoderFormat(config: EncoderConfig, level: Int?): MediaFormat =
    MediaFormat.createVideoFormat(config.codec.mime, config.width, config.height).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, config.bitrate)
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
        val profile = config.codec.profile
        if (profile != null && level != null) {
            // Android requires the two to be set together.
            setInteger(MediaFormat.KEY_PROFILE, profile)
            setInteger(MediaFormat.KEY_LEVEL, level)
        }
    }
