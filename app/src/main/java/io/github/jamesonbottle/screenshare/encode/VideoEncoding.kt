package io.github.jamesonbottle.screenshare.encode

// What one session encodes with. encoderName = the exact MediaCodec to create; null = the platform's
// default for the codec.
data class VideoEncoding(val codec: VideoCodec, val encoderName: String? = null)
