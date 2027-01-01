package com.example.audio

import com.example.data.SfxSelection

/**
 * Combines voice PCM with optional intro, underlay, and outro DJ sound effects
 * into a single clean dry mix ready for real-time DSP filtering and MP3 export.
 */
object DropMixer {
    fun mix(
        voice: FloatArray,
        sfx: SfxSelection,
        sampleRate: Int = AudioConstants.SAMPLE_RATE,
    ): FloatArray {
        val introSamples = sfx.introSfx?.let { SfxSynthesizer.getSfx(it, sampleRate) }
        val underlaySamples = sfx.underlaySfx?.let { SfxSynthesizer.getSfx(it, sampleRate) }
        val outroSamples = sfx.outroSfx?.let { SfxSynthesizer.getSfx(it, sampleRate) }

        val introOverlap = if (introSamples != null) (sampleRate * 0.25f).toInt() else 0
        val voiceStart = if (introSamples != null) {
            (introSamples.size - introOverlap).coerceAtLeast(0)
        } else 0
        val voiceEnd = voiceStart + voice.size
        val outroOverlap = if (outroSamples != null) (sampleRate * 0.16f).toInt() else 0
        val outroStart = (voiceEnd - outroOverlap).coerceAtLeast(0)
        val outroEnd = outroStart + (outroSamples?.size ?: 0)
        val totalLen = maxOf(voiceEnd, outroEnd, sampleRate / 2)

        val mix = FloatArray(totalLen)
        val sfxGain = sfx.sfxGain.coerceIn(0f, 1.5f)
        val voiceGain = sfx.voiceGain.coerceIn(0f, 1.5f)

        // Intro SFX
        if (introSamples != null) {
            for (i in introSamples.indices) {
                if (i < mix.size) mix[i] += introSamples[i] * sfxGain
            }
        }

        // Underlay SFX (softly looped or padded underneath voice)
        if (underlaySamples != null && underlaySamples.isNotEmpty()) {
            val layerGain = sfxGain * 0.36f
            for (i in voiceStart until voiceEnd) {
                if (i < mix.size) {
                    val uIdx = (i - voiceStart) % underlaySamples.size
                    mix[i] += underlaySamples[uIdx] * layerGain
                }
            }
        }

        // Main Voice Track
        for (i in voice.indices) {
            val target = voiceStart + i
            if (target < mix.size) mix[target] += voice[i] * voiceGain
        }

        // Outro SFX
        if (outroSamples != null) {
            for (i in outroSamples.indices) {
                val target = outroStart + i
                if (target < mix.size) mix[target] += outroSamples[i] * sfxGain
            }
        }

        return WavCodec.normalizePeak(mix, 0.88f)
    }

    fun formatSfxSummary(sfx: SfxSelection): String {
        val parts = listOfNotNull(
            sfx.introSfx?.let { "In: ${it.title}" },
            sfx.underlaySfx?.let { "Layer: ${it.title}" },
            sfx.outroSfx?.let { "Out: ${it.title}" },
        )
        return if (parts.isEmpty()) "Voice Only" else parts.joinToString(" • ")
    }
}
