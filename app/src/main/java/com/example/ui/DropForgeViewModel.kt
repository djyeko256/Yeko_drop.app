package com.example.ui

import android.app.Application
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioConstants
import com.example.audio.DeviceVoiceOption
import com.example.audio.DropMixer
import com.example.audio.ExportedMp3Result
import com.example.audio.MediaDecoder
import com.example.audio.Mp3Exporter
import com.example.audio.PlaybackTelemetry
import com.example.audio.RealtimeAudioEngine
import com.example.audio.RecordingState
import com.example.audio.VoiceRecorder
import com.example.audio.VoiceSynthesizer
import com.example.data.AppDatabase
import com.example.data.AudioFilterSettings
import com.example.data.CustomPresetEntity
import com.example.data.DjFilterPreset
import com.example.data.DropEntity
import com.example.data.DropRepository
import com.example.data.FactoryFilterPresets
import com.example.data.SfxSelection
import com.example.data.SfxSlot
import com.example.data.SfxType
import com.example.data.VoicePersona
import com.example.data.VoicePersonas
import com.example.data.VoiceSourceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class StudioTab { STUDIO, FX_RACK, CRATES }

data class StudioUiState(
    val activeTab: StudioTab = StudioTab.STUDIO,
    val script: String = "Yo! You are now tuned in to DJ Nova, live in the mix!",
    val voiceMode: VoiceSourceMode = VoiceSourceMode.BUILT_IN,
    val selectedPersona: VoicePersona = VoicePersonas.all.first(),
    val customTtsVoiceId: String? = null,
    val deviceVoices: List<DeviceVoiceOption> = emptyList(),
    val ttsPitch: Float = VoicePersonas.all.first().ttsPitch,
    val ttsRate: Float = VoicePersonas.all.first().ttsRate,
    val importedClipName: String? = null,
    val importedDurationMs: Long = 0L,
    val sfxSelection: SfxSelection = SfxSelection(),
    val activeSfxSlot: SfxSlot = SfxSlot.INTRO,
    val lastAuditionedSfx: SfxType? = null,
    val filterSettings: AudioFilterSettings = FactoryFilterPresets.all.first().settings,
    val activePresetId: String? = FactoryFilterPresets.all.first().id,
    val loopEnabled: Boolean = true,
    val hasGeneratedMix: Boolean = false,
    val isSynthesizing: Boolean = false,
    val waveformBars: List<Float> = List(AudioConstants.MAX_WAVEFORM_BARS) { 0.08f },
    val mixDurationMs: Long = 0L,
    val isExportSheetOpen: Boolean = false,
    val isExporting: Boolean = false,
    val lastExportResult: ExportedMp3Result? = null,
    val lastExportTitle: String = "",
    val exportTitleDraft: String = "DJ Nova Live Drop",
    val exportBitrateKbps: Int = 192,
    val saveToPublicMusic: Boolean = true,
    val playingCrateDropId: Long? = null,
    val cratePlayProgress: Float = 0f,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null,
)

class DropForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DropRepository(AppDatabase.getInstance(application).dropDao())
    private val voiceSynthesizer = VoiceSynthesizer(application)
    private val voiceRecorder = VoiceRecorder()
    private val audioEngine = RealtimeAudioEngine()

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val playbackTelemetry: StateFlow<PlaybackTelemetry> = audioEngine.telemetry
    val recordingState: StateFlow<RecordingState> = voiceRecorder.state

    val exportedDrops: StateFlow<List<DropEntity>> = repository.drops
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customPresets: StateFlow<List<CustomPresetEntity>> = repository.customPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var voiceSamples: FloatArray = FloatArray(0)
    private var recordedSamples: FloatArray = FloatArray(0)
    private var importedSamples: FloatArray = FloatArray(0)
    private var currentDryMix: FloatArray = FloatArray(0)

    private var crateMediaPlayer: MediaPlayer? = null
    private var crateProgressJob: Job? = null

    init {
        audioEngine.updateFilterSettings(_uiState.value.filterSettings)
        audioEngine.setLoopEnabled(true)
        // Load installed device TTS voices lazily
        viewModelScope.launch {
            val voices = voiceSynthesizer.getAvailableVoices()
            _uiState.update { it.copy(deviceVoices = voices) }
        }
        // Build an initial SFX preview mix so FX Rack is immediately interactive on first tap
        seedInitialDemoMix()
    }

    private fun seedInitialDemoMix() {
        viewModelScope.launch(Dispatchers.Default) {
            val dry = DropMixer.mix(FloatArray(0), _uiState.value.sfxSelection)
            currentDryMix = dry
            audioEngine.setMix(dry)
            val bars = WavCodecHelper.peaks(dry)
            _uiState.update {
                it.copy(
                    waveformBars = bars,
                    mixDurationMs = (dry.size.toLong() * 1000L) / AudioConstants.SAMPLE_RATE,
                    hasGeneratedMix = false,
                )
            }
        }
    }

    fun selectTab(tab: StudioTab) {
        if (tab != StudioTab.CRATES) stopCratePlayback()
        if (tab == StudioTab.STUDIO && _uiState.value.activeTab == StudioTab.FX_RACK) {
            audioEngine.stop()
        }
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateScript(value: String) {
        _uiState.update { it.copy(script = value.take(280)) }
    }

    fun applyScriptTemplate(text: String) {
        _uiState.update { it.copy(script = text, voiceMode = VoiceSourceMode.BUILT_IN) }
    }

    fun selectVoiceMode(mode: VoiceSourceMode) {
        _uiState.update { it.copy(voiceMode = mode, errorMessage = null) }
    }

    fun selectPersona(persona: VoicePersona, applySuggestedFx: Boolean = false) {
        _uiState.update { state ->
            val nextFx = if (applySuggestedFx) persona.suggestedFilter else state.filterSettings
            if (applySuggestedFx) audioEngine.updateFilterSettings(nextFx)
            state.copy(
                selectedPersona = persona,
                ttsPitch = persona.ttsPitch,
                ttsRate = persona.ttsRate,
                filterSettings = nextFx,
                activePresetId = if (applySuggestedFx) null else state.activePresetId,
            )
        }
    }

    fun selectDeviceVoice(voiceId: String?) {
        _uiState.update { it.copy(customTtsVoiceId = voiceId) }
    }

    fun updateTtsPitch(value: Float) {
        _uiState.update { it.copy(ttsPitch = value.coerceIn(0.45f, 1.8f)) }
    }

    fun updateTtsRate(value: Float) {
        _uiState.update { it.copy(ttsRate = value.coerceIn(0.6f, 1.7f)) }
    }

    fun selectSfxSlot(slot: SfxSlot) {
        _uiState.update { it.copy(activeSfxSlot = slot) }
    }

    fun toggleSfxPad(type: SfxType) {
        audioEngine.auditionSfx(type, _uiState.value.sfxSelection.sfxGain.coerceIn(0.35f, 1f))
        _uiState.update { state ->
            val current = state.sfxSelection
            val updated = when (state.activeSfxSlot) {
                SfxSlot.INTRO -> current.copy(introSfx = if (current.introSfx == type) null else type)
                SfxSlot.UNDERLAY -> current.copy(underlaySfx = if (current.underlaySfx == type) null else type)
                SfxSlot.OUTRO -> current.copy(outroSfx = if (current.outroSfx == type) null else type)
            }
            state.copy(sfxSelection = updated, lastAuditionedSfx = type)
        }
        rebuildMixIfVoiceReady()
    }

    fun clearSfxSlot(slot: SfxSlot) {
        _uiState.update { state ->
            val current = state.sfxSelection
            val updated = when (slot) {
                SfxSlot.INTRO -> current.copy(introSfx = null)
                SfxSlot.UNDERLAY -> current.copy(underlaySfx = null)
                SfxSlot.OUTRO -> current.copy(outroSfx = null)
            }
            state.copy(sfxSelection = updated)
        }
        rebuildMixIfVoiceReady()
    }

    fun updateSfxGain(gain: Float) {
        _uiState.update { it.copy(sfxSelection = it.sfxSelection.copy(sfxGain = gain.coerceIn(0f, 1.25f))) }
        rebuildMixIfVoiceReady()
    }

    fun updateVoiceGain(gain: Float) {
        _uiState.update { it.copy(sfxSelection = it.sfxSelection.copy(voiceGain = gain.coerceIn(0.2f, 1.4f))) }
        rebuildMixIfVoiceReady()
    }

    // --- Custom Voice Recording ---
    fun startRecording() {
        audioEngine.stop()
        stopCratePlayback()
        voiceRecorder.startRecording(maxDurationMs = 20_000L) { result ->
            result.onSuccess { samples ->
                recordedSamples = samples
                _uiState.update {
                    it.copy(
                        voiceMode = VoiceSourceMode.RECORD,
                        snackbarMessage = "Custom voice recorded (${formatMs((samples.size * 1000L) / AudioConstants.SAMPLE_RATE)})",
                    )
                }
                rebuildMixIfVoiceReady()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Recording failed.") }
            }
        }
    }

    fun stopRecording() {
        voiceRecorder.stopRecording()
    }

    fun clearRecording() {
        recordedSamples = FloatArray(0)
        voiceRecorder.clearTake()
    }

    // --- Custom Audio Import ---
    fun importAudioUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSynthesizing = true, errorMessage = null) }
            val result = MediaDecoder.decodeUri(getApplication(), uri)
            result.onSuccess { clip ->
                importedSamples = clip.samples
                _uiState.update {
                    it.copy(
                        isSynthesizing = false,
                        voiceMode = VoiceSourceMode.IMPORT,
                        importedClipName = clip.displayName,
                        importedDurationMs = clip.durationMs,
                        exportTitleDraft = "${clip.displayName} Drop".take(36),
                        snackbarMessage = "Imported \"${clip.displayName}\"",
                    )
                }
                rebuildMixIfVoiceReady()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSynthesizing = false,
                        errorMessage = err.message ?: "Could not import audio file.",
                    )
                }
            }
        }
    }

    // --- Synthesize & Mix ---
    fun generateAndOpenFxRack() {
        val state = _uiState.value
        stopCratePlayback()
        viewModelScope.launch {
            _uiState.update { it.copy(isSynthesizing = true, errorMessage = null) }

            val activeVoice: FloatArray = when (state.voiceMode) {
                VoiceSourceMode.BUILT_IN -> {
                    val res = voiceSynthesizer.synthesizeToFloat(
                        text = state.script,
                        persona = state.selectedPersona,
                        customVoiceId = state.customTtsVoiceId,
                        pitchOverride = state.ttsPitch,
                        rateOverride = state.ttsRate,
                    )
                    res.getOrElse { err ->
                        _uiState.update {
                            it.copy(
                                isSynthesizing = false,
                                errorMessage = err.message ?: "Speech synthesis failed.",
                            )
                        }
                        return@launch
                    }
                }
                VoiceSourceMode.RECORD -> {
                    if (recordedSamples.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isSynthesizing = false,
                                errorMessage = "Record your voice first before opening the FX Rack.",
                            )
                        }
                        return@launch
                    }
                    recordedSamples
                }
                VoiceSourceMode.IMPORT -> {
                    if (importedSamples.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isSynthesizing = false,
                                errorMessage = "Import an audio clip first.",
                            )
                        }
                        return@launch
                    }
                    importedSamples
                }
            }

            voiceSamples = activeVoice
            val dryMix = withContext(Dispatchers.Default) {
                DropMixer.mix(activeVoice, state.sfxSelection)
            }
            val bars = withContext(Dispatchers.Default) { WavCodecHelper.peaks(dryMix) }
            currentDryMix = dryMix
            audioEngine.setMix(dryMix)
            audioEngine.updateFilterSettings(state.filterSettings)

            val suggestedTitle = state.script
                .split(Regex("\\s+"))
                .take(4)
                .joinToString(" ")
                .replace(Regex("[^a-zA-Z0-9 ]"), "")
                .trim()
                .ifBlank { "My DJ Drop" }

            _uiState.update {
                it.copy(
                    isSynthesizing = false,
                    hasGeneratedMix = true,
                    waveformBars = bars,
                    mixDurationMs = (dryMix.size.toLong() * 1000L) / AudioConstants.SAMPLE_RATE,
                    activeTab = StudioTab.FX_RACK,
                    exportTitleDraft = if (state.voiceMode == VoiceSourceMode.IMPORT && state.importedClipName != null) {
                        "${state.importedClipName} Drop".take(36)
                    } else suggestedTitle,
                    lastExportResult = null,
                )
            }
            audioEngine.play()
        }
    }

    private fun rebuildMixIfVoiceReady() {
        val activeVoice = when (_uiState.value.voiceMode) {
            VoiceSourceMode.BUILT_IN -> voiceSamples
            VoiceSourceMode.RECORD -> recordedSamples
            VoiceSourceMode.IMPORT -> importedSamples
        }
        val mixSource = if (activeVoice.isNotEmpty()) activeVoice else FloatArray(0)
        viewModelScope.launch(Dispatchers.Default) {
            val dry = DropMixer.mix(mixSource, _uiState.value.sfxSelection)
            val bars = WavCodecHelper.peaks(dry)
            currentDryMix = dry
            audioEngine.setMix(dry)
            _uiState.update {
                it.copy(
                    waveformBars = bars,
                    mixDurationMs = (dry.size.toLong() * 1000L) / AudioConstants.SAMPLE_RATE,
                    hasGeneratedMix = activeVoice.isNotEmpty(),
                )
            }
        }
    }

    // --- Real-Time Custom Audio Filter Controls ---
    fun updateFilter(transform: (AudioFilterSettings) -> AudioFilterSettings) {
        val updated = transform(_uiState.value.filterSettings)
        audioEngine.updateFilterSettings(updated)
        _uiState.update {
            it.copy(
                filterSettings = updated,
                activePresetId = null,
            )
        }
    }

    fun applyFilterPreset(preset: DjFilterPreset) {
        val settings = preset.settings.copy(bypass = false)
        audioEngine.updateFilterSettings(settings)
        _uiState.update {
            it.copy(
                filterSettings = settings,
                activePresetId = preset.id,
            )
        }
    }

    fun toggleBypass() {
        val next = _uiState.value.filterSettings.copy(bypass = !_uiState.value.filterSettings.bypass)
        audioEngine.updateFilterSettings(next)
        _uiState.update { it.copy(filterSettings = next) }
    }

    fun toggleLoop() {
        val next = !_uiState.value.loopEnabled
        audioEngine.setLoopEnabled(next)
        _uiState.update { it.copy(loopEnabled = next) }
    }

    fun togglePreviewPlay() {
        stopCratePlayback()
        if (currentDryMix.isEmpty()) {
            rebuildMixIfVoiceReady()
            return
        }
        audioEngine.togglePlay()
    }

    fun seekPreview(progress: Float) {
        audioEngine.seekTo(progress)
    }

    fun saveCustomPreset(name: String) {
        viewModelScope.launch {
            val id = repository.saveCustomPreset(name, _uiState.value.filterSettings)
            _uiState.update {
                it.copy(
                    activePresetId = "custom_$id",
                    snackbarMessage = "Preset \"${name.trim().ifEmpty { "Custom FX" }}\" saved",
                )
            }
        }
    }

    fun deleteCustomPreset(preset: CustomPresetEntity) {
        viewModelScope.launch {
            repository.deleteCustomPreset(preset)
            _uiState.update { it.copy(snackbarMessage = "Preset deleted") }
        }
    }

    // --- MP3 Export ---
    fun openExportSheet() {
        audioEngine.stop()
        _uiState.update { it.copy(isExportSheetOpen = true, lastExportResult = null, errorMessage = null) }
    }

    fun dismissExportSheet() {
        if (!_uiState.value.isExporting) {
            _uiState.update { it.copy(isExportSheetOpen = false) }
        }
    }

    fun updateExportTitle(title: String) {
        _uiState.update { it.copy(exportTitleDraft = title.take(48)) }
    }

    fun selectExportBitrate(kbps: Int) {
        _uiState.update { it.copy(exportBitrateKbps = kbps) }
    }

    fun toggleSaveToPublicMusic() {
        _uiState.update { it.copy(saveToPublicMusic = !it.saveToPublicMusic) }
    }

    fun runMp3Export() {
        val state = _uiState.value
        if (state.isExporting) return
        val mix = currentDryMix
        if (mix.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Generate a drop first before exporting.") }
            return
        }
        val title = state.exportTitleDraft.trim().ifBlank { "YEKO DROP" }

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, errorMessage = null) }
            val result = Mp3Exporter.exportMp3(
                context = getApplication(),
                dryMix = mix,
                filterSettings = state.filterSettings,
                title = title,
                bitrateKbps = state.exportBitrateKbps,
                saveToPublicMusic = state.saveToPublicMusic,
            )
            result.onSuccess { exported ->
                val voiceLabel = when (state.voiceMode) {
                    VoiceSourceMode.BUILT_IN -> state.selectedPersona.name
                    VoiceSourceMode.RECORD -> "Custom Mic"
                    VoiceSourceMode.IMPORT -> state.importedClipName ?: "Imported Voice"
                }
                repository.saveDrop(
                    DropEntity(
                        title = title,
                        script = if (state.voiceMode == VoiceSourceMode.BUILT_IN) state.script else voiceLabel,
                        voiceLabel = voiceLabel,
                        filterSummary = state.filterSettings.summaryLine(),
                        filterJson = state.filterSettings.toJsonString(),
                        sfxSummary = DropMixer.formatSfxSummary(state.sfxSelection),
                        filePath = exported.internalFile.absolutePath,
                        publicUri = exported.publicUri?.toString(),
                        durationMs = exported.durationMs,
                        bitrateKbps = exported.bitrateKbps,
                        fileSizeBytes = exported.fileSizeBytes,
                    )
                )
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        lastExportResult = exported,
                        lastExportTitle = title,
                        snackbarMessage = if (exported.publicUri != null) {
                            "Saved MP3 to Music/YEKO DROP & Crates"
                        } else {
                            "Saved MP3 to Crates"
                        },
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = err.message ?: "MP3 export failed.",
                    )
                }
            }
        }
    }

    fun saveLastExportAs(destination: Uri) {
        val file = _uiState.value.lastExportResult?.internalFile ?: return
        saveFileToUri(file, destination)
    }

    fun saveFileToUri(file: File, destination: Uri) {
        viewModelScope.launch {
            Mp3Exporter.copyFileToUri(getApplication(), file, destination)
                .onSuccess {
                    _uiState.update { it.copy(snackbarMessage = "MP3 copy exported successfully") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Could not save copy.") }
                }
        }
    }

    fun buildShareIntent(file: File, title: String): Intent? {
        return runCatching {
            val ctx = getApplication<Application>()
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = "audio/mpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    // --- Crates Playback & Actions ---
    fun toggleCratePlayback(drop: DropEntity) {
        if (_uiState.value.playingCrateDropId == drop.id) {
            stopCratePlayback()
            return
        }
        audioEngine.stop()
        stopCratePlayback()
        val file = File(drop.filePath)
        if (!file.exists()) {
            _uiState.update { it.copy(errorMessage = "Audio file not found on device.") }
            return
        }
        val mp = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener { stopCratePlayback() }
                start()
            }
        }.getOrNull()

        if (mp == null) {
            _uiState.update { it.copy(errorMessage = "Could not play MP3 preview.") }
            return
        }

        crateMediaPlayer = mp
        _uiState.update { it.copy(playingCrateDropId = drop.id, cratePlayProgress = 0f) }
        crateProgressJob = viewModelScope.launch {
            while (crateMediaPlayer != null) {
                val dur = mp.duration.coerceAtLeast(1)
                val pos = mp.currentPosition.coerceIn(0, dur)
                _uiState.update { it.copy(cratePlayProgress = pos.toFloat() / dur) }
                delay(60L)
            }
        }
    }

    fun stopCratePlayback() {
        crateProgressJob?.cancel()
        crateProgressJob = null
        runCatching {
            crateMediaPlayer?.stop()
            crateMediaPlayer?.release()
        }
        crateMediaPlayer = null
        _uiState.update { it.copy(playingCrateDropId = null, cratePlayProgress = 0f) }
    }

    fun loadDropFiltersToRack(drop: DropEntity) {
        val settings = AudioFilterSettings.fromJsonString(drop.filterJson)
        audioEngine.updateFilterSettings(settings)
        _uiState.update {
            it.copy(
                filterSettings = settings,
                activePresetId = null,
                activeTab = StudioTab.FX_RACK,
                snackbarMessage = "Loaded FX from \"${drop.title}\"",
            )
        }
    }

    fun deleteDrop(drop: DropEntity) {
        if (_uiState.value.playingCrateDropId == drop.id) stopCratePlayback()
        viewModelScope.launch {
            repository.deleteDrop(drop)
            _uiState.update { it.copy(snackbarMessage = "Deleted \"${drop.title}\"") }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(snackbarMessage = null, errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
        voiceSynthesizer.release()
        voiceRecorder.release()
        stopCratePlayback()
    }
}

private object WavCodecHelper {
    fun peaks(samples: FloatArray): List<Float> =
        com.example.audio.WavCodec.computeWaveformBars(samples, AudioConstants.MAX_WAVEFORM_BARS)
}

fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000.0)
    return if (totalSec < 60) {
        "%.1fs".format(totalSec)
    } else {
        val m = (totalSec / 60).toInt()
        val s = (totalSec % 60).toInt()
        "%d:%02d".format(m, s)
    }
}

fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> "%.2f MB".format(bytes / (1024f * 1024f))
    }
}
