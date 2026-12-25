package io.github.jamesonbottle.screenshare.encode

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import java.io.IOException

// Finds the hardware encoder for a session's codec, size, rate and bitrate. Nothing is adjusted to make
// an encoder fit: either one takes the format as asked, or the error says which limit stopped it.
object EncoderSelection {
    // Blocking (it opens codecs): call off the main thread. IllegalStateException says why none will do.
    fun choose(config: EncoderConfig): ChosenEncoder {
        val codec = config.codec
        val encoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
            info.isEncoder && !info.isAlias && info.isHardwareAccelerated &&
                info.supportedTypes.any { it.equals(codec.mime, ignoreCase = true) }
        }
        check(encoders.isNotEmpty()) { "This phone has no hardware ${codec.label} encoder" }

        val refusals = mutableListOf<String>()
        for (info in encoders) {
            try {
                return attempt(info, config)
            } catch (e: IllegalStateException) {
                // Includes MediaCodec.CodecException.
                refusals += "${info.name}: ${e.message}"
            } catch (e: IllegalArgumentException) {
                refusals += "${info.name}: ${e.message}"
            } catch (e: IOException) {
                refusals += "${info.name}: ${e.message}"
            }
        }
        error("No ${codec.label} encoder can do this. ${refusals.joinToString("; ")}")
    }

    // The declared capabilities first, then a trial configure: only that shows the format is taken.
    private fun attempt(info: MediaCodecInfo, config: EncoderConfig): ChosenEncoder {
        val codec = config.codec
        val capabilities = info.getCapabilitiesForType(codec.mime)
        val video = checkNotNull(capabilities.videoCapabilities) { "no video capabilities" }
        check(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface in capabilities.colorFormats) { "no Surface input" }
        check(codec.profile == null || capabilities.profileLevels.any { it.profile == codec.profile }) {
            "no ${codec.label} Main profile"
        }
        val cbr = MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
        check(capabilities.encoderCapabilities?.isBitrateModeSupported(cbr) == true) { "no constant bitrate" }
        check(video.areSizeAndRateSupported(config.width, config.height, config.fps.toDouble())) {
            "cannot encode ${config.width}x${config.height} at ${config.fps} fps"
        }
        check(video.bitrateRange.contains(config.bitrate)) {
            "bitrate ${config.bitrate / 1e6} Mbit/s is outside ${video.bitrateRange.lower / 1e6} to " +
                "${video.bitrateRange.upper / 1e6} Mbit/s"
        }
        val advertised = capabilities.profileLevels.map { ProfileLevel(it.profile, it.level) }
        val chosen = ChosenEncoder(info.name, config, codec.level(config, advertised))

        val trial = MediaCodec.createByCodecName(chosen.name)
        try {
            trial.configure(chosen.format(), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            trial.createInputSurface().release()
        } finally {
            trial.release()
        }
        return chosen
    }
}
