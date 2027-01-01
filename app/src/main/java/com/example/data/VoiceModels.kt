package com.example.data

enum class VoiceSourceMode(val label: String) {
    BUILT_IN("Built-In"),
    RECORD("Record"),
    IMPORT("Import"),
}

data class VoicePersona(
    val id: String,
    val name: String,
    val styleTag: String,
    val description: String,
    val ttsPitch: Float,
    val ttsRate: Float,
    val preferMale: Boolean,
    val languageTag: String = "en-US",
    val suggestedFilter: AudioFilterSettings = AudioFilterSettings(),
)

object VoicePersonas {
    val all: List<VoicePersona> = listOf(
        VoicePersona(
            id = "deep_hype",
            name = "Club Announcer",
            styleTag = "DEEP",
            description = "Authoritative festival drop tone",
            ttsPitch = 0.72f,
            ttsRate = 0.92f,
            preferMale = true,
            suggestedFilter = FactoryFilterPresets.all[0].settings,
        ),
        VoicePersona(
            id = "radio_pro",
            name = "FM Radio Pro",
            styleTag = "CRISP",
            description = "Bright top-40 station sweeper",
            ttsPitch = 1.02f,
            ttsRate = 1.08f,
            preferMale = false,
            suggestedFilter = FactoryFilterPresets.all[3].settings,
        ),
        VoicePersona(
            id = "monster_boss",
            name = "Bass Titan",
            styleTag = "SUB",
            description = "Ultra-low sub-octave dub voice",
            ttsPitch = 0.56f,
            ttsRate = 0.84f,
            preferMale = true,
            suggestedFilter = FactoryFilterPresets.all[2].settings,
        ),
        VoicePersona(
            id = "festival_mc",
            name = "Festival MC",
            styleTag = "HYPE",
            description = "Fast punchy mainstage energy",
            ttsPitch = 0.94f,
            ttsRate = 1.18f,
            preferMale = true,
            suggestedFilter = FactoryFilterPresets.all[0].settings,
        ),
        VoicePersona(
            id = "velvet_night",
            name = "Late Night",
            styleTag = "SMOOTH",
            description = "Warm silky lounge ID tag",
            ttsPitch = 0.88f,
            ttsRate = 0.88f,
            preferMale = false,
            suggestedFilter = FactoryFilterPresets.all[4].settings,
        ),
        VoicePersona(
            id = "uk_grime",
            name = "London Pirate",
            styleTag = "UK",
            description = "Sharp UK sound-system shout",
            ttsPitch = 0.85f,
            ttsRate = 1.04f,
            preferMale = true,
            languageTag = "en-GB",
            suggestedFilter = FactoryFilterPresets.all[6].settings,
        ),
        VoicePersona(
            id = "cyber_vox",
            name = "Cyber Vox",
            styleTag = "SYNTH",
            description = "Futuristic flanged MC tag",
            ttsPitch = 1.10f,
            ttsRate = 0.96f,
            preferMale = false,
            suggestedFilter = FactoryFilterPresets.all[5].settings,
        ),
        VoicePersona(
            id = "street_tag",
            name = "High-Pitch Tag",
            styleTag = "VIRAL",
            description = "Snappy raised-pitch producer tag",
            ttsPitch = 1.24f,
            ttsRate = 1.12f,
            preferMale = false,
            suggestedFilter = FactoryFilterPresets.all[7].settings,
        ),
    )
}

enum class SfxType(
    val title: String,
    val shortCode: String,
    val durationSec: Float,
) {
    AIRHORN("Airhorn", "HORN", 1.15f),
    BASS_DROP("808 Drop", "BASS", 1.45f),
    VINYL_SCRATCH("Scratch", "SCRT", 0.78f),
    SIREN_RISER("Siren Rise", "SREN", 1.60f),
    LASER_ZAP("Laser Zap", "LASR", 0.45f),
    EXPLOSION("Sub Boom", "BOOM", 1.35f),
    REVERSE_CYMBAL("Rev Cymbal", "CYMB", 1.10f),
    TAPE_STOP("Tape Stop", "TAPE", 0.95f),
    SNARE_HIT("Impact Hit", "HIT!", 0.65f),
    CROWD_ROAR("Crowd Hype", "CRWD", 1.50f),
}

enum class SfxSlot(val label: String) {
    INTRO("Intro"),
    UNDERLAY("Layer"),
    OUTRO("Outro"),
}

data class SfxSelection(
    val introSfx: SfxType? = SfxType.AIRHORN,
    val underlaySfx: SfxType? = null,
    val outroSfx: SfxType? = SfxType.BASS_DROP,
    val sfxGain: Float = 0.68f,
    val voiceGain: Float = 1.0f,
)

object ScriptTemplates {
    val chips: List<Pair<String, String>> = listOf(
        "Live Mix" to "Yo! You are now tuned in to DJ Nova, live in the mix!",
        "Exclusive" to "World premiere exclusive! Turn the speakers all the way up!",
        "Club Drop" to "Put your hands up! This is the hottest drop of the night!",
        "Producer Tag" to "Warning. Heavy bass incoming. Run that back!",
        "Radio ID" to "Stay locked right here for non-stop club anthems all weekend long.",
    )
}
