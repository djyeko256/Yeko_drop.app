package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder

data class DecodedAudioClip(
    val displayName: String,
    val samples: FloatArray,
    val durationMs: Long,
)

/**
 * Decodes user-selected audio files (MP3, M4A, AAC, WAV, OGG) via Android MediaExtractor
 * + MediaCodec into normalized 44.1 kHz mono float PCM so any custom voice can enter the FX rack.
 */
object MediaDecoder {

    suspend fun decodeUri(
        context: Context,
        uri: Uri,
        maxSeconds: Float = 25f,
        targetSampleRate: Int = AudioConstants.SAMPLE_RATE,
    ): Result<DecodedAudioClip> = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(context, uri)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) {
                return@withContext Result.failure(IllegalArgumentException("No audio track found in selected file."))
            }

            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            var srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val maxSrcSamples = (maxSeconds * srcRate).toInt()
            val monoList = FloatArrayList(minOf(maxSrcSamples, srcRate * 8))
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone && monoList.size < maxSrcSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val remaining = shortBuf.remaining()
                        val frames = remaining / srcChannels
                        for (f in 0 until frames) {
                            if (monoList.size >= maxSrcSamples) break
                            var sum = 0f
                            for (c in 0 until srcChannels) {
                                sum += shortBuf.get() / 32768f
                            }
                            monoList.add((sum / srcChannels).coerceIn(-1f, 1f))
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val newFmt = codec.outputFormat
                    if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        srcRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        srcChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                }
            }

            val raw = monoList.toArray()
            if (raw.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Could not decode audio clip."))
            }
            val resampled = WavCodec.resampleLinear(raw, srcRate, targetSampleRate)
            val norm = WavCodec.normalizePeak(resampled, 0.90f)
            val durMs = (norm.size.toLong() * 1000L) / targetSampleRate
            Result.success(DecodedAudioClip(displayName, norm, durMs))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.substringBeforeLast('.') ?: "Custom Voice"
    }

    private class FloatArrayList(initialCapacity: Int = 4096) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(256))
        var size = 0
            private set

        fun add(value: Float) {
            if (size >= data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = value
        }

        fun toArray(): FloatArray = data.copyOf(size)
    }
}
