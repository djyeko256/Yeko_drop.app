package com.example

import com.example.audio.AudioConstants
import com.example.audio.DropMixer
import com.example.audio.DspEffectChain
import com.example.audio.SfxSynthesizer
import com.example.audio.WavCodec
import com.example.data.FactoryFilterPresets
import com.example.data.SfxSelection
import com.example.data.SfxType
import de.sciss.jump3r.Main as LameMain
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class DspAndMp3UnitTest {

    @Test
    fun allSfxSynthesizeFiniteNormalizedAudio() {
        for (type in SfxType.entries) {
            val samples = SfxSynthesizer.getSfx(type)
            assertTrue("${type.name} should not be empty", samples.size > 1000)
            var peak = 0f
            for (s in samples) {
                assertFalse("${type.name} emitted NaN", s.isNaN())
                assertFalse("${type.name} emitted Infinite", s.isInfinite())
                if (abs(s) > peak) peak = abs(s)
            }
            assertTrue("${type.name} peak should be audible ($peak)", peak > 0.2f)
        }
    }

    @Test
    fun allFactoryPresetsProcessWithoutClippingOrNan() {
        val sr = AudioConstants.SAMPLE_RATE
        val tone = FloatArray(sr) { i -> (0.6f * sin(2.0 * PI * 330.0 * i / sr)).toFloat() }
        val chain = DspEffectChain(sr)

        for (preset in FactoryFilterPresets.all) {
            val out = chain.processOffline(tone, preset.settings)
            assertTrue("${preset.name} output should include tail", out.size >= tone.size)
            var peak = 0f
            for (s in out) {
                assertFalse("${preset.name} emitted NaN", s.isNaN())
                assertFalse("${preset.name} emitted Inf", s.isInfinite())
                val a = abs(s)
                if (a > peak) peak = a
            }
            assertTrue("${preset.name} output peak invalid: $peak", peak in 0.1f..1.0f)
        }
    }

    @Test
    fun jump3rEncodesValidMp3FromMixedDrop() {
        val sr = AudioConstants.SAMPLE_RATE
        val voice = FloatArray(sr) { i -> (0.5f * sin(2.0 * PI * 220.0 * i / sr)).toFloat() }
        val mix = DropMixer.mix(voice, SfxSelection(introSfx = SfxType.AIRHORN, outroSfx = SfxType.BASS_DROP))
        val processed = DspEffectChain(sr).processOffline(mix, FactoryFilterPresets.all.first().settings)

        val tempWav = File.createTempFile("df_test_", ".wav")
        val tempMp3 = File.createTempFile("df_test_", ".mp3")
        try {
            WavCodec.writeMonoWav(tempWav, processed, sr)
            assertTrue("WAV should be written", tempWav.length() > 44)

            val readBack = WavCodec.readWavToMonoFloat(tempWav, sr)
            assertTrue("WAV roundtrip should match length", abs(readBack.size - processed.size) <= 2)

            LameMain().run(arrayOf("-b", "192", "--silent", "-q", "2", tempWav.absolutePath, tempMp3.absolutePath))
            assertTrue("MP3 file should be non-empty (${tempMp3.length()} bytes)", tempMp3.length() > 5000)

            val header = tempMp3.readBytes().take(3)
            val isId3 = header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()
            val isMpegSync = (header[0].toInt() and 0xFF) == 0xFF && (header[1].toInt() and 0xE0) == 0xE0
            assertTrue("Output should have valid MP3 header, got $header", isId3 || isMpegSync)
        } finally {
            tempWav.delete()
            tempMp3.delete()
        }
    }
}
