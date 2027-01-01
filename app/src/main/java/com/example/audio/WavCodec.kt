package com.example.audio

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

object AudioConstants {
    const val SAMPLE_RATE = 44100
    const val MAX_WAVEFORM_BARS = 72
}

object WavCodec {

    fun writeMonoWav(file: File, samples: FloatArray, sampleRate: Int = AudioConstants.SAMPLE_RATE) {
        file.parentFile?.mkdirs()
        val dataSize = samples.size * 2
        val header = ByteBuffer.allocate(44).apply {
            order(ByteOrder.LITTLE_ENDIAN)
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // AudioFormat = PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // ByteRate
            putShort(2) // BlockAlign
            putShort(16) // BitsPerSample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        BufferedOutputStream(FileOutputStream(file), 16 * 1024).use { out ->
            out.write(header)
            val pcmBytes = ByteArray(4096)
            var idx = 0
            while (idx < samples.size) {
                val count = min(pcmBytes.size / 2, samples.size - idx)
                for (i in 0 until count) {
                    val s = samples[idx + i].coerceIn(-1f, 1f)
                    val v = (s * 32767f).toInt().toShort()
                    pcmBytes[i * 2] = (v.toInt() and 0xFF).toByte()
                    pcmBytes[i * 2 + 1] = ((v.toInt() shr 8) and 0xFF).toByte()
                }
                out.write(pcmBytes, 0, count * 2)
                idx += count
            }
            out.flush()
        }
    }

    fun readWavToMonoFloat(file: File, targetSampleRate: Int = AudioConstants.SAMPLE_RATE): FloatArray {
        val bytes = file.readBytes()
        if (bytes.size < 44) return FloatArray(0)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes.sliceArray(0 until 4).toString(Charsets.US_ASCII) != "RIFF") return FloatArray(0)

        var pos = 12
        var audioFormat = 1
        var numChannels = 1
        var sampleRate = targetSampleRate
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = buf.getInt(pos + 4)
            val payloadPos = pos + 8
            if (chunkId == "fmt " && payloadPos + 16 <= bytes.size) {
                audioFormat = buf.getShort(payloadPos).toInt() and 0xFFFF
                numChannels = (buf.getShort(payloadPos + 2).toInt() and 0xFFFF).coerceAtLeast(1)
                sampleRate = buf.getInt(payloadPos + 4).coerceAtLeast(8000)
                bitsPerSample = (buf.getShort(payloadPos + 14).toInt() and 0xFFFF).coerceAtLeast(8)
            } else if (chunkId == "data") {
                dataOffset = payloadPos
                dataSize = chunkSize.coerceAtMost((bytes.size - payloadPos).coerceAtLeast(0))
                break
            }
            val paddedSize = chunkSize + (chunkSize and 1)
            pos = payloadPos + paddedSize
        }

        if (dataOffset < 0 || dataSize <= 0) return FloatArray(0)

        val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
        val frameSize = bytesPerSample * numChannels
        val frameCount = dataSize / frameSize
        if (frameCount <= 0) return FloatArray(0)

        val mono = FloatArray(frameCount)
        for (i in 0 until frameCount) {
            val framePos = dataOffset + i * frameSize
            var sum = 0f
            for (ch in 0 until numChannels) {
                val samplePos = framePos + ch * bytesPerSample
                if (samplePos + bytesPerSample > bytes.size) break
                sum += when {
                    audioFormat == 3 && bitsPerSample == 32 -> buf.getFloat(samplePos)
                    bitsPerSample == 8 -> ((bytes[samplePos].toInt() and 0xFF) - 128) / 128f
                    bitsPerSample == 16 -> buf.getShort(samplePos) / 32768f
                    bitsPerSample == 24 -> {
                        val b0 = bytes[samplePos].toInt() and 0xFF
                        val b1 = bytes[samplePos + 1].toInt() and 0xFF
                        val b2 = bytes[samplePos + 2].toInt()
                        ((b2 shl 16) or (b1 shl 8) or b0) / 8388608f
                    }
                    bitsPerSample == 32 -> buf.getInt(samplePos) / 2147483648f
                    else -> 0f
                }
            }
            mono[i] = (sum / numChannels).coerceIn(-1f, 1f)
        }

        return if (sampleRate == targetSampleRate) {
            mono
        } else {
            resampleLinear(mono, sampleRate, targetSampleRate)
        }
    }

    fun resampleLinear(input: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (input.isEmpty() || fromRate == toRate || fromRate <= 0) return input
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLen = (input.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        val maxIdx = input.size - 1
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx = srcPos.toInt()
            val frac = (srcPos - idx).toFloat()
            val s0 = input[idx.coerceIn(0, maxIdx)]
            val s1 = input[(idx + 1).coerceIn(0, maxIdx)]
            out[i] = s0 + (s1 - s0) * frac
        }
        return out
    }

    fun normalizePeak(samples: FloatArray, targetPeak: Float = 0.91f): FloatArray {
        if (samples.isEmpty()) return samples
        var peak = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        if (peak < 1e-4f) return samples
        val gain = (targetPeak / peak).coerceAtMost(6.0f)
        return FloatArray(samples.size) { (samples[it] * gain).coerceIn(-0.99f, 0.99f) }
    }

    fun trimSilence(samples: FloatArray, threshold: Float = 0.012f, sampleRate: Int = AudioConstants.SAMPLE_RATE): FloatArray {
        if (samples.isEmpty()) return samples
        val pad = (sampleRate * 0.04f).toInt()
        var start = 0
        while (start < samples.size && abs(samples[start]) < threshold) start++
        var end = samples.size - 1
        while (end > start && abs(samples[end]) < threshold) end--
        if (start >= end) return samples
        val s = (start - pad).coerceAtLeast(0)
        val e = (end + pad).coerceAtMost(samples.size - 1)
        return samples.copyOfRange(s, e + 1)
    }

    fun computeWaveformBars(samples: FloatArray, barCount: Int = AudioConstants.MAX_WAVEFORM_BARS): List<Float> {
        if (samples.isEmpty() || barCount <= 0) return List(barCount) { 0.08f }
        val step = (samples.size.toFloat() / barCount).coerceAtLeast(1f)
        val raw = FloatArray(barCount)
        var maxPeak = 0.001f
        for (b in 0 until barCount) {
            val start = (b * step).toInt().coerceIn(0, samples.size - 1)
            val end = ((b + 1) * step).toInt().coerceIn(start + 1, samples.size)
            var peak = 0f
            val stride = ((end - start) / 64).coerceAtLeast(1)
            var i = start
            while (i < end) {
                val a = abs(samples[i])
                if (a > peak) peak = a
                i += stride
            }
            raw[b] = peak
            if (peak > maxPeak) maxPeak = peak
        }
        return List(barCount) { i -> (raw[i] / maxPeak).coerceIn(0.06f, 1.0f) }
    }
}
