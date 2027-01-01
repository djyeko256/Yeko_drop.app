package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.CratesScreen
import com.example.ui.DropForgeViewModel
import com.example.ui.ExportMp3Sheet
import com.example.ui.FxRackScreen
import com.example.ui.StudioScreen
import com.example.ui.StudioTab
import com.example.ui.theme.BgObsidian
import com.example.ui.theme.CoralPeak
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.DropForgeTheme
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceRack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            DropForgeTheme {
                DropForgeApp()
            }
        }
    }
}

private data class NavTabMeta(
    val tab: StudioTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val NAV_TABS = listOf(
    NavTabMeta(StudioTab.STUDIO, R.string.nav_studio, Icons.Rounded.Mic, Icons.Outlined.Mic, "nav_studio"),
    NavTabMeta(StudioTab.FX_RACK, R.string.nav_fx_rack, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_fx_rack"),
    NavTabMeta(StudioTab.CRATES, R.string.nav_crates, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_crates"),
)

@Composable
private fun DropForgeApp(
    viewModel: DropForgeViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val telemetry by viewModel.playbackTelemetry.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val drops by viewModel.exportedDrops.collectAsStateWithLifecycle()
    val customPresets by viewModel.customPresets.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    if (state.activeTab != StudioTab.STUDIO) {
        BackHandler {
            viewModel.selectTab(StudioTab.STUDIO)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian),
    ) {
        val useRail = maxWidth >= 600.dp
        val activeFxCount = state.filterSettings.activeEffectCount()

        val mainContent: @Composable (Modifier) -> Unit = { contentMod ->
            Box(modifier = contentMod) {
                when (state.activeTab) {
                    StudioTab.STUDIO -> StudioScreen(
                        state = state,
                        recordingState = recordingState,
                        onScriptChange = viewModel::updateScript,
                        onApplyTemplate = viewModel::applyScriptTemplate,
                        onSelectVoiceMode = viewModel::selectVoiceMode,
                        onSelectPersona = viewModel::selectPersona,
                        onSelectDeviceVoice = viewModel::selectDeviceVoice,
                        onTtsPitchChange = viewModel::updateTtsPitch,
                        onTtsRateChange = viewModel::updateTtsRate,
                        onStartRecording = viewModel::startRecording,
                        onStopRecording = viewModel::stopRecording,
                        onClearRecording = viewModel::clearRecording,
                        onImportAudioUri = viewModel::importAudioUri,
                        onSelectSfxSlot = viewModel::selectSfxSlot,
                        onToggleSfxPad = viewModel::toggleSfxPad,
                        onClearSfxSlot = viewModel::clearSfxSlot,
                        onSfxGainChange = viewModel::updateSfxGain,
                        onVoiceGainChange = viewModel::updateVoiceGain,
                        onGenerateClick = viewModel::generateAndOpenFxRack,
                        onJumpToFxRack = { viewModel.selectTab(StudioTab.FX_RACK) },
                    )
                    StudioTab.FX_RACK -> FxRackScreen(
                        state = state,
                        telemetry = telemetry,
                        customPresets = customPresets,
                        onTogglePlay = viewModel::togglePreviewPlay,
                        onSeek = viewModel::seekPreview,
                        onToggleLoop = viewModel::toggleLoop,
                        onToggleBypass = viewModel::toggleBypass,
                        onUpdateFilter = viewModel::updateFilter,
                        onApplyPreset = viewModel::applyFilterPreset,
                        onSaveCustomPreset = viewModel::saveCustomPreset,
                        onDeleteCustomPreset = viewModel::deleteCustomPreset,
                        onOpenExport = viewModel::openExportSheet,
                        onBackToStudio = { viewModel.selectTab(StudioTab.STUDIO) },
                    )
                    StudioTab.CRATES -> CratesScreen(
                        drops = drops,
                        playingDropId = state.playingCrateDropId,
                        playProgress = state.cratePlayProgress,
                        onTogglePlay = viewModel::toggleCratePlayback,
                        onLoadFx = viewModel::loadDropFiltersToRack,
                        onDelete = viewModel::deleteDrop,
                        onSaveCopyToUri = viewModel::saveFileToUri,
                        onBuildShareIntent = viewModel::buildShareIntent,
                        onOpenStudio = { viewModel.selectTab(StudioTab.STUDIO) },
                    )
                }
            }
        }

        Scaffold(
            containerColor = BgObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    val isError = state.errorMessage != null
                    Snackbar(
                        snackbarData = data,
                        containerColor = if (isError) CoralPeak else SurfaceCard,
                        contentColor = if (isError) Color.Black else TextPrimary,
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = SurfaceRack,
                        tonalElevation = 8.dp,
                    ) {
                        NAV_TABS.forEach { item ->
                            val selected = state.activeTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (item.tab == StudioTab.FX_RACK && activeFxCount > 0) {
                                                Badge(containerColor = CyanPulse, contentColor = Color.Black) {
                                                    Text("$activeFxCount")
                                                }
                                            } else if (item.tab == StudioTab.CRATES && drops.isNotEmpty()) {
                                                Badge(containerColor = SurfaceCard, contentColor = CyanPulse) {
                                                    Text("${drops.size}")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes),
                                        )
                                    }
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanPulse,
                                    selectedTextColor = CyanPulse,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(
                        containerColor = SurfaceRack,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                    ) {
                        NAV_TABS.forEach { item ->
                            val selected = state.activeTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanPulse,
                                    selectedTextColor = CyanPulse,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                    mainContent(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                mainContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }

    if (state.isExportSheetOpen) {
        ExportMp3Sheet(
            state = state,
            onDismiss = viewModel::dismissExportSheet,
            onTitleChange = viewModel::updateExportTitle,
            onSelectBitrate = viewModel::selectExportBitrate,
            onToggleSaveToMusic = viewModel::toggleSaveToPublicMusic,
            onStartExport = viewModel::runMp3Export,
            onSaveAsUri = viewModel::saveLastExportAs,
            onBuildShareIntent = viewModel::buildShareIntent,
            onOpenCrates = { viewModel.selectTab(StudioTab.CRATES) },
        )
    }
}
