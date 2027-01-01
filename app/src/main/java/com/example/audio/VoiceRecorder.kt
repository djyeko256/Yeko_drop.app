package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

data class RecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val level: Float = 0f,
    val hasTake: Boolean = false,
    val takeDurationMs: Long = 0L,
)

/**
 * Captures a custom user DJ voice drop using AudioRecord at 44.1 kHz mono PCM.
 * Caller must verify RECORD_AUDIO permission before calling startRecording().
 */
class VoiceRecorder(private val sampleRate: Int = AudioConstants.SAMPLE_RATE) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var recorder: AudioRecord? = null

    @Volatile
    private var stopFlag = false

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    @SuppressLint("MissingPermission")
    fun startRecording(maxDurationMs: Long = 20_000L, onComplete: (Result<FloatArray>) -> Unit) {
        if (_state.value.isRecording) return
        stopFlag = false

        job = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            val ar = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2,
                )
            }.getOrNull()

            if (ar == null || ar.state != AudioRecord.STATE_INITIALIZED) {
                ar?.release()
                onComplete(Result.failure(IllegalStateException("Could not open microphone.")))
                return@launch
            }

            recorder = ar
            val buffer = ShortArray(1024)
            val collected = ByteArrayOutputStream(sampleRate * 4)
            val byteBuf = ByteBuffer.allocate(buffer.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            val startMs = System.currentTimeMillis()

            try {
                ar.startRecording()
                _state.value = _state.value.copy(isRecording = true, elapsedMs = 0L, level = 0f)

                while (isActive && !stopFlag) {
                    val read = ar.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var peak = 0f
                        byteBuf.clear()
                        for (i in 0 until read) {
                            val s = buffer[i]
                            byteBuf.putShort(s)
                            val a = abs(s / 32768f)
                            if (a > peak) peak = a
                        }
                        collected.write(byteBuf.array(), 0, read * 2)
                        val elapsed = System.currentTimeMillis() - startMs
                        _state.value = _state.value.copy(
                            isRecording = true,
                            elapsedMs = elapsed,
                            level = (_state.value.level * 0.45f + peak * 0.55f).coerceIn(0f, 1f),
                        )
                        if (elapsed >= maxDurationMs) break
                    }
                }

                val rawBytes = collected.toByteArray()
                val sampleCount = rawBytes.size / 2
                if (sampleCount < sampleRate / 6) {
                    _state.value = _state.value.copy(isRecording = false, level = 0f)
                    onComplete(Result.failure(IllegalStateException("Recording was too short. Try speaking a bit longer.")))
                    return@launch
                }

                val sb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
                val floats = FloatArray(sampleCount) { sb.short / 32768f }
                val trimmed = WavCodec.trimSilence(floats, threshold = 0.015f, sampleRate = sampleRate)
                val norm = WavCodec.normalizePeak(trimmed, 0.90f)
                val durMs = (norm.size.toLong() * 1000L) / sampleRate

                _state.value = RecordingState(
                    isRecording = false,
                    elapsedMs = 0L,
                    level = 0f,
                    hasTake = true,
                    takeDurationMs = durMs,
                )
                onComplete(Result.success(norm))
            } catch (e: Exception) {
                _state.value = _state.value.copy(isRecording = false, level = 0f)
                onComplete(Result.failure(e))
            } finally {
                runCatching { ar.stop() }
                runCatching { ar.release() }
                recorder = null
            }
        }
    }

    fun stopRecording() {
        stopFlag = true
    }

    fun clearTake() {
        _state.value = RecordingState()
    }

    fun release() {
        stopFlag = true
        job?.cancel()
        runCatching { recorder?.release() }
        recorder = null
    }
}
