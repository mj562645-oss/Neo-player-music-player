package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserPreferences
import com.example.playback.EqPreset
import com.example.playback.EqPresets
import com.example.playback.SleepTimerOption
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.tabularNumericStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerSheet(
    preferences: UserPreferences,
    playbackSpeed: Float,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSeconds: Int,
    onDismiss: () -> Unit,
    onToggleEq: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onUpdateBand: (Int, Int) -> Unit,
    onUpdateLoudnessGain: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit
) {
    val neo = LocalNeoTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val bandLabels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
    val speeds = listOf(0.75f, 1.0f, 1.15f, 1.25f, 1.5f, 2.0f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Equalizer & Studio FX",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Hardware DSP + Playback Speed & Sleep Timer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.equalizerEnabled,
                    onCheckedChange = onToggleEq
                )
            }

            // Smooth Bezier EQ Frequency Response Curve Canvas
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Frequency Response Curve", style = MaterialTheme.typography.labelLarge)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    ) {
                        val bands = preferences.bandLevels
                        val w = size.width
                        val h = size.height
                        val midY = h / 2f

                        drawLine(
                            color = Color.White.copy(alpha = 0.14f),
                            start = Offset(0f, midY),
                            end = Offset(w, midY),
                            strokeWidth = 2f
                        )

                        val pts = bands.mapIndexed { idx, mb ->
                            val x = (idx.toFloat() / (bands.size - 1).coerceAtLeast(1)) * w
                            val norm = (mb.toFloat() / 1200f).coerceIn(-1f, 1f)
                            val y = midY - norm * (h * 0.40f)
                            Offset(x, y)
                        }

                        if (pts.size >= 2) {
                            val curvePath = Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                for (i in 0 until pts.lastIndex) {
                                    val p0 = pts[i]
                                    val p1 = pts[i + 1]
                                    val cx = (p0.x + p1.x) / 2f
                                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                }
                            }
                            drawPath(
                                path = curvePath,
                                brush = Brush.horizontalGradient(
                                    listOf(neo.palette.accent, neo.palette.secondary)
                                ),
                                style = Stroke(width = 5f, cap = StrokeCap.Round)
                            )
                            pts.forEach { p ->
                                drawCircle(color = Color.White, radius = 7f, center = p)
                                drawCircle(color = neo.palette.accent, radius = 4f, center = p)
                            }
                        }
                    }

                    // Presets
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EqPresets.all.forEach { preset ->
                            val selected = preferences.equalizerPreset == preset.name
                            LiquidGlassChip(
                                selected = selected,
                                onClick = { onSelectPreset(preset) }
                            ) {
                                Text(
                                    text = preset.name,
                                    fontSize = 12.sp,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // 5-Band Sliders
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    preferences.bandLevels.forEachIndexed { idx, mb ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = bandLabels.getOrElse(idx) { "Band" },
                                style = tabularNumericStyle(12f, MaterialTheme.colorScheme.onSurfaceVariant),
                                modifier = Modifier.padding(end = 10.dp)
                            )
                            Slider(
                                value = mb.toFloat(),
                                onValueChange = { onUpdateBand(idx, it.toInt()) },
                                valueRange = -1200f..1200f,
                                colors = SliderDefaults.colors(
                                    thumbColor = neo.palette.accent,
                                    activeTrackColor = neo.palette.accent
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "%+.1fdB".format(mb / 100f),
                                style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurface),
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Loudness",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 10.dp)
                        )
                        Slider(
                            value = preferences.loudnessGainMb.toFloat(),
                            onValueChange = { onUpdateLoudnessGain(it.toInt()) },
                            valueRange = 0f..1000f,
                            colors = SliderDefaults.colors(
                                thumbColor = neo.palette.secondary,
                                activeTrackColor = neo.palette.secondary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "+${preferences.loudnessGainMb / 100}dB",
                            style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurface)
                        )
                    }
                }
            }

            // Playback Speed
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Playback Speed", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        speeds.forEach { spd ->
                            val selected = kotlin.math.abs(playbackSpeed - spd) < 0.02f
                            LiquidGlassChip(selected = selected, onClick = { onSelectSpeed(spd) }) {
                                Text(
                                    text = "${spd}x",
                                    fontSize = 12.sp,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Sleep Timer
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Sleep Timer", style = MaterialTheme.typography.labelLarge)
                        if (sleepRemainingSeconds > 0) {
                            Text(
                                text = "%d:%02d remaining".format(sleepRemainingSeconds / 60, sleepRemainingSeconds % 60),
                                style = tabularNumericStyle(12f, neo.palette.accent)
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SleepTimerOption.entries.forEach { opt ->
                            val selected = sleepTimerOption == opt
                            LiquidGlassChip(selected = selected, onClick = { onSelectSleepTimer(opt) }) {
                                Text(
                                    text = opt.label,
                                    fontSize = 12.sp,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
