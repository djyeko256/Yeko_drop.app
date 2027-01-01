package com.example.audio

import com.example.data.SfxType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Procedural DSP synthesizer producing punchy, club-ready DJ sound effects at 44.1 kHz
 * with zero external sample licensing issues or missing asset errors.
 */
object SfxSynthesizer {
    private val cache = ConcurrentHashMap<SfxType, FloatArray>()

    fun getSfx(type: SfxType, sampleRate: Int = AudioConstants.SAMPLE_RATE): FloatArray {
        if (sampleRate == AudioConstants.SAMPLE_RATE) {
            cache[type]?.let { return it }
        }
        val generated = when (type) {
            SfxType.AIRHORN -> synthAirhorn(sampleRate)
            SfxType.BASS_DROP -> synthBassDrop(sampleRate)
            SfxType.VINYL_SCRATCH -> synthVinylScratch(sampleRate)
            SfxType.SIREN_RISER -> synthSirenRiser(sampleRate)
            SfxType.LASER_ZAP -> synthLaserZap(sampleRate)
            SfxType.EXPLOSION -> synthExplosion(sampleRate)
            SfxType.REVERSE_CYMBAL -> synthReverseCymbal(sampleRate)
            SfxType.TAPE_STOP -> synthTapeStop(sampleRate)
            SfxType.SNARE_HIT -> synthImpactHit(sampleRate)
            SfxType.CROWD_ROAR -> synthCrowdRoar(sampleRate)
        }
        val normalized = WavCodec.normalizePeak(generated, 0.88f)
        if (sampleRate == AudioConstants.SAMPLE_RATE) {
            cache[type] = normalized
        }
        return normalized
    }

    private fun synthAirhorn(sr: Int): FloatArray {
        // Classic triple reggae/club airhorn blast
        val len = (1.15f * sr).toInt()
        val out = FloatArray(len)
        val freqs = doubleArrayOf(355.0, 448.0, 534.0, 712.0, 358.5)
        val phases = DoubleArray(freqs.size)
        val bursts = listOf(0.0f to 0.14f, 0.17f to 0.30f, 0.34f to 1.05f)
        val twoPi = 2.0 * PI

        for (i in 0 until len) {
            val t = i.toFloat() / sr
            var env = 0f
            for ((s, e) in bursts) {
                if (t in s..e) {
                    val attack = ((t - s) / 0.012f).coerceIn(0f, 1f)
                    val release = if (e > 0.5f) {
                        ((e - t) / 0.22f).coerceIn(0f, 1f)
                    } else {
                        ((e - t) / 0.025f).coerceIn(0f, 1f)
                    }
                    env = maxOf(env, attack * release)
                }
            }
            if (env <= 0f) continue
            val vib = 1.0 + 0.008 * sin(twoPi * 6.5 * t)
            var sum = 0.0
            for (k in freqs.indices) {
                phases[k] += twoPi * freqs[k] * vib / sr
                val p = phases[k]
                // Brassy odd/even harmonic saw blend
                val s = sin(p) + 0.65 * sin(2.0 * p) + 0.45 * sin(3.0 * p) + 0.25 * sin(4.0 * p)
                sum += s
            }
            out[i] = tanh(sum * 0.42).toFloat() * env
        }
        return out
    }

    private fun synthBassDrop(sr: Int): FloatArray {
        val len = (1.45f * sr).toInt()
        val out = FloatArray(len)
        var phase = 0.0
        val twoPi = 2.0 * PI
        for (i in 0 until len) {
            val t = i.toFloat() / sr
            val freq = 30.0 + 135.0 * exp(-t * 4.2)
            phase += twoPi * freq / sr
            val env = ((t / 0.008f).coerceIn(0f, 1f)) * exp(-t * 1.95f)
            val sub = sin(phase) + 0.22 * sin(phase * 2.0)
            val click = if (t < 0.025f) sin(twoPi * 1200.0 * t).toFloat() * (1f - t / 0.025f) * 0.25f else 0f
            out[i] = tanh(sub * 1.35).toFloat() * env + click
        }
        return out
    }

    private fun synthVinylScratch(sr: Int): FloatArray {
        val len = (0.78f * sr).toInt()
        val out = FloatArray(len)
        val rng = Random(42)
        var phase = 0.0
        var lp = 0f
        val twoPi = 2.0 * PI
        for (i in 0 until len) {
            val t = i.toFloat() / sr
            // Back-and-forth turntable velocity chirp ("wicky-wicky")
            val w = sin(twoPi * 6.5 * t).toFloat() * exp(-t * 1.4f)
            val speed = kotlin.math.abs(w)
            val freq = 180.0 + 1150.0 * speed
            phase += twoPi * freq / sr
            val tone = sin(phase) * 0.65 + sin(phase * 2.1) * 0.35
            val hiss = (rng.nextFloat() * 2f - 1f) * 0.45f
            lp += (hiss - lp) * (0.25f + 0.55f * speed)
            val env = ((t / 0.01f).coerceIn(0f, 1f)) * ((0.78f - t) / 0.06f).coerceIn(0f, 1f)
            out[i] = ((tone.toFloat() * 0.8f) + lp) * env * (0.35f + 0.65f * speed)
        }
        return out
    }

    private fun synthSirenRiser(sr: Int): FloatArray {
        val len = (1.60f * sr).toInt()
        val out = FloatArray(len)
        var phase = 0.0
        val twoPi = 2.0 * PI
        for (i in 0 until len) {
            val t = i.toFloat() / sr
            val norm = t / 1.60f
            val baseFreq = 320.0 + 1750.0 * norm.toDouble().pow(1.7)
            val lfo = sin(twoPi * (4.0 + norm * 8.0) * t) * 140.0
            phase += twoPi * (baseFreq + lfo) / sr
            val env = ((t / 0.04f).coerceIn(0f, 1f)) * ((1.60f - t) / 0.14f).coerceIn(0f, 1f)
            out[i] = tanh((sin(phase) + 0.5 * sin(phase * 2.0)) * 0.9).toFloat() * env
        }
        return out
    }

    private fun synthLaserZap(sr: Int): FloatArray {
        val len = (0.45f * sr).toInt()
        val out = FloatArray(len)
        var phase = 0.0
        val twoPi = 2.0 * PI
        for (i in 0 until len) {
            val t = i.toFloat() / sr
            val freq = 140.0 + 2600.0 * exp(-t * 14.0)
            phase += twoPi * freq / sr
            val mod = sin(twoPi * 60.0 * t) * 0.35
            val env = ((t / 0.004f).coerceIn(0f, 1f)) * exp(-t * 7.5f)
            out[i] = tanh(sin(phase + mod) * 1.4).toFloat() * env
        }
        return out
    }

    private fun synthExplosion(sr: Int): FloatArray {
        val len = (1.35f * sr).toInt()
        val out = FloatArray(len)
        val rng = Random(1337)
        var brown = 0f
        var lp = 0f
        var phase = 0.0
        val twoPi = 2.0 * PI
        for (i in 0 until len) {
            val t = i.toFloat() / sr
            val white = rng.nextFloat() * 2f - 1f
            brown = (brown + 0.08f * white).coerceIn(-1f, 1f)
            val cutoff = (0.04f + 0.55f * exp(-t * 4.5f)).coerceIn(0.02f, 0.7f)
            lp += (white * 0.7f + brown * 0.9f - lp) * cutoff
            val subFreq = 28.0 + 95.0 * exp(-t * 5.0)
            phase += twoPi * subFreq / sr
            val sub = sin(phase).toFloat() * exp(-t * 2.8f) * 0.75f
            val env = ((t / 0.005f).coerceIn(0f, 1f)) * exp(-t * 2.1f)
            out[i] = tanh((lp * 1.4f + sub) * env).toFloat()
        }
        return out
    }

    private fun synthReverseCymbal(sr: Int): FloatArray {
        val len = (1.10f * sr).toInt()
        val out = FloatArray(len)
        val rng = Random(909)
        var prev = 0f
        var prev2 = 0f
        for (i in 0 until len) {
            val norm = i.toFloat() / len
            // Highpass shimmer noise swelling exponentially into hard cut
            val w = rng.nextFloat() * 2f - 1f
            val hp = w - 0.86f * prev + 0.25f * prev2
            prev2 = prev
            prev = w
            val metallic = sin(i * 0.73).toFloat() * 0.14f + sin(i * 1.19).toFloat() * 0.12f
            val env = norm.pow(2.9f) * if (i > len - (0.015f * sr).toInt()) {
                (len - i).toFloat() / (0.015f * sr)
            } else 1f
            out[i] = (hp * 0.65f + metallic) * env
        }
        return out
    }

    private fun synthTapeStop(sr: Int): FloatArray {
        val len = (0.95f * sr).toInt()
        val out = FloatArray(len)
        val baseChord = doubleArrayOf(220.0, 277.18, 329.63, 440.0)
        val phases = DoubleArray(baseChord.size)
        val twoPi = 2.0 * PI
        for (i in 0 until len) {
            val norm = (i.toFloat() / len).coerceIn(0f, 1f)
            // Turntable deceleration curve
            val speed = (1.0 - norm.toDouble().pow(1.4)).coerceAtLeast(0.02)
            var sum = 0.0
            for (k in baseChord.indices) {
                phases[k] += twoPi * baseChord[k] * speed / sr
                val saw = ((phases[k] / twoPi) % 1.0) * 2.0 - 1.0
                sum += saw * 0.6 + sin(phases[k]) * 0.4
            }
            val env = ((1f - norm) / 0.08f).coerceIn(0f, 1f) * (i.toFloat() / (0.01f * sr)).coerceIn(0f, 1f)
            out[i] = tanh(sum * 0.35).toFloat() * env
        }
        return out
    }

    private fun synthImpactHit(sr: Int): FloatArray {
        val len = (0.65f * sr).toInt()
        val out = FloatArray(len)
        val rng = Random(77)
        var phase = 0.0
        var lp = 0f
        val twoPi = 2.0 * PI
        for (i in 0 until len) {
            val t = i.toFloat() / sr
            val freq = 55.0 + 185.0 * exp(-t * 28.0)
            phase += twoPi * freq / sr
            val punch = sin(phase).toFloat() * exp(-t * 9.0f)
            val noise = (rng.nextFloat() * 2f - 1f) * exp(-t * 14.0f)
            lp += (noise - lp) * 0.4f
            out[i] = tanh((punch * 1.4f + lp * 1.1f)).toFloat() * ((t / 0.002f).coerceIn(0f, 1f))
        }
        return out
    }

    private fun synthCrowdRoar(sr: Int): FloatArray {
        val len = (1.50f * sr).toInt()
        val out = FloatArray(len)
        val rng = Random(2027)
        var lp1 = 0f
        var lp2 = 0f
        var hpPrev = 0f
        val twoPi = 2.0 * PI
        for (i in 0 until len) {
            val t = i.toFloat() / sr
            val norm = t / 1.50f
            val white = rng.nextFloat() * 2f - 1f
            // Modulated bandpass crowd wall
            val mod = 0.14f + 0.08f * sin(twoPi * 4.2 * t).toFloat()
            lp1 += (white - lp1) * mod
            lp2 += (lp1 - lp2) * 0.25f
            val bp = lp2 - 0.55f * hpPrev
            hpPrev = lp2
            val env = ((norm / 0.18f).coerceIn(0f, 1f)) * (((1f - norm) / 0.35f).coerceIn(0f, 1f))
            out[i] = tanh(bp * 3.8).toFloat() * env
        }
        return out
    }
}
