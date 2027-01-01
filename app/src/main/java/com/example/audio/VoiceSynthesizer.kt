package com.example.audio

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.VoicePersona
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

data class DeviceVoiceOption(
    val id: String,
    val label: String,
    val localeLabel: String,
    val qualityLabel: String,
)

/**
 * Synthesizes real speech audio from text using Android's on-device TextToSpeech engine
 * directly into a WAV file, resamples to 44.1 kHz float PCM, and exposes installed device voices.
 */
class VoiceSynthesizer(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false

    private suspend fun ensureInitialized(): Result<TextToSpeech> = withContext(Dispatchers.Main) {
        if (isReady && tts != null) {
            return@withContext Result.success(tts!!)
        }
        val initialized = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine { cont ->
                var instance: TextToSpeech? = null
                instance = TextToSpeech(appContext) { status ->
                    val readyEngine = instance
                    if (status == TextToSpeech.SUCCESS && readyEngine != null) {
                        tts = readyEngine
                        isReady = true
                        if (cont.isActive) cont.resume(Result.success(readyEngine))
                    } else {
                        if (cont.isActive) {
                            cont.resume(
                                Result.failure(
                                    IllegalStateException("Device speech engine unavailable. Try Record or Import voice instead.")
                                )
                            )
                        }
                    }
                }
            }
        }
        initialized ?: Result.failure(
            IllegalStateException("Speech engine timed out. Try Record or Import voice.")
        )
    }

    suspend fun getAvailableVoices(): List<DeviceVoiceOption> {
        val engine = ensureInitialized().getOrNull() ?: return emptyList()
        return runCatching {
            engine.voices
                ?.filter { !it.isNetworkConnectionRequired && it.locale.language == "en" }
                ?.sortedByDescending { it.quality }
                ?.take(24)
                ?.map { voice ->
                    val quality = when {
                        voice.quality >= Voice.QUALITY_HIGH -> "HD"
                        voice.quality >= Voice.QUALITY_NORMAL -> "STD"
                        else -> "LITE"
                    }
                    val friendly = voice.name
                        .substringAfterLast('#')
                        .substringAfterLast('-')
                        .replace('_', ' ')
                        .replaceFirstChar { it.uppercase() }
                    DeviceVoiceOption(
                        id = voice.name,
                        label = friendly.ifBlank { voice.locale.displayLanguage },
                        localeLabel = "${voice.locale.language.uppercase()}-${voice.locale.country}",
                        qualityLabel = quality,
                    )
                } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun synthesizeToFloat(
        text: String,
        persona: VoicePersona,
        customVoiceId: String?,
        pitchOverride: Float,
        rateOverride: Float,
    ): Result<FloatArray> {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a DJ drop script first."))
        }
        val engine = ensureInitialized().getOrElse { return Result.failure(it) }
        val outFile = File(appContext.cacheDir, "tts_${UUID.randomUUID()}.wav")

        val synthResult = withTimeoutOrNull(20_000L) {
            suspendCancellableCoroutine<Result<File>> { cont ->
                val utteranceId = "drop_${UUID.randomUUID()}"
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resume(Result.success(outFile))
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("Speech synthesis failed.")))
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resume(
                                Result.failure(IllegalStateException("Speech synthesis error ($errorCode)."))
                            )
                        }
                    }
                })

                runCatching {
                    val locale = Locale.forLanguageTag(persona.languageTag)
                    engine.language = locale
                    val selectedVoice = resolveVoice(engine, persona, customVoiceId)
                    if (selectedVoice != null) {
                        engine.voice = selectedVoice
                    }
                    engine.setPitch(pitchOverride.coerceIn(0.45f, 1.8f))
                    engine.setSpeechRate(rateOverride.coerceIn(0.6f, 1.7f))

                    val params = Bundle()
                    val code = engine.synthesizeToFile(cleanText, params, outFile, utteranceId)
                    if (code != TextToSpeech.SUCCESS && cont.isActive) {
                        cont.resume(
                            Result.failure(IllegalStateException("Could not synthesize speech on this device."))
                        )
                    }
                }.onFailure { err ->
                    if (cont.isActive) cont.resume(Result.failure(err))
                }
            }
        } ?: Result.failure(IllegalStateException("Speech synthesis timed out."))

        return withContext(Dispatchers.IO) {
            try {
                val wavFile = synthResult.getOrElse { return@withContext Result.failure(it) }
                if (!wavFile.exists() || wavFile.length() < 100L) {
                    return@withContext Result.failure(
                        IllegalStateException("Generated voice file was empty. Try Record or Import.")
                    )
                }
                val raw = WavCodec.readWavToMonoFloat(wavFile, AudioConstants.SAMPLE_RATE)
                if (raw.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalStateException("Unsupported TTS audio format.")
                    )
                }
                val trimmed = WavCodec.trimSilence(raw)
                Result.success(WavCodec.normalizePeak(trimmed, 0.90f))
            } finally {
                runCatching { outFile.delete() }
            }
        }
    }

    private fun resolveVoice(engine: TextToSpeech, persona: VoicePersona, customVoiceId: String?): Voice? {
        val voices = runCatching { engine.voices }.getOrNull() ?: return null
        if (!customVoiceId.isNullOrBlank()) {
            voices.firstOrNull { it.name == customVoiceId }?.let { return it }
        }
        val localeMatches = voices.filter {
            !it.isNetworkConnectionRequired &&
                it.locale.language.equals(persona.languageTag.substringBefore('-'), ignoreCase = true)
        }
        val country = persona.languageTag.substringAfter('-', "")
        val countryMatches = if (country.isNotEmpty()) {
            localeMatches.filter { it.locale.country.equals(country, ignoreCase = true) }
        } else emptyList()
        val pool = countryMatches.ifEmpty { localeMatches }
        if (pool.isEmpty()) return null
        val maleHint = listOf("male", "iom", "rjs", "tpd", "sfg", "gba")
        val femaleHint = listOf("female", "iol", "sfg", "tpf", "iob", "gbb")
        val hints = if (persona.preferMale) maleHint else femaleHint
        return pool.firstOrNull { v ->
            hints.any { h -> v.name.lowercase().contains(h) }
        } ?: pool.maxByOrNull { it.quality }
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
