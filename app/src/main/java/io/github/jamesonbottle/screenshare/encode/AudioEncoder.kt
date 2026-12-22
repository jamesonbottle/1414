package io.github.jamesonbottle.screenshare.encode

import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat

// PCM from an AudioRecord → AAC-LC frames with ADTS headers, or bare Opus packets. One thread reads, encodes and frees both.
// ptsUs counts from originUs on the CLOCK_MONOTONIC clock, the one the video timestamps use.
// Takes ownership of the record. onFrame and onError run on the encoder thread.
class AudioEncoder(
    private val record: AudioRecord,
    private val config: AudioConfig,
    private val originUs: Long,
    private val onFrame: (ptsUs: Long, frame: ByteArray) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val chunkBytes = config.codec.samplesPerPacket * BYTES_PER_FRAME // one packet

    private val codec = try {
        MediaCodec.createEncoderByType(config.codec.mime)
    } catch (e: Exception) {
        record.release()
        throw e
    }
    @Volatile private var stopping = false
    private val thread = Thread(::run, "AudioEncoder")

    init {
        try {
            val format = MediaFormat.createAudioFormat(config.codec.mime, config.sampleRate, config.channels).apply {
                if (config.codec == AudioCodec.AAC) {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                }
                setInteger(MediaFormat.KEY_BIT_RATE, config.bitrate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, chunkBytes)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        } catch (e: Exception) {
            codec.release()
            record.release()
            throw e
        }
    }

    fun start() = thread.start()

    // Safe to call twice. Never started: frees at once. Otherwise the thread frees on its way out.
    fun release() {
        if (stopping) return
        stopping = true
        if (thread.state == Thread.State.NEW) {
            codec.release()
            record.release()
        }
    }

    private fun run() {
        try {
            codec.start()
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "recording did not start" }
            val chunk = ByteArray(chunkBytes)
            val info = MediaCodec.BufferInfo()
            var framesRead = 0L
            while (!stopping) {
                val read = record.read(chunk, 0, chunk.size)
                check(read >= 0) { "read error $read" }
                if (read == 0) continue
                queue(chunk, read, captureUs(framesRead, read / BYTES_PER_FRAME) - originUs)
                framesRead += read / BYTES_PER_FRAME
                drain(info)
            }
        } catch (e: Exception) {
            if (!stopping) onError("Audio encoder failed: ${e.message}")
        } finally {
            runCatching { record.stop() }
            record.release()
            runCatching { codec.stop() }
            codec.release()
        }
    }

    // When the chunk's first frame was captured.
    private fun captureUs(firstFrame: Long, frames: Int): Long {
        val stamp = AudioTimestamp()
        return if (record.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS) {
            stamp.nanoTime / 1000 + (firstFrame - stamp.framePosition) * 1_000_000 / config.sampleRate
        } else {
            System.nanoTime() / 1000 - frames * 1_000_000L / config.sampleRate
        }
    }

    // A chunk the codec has no room for is dropped; the timestamps keep the rest in place.
    private fun queue(chunk: ByteArray, size: Int, ptsUs: Long) {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return
        val buffer = checkNotNull(codec.getInputBuffer(index))
        buffer.clear()
        buffer.put(chunk, 0, size)
        codec.queueInputBuffer(index, 0, size, maxOf(0, ptsUs), 0)
    }

    private fun drain(info: MediaCodec.BufferInfo) {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 0)
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) return
            if (index < 0) continue // format or buffer set changed
            val buffer = checkNotNull(codec.getOutputBuffer(index))
            buffer.position(info.offset).limit(info.offset + info.size)
            val data = ByteArray(info.size).also { buffer.get(it) }
            codec.releaseOutputBuffer(index, false)
            // The codec config is not sent: ADTS headers carry AAC's, and Opus packets need none.
            if (data.isNotEmpty() && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                val packet = if (config.codec == AudioCodec.AAC) Adts.wrap(data) else data
                onFrame(maxOf(0, info.presentationTimeUs), packet)
            }
        }
    }

    private companion object {
        const val BYTES_PER_FRAME = 4 // 16-bit stereo
        const val TIMEOUT_US = 10_000L
    }
}
