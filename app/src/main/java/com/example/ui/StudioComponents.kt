package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberVu
import com.example.ui.theme.CoralPeak
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MintReady
import com.example.ui.theme.OutlineActive
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHighest
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs

@Composable
fun StudioWaveformView(
    bars: List<Float>,
    progress: Float,
    isPlaying: Boolean,
    isBypassed: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = if (isBypassed) AmberVu else CyanPulse
    val inactiveColor = SurfaceHighest

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0B10))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val p = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek(p)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val p = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek(p)
                }
            }
            .testTag("waveform_scrubber")
    ) {
        val count = bars.size.coerceAtLeast(1)
        val totalGap = size.width * 0.34f
        val gap = totalGap / count
        val barWidth = ((size.width - totalGap) / count).coerceAtLeast(2f)
        val centerY = size.height / 2f
        val maxHalf = size.height * 0.42f

        // Center subtle axis line
        drawLine(
            color = OutlineSubtle.copy(alpha = 0.6f),
            start = Offset(0f, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = 1f,
        )

        bars.forEachIndexed { idx, amp ->
            val x = idx * (barWidth + gap) + gap / 2f
            val barProgress = idx.toFloat() / count
            val passed = isPlaying && barProgress <= progress
            val halfH = (amp.coerceIn(0.06f, 1f) * maxHalf).coerceAtLeast(3f)
            val color = when {
                passed -> activeColor
                isPlaying -> activeColor.copy(alpha = 0.28f)
                else -> if (amp > 0.5f) activeColor.copy(alpha = 0.52f) else inactiveColor
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, centerY - halfH),
                size = Size(barWidth, halfH * 2f),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }

        // Glowing playhead line
        if (isPlaying || progress > 0.005f) {
            val headX = (progress.coerceIn(0f, 1f) * size.width)
            drawLine(
                color = AmberVu.copy(alpha = 0.35f),
                start = Offset(headX, 0f),
                end = Offset(headX, size.height),
                strokeWidth = 6f,
            )
            drawLine(
                color = AmberVu,
                start = Offset(headX, 0f),
                end = Offset(headX, size.height),
                strokeWidth = 2.5f,
            )
        }
    }
}

@Composable
fun VuMeterBar(
    level: Float,
    modifier: Modifier = Modifier,
    segments: Int = 18,
    label: String? = null,
) {
    val animatedLevel by animateFloatAsState(
        targetValue = level.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 60),
        label = "vu_level",
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
            )
        }
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
        ) {
            val gap = 3.dp.toPx()
            val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(2f)
            val litCount = (animatedLevel * segments).toInt()
            for (i in 0 until segments) {
                val frac = i.toFloat() / segments
                val baseColor = when {
                    frac >= 0.82f -> CoralPeak
                    frac >= 0.60f -> AmberVu
                    else -> MintReady
                }
                val isLit = i < litCount
                drawRoundRect(
                    color = if (isLit) baseColor else SurfaceHighest.copy(alpha = 0.65f),
                    topLeft = Offset(i * (segW + gap), 0f),
                    size = Size(segW, size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        }
        val dbText = if (animatedLevel < 0.01f) "-∞" else {
            val db = (20.0 * kotlin.math.log10(animatedLevel.toDouble())).coerceAtLeast(-48.0)
            "%+.0f".format(db)
        }
        Text(
            text = "$dbText dB",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = if (animatedLevel > 0.88f) CoralPeak else TextSecondary,
            modifier = Modifier.width(44.dp),
        )
    }
}

@Composable
fun RackModuleCard(
    title: String,
    subtitle: String,
    enabled: Boolean,
    accentColor: Color,
    onToggleEnabled: (Boolean) -> Unit,
    onReset: () -> Unit,
    switchTestTag: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderColor by animateColorAsState(
        targetValue = if (enabled) accentColor.copy(alpha = 0.55f) else OutlineSubtle,
        label = "rack_border",
    )
    val ledColor by animateColorAsState(
        targetValue = if (enabled) accentColor else SurfaceHighest,
        label = "rack_led",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = if (enabled) 4.dp else 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(ledColor)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (enabled) TextPrimary else TextSecondary,
                        )
                        if (badge != null) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (enabled) accentColor.copy(alpha = 0.16f)
                                        else SurfaceElevated
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (enabled) accentColor else TextMuted,
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
                IconButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("${switchTestTag}_reset"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reset $title",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag(switchTestTag),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF061014),
                        checkedTrackColor = accentColor,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = SurfaceElevated,
                        uncheckedBorderColor = OutlineActive,
                    ),
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun StudioParamSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) TextSecondary else TextMuted,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp,
                ),
                color = if (enabled) accentColor else TextMuted,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = SurfaceHighest,
                disabledThumbColor = TextMuted,
                disabledActiveTrackColor = OutlineActive,
                disabledInactiveTrackColor = SurfaceElevated,
            ),
        )
    }
}

@Composable
fun QuickValueChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accentColor.copy(alpha = 0.2f) else SurfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor else OutlineSubtle,
        ),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = if (selected) accentColor else TextSecondary,
                maxLines = 1,
            )
        }
    }
}

fun formatSemitones(st: Float): String {
    if (abs(st) < 0.05f) return "0.0 st"
    val sign = if (st > 0f) "+" else ""
    return "$sign${"%.1f".format(st)} st"
}

fun formatHz(hz: Float): String {
    return if (hz >= 1000f) "%.1f kHz".format(hz / 1000f) else "${hz.toInt()} Hz"
}

fun studioGradientBrush(accent: Color): Brush {
    return Brush.linearGradient(
        colors = listOf(accent, CyanPulse.copy(alpha = 0.85f))
    )
}
