package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.AudioFilterSettings
import com.example.data.SfxType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

data class PlaybackTelemetry(
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val vuLevel: Float = 0f,
    val currentTimeMs: Long = 0L,
    val totalTimeMs: Long = 0L,
)

/**
 * Real-time streaming AudioTrack engine that runs the dry mix through DspEffectChain
 * block-by-block so users hear Reverb, Pitch Shift, Echo, Tone Filter, Drive, Bass,
 * and Flanger updates immediately while playing or looping their DJ drop.
 */
class RealtimeAudioEngine(
    private val sampleRate: Int = AudioConstants.SAMPLE_RATE,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dspChain = DspEffectChain(sampleRate)
    private val liveSettings = AtomicReference(AudioFilterSettings())
    private val seekSampleRequest = AtomicInteger(-1)

    @Volatile
    private var loopEnabled = true

    @Volatile
    private var currentMix: FloatArray = FloatArray(0)

    private var playJob: Job? = null
    private var sfxJob: Job? = null

    private val _telemetry = MutableStateFlow(PlaybackTelemetry())
    val telemetry: StateFlow<PlaybackTelemetry> = _telemetry.asStateFlow()

    fun updateFilterSettings(settings: AudioFilterSettings) {
        liveSettings.set(settings)
    }

    fun setLoopEnabled(enabled: Boolean) {
        loopEnabled = enabled
    }

    fun setMix(samples: FloatArray) {
        currentMix = samples
        val totalMs = ((samples.size.toLong() * 1000L) / sampleRate)
        _telemetry.value = _telemetry.value.copy(
            totalTimeMs = totalMs,
            progress = 0f,
            currentTimeMs = 0L,
        )
    }

    fun seekTo(progress: Float) {
        val mix = currentMix
        if (mix.isEmpty()) return
        val target = (progress.coerceIn(0f, 1f) * mix.size).toInt().coerceIn(0, mix.size - 1)
        seekSampleRequest.set(target)
    }

    fun togglePlay() {
        if (_telemetry.value.isPlaying) {
            stop()
        } else {
            play()
        }
    }

    fun play() {
        val mix = currentMix
        if (mix.isEmpty()) return
        stop()

        playJob = scope.launch {
            val chunkFrames = 1024
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(chunkFrames * 4)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val floatOut = FloatArray(chunkFrames)
            val pcmOut = ShortArray(chunkFrames)
            dspChain.reset()

            var cursor = 0
            val initialTailFrames = (liveSettings.get().tailDurationSeconds() * sampleRate).toInt()
            var tailRemaining = initialTailFrames
            var inTail = false

            try {
                track.play()
                val totalMs = (mix.size.toLong() * 1000L) / sampleRate
                _telemetry.value = PlaybackTelemetry(
                    isPlaying = true,
                    progress = 0f,
                    vuLevel = 0f,
                    currentTimeMs = 0L,
                    totalTimeMs = totalMs,
                )

                while (isActive) {
                    val activeMix = currentMix
                    if (activeMix.isEmpty()) break

                    val requestedSeek = seekSampleRequest.getAndSet(-1)
                    if (requestedSeek >= 0) {
                        cursor = requestedSeek.coerceIn(0, activeMix.size - 1)
                        inTail = false
                        tailRemaining = (liveSettings.get().tailDurationSeconds() * sampleRate).toInt()
                        dspChain.reset()
                    }

                    val settings = liveSettings.get()
                    val framesToProcess = chunkFrames

                    if (!inTail && cursor >= activeMix.size) {
                        inTail = true
                        tailRemaining = (settings.tailDurationSeconds() * sampleRate).toInt()
                    }

                    if (inTail) {
                        // Process silence through DSP so echo & reverb tails ring out naturally!
                        dspChain.processBlock(EMPTY_SILENCE, 0, floatOut, framesToProcess, settings)
                        tailRemaining -= framesToProcess
                        if (tailRemaining <= 0) {
                            if (loopEnabled) {
                                cursor = 0
                                inTail = false
                                continue
                            } else {
                                break
                            }
                        }
                    } else {
                        dspChain.processBlock(activeMix, cursor, floatOut, framesToProcess, settings)
                        cursor += framesToProcess
                    }

                    var peak = 0f
                    for (i in 0 until framesToProcess) {
                        val s = floatOut[i].coerceIn(-1f, 1f)
                        val a = abs(s)
                        if (a > peak) peak = a
                        pcmOut[i] = (s * 32767f).toInt().toShort()
                    }

                    val written = track.write(pcmOut, 0, framesToProcess)
                    if (written < 0) break

                    val progress = (cursor.toFloat() / activeMix.size.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val curMs = (cursor.toLong() * 1000L) / sampleRate
                    val total = (activeMix.size.toLong() * 1000L) / sampleRate
                    val smoothedVu = (_telemetry.value.vuLevel * 0.55f + peak * 0.45f).coerceIn(0f, 1f)

                    _telemetry.value = PlaybackTelemetry(
                        isPlaying = true,
                        progress = progress,
                        vuLevel = smoothedVu,
                        currentTimeMs = curMs.coerceAtMost(total),
                        totalTimeMs = total,
                    )
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                }
                track.release()
                val total = (currentMix.size.toLong() * 1000L) / sampleRate
                _telemetry.value = PlaybackTelemetry(
                    isPlaying = false,
                    progress = 0f,
                    vuLevel = 0f,
                    currentTimeMs = 0L,
                    totalTimeMs = total,
                )
            }
        }
    }

    fun auditionSfx(type: SfxType, gain: Float = 0.8f) {
        sfxJob?.cancel()
        sfxJob = scope.launch {
            val samples = SfxSynthesizer.getSfx(type, sampleRate)
            if (samples.isEmpty()) return@launch
            val pcm = ShortArray(samples.size) { i ->
                (samples[i] * gain.coerceIn(0.1f, 1f) * 32767f).toInt().coerceIn(-32767, 32767).toShort()
            }
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes((pcm.size * 2).coerceAtLeast(4096))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            }.getOrNull() ?: return@launch

            try {
                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = ((samples.size.toLong() * 1000L) / sampleRate) + 120L
                kotlinx.coroutines.delay(durationMs)
            } finally {
                runCatching { track.stop() }
                track.release()
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        _telemetry.value = _telemetry.value.copy(isPlaying = false, vuLevel = 0f)
    }

    fun release() {
        stop()
        sfxJob?.cancel()
    }

    companion object {
        private val EMPTY_SILENCE = FloatArray(1024)
    }
}
