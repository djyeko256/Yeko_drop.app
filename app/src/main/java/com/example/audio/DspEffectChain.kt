package com.example.audio

import com.example.data.AudioFilterSettings
import com.example.data.ToneFilterMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Stateful, real-time-safe custom audio filter rack running at 44.1 kHz mono.
 * Supports live lock-free parameter tweaks during playback and offline rendering with tail.
 *
 * Signal flow:
 * Input -> Pitch Shift -> Overdrive/Saturation -> Bass Boost (Low-Shelf) ->
 * Tone Filter (LPF/HPF/Radio BPF) -> Flanger -> Echo/Delay -> Reverb (Freeverb) -> Limiter
 */
class DspEffectChain(private val sampleRate: Int = AudioConstants.SAMPLE_RATE) {

    // --- 1. Granular Dual-Head Pitch Shifter (zero allocation, live adjustable) ---
    private val pitchBufSize = 4096 // power of 2
    private val pitchBufMask = pitchBufSize - 1
    private val pitchBuf = FloatArray(pitchBufSize)
    private var pitchWriteIdx = 0
    private var pitchPhase = 0.0
    private val grainSize = 2048.0 // ~46ms at 44.1 kHz, sweet spot for punchy DJ voice

    // --- 2. Low-Shelf Bass Boost Biquad ---
    private val bassShelf = BiquadFilter()
    private var lastBassDb = -999f

    // --- 3. Tone Filter Biquad (LPF / HPF / Band-Pass Radio) ---
    private val toneFilter = BiquadFilter()
    private var lastFilterMode: ToneFilterMode? = null
    private var lastCutoffHz = -999f
    private var lastResonance = -999f

    // --- 4. Flanger ---
    private val flangerBufSize = 1024
    private val flangerMask = flangerBufSize - 1
    private val flangerBuf = FloatArray(flangerBufSize)
    private var flangerWriteIdx = 0
    private var flangerPhase = 0.0

    // --- 5. Echo / Delay ---
    private val delayBufSize = (sampleRate * 0.9f).toInt().coerceAtLeast(4096)
    private val delayBuf = FloatArray(delayBufSize)
    private var delayWriteIdx = 0
    private var delayLpState = 0f

    // --- 6. Freeverb-inspired Mono Reverb (4 parallel comb + 2 series allpass) ---
    private val combDelaysBase = intArrayOf(1116, 1277, 1422, 1617)
    private val allpassDelaysBase = intArrayOf(556, 441)
    private val scale = sampleRate / 44100f
    private val combs = combDelaysBase.map { CombFilter((it * scale).toInt().coerceAtLeast(64)) }
    private val allpasses = allpassDelaysBase.map { AllpassFilter((it * scale).toInt().coerceAtLeast(32)) }

    fun reset() {
        pitchBuf.fill(0f)
        pitchWriteIdx = 0
        pitchPhase = 0.0
        bassShelf.reset()
        lastBassDb = -999f
        toneFilter.reset()
        lastFilterMode = null
        lastCutoffHz = -999f
        lastResonance = -999f
        flangerBuf.fill(0f)
        flangerWriteIdx = 0
        flangerPhase = 0.0
        delayBuf.fill(0f)
        delayWriteIdx = 0
        delayLpState = 0f
        combs.forEach { it.reset() }
        allpasses.forEach { it.reset() }
    }

    fun processBlock(
        input: FloatArray,
        inputOffset: Int,
        output: FloatArray,
        frameCount: Int,
        settings: AudioFilterSettings,
    ) {
        if (settings.bypass) {
            for (i in 0 until frameCount) {
                val idx = inputOffset + i
                output[i] = if (idx < input.size) input[idx].coerceIn(-1f, 1f) else 0f
            }
            return
        }

        // Update filter coefficients only when changed
        if (settings.driveEnabled && settings.bassBoostDb >= 0.2f) {
            if (abs(settings.bassBoostDb - lastBassDb) > 0.05f) {
                bassShelf.configureLowShelf(sampleRate.toFloat(), 145f, settings.bassBoostDb)
                lastBassDb = settings.bassBoostDb
            }
        }
        if (settings.toneFilterEnabled) {
            if (settings.toneFilterMode != lastFilterMode ||
                abs(settings.toneCutoffHz - lastCutoffHz) > 1f ||
                abs(settings.toneResonance - lastResonance) > 0.05f
            ) {
                toneFilter.configure(
                    mode = settings.toneFilterMode,
                    sampleRate = sampleRate.toFloat(),
                    freqHz = settings.toneCutoffHz,
                    q = settings.toneResonance,
                )
                lastFilterMode = settings.toneFilterMode
                lastCutoffHz = settings.toneCutoffHz
                lastResonance = settings.toneResonance
            }
        }

        val doPitch = settings.pitchEnabled && abs(settings.pitchSemitones) >= 0.08f
        val pitchRatio = if (doPitch) 2.0.pow(settings.pitchSemitones / 12.0) else 1.0
        val pitchPhaseInc = (1.0 - pitchRatio) / grainSize

        val doDrive = settings.driveEnabled && settings.driveAmount >= 0.02f
        val driveGain = 1f + settings.driveAmount * 6.5f
        val driveNorm = if (doDrive) tanh(driveGain.toDouble()).toFloat().coerceAtLeast(0.1f) else 1f
        val doBass = settings.driveEnabled && settings.bassBoostDb >= 0.2f

        val doTone = settings.toneFilterEnabled

        val doFlanger = settings.flangerEnabled && settings.flangerWet >= 0.02f
        val flangerInc = (2.0 * PI * settings.flangerRateHz.coerceIn(0.05f, 8f)) / sampleRate

        val doEcho = settings.echoEnabled && settings.echoWet >= 0.02f
        val delaySamples = (settings.echoDelayMs.coerceIn(50f, 750f) * sampleRate / 1000f)
            .coerceIn(1f, (delayBufSize - 2).toFloat())
        val echoFb = settings.echoFeedback.coerceIn(0f, 0.86f)
        val echoWet = settings.echoWet.coerceIn(0f, 1f)

        val doReverb = settings.reverbEnabled && settings.reverbWet >= 0.02f
        val roomFeedback = (0.48f + settings.reverbRoomSize.coerceIn(0f, 1f) * 0.44f).coerceIn(0.2f, 0.94f)
        val damp = settings.reverbDamping.coerceIn(0.02f, 0.92f)
        val revWet = settings.reverbWet.coerceIn(0f, 1f)

        for (i in 0 until frameCount) {
            val idx = inputOffset + i
            var s = if (idx in input.indices) input[idx] else 0f

            // 1. Pitch Shift (dual overlapping Hann grains)
            if (doPitch) {
                pitchBuf[pitchWriteIdx] = s
                pitchPhase += pitchPhaseInc
                if (pitchPhase >= 1.0) pitchPhase -= 1.0
                if (pitchPhase < 0.0) pitchPhase += 1.0

                val p1 = pitchPhase
                val p2 = if (p1 >= 0.5) p1 - 0.5 else p1 + 0.5
                val d1 = p1 * grainSize
                val d2 = p2 * grainSize
                val w1 = 0.5 * (1.0 - cos(2.0 * PI * p1))
                val w2 = 0.5 * (1.0 - cos(2.0 * PI * p2))
                s = (readCircularLinear(pitchBuf, pitchWriteIdx, d1, pitchBufMask) * w1 +
                    readCircularLinear(pitchBuf, pitchWriteIdx, d2, pitchBufMask) * w2).toFloat()
                pitchWriteIdx = (pitchWriteIdx + 1) and pitchBufMask
            }

            // 2. Drive / Soft-Clip Overdrive
            if (doDrive) {
                val wet = tanh((s * driveGain).toDouble()).toFloat() / driveNorm
                s = s * (1f - settings.driveAmount * 0.7f) + wet * (settings.driveAmount * 0.7f + 0.25f)
            }

            // 3. Low-Shelf Bass Boost
            if (doBass) {
                s = bassShelf.process(s)
            }

            // 4. Custom Tone Filter (LPF / HPF / Band-Pass Radio)
            if (doTone) {
                s = toneFilter.process(s)
            }

            // 5. Flanger Sweep
            if (doFlanger) {
                val modDelay = (0.0028 + 0.0022 * sin(flangerPhase)) * sampleRate
                flangerPhase += flangerInc
                if (flangerPhase > 2.0 * PI) flangerPhase -= 2.0 * PI
                val delayed = readCircularLinear(flangerBuf, flangerWriteIdx, modDelay, flangerMask)
                flangerBuf[flangerWriteIdx] = (s + delayed * 0.48f).coerceIn(-2f, 2f)
                flangerWriteIdx = (flangerWriteIdx + 1) and flangerMask
                s = s * (1f - settings.flangerWet * 0.5f) + delayed * settings.flangerWet * 0.85f
            }

            // 6. Echo / Delay with damped feedback
            if (doEcho) {
                var readPos = delayWriteIdx - delaySamples
                if (readPos < 0f) readPos += delayBufSize
                val i0 = readPos.toInt()
                val i1 = (i0 + 1) % delayBufSize
                val frac = readPos - i0
                val delayed = delayBuf[i0] + (delayBuf[i1] - delayBuf[i0]) * frac
                // Gentle low-pass on echo repeats for warm analog feel
                delayLpState += (delayed - delayLpState) * 0.45f
                delayBuf[delayWriteIdx] = (s + delayLpState * echoFb).coerceIn(-2f, 2f)
                delayWriteIdx = (delayWriteIdx + 1) % delayBufSize
                s += delayed * echoWet * 0.88f
            }

            // 7. Freeverb-style Reverb
            if (doReverb) {
                val revInput = s * 0.28f
                var combSum = 0f
                for (c in combs) {
                    combSum += c.process(revInput, roomFeedback, damp)
                }
                var revOut = combSum * 0.5f
                for (ap in allpasses) {
                    revOut = ap.process(revOut)
                }
                s = s * (1f - revWet * 0.35f) + revOut * revWet * 1.45f
            }

            // 8. Soft Master Limiter
            output[i] = softLimit(s)
        }
    }

    fun processOffline(input: FloatArray, settings: AudioFilterSettings): FloatArray {
        reset()
        val tailSamples = (settings.tailDurationSeconds() * sampleRate).toInt().coerceAtLeast(0)
        val totalLen = input.size + tailSamples
        val output = FloatArray(totalLen)
        val chunk = 1024
        val tempOut = FloatArray(chunk)
        var pos = 0
        while (pos < totalLen) {
            val count = minOf(chunk, totalLen - pos)
            processBlock(input, pos, tempOut, count, settings)
            System.arraycopy(tempOut, 0, output, pos, count)
            pos += count
        }
        return if (settings.normalizeOutput) {
            WavCodec.normalizePeak(output, 0.92f)
        } else {
            output
        }
    }

    private fun readCircularLinear(buf: FloatArray, writeIdx: Int, delay: Double, mask: Int): Float {
        val pos = writeIdx - delay
        val i0 = kotlin.math.floor(pos).toInt()
        val frac = (pos - i0).toFloat()
        val s0 = buf[i0 and mask]
        val s1 = buf[(i0 + 1) and mask]
        return s0 + (s1 - s0) * frac
    }

    private fun softLimit(x: Float): Float {
        return when {
            x > 0.92f -> 0.92f + 0.07f * tanh(((x - 0.92f) * 8f).toDouble()).toFloat()
            x < -0.92f -> -0.92f + 0.07f * tanh(((x + 0.92f) * 8f).toDouble()).toFloat()
            else -> x
        }
    }

    private class CombFilter(size: Int) {
        private val buffer = FloatArray(size)
        private var idx = 0
        private var filterStore = 0f

        fun reset() {
            buffer.fill(0f)
            idx = 0
            filterStore = 0f
        }

        fun process(input: Float, feedback: Float, damp: Float): Float {
            val out = buffer[idx]
            filterStore = out * (1f - damp) + filterStore * damp
            buffer[idx] = input + filterStore * feedback
            idx++
            if (idx >= buffer.size) idx = 0
            return out
        }
    }

    private class AllpassFilter(size: Int) {
        private val buffer = FloatArray(size)
        private var idx = 0

        fun reset() {
            buffer.fill(0f)
            idx = 0
        }

        fun process(input: Float): Float {
            val bufOut = buffer[idx]
            val out = -input + bufOut
            buffer[idx] = input + bufOut * 0.5f
            idx++
            if (idx >= buffer.size) idx = 0
            return out
        }
    }

    private class BiquadFilter {
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f
        private var z1 = 0f
        private var z2 = 0f

        fun reset() {
            z1 = 0f
            z2 = 0f
        }

        fun configure(mode: ToneFilterMode, sampleRate: Float, freqHz: Float, q: Float) {
            val f = freqHz.coerceIn(80f, sampleRate * 0.45f)
            val safeQ = q.coerceIn(0.4f, 10f)
            val omega = 2.0 * PI * f / sampleRate
            val sn = sin(omega)
            val cs = cos(omega)
            val alpha = sn / (2.0 * safeQ)
            val a0: Double

            when (mode) {
                ToneFilterMode.LOW_PASS -> {
                    a0 = 1.0 + alpha
                    b0 = (((1.0 - cs) / 2.0) / a0).toFloat()
                    b1 = ((1.0 - cs) / a0).toFloat()
                    b2 = b0
                    a1 = ((-2.0 * cs) / a0).toFloat()
                    a2 = ((1.0 - alpha) / a0).toFloat()
                }
                ToneFilterMode.HIGH_PASS -> {
                    a0 = 1.0 + alpha
                    b0 = (((1.0 + cs) / 2.0) / a0).toFloat()
                    b1 = (-(1.0 + cs) / a0).toFloat()
                    b2 = b0
                    a1 = ((-2.0 * cs) / a0).toFloat()
                    a2 = ((1.0 - alpha) / a0).toFloat()
                }
                ToneFilterMode.BAND_PASS_RADIO -> {
                    a0 = 1.0 + alpha
                    // Boosted band-pass for punchy DJ megaphone/radio presence
                    val gainBoost = 1.35
                    b0 = ((alpha * gainBoost) / a0).toFloat()
                    b1 = 0f
                    b2 = ((-alpha * gainBoost) / a0).toFloat()
                    a1 = ((-2.0 * cs) / a0).toFloat()
                    a2 = ((1.0 - alpha) / a0).toFloat()
                }
            }
        }

        fun configureLowShelf(sampleRate: Float, freqHz: Float, gainDb: Float) {
            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * freqHz / sampleRate
            val sn = sin(omega)
            val cs = cos(omega)
            val alpha = sn / 2.0 * sqrt(2.0)
            val beta = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cs + beta
            b0 = ((a * ((a + 1.0) - (a - 1.0) * cs + beta)) / a0).toFloat()
            b1 = ((2.0 * a * ((a - 1.0) - (a + 1.0) * cs)) / a0).toFloat()
            b2 = ((a * ((a + 1.0) - (a - 1.0) * cs - beta)) / a0).toFloat()
            a1 = ((-2.0 * ((a - 1.0) + (a + 1.0) * cs)) / a0).toFloat()
            a2 = (((a + 1.0) + (a - 1.0) * cs - beta) / a0).toFloat()
        }

        fun process(x: Float): Float {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }
}
