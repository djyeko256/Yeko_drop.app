package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.RecordingState
import com.example.data.ScriptTemplates
import com.example.data.SfxSlot
import com.example.data.SfxType
import com.example.data.VoicePersonas
import com.example.data.VoiceSourceMode
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberVu
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CoralPeak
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    recordingState: RecordingState,
    onScriptChange: (String) -> Unit,
    onApplyTemplate: (String) -> Unit,
    onSelectVoiceMode: (VoiceSourceMode) -> Unit,
    onSelectPersona: (com.example.data.VoicePersona, Boolean) -> Unit,
    onSelectDeviceVoice: (String?) -> Unit,
    onTtsPitchChange: (Float) -> Unit,
    onTtsRateChange: (Float) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onClearRecording: () -> Unit,
    onImportAudioUri: (android.net.Uri) -> Unit,
    onSelectSfxSlot: (SfxSlot) -> Unit,
    onToggleSfxPad: (SfxType) -> Unit,
    onClearSfxSlot: (SfxSlot) -> Unit,
    onSfxGainChange: (Float) -> Unit,
    onVoiceGainChange: (Float) -> Unit,
    onGenerateClick: () -> Unit,
    onJumpToFxRack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showDeviceVoicesSheet by remember { mutableStateOf(false) }
    var micPermissionDenied by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                micPermissionDenied = false
                onStartRecording()
            } else {
                micPermissionDenied = true
            }
        }
    )

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                onImportAudioUri(uri)
            }
        }
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 110.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // --- Studio Hero Banner ---
            item {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.img_studio_hero)
                } else null

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2.35f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(SurfaceRack)
                ) {
                    AsyncImage(
                        model = R.drawable.img_studio_hero,
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        BgObsidian.copy(alpha = 0.25f),
                                        BgObsidian.copy(alpha = 0.88f),
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(CyanPulse)
                            )
                            Text(
                                text = stringResource(R.string.studio_tagline),
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPulse,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Text to voice, custom mic, SFX & real-time MP3 filters",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Surface(
                        onClick = onJumpToFxRack,
                        shape = RoundedCornerShape(10.dp),
                        color = BgObsidian.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .testTag("hero_fx_badge"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = CyanPulse,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "${state.filterSettings.activeEffectCount()} FX ON",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPulse,
                            )
                        }
                    }
                }
            }

            // --- Voice Engine Selector Card ---
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, OutlineSubtle),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = CyanPulse,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.voice_section_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                )
                            }
                            if (state.voiceMode == VoiceSourceMode.BUILT_IN && state.deviceVoices.isNotEmpty()) {
                                TextButton(
                                    onClick = { showDeviceVoicesSheet = true },
                                    modifier = Modifier.testTag("device_voices_button"),
                                ) {
                                    Text(
                                        text = if (state.customTtsVoiceId != null) "Custom TTS" else "Voices",
                                        color = AmberBright,
                                    )
                                }
                            }
                        }

                        // Segmented Voice Mode Switcher
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceRack)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            VoiceSourceMode.entries.forEach { mode ->
                                val selected = state.voiceMode == mode
                                val bg by animateColorAsState(
                                    if (selected) SurfaceElevated else Color.Transparent,
                                    label = "voice_tab_bg",
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(bg)
                                        .clickable { onSelectVoiceMode(mode) }
                                        .padding(vertical = 10.dp)
                                        .testTag("voice_mode_${mode.name.lowercase()}"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = when (mode) {
                                                VoiceSourceMode.BUILT_IN -> Icons.Rounded.AutoAwesome
                                                VoiceSourceMode.RECORD -> Icons.Rounded.Mic
                                                VoiceSourceMode.IMPORT -> Icons.Rounded.UploadFile
                                            },
                                            contentDescription = null,
                                            tint = if (selected) CyanPulse else TextMuted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) TextPrimary else TextMuted,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        // --- Mode-specific Content ---
                        when (state.voiceMode) {
                            VoiceSourceMode.BUILT_IN -> {
                                // Script Editor
                                OutlinedTextField(
                                    value = state.script,
                                    onValueChange = onScriptChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("script_input"),
                                    label = { Text(stringResource(R.string.script_card_title)) },
                                    placeholder = { Text(stringResource(R.string.script_hint)) },
                                    minLines = 2,
                                    maxLines = 4,
                                    supportingText = {
                                        Text(
                                            text = "${state.script.length}/280 chars",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                        )
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CyanPulse,
                                        unfocusedBorderColor = OutlineActive,
                                        focusedContainerColor = SurfaceRack,
                                        unfocusedContainerColor = SurfaceRack,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                        focusedLabelColor = CyanPulse,
                                        unfocusedLabelColor = TextMuted,
                                        cursorColor = CyanPulse,
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                )

                                // Quick script chips
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(ScriptTemplates.chips) { (label, line) ->
                                        QuickValueChip(
                                            label = label,
                                            selected = state.script == line,
                                            accentColor = CyanPulse,
                                            onClick = { onApplyTemplate(line) },
                                            testTag = "template_${label.lowercase().replace(' ', '_')}",
                                        )
                                    }
                                }

                                // Voice Personas Carousel
                                Text(
                                    text = "Select Voice Style",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextSecondary,
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(VoicePersonas.all, key = { it.id }) { persona ->
                                        val selected = state.selectedPersona.id == persona.id
                                        Surface(
                                            onClick = { onSelectPersona(persona, false) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) CyanContainer else SurfaceRack,
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) CyanPulse else OutlineSubtle,
                                            ),
                                            modifier = Modifier
                                                .width(142.dp)
                                                .testTag("persona_${persona.id}"),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(
                                                                if (selected) CyanPulse.copy(alpha = 0.22f)
                                                                else SurfaceElevated
                                                            )
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = persona.styleTag,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (selected) CyanPulse else AmberBright,
                                                        )
                                                    }
                                                    if (selected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = CyanPulse,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = persona.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = persona.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextMuted,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }

                                // Base Voice Pitch & Speed sliders
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    StudioParamSlider(
                                        label = "Voice Pitch",
                                        valueText = "${"%.2f".format(state.ttsPitch)}x",
                                        value = state.ttsPitch,
                                        valueRange = 0.5f..1.5f,
                                        accentColor = CyanPulse,
                                        enabled = true,
                                        onValueChange = onTtsPitchChange,
                                        testTag = "tts_pitch_slider",
                                        modifier = Modifier.weight(1f),
                                    )
                                    StudioParamSlider(
                                        label = "Speed",
                                        valueText = "${"%.2f".format(state.ttsRate)}x",
                                        value = state.ttsRate,
                                        valueRange = 0.65f..1.55f,
                                        accentColor = AmberVu,
                                        enabled = true,
                                        onValueChange = onTtsRateChange,
                                        testTag = "tts_rate_slider",
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            VoiceSourceMode.RECORD -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(SurfaceRack)
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = when {
                                            recordingState.isRecording -> "Recording live… ${formatMs(recordingState.elapsedMs)}"
                                            recordingState.hasTake -> "Custom take ready (${formatMs(recordingState.takeDurationMs)})"
                                            else -> "Record your own DJ tag (up to 20s)"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (recordingState.isRecording) CoralPeak else TextPrimary,
                                    )
                                    VuMeterBar(
                                        level = recordingState.level,
                                        label = "MIC",
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Button(
                                            onClick = {
                                                if (recordingState.isRecording) {
                                                    onStopRecording()
                                                } else {
                                                    val hasPerm = ContextCompat.checkSelfPermission(
                                                        context,
                                                        Manifest.permission.RECORD_AUDIO,
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (hasPerm) {
                                                        onStartRecording()
                                                    } else {
                                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (recordingState.isRecording) CoralPeak else AmberVu,
                                                contentColor = OnAccentDark,
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .height(50.dp)
                                                .testTag("record_toggle_button"),
                                        ) {
                                            Icon(
                                                imageVector = if (recordingState.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                                contentDescription = null,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = if (recordingState.isRecording) "Stop Take" else "Record Voice",
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        if (recordingState.hasTake && !recordingState.isRecording) {
                                            OutlinedButton(
                                                onClick = onClearRecording,
                                                modifier = Modifier
                                                    .height(50.dp)
                                                    .testTag("clear_take_button"),
                                            ) {
                                                Text("Clear", color = TextSecondary)
                                            }
                                        }
                                    }
                                    AnimatedVisibility(visible = micPermissionDenied) {
                                        Text(
                                            text = "Microphone permission denied. Enable it in Settings or switch to Built-In / Import.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CoralPeak,
                                        )
                                    }
                                }
                            }

                            VoiceSourceMode.IMPORT -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(SurfaceRack)
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.UploadFile,
                                        contentDescription = null,
                                        tint = CyanPulse,
                                        modifier = Modifier.size(32.dp),
                                    )
                                    Text(
                                        text = state.importedClipName?.let {
                                            "$it (${formatMs(state.importedDurationMs)})"
                                        } ?: "Import any MP3, WAV, M4A, or OGG voice clip",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                    )
                                    OutlinedButton(
                                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                        border = BorderStroke(1.dp, CyanPulse),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("import_audio_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.UploadFile,
                                            contentDescription = null,
                                            tint = CyanPulse,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.btn_pick_audio),
                                            color = CyanPulse,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- Sound Effects Pad Bank Card ---
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, OutlineSubtle),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.sfx_section_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.sfx_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = MagentaDrop,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        // Slot Selector Chips (Intro / Layer / Outro)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SfxSlot.entries.forEach { slot ->
                                val assigned = when (slot) {
                                    SfxSlot.INTRO -> state.sfxSelection.introSfx
                                    SfxSlot.UNDERLAY -> state.sfxSelection.underlaySfx
                                    SfxSlot.OUTRO -> state.sfxSelection.outroSfx
                                }
                                val selected = state.activeSfxSlot == slot
                                val slotAccent = when (slot) {
                                    SfxSlot.INTRO -> CyanPulse
                                    SfxSlot.UNDERLAY -> MagentaDrop
                                    SfxSlot.OUTRO -> AmberVu
                                }
                                Surface(
                                    onClick = { onSelectSfxSlot(slot) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) slotAccent.copy(alpha = 0.16f) else SurfaceRack,
                                    border = BorderStroke(1.dp, if (selected) slotAccent else OutlineSubtle),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sfx_slot_${slot.name.lowercase()}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = slot.label.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) slotAccent else TextMuted,
                                            )
                                            if (assigned != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(slotAccent)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = assigned?.title ?: "None",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (assigned != null) TextPrimary else TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (assigned != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .clickable { onClearSfxSlot(slot) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Clear ${slot.label} SFX",
                                                        tint = TextMuted,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2 x 5 Neon MPC Pad Grid
                        val rows = SfxType.entries.chunked(2)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { sfx ->
                                        val isIntro = state.sfxSelection.introSfx == sfx
                                        val isLayer = state.sfxSelection.underlaySfx == sfx
                                        val isOutro = state.sfxSelection.outroSfx == sfx
                                        val padAccent = when {
                                            isIntro -> CyanPulse
                                            isLayer -> MagentaDrop
                                            isOutro -> AmberVu
                                            else -> OutlineActive
                                        }
                                        val isAssigned = isIntro || isLayer || isOutro
                                        Surface(
                                            onClick = { onToggleSfxPad(sfx) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isAssigned) padAccent.copy(alpha = 0.16f) else SurfaceRack,
                                            border = BorderStroke(
                                                width = if (isAssigned) 1.5.dp else 1.dp,
                                                color = if (isAssigned) padAccent else OutlineSubtle,
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(56.dp)
                                                .testTag("sfx_pad_${sfx.name.lowercase()}"),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column {
                                                    Text(
                                                        text = sfx.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = if (isAssigned) TextPrimary else TextSecondary,
                                                        maxLines = 1,
                                                    )
                                                    Text(
                                                        text = when {
                                                            isIntro -> "INTRO"
                                                            isLayer -> "LAYER"
                                                            isOutro -> "OUTRO"
                                                            else -> "${"%.1f".format(sfx.durationSec)}s"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFamily
                                                        ),
                                                        color = if (isAssigned) padAccent else TextMuted,
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isAssigned) padAccent else SurfaceElevated)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Voice vs SFX Balance Sliders
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StudioParamSlider(
                                label = "Voice Level",
                                valueText = "${(state.sfxSelection.voiceGain * 100).toInt()}%",
                                value = state.sfxSelection.voiceGain,
                                valueRange = 0.3f..1.4f,
                                accentColor = CyanPulse,
                                enabled = true,
                                onValueChange = onVoiceGainChange,
                                testTag = "voice_gain_slider",
                                modifier = Modifier.weight(1f),
                            )
                            StudioParamSlider(
                                label = "SFX Level",
                                valueText = "${(state.sfxSelection.sfxGain * 100).toInt()}%",
                                value = state.sfxSelection.sfxGain,
                                valueRange = 0f..1.25f,
                                accentColor = MagentaDrop,
                                enabled = true,
                                onValueChange = onSfxGainChange,
                                testTag = "sfx_gain_slider",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // --- Primary Generate & Open FX Rack Button ---
            item {
                Button(
                    onClick = onGenerateClick,
                    enabled = !state.isSynthesizing,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPulse,
                        contentColor = OnAccentDark,
                        disabledContainerColor = SurfaceElevated,
                        disabledContentColor = TextMuted,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("generate_drop_button"),
                ) {
                    if (state.isSynthesizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = CyanPulse,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.btn_building_mix),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.btn_build_mix),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }

    if (showDeviceVoicesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDeviceVoicesSheet = false },
            containerColor = SurfaceCard,
            contentColor = TextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Installed Device Voices",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
                Text(
                    text = "Select a specific speech engine voice or keep Auto to match the persona.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    onClick = {
                        onSelectDeviceVoice(null)
                        showDeviceVoicesSheet = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (state.customTtsVoiceId == null) CyanContainer else SurfaceRack,
                    border = BorderStroke(
                        1.dp,
                        if (state.customTtsVoiceId == null) CyanPulse else OutlineSubtle,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Auto (Match Persona)", style = MaterialTheme.typography.titleSmall)
                        if (state.customTtsVoiceId == null) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = CyanPulse)
                        }
                    }
                }
                state.deviceVoices.take(8).forEach { voice ->
                    val chosen = state.customTtsVoiceId == voice.id
                    Surface(
                        onClick = {
                            onSelectDeviceVoice(voice.id)
                            showDeviceVoicesSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (chosen) CyanContainer else SurfaceRack,
                        border = BorderStroke(1.dp, if (chosen) CyanPulse else OutlineSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(voice.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${voice.localeLabel} • ${voice.qualityLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            if (chosen) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = MintReady)
                            }
                        }
                    }
                }
            }
        }
    }
}
