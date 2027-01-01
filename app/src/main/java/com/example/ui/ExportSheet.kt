package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmberVu
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.JetBrainsMonoFamily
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
fun ExportMp3Sheet(
    state: StudioUiState,
    onDismiss: () -> Unit,
    onTitleChange: (String) -> Unit,
    onSelectBitrate: (Int) -> Unit,
    onToggleSaveToMusic: () -> Unit,
    onStartExport: () -> Unit,
    onSaveAsUri: (android.net.Uri) -> Unit,
    onBuildShareIntent: (java.io.File, String) -> Intent?,
    onOpenCrates: () -> Unit,
) {
    val context = LocalContext.current
    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mpeg"),
        onResult = { uri ->
            if (uri != null) onSaveAsUri(uri)
        }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.export_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
            )

            val doneResult = state.lastExportResult
            if (doneResult != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MintReady.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MintReady.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MintReady,
                            modifier = Modifier.size(28.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.export_done),
                                style = MaterialTheme.typography.titleSmall,
                                color = MintReady,
                            )
                            Text(
                                text = "${doneResult.bitrateKbps} kbps MP3 • ${formatMs(doneResult.durationMs)} • ${formatBytes(doneResult.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = TextSecondary,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val safe = state.lastExportTitle.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                            createDocLauncher.launch("${safe}.mp3")
                        },
                        border = BorderStroke(1.dp, CyanPulse),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_save_as_button"),
                    ) {
                        Icon(Icons.Rounded.FolderCopy, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save As", color = CyanPulse)
                    }
                    Button(
                        onClick = {
                            onBuildShareIntent(doneResult.internalFile, state.lastExportTitle)?.let { intent ->
                                context.startActivity(Intent.createChooser(intent, "Share MP3 Drop"))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberVu, contentColor = OnAccentDark),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_share_button"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.export_share))
                    }
                }
                Button(
                    onClick = {
                        onDismiss()
                        onOpenCrates()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = OnAccentDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("export_open_crates_button"),
                ) {
                    Text("View in Crates Library", fontWeight = FontWeight.Bold)
                }
            } else {
                OutlinedTextField(
                    value = state.exportTitleDraft,
                    onValueChange = onTitleChange,
                    label = { Text(stringResource(R.string.export_title_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_title_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPulse,
                        unfocusedBorderColor = OutlineActive,
                        focusedContainerColor = SurfaceRack,
                        unfocusedContainerColor = SurfaceRack,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                )

                Text(
                    text = "Active FX Chain: ${state.filterSettings.summaryLine()}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = CyanPulse,
                )

                Text(
                    text = stringResource(R.string.export_bitrate_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(128 to "128 kbps", 192 to "192 kbps", 320 to "320 kbps").forEach { (kbps, lbl) ->
                        QuickValueChip(
                            label = lbl,
                            selected = state.exportBitrateKbps == kbps,
                            accentColor = AmberVu,
                            onClick = { onSelectBitrate(kbps) },
                            testTag = "bitrate_$kbps",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceRack,
                    border = BorderStroke(1.dp, OutlineSubtle),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.export_save_music),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = "44.1 kHz MP3 encoded with LAME DSP",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                        Switch(
                            checked = state.saveToPublicMusic,
                            onCheckedChange = { onToggleSaveToMusic() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnAccentDark,
                                checkedTrackColor = CyanPulse,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = SurfaceElevated,
                            ),
                        )
                    }
                }

                Button(
                    onClick = onStartExport,
                    enabled = !state.isExporting,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberVu,
                        contentColor = OnAccentDark,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("confirm_export_mp3_button"),
                ) {
                    if (state.isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = OnAccentDark,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Rendering Filters & Encoding MP3…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Render & Download MP3", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
