package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlaybackTelemetry
import com.example.data.AudioFilterSettings
import com.example.data.CustomPresetEntity
import com.example.data.DjFilterPreset
import com.example.data.FactoryFilterPresets
import com.example.data.ToneFilterMode
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberVu
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MagentaDrop
import com.example.ui.theme.MintReady
import com.example.ui.theme.OnAccentDark
import com.example.ui.theme.OutlineActive
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceRack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs

@Composable
fun FxRackScreen(
    state: StudioUiState,
    telemetry: PlaybackTelemetry,
    customPresets: List<CustomPresetEntity>,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleLoop: () -> Unit,
    onToggleBypass: () -> Unit,
    onUpdateFilter: ((AudioFilterSettings) -> AudioFilterSettings) -> Unit,
    onApplyPreset: (DjFilterPreset) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (CustomPresetEntity) -> Unit,
    onOpenExport: () -> Unit,
    onBackToStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fx = state.filterSettings
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameDraft by remember { mutableStateOf("") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            // --- Sticky Live Transport & Waveform Deck ---
            Surface(
                color = SurfaceRack,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.fx_rack_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = if (state.hasGeneratedMix) {
                                    "Live DSP active • Tail +${"%.1f".format(fx.tailDurationSeconds())}s"
                                } else {
                                    "SFX demo loaded • Generate voice in Studio"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.hasGeneratedMix) CyanPulse else AmberBright,
                            )
                        }
                        // A/B Bypass Toggle Pill
                        Surface(
                            onClick = onToggleBypass,
                            shape = RoundedCornerShape(10.dp),
                            color = if (fx.bypass) AmberContainer else CyanContainer,
                            border = BorderStroke(
                                1.dp,
                                if (fx.bypass) AmberVu else CyanPulse,
                            ),
                            modifier = Modifier.testTag("bypass_toggle"),
                        ) {
                            Text(
                                text = if (fx.bypass) {
                                    stringResource(R.string.fx_bypass_active)
                                } else {
                                    stringResource(R.string.fx_bypass_off)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = if (fx.bypass) AmberBright else CyanPulse,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }

                    // Interactive Waveform Scrubber
                    StudioWaveformView(
                        bars = state.waveformBars,
                        progress = telemetry.progress,
                        isPlaying = telemetry.isPlaying,
                        isBypassed = fx.bypass,
                        onSeek = onSeek,
                    )

                    // Real-Time VU Meter
                    VuMeterBar(
                        level = telemetry.vuLevel,
                        label = "OUT",
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Transport Controls Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onTogglePlay,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (telemetry.isPlaying) AmberVu else CyanPulse,
                                contentColor = OnAccentDark,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("fx_play_stop_button"),
                        ) {
                            Icon(
                                imageVector = if (telemetry.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (telemetry.isPlaying) "Stop" else "Live Preview",
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Surface(
                            onClick = onToggleLoop,
                            shape = RoundedCornerShape(12.dp),
                            color = if (state.loopEnabled) CyanContainer else SurfaceCard,
                            border = BorderStroke(
                                1.dp,
                                if (state.loopEnabled) CyanPulse else OutlineSubtle,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("fx_loop_toggle"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Loop,
                                    contentDescription = "Toggle loop",
                                    tint = if (state.loopEnabled) CyanPulse else TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.fx_loop_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (state.loopEnabled) CyanPulse else TextMuted,
                                )
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        Text(
                            text = "${formatMs(telemetry.currentTimeMs)} / ${formatMs(state.mixDurationMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = TextSecondary,
                        )
                    }
                }
            }

            // --- Scrollable Modular FX Rack ---
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 110.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!state.hasGeneratedMix) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AmberContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, AmberVu.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Previewing SFX bank. Add your voice script or mic take for full drop.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberBright,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onBackToStudio) {
                                    Text("Studio", color = CyanPulse)
                                }
                            }
                        }
                    }
                }

                // --- Filter Presets Strip ---
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = CyanPulse,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.fx_presets_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextSecondary,
                                )
                            }
                            TextButton(
                                onClick = {
                                    presetNameDraft = ""
                                    showSavePresetDialog = true
                                },
                                modifier = Modifier.testTag("save_preset_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = CyanPulse,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.btn_save_preset), color = CyanPulse)
                            }
                        }

                        val customAsPresets = customPresets.map { entity ->
                            DjFilterPreset(
                                id = "custom_${entity.id}",
                                name = entity.name,
                                badge = "USER",
                                settings = AudioFilterSettings.fromJsonString(entity.filterJson),
                                isCustom = true,
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(customAsPresets, key = { it.id }) { preset ->
                                val selected = state.activePresetId == preset.id
                                val entity = customPresets.firstOrNull { "custom_${it.id}" == preset.id }
                                Surface(
                                    onClick = { onApplyPreset(preset) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MagentaDrop.copy(alpha = 0.2f) else SurfaceCard,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MagentaDrop else OutlineSubtle,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text(
                                                preset.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) MagentaDrop else TextPrimary,
                                            )
                                            Text(
                                                preset.badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted,
                                            )
                                        }
                                        if (entity != null) {
                                            IconButton(onClick = { onDeleteCustomPreset(entity) }) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Delete preset ${preset.name}",
                                                    tint = TextMuted,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            items(FactoryFilterPresets.all, key = { it.id }) { preset ->
                                val selected = state.activePresetId == preset.id
                                Surface(
                                    onClick = { onApplyPreset(preset) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) CyanContainer else SurfaceCard,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) CyanPulse else OutlineSubtle,
                                    ),
                                    modifier = Modifier.testTag("preset_${preset.id}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            preset.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) CyanPulse else TextPrimary,
                                        )
                                        Text(
                                            preset.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) CyanPulse.copy(alpha = 0.8f) else TextMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // --- Module 1: Pitch Shift ---
                item {
                    RackModuleCard(
                        title = stringResource(R.string.fx_pitch_title),
                        subtitle = "Granular tempo-locked voice shifter",
                        badge = formatSemitones(fx.pitchSemitones),
                        enabled = fx.pitchEnabled,
                        accentColor = AmberVu,
                        onToggleEnabled = { en -> onUpdateFilter { it.copy(pitchEnabled = en) } },
                        onReset = { onUpdateFilter { it.copy(pitchEnabled = false, pitchSemitones = 0f) } },
                        switchTestTag = "fx_pitch_switch",
                    ) {
                        StudioParamSlider(
                            label = "Shift Semitones",
                            valueText = formatSemitones(fx.pitchSemitones),
                            value = fx.pitchSemitones,
                            valueRange = -12f..12f,
                            accentColor = AmberVu,
                            enabled = fx.pitchEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(pitchSemitones = v) } },
                            testTag = "pitch_semitones_slider",
                        )
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val stops = listOf(-12f to "Sub -12", -5f to "Deep -5", -2f to "Club -2", 0f to "0", 4f to "Hype +4", 7f to "Tag +7", 12f to "+12")
                            items(stops) { (st, lbl) ->
                                QuickValueChip(
                                    label = lbl,
                                    selected = fx.pitchEnabled && abs(fx.pitchSemitones - st) < 0.25f,
                                    accentColor = AmberVu,
                                    onClick = { onUpdateFilter { it.copy(pitchEnabled = st != 0f, pitchSemitones = st) } },
                                    testTag = "pitch_chip_${st.toInt()}",
                                )
                            }
                        }
                    }
                }

                // --- Module 2: Reverb Space ---
                item {
                    RackModuleCard(
                        title = stringResource(R.string.fx_reverb_title),
                        subtitle = "Freeverb comb + all-pass stereo hall",
                        badge = "${(fx.reverbWet * 100).toInt()}%",
                        enabled = fx.reverbEnabled,
                        accentColor = CyanPulse,
                        onToggleEnabled = { en -> onUpdateFilter { it.copy(reverbEnabled = en) } },
                        onReset = {
                            onUpdateFilter {
                                it.copy(reverbEnabled = false, reverbWet = 0.28f, reverbRoomSize = 0.68f, reverbDamping = 0.42f)
                            }
                        },
                        switchTestTag = "fx_reverb_switch",
                    ) {
                        StudioParamSlider(
                            label = "Wet Mix",
                            valueText = "${(fx.reverbWet * 100).toInt()}%",
                            value = fx.reverbWet,
                            valueRange = 0f..1f,
                            accentColor = CyanPulse,
                            enabled = fx.reverbEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(reverbWet = v) } },
                            testTag = "reverb_wet_slider",
                        )
                        StudioParamSlider(
                            label = "Room Size",
                            valueText = "${(fx.reverbRoomSize * 100).toInt()}%",
                            value = fx.reverbRoomSize,
                            valueRange = 0.1f..0.98f,
                            accentColor = CyanPulse,
                            enabled = fx.reverbEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(reverbRoomSize = v) } },
                            testTag = "reverb_room_slider",
                        )
                        StudioParamSlider(
                            label = "HF Damping",
                            valueText = "${(fx.reverbDamping * 100).toInt()}%",
                            value = fx.reverbDamping,
                            valueRange = 0.05f..0.92f,
                            accentColor = CyanPulse,
                            enabled = fx.reverbEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(reverbDamping = v) } },
                            testTag = "reverb_damp_slider",
                        )
                    }
                }

                // --- Module 3: Echo & Delay ---
                item {
                    RackModuleCard(
                        title = stringResource(R.string.fx_echo_title),
                        subtitle = "Warm analog damped feedback repeat",
                        badge = "${fx.echoDelayMs.toInt()} ms",
                        enabled = fx.echoEnabled,
                        accentColor = MagentaDrop,
                        onToggleEnabled = { en -> onUpdateFilter { it.copy(echoEnabled = en) } },
                        onReset = {
                            onUpdateFilter {
                                it.copy(echoEnabled = false, echoWet = 0.24f, echoDelayMs = 260f, echoFeedback = 0.42f)
                            }
                        },
                        switchTestTag = "fx_echo_switch",
                    ) {
                        StudioParamSlider(
                            label = "Echo Mix",
                            valueText = "${(fx.echoWet * 100).toInt()}%",
                            value = fx.echoWet,
                            valueRange = 0f..0.95f,
                            accentColor = MagentaDrop,
                            enabled = fx.echoEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(echoWet = v) } },
                            testTag = "echo_wet_slider",
                        )
                        StudioParamSlider(
                            label = "Delay Time",
                            valueText = "${fx.echoDelayMs.toInt()} ms",
                            value = fx.echoDelayMs,
                            valueRange = 60f..680f,
                            accentColor = MagentaDrop,
                            enabled = fx.echoEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(echoDelayMs = v) } },
                            testTag = "echo_time_slider",
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val taps = listOf(120f to "Slap", 240f to "1/8 @125", 360f to "1/4 Dot", 480f to "Dub 480")
                            items(taps) { (ms, lbl) ->
                                QuickValueChip(
                                    label = lbl,
                                    selected = fx.echoEnabled && abs(fx.echoDelayMs - ms) < 12f,
                                    accentColor = MagentaDrop,
                                    onClick = { onUpdateFilter { it.copy(echoEnabled = true, echoDelayMs = ms) } },
                                    testTag = "echo_tap_${ms.toInt()}",
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        StudioParamSlider(
                            label = "Feedback",
                            valueText = "${(fx.echoFeedback * 100).toInt()}%",
                            value = fx.echoFeedback,
                            valueRange = 0f..0.84f,
                            accentColor = MagentaDrop,
                            enabled = fx.echoEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(echoFeedback = v) } },
                            testTag = "echo_feedback_slider",
                        )
                    }
                }

                // --- Module 4: Custom Tone Filter (Biquad LPF / HPF / Radio) ---
                item {
                    RackModuleCard(
                        title = stringResource(R.string.fx_filter_title),
                        subtitle = "Resonant biquad sweep & radio EQ",
                        badge = fx.toneFilterMode.shortLabel,
                        enabled = fx.toneFilterEnabled,
                        accentColor = MintReady,
                        onToggleEnabled = { en -> onUpdateFilter { it.copy(toneFilterEnabled = en) } },
                        onReset = {
                            onUpdateFilter {
                                it.copy(toneFilterEnabled = false, toneCutoffHz = 1800f, toneResonance = 1.6f)
                            }
                        },
                        switchTestTag = "fx_tone_switch",
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ToneFilterMode.entries.forEach { mode ->
                                QuickValueChip(
                                    label = mode.label,
                                    selected = fx.toneFilterEnabled && fx.toneFilterMode == mode,
                                    accentColor = MintReady,
                                    onClick = {
                                        onUpdateFilter {
                                            it.copy(toneFilterEnabled = true, toneFilterMode = mode)
                                        }
                                    },
                                    testTag = "tone_mode_${mode.name.lowercase()}",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        StudioParamSlider(
                            label = "Cutoff Frequency",
                            valueText = formatHz(fx.toneCutoffHz),
                            value = fx.toneCutoffHz,
                            valueRange = 180f..10000f,
                            accentColor = MintReady,
                            enabled = fx.toneFilterEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(toneCutoffHz = v) } },
                            testTag = "tone_cutoff_slider",
                        )
                        StudioParamSlider(
                            label = "Resonance (Q)",
                            valueText = "%.1f".format(fx.toneResonance),
                            value = fx.toneResonance,
                            valueRange = 0.6f..6.5f,
                            accentColor = MintReady,
                            enabled = fx.toneFilterEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(toneResonance = v) } },
                            testTag = "tone_resonance_slider",
                        )
                    }
                }

                // --- Module 5: Drive & Bass Boost ---
                item {
                    RackModuleCard(
                        title = stringResource(R.string.fx_drive_title),
                        subtitle = "Soft-clip saturation & 145Hz sub shelf",
                        badge = "+${fx.bassBoostDb.toInt()} dB",
                        enabled = fx.driveEnabled,
                        accentColor = AmberBright,
                        onToggleEnabled = { en -> onUpdateFilter { it.copy(driveEnabled = en) } },
                        onReset = {
                            onUpdateFilter {
                                it.copy(driveEnabled = false, driveAmount = 0.25f, bassBoostDb = 0f)
                            }
                        },
                        switchTestTag = "fx_drive_switch",
                    ) {
                        StudioParamSlider(
                            label = "Overdrive Grit",
                            valueText = "${(fx.driveAmount * 100).toInt()}%",
                            value = fx.driveAmount,
                            valueRange = 0f..1f,
                            accentColor = AmberBright,
                            enabled = fx.driveEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(driveAmount = v) } },
                            testTag = "drive_amount_slider",
                        )
                        StudioParamSlider(
                            label = "Bass Boost",
                            valueText = "+${"%.1f".format(fx.bassBoostDb)} dB",
                            value = fx.bassBoostDb,
                            valueRange = 0f..12f,
                            accentColor = AmberBright,
                            enabled = fx.driveEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(bassBoostDb = v) } },
                            testTag = "bass_boost_slider",
                        )
                    }
                }

                // --- Module 6: Flanger Sweep ---
                item {
                    RackModuleCard(
                        title = stringResource(R.string.fx_flanger_title),
                        subtitle = "LFO jet-sweep comb modulation",
                        badge = "${"%.1f".format(fx.flangerRateHz)} Hz",
                        enabled = fx.flangerEnabled,
                        accentColor = CyanPulse,
                        onToggleEnabled = { en -> onUpdateFilter { it.copy(flangerEnabled = en) } },
                        onReset = {
                            onUpdateFilter {
                                it.copy(flangerEnabled = false, flangerWet = 0.35f, flangerRateHz = 0.7f)
                            }
                        },
                        switchTestTag = "fx_flanger_switch",
                    ) {
                        StudioParamSlider(
                            label = "Sweep Mix",
                            valueText = "${(fx.flangerWet * 100).toInt()}%",
                            value = fx.flangerWet,
                            valueRange = 0f..1f,
                            accentColor = CyanPulse,
                            enabled = fx.flangerEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(flangerWet = v) } },
                            testTag = "flanger_wet_slider",
                        )
                        StudioParamSlider(
                            label = "LFO Speed",
                            valueText = "${"%.1f".format(fx.flangerRateHz)} Hz",
                            value = fx.flangerRateHz,
                            valueRange = 0.1f..5.0f,
                            accentColor = CyanPulse,
                            enabled = fx.flangerEnabled,
                            onValueChange = { v -> onUpdateFilter { it.copy(flangerRateHz = v) } },
                            testTag = "flanger_rate_slider",
                        )
                    }
                }

                // --- Master Output Limiter ---
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, OutlineSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.fx_master_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "Auto-normalize peak to -0.8 dBFS on MP3 export",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                )
                            }
                            Switch(
                                checked = fx.normalizeOutput,
                                onCheckedChange = { norm -> onUpdateFilter { it.copy(normalizeOutput = norm) } },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OnAccentDark,
                                    checkedTrackColor = MintReady,
                                    uncheckedThumbColor = TextMuted,
                                    uncheckedTrackColor = SurfaceElevated,
                                ),
                                modifier = Modifier.testTag("master_normalize_switch"),
                            )
                        }
                    }
                }

                // --- Export MP3 Primary Action ---
                item {
                    Button(
                        onClick = onOpenExport,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberVu,
                            contentColor = OnAccentDark,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .testTag("open_export_sheet_button"),
                    ) {
                        Icon(imageVector = Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "${stringResource(R.string.btn_export_mp3)}  •  ${fx.activeEffectCount()} FX Applied",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = SurfaceCard,
            title = { Text("Save Custom Filter Preset", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = fx.summaryLine(),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPulse,
                    )
                    OutlinedTextField(
                        value = presetNameDraft,
                        onValueChange = { presetNameDraft = it.take(24) },
                        label = { Text("Preset Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_preset_name_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveCustomPreset(presetNameDraft.ifBlank { "My Filter Chain" })
                        showSavePresetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = OnAccentDark),
                    modifier = Modifier.testTag("confirm_save_preset_button"),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}
