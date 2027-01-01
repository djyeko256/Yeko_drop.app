package com.example.data

import org.json.JSONObject
import kotlin.math.abs

enum class ToneFilterMode(val label: String, val shortLabel: String) {
    LOW_PASS("Low-Pass", "LPF"),
    HIGH_PASS("High-Pass", "HPF"),
    BAND_PASS_RADIO("Radio Band", "RADIO"),
}

data class AudioFilterSettings(
    val bypass: Boolean = false,
    // Reverb (Freeverb comb + allpass)
    val reverbEnabled: Boolean = true,
    val reverbWet: Float = 0.28f,
    val reverbRoomSize: Float = 0.68f,
    val reverbDamping: Float = 0.42f,
    // Pitch Shift (dual-head Hann granular)
    val pitchEnabled: Boolean = false,
    val pitchSemitones: Float = 0f,
    // Echo / Delay
    val echoEnabled: Boolean = true,
    val echoWet: Float = 0.24f,
    val echoDelayMs: Float = 260f,
    val echoFeedback: Float = 0.42f,
    // Custom Biquad Tone Filter
    val toneFilterEnabled: Boolean = false,
    val toneFilterMode: ToneFilterMode = ToneFilterMode.BAND_PASS_RADIO,
    val toneCutoffHz: Float = 1800f,
    val toneResonance: Float = 1.6f,
    // Drive & Low-Shelf Bass
    val driveEnabled: Boolean = false,
    val driveAmount: Float = 0.35f,
    val bassBoostDb: Float = 3f,
    // Flanger Sweep
    val flangerEnabled: Boolean = false,
    val flangerWet: Float = 0.35f,
    val flangerRateHz: Float = 0.7f,
    // Master limiter / normalizer
    val normalizeOutput: Boolean = true,
) {
    fun activeEffectCount(): Int {
        if (bypass) return 0
        var count = 0
        if (pitchEnabled && abs(pitchSemitones) >= 0.1f) count++
        if (reverbEnabled && reverbWet >= 0.02f) count++
        if (echoEnabled && echoWet >= 0.02f) count++
        if (toneFilterEnabled) count++
        if (driveEnabled && (driveAmount >= 0.02f || bassBoostDb >= 0.2f)) count++
        if (flangerEnabled && flangerWet >= 0.02f) count++
        return count
    }

    fun tailDurationSeconds(): Float {
        if (bypass) return 0.15f
        var tail = 0.2f
        if (echoEnabled && echoWet > 0.02f) {
            val echoTail = (echoDelayMs / 1000f) * (1.2f + echoFeedback * 5.0f)
            tail = maxOf(tail, echoTail.coerceAtMost(3.2f))
        }
        if (reverbEnabled && reverbWet > 0.02f) {
            val revTail = 0.6f + reverbRoomSize * 2.1f
            tail = maxOf(tail, revTail.coerceAtMost(2.8f))
        }
        return tail
    }

    fun summaryLine(): String {
        if (bypass) return "Clean / Bypassed"
        val tags = mutableListOf<String>()
        if (pitchEnabled && abs(pitchSemitones) >= 0.1f) {
            val sign = if (pitchSemitones > 0f) "+" else ""
            tags += "Pitch $sign${"%.1f".format(pitchSemitones)}st"
        }
        if (reverbEnabled && reverbWet >= 0.02f) tags += "Reverb ${(reverbWet * 100).toInt()}%"
        if (echoEnabled && echoWet >= 0.02f) tags += "Echo ${echoDelayMs.toInt()}ms"
        if (toneFilterEnabled) tags += toneFilterMode.shortLabel
        if (driveEnabled && driveAmount >= 0.02f) tags += "Drive ${(driveAmount * 100).toInt()}%"
        if (driveEnabled && bassBoostDb >= 0.5f) tags += "Bass +${bassBoostDb.toInt()}dB"
        if (flangerEnabled && flangerWet >= 0.02f) tags += "Flanger"
        return if (tags.isEmpty()) "Clean" else tags.joinToString(" • ")
    }

    fun toJsonString(): String {
        return JSONObject().apply {
            put("reverbEnabled", reverbEnabled)
            put("reverbWet", reverbWet.toDouble())
            put("reverbRoomSize", reverbRoomSize.toDouble())
            put("reverbDamping", reverbDamping.toDouble())
            put("pitchEnabled", pitchEnabled)
            put("pitchSemitones", pitchSemitones.toDouble())
            put("echoEnabled", echoEnabled)
            put("echoWet", echoWet.toDouble())
            put("echoDelayMs", echoDelayMs.toDouble())
            put("echoFeedback", echoFeedback.toDouble())
            put("toneFilterEnabled", toneFilterEnabled)
            put("toneFilterMode", toneFilterMode.name)
            put("toneCutoffHz", toneCutoffHz.toDouble())
            put("toneResonance", toneResonance.toDouble())
            put("driveEnabled", driveEnabled)
            put("driveAmount", driveAmount.toDouble())
            put("bassBoostDb", bassBoostDb.toDouble())
            put("flangerEnabled", flangerEnabled)
            put("flangerWet", flangerWet.toDouble())
            put("flangerRateHz", flangerRateHz.toDouble())
            put("normalizeOutput", normalizeOutput)
        }.toString()
    }

    companion object {
        fun fromJsonString(raw: String): AudioFilterSettings {
            return runCatching {
                val o = JSONObject(raw)
                val modeName = o.optString("toneFilterMode", ToneFilterMode.BAND_PASS_RADIO.name)
                val mode = ToneFilterMode.entries.firstOrNull { it.name == modeName }
                    ?: ToneFilterMode.BAND_PASS_RADIO
                AudioFilterSettings(
                    reverbEnabled = o.optBoolean("reverbEnabled", true),
                    reverbWet = o.optDouble("reverbWet", 0.28).toFloat(),
                    reverbRoomSize = o.optDouble("reverbRoomSize", 0.68).toFloat(),
                    reverbDamping = o.optDouble("reverbDamping", 0.42).toFloat(),
                    pitchEnabled = o.optBoolean("pitchEnabled", false),
                    pitchSemitones = o.optDouble("pitchSemitones", 0.0).toFloat(),
                    echoEnabled = o.optBoolean("echoEnabled", true),
                    echoWet = o.optDouble("echoWet", 0.24).toFloat(),
                    echoDelayMs = o.optDouble("echoDelayMs", 260.0).toFloat(),
                    echoFeedback = o.optDouble("echoFeedback", 0.42).toFloat(),
                    toneFilterEnabled = o.optBoolean("toneFilterEnabled", false),
                    toneFilterMode = mode,
                    toneCutoffHz = o.optDouble("toneCutoffHz", 1800.0).toFloat(),
                    toneResonance = o.optDouble("toneResonance", 1.6).toFloat(),
                    driveEnabled = o.optBoolean("driveEnabled", false),
                    driveAmount = o.optDouble("driveAmount", 0.35).toFloat(),
                    bassBoostDb = o.optDouble("bassBoostDb", 3.0).toFloat(),
                    flangerEnabled = o.optBoolean("flangerEnabled", false),
                    flangerWet = o.optDouble("flangerWet", 0.35).toFloat(),
                    flangerRateHz = o.optDouble("flangerRateHz", 0.7).toFloat(),
                    normalizeOutput = o.optBoolean("normalizeOutput", true),
                )
            }.getOrDefault(AudioFilterSettings())
        }
    }
}

data class DjFilterPreset(
    val id: String,
    val name: String,
    val badge: String,
    val settings: AudioFilterSettings,
    val isCustom: Boolean = false,
)

object FactoryFilterPresets {
    val all: List<DjFilterPreset> = listOf(
        DjFilterPreset(
            id = "club_hype",
            name = "Club Hype",
            badge = "BIG ROOM",
            settings = AudioFilterSettings(
                reverbEnabled = true, reverbWet = 0.28f, reverbRoomSize = 0.72f, reverbDamping = 0.38f,
                pitchEnabled = true, pitchSemitones = -1.5f,
                echoEnabled = true, echoWet = 0.28f, echoDelayMs = 240f, echoFeedback = 0.44f,
                driveEnabled = true, driveAmount = 0.18f, bassBoostDb = 5f,
            )
        ),
        DjFilterPreset(
            id = "clean",
            name = "Clean Booth",
            badge = "DRY",
            settings = AudioFilterSettings(
                reverbEnabled = false,
                pitchEnabled = false,
                echoEnabled = false,
                toneFilterEnabled = false,
                driveEnabled = false,
                flangerEnabled = false,
                normalizeOutput = true,
            )
        ),
        DjFilterPreset(
            id = "monster_bass",
            name = "Monster Sub",
            badge = "DEEP",
            settings = AudioFilterSettings(
                reverbEnabled = true, reverbWet = 0.32f, reverbRoomSize = 0.80f, reverbDamping = 0.55f,
                pitchEnabled = true, pitchSemitones = -5.5f,
                echoEnabled = true, echoWet = 0.22f, echoDelayMs = 310f, echoFeedback = 0.38f,
                driveEnabled = true, driveAmount = 0.36f, bassBoostDb = 9.5f,
            )
        ),
        DjFilterPreset(
            id = "radio_eq",
            name = "Radio FM",
            badge = "AIRPLAY",
            settings = AudioFilterSettings(
                reverbEnabled = true, reverbWet = 0.14f, reverbRoomSize = 0.45f, reverbDamping = 0.50f,
                echoEnabled = true, echoWet = 0.20f, echoDelayMs = 150f, echoFeedback = 0.30f,
                toneFilterEnabled = true, toneFilterMode = ToneFilterMode.BAND_PASS_RADIO,
                toneCutoffHz = 1650f, toneResonance = 2.2f,
                driveEnabled = true, driveAmount = 0.28f, bassBoostDb = 1f,
            )
        ),
        DjFilterPreset(
            id = "cathedral",
            name = "Arena Hall",
            badge = "REVERB",
            settings = AudioFilterSettings(
                reverbEnabled = true, reverbWet = 0.62f, reverbRoomSize = 0.92f, reverbDamping = 0.26f,
                echoEnabled = true, echoWet = 0.34f, echoDelayMs = 380f, echoFeedback = 0.56f,
                pitchEnabled = false,
            )
        ),
        DjFilterPreset(
            id = "robot_cyber",
            name = "Cyber Sweep",
            badge = "FLANGE",
            settings = AudioFilterSettings(
                pitchEnabled = true, pitchSemitones = 3.0f,
                reverbEnabled = true, reverbWet = 0.22f, reverbRoomSize = 0.55f, reverbDamping = 0.30f,
                echoEnabled = true, echoWet = 0.30f, echoDelayMs = 110f, echoFeedback = 0.58f,
                flangerEnabled = true, flangerWet = 0.68f, flangerRateHz = 1.9f,
                driveEnabled = true, driveAmount = 0.30f, bassBoostDb = 2f,
            )
        ),
        DjFilterPreset(
            id = "megaphone",
            name = "Megaphone",
            badge = "GRIT",
            settings = AudioFilterSettings(
                toneFilterEnabled = true, toneFilterMode = ToneFilterMode.BAND_PASS_RADIO,
                toneCutoffHz = 2100f, toneResonance = 3.4f,
                driveEnabled = true, driveAmount = 0.62f, bassBoostDb = 0f,
                echoEnabled = true, echoWet = 0.32f, echoDelayMs = 200f, echoFeedback = 0.48f,
                reverbEnabled = true, reverbWet = 0.18f, reverbRoomSize = 0.50f, reverbDamping = 0.60f,
            )
        ),
        DjFilterPreset(
            id = "helium_hype",
            name = "Chipmunk Tag",
            badge = "HIGH",
            settings = AudioFilterSettings(
                pitchEnabled = true, pitchSemitones = 7.0f,
                echoEnabled = true, echoWet = 0.28f, echoDelayMs = 180f, echoFeedback = 0.45f,
                reverbEnabled = true, reverbWet = 0.24f, reverbRoomSize = 0.62f, reverbDamping = 0.35f,
            )
        ),
    )
}
