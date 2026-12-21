package com.neoplayer.app.ui.screens

import com.neoplayer.app.ui.theme.BrowseBottomSheet

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.UserPreferences
import com.neoplayer.app.playback.EqBands
import com.neoplayer.app.playback.EqPreset
import com.neoplayer.app.playback.EqPresets
import com.neoplayer.app.playback.SleepTimerOption
import com.neoplayer.app.ui.components.FluidTrackSlider
import com.neoplayer.app.ui.components.NeoFluidSwitch
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LiquidGlassChip
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.tabularNumericStyle
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.readableSp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The 10-band graphic equaliser.
 *
 * Behaves like the equaliser in any other music player: ten vertical sliders on a fixed dB grid,
 * drag any of them (straight up and down or sideways through its neighbours), a live response curve
 * above, horizontal-scrolling preset chips, reset, and the device's own bass boost.
 *
 * Everything scales off the real window size, so a 320dp-wide / 480dp-tall phone gets the same
 * controls without clipping, scrolling the sheet instead of squashing the graph.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onResetEqualizer: () -> Unit = {},
    onSetBassBoost: (Int) -> Unit = {},
    onSetVolumeNormalization: (Boolean) -> Unit = {}
) {
    val neo = LocalNeoTheme.current
    // Full height, not half: a form you cannot reach the bottom of is the same as a form
    // with missing fields.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.94f).dp
    val speeds = listOf(0.75f, 1.0f, 1.15f, 1.25f, 1.5f, 2.0f)

    // Shared metrics rather than a private LocalConfiguration read: this sheet was the last screen
    // still judging screen size on its own, which is how it ended up disagreeing with the rest.
    val metrics = LocalScreenMetrics.current
    val compactWidth = metrics.compactWidth
    val compactHeight = metrics.compactHeight
    val gutter = if (compactWidth) 10.dp else 20.dp

    var presetsExpanded by remember { mutableStateOf(false) }
    val bands = preferences.bandLevels

    // Local copy so a drag is never fought by the DataStore round-trip: the finger wins, and the
    // persisted value (written at most every 90ms) agrees a few frames later.
    var liveBands by remember { mutableStateOf(EqBands.normalise(bands)) }

    // Adopt a preset chosen anywhere else (Reset in another screen, a chip tap) without ever
    // fighting our own drags: "Custom" carries no curve, so it is ignored here.
    androidx.compose.runtime.LaunchedEffect(preferences.equalizerPreset) {
        val target = EqPresets.all.firstOrNull {
            it.name.equals(preferences.equalizerPreset, ignoreCase = true)
        } ?: return@LaunchedEffect
        val wanted = EqBands.normalise(target.bandOffsetsMb)
        if (wanted != EqBands.normalise(liveBands)) liveBands = wanted
    }

    // A hand-drawn fader bank cannot reflow, so on a large system font it gains height instead of
    // squeezing the ten track slots until they overlap.
    val faderBankHeight = metrics.rowHeight(if (compactHeight) 176.dp else 208.dp, grow = 0.28f)

    BrowseBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(if (compactHeight) 0.94f else 0.88f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = gutter, end = gutter, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactHeight) 10.dp else 14.dp)
            ) {
                // ---- Header ----------------------------------------------------------------
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Equalizer",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = if (compactWidth) 25.sp else 30.sp
                            )
                        )
                        if (!compactWidth) {
                            Text(
                                text = "Shape your sound · ${preferences.equalizerPreset}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = preferences.equalizerPreset,
                                style = MaterialTheme.typography.labelSmall,
                                color = neo.activeAccent,
                                maxLines = 1
                            )
                        }
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("eq_done")) {
                        Text("Done", color = neo.activeAccent, fontWeight = FontWeight.SemiBold)
                    }
                }

                LiquidGlassCard(shape = RoundedCornerShape(24.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Equalizer", fontWeight = FontWeight.SemiBold)
                            Text(if (preferences.equalizerEnabled) "Customise your listening" else "Off · original sound",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    NeoFluidSwitch(
                        checked = preferences.equalizerEnabled,
                        onCheckedChange = onToggleEq
                    )
                    }
                }

                // ---- Live response curve ---------------------------------------------------
                LiquidGlassCard(shape = RoundedCornerShape(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Response",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (preferences.equalizerEnabled) "Curve enabled" else "Bypassed",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (preferences.equalizerEnabled) Color(0xFF30D158)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        EqResponseCurve(
                            levelsMb = if (preferences.equalizerEnabled) liveBands else EqBands.flat(),
                            accent = neo.activeAccent,
                            secondary = neo.palette.secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (compactHeight) 62.dp else 78.dp)
                        )
                    }
                }

                // ---- The ten faders --------------------------------------------------------
                LiquidGlassCard(shape = RoundedCornerShape(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "10-Band Equalizer",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "dB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // The fader bank scrolls sideways on narrow phones so the sliders never
                        // become hairline-thin; on a comfortable phone all ten fit at once.
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val slot = when {
                                maxWidth >= 560.dp -> 40.dp
                                maxWidth >= 440.dp -> 32.dp
                                maxWidth >= 360.dp -> 28.dp
                                else -> 30.dp
                            }
                            val needsScroll = slot * EqBands.COUNT > maxWidth
                            val rowModifier = if (needsScroll) {
                                Modifier.horizontalScroll(rememberScrollState())
                            } else {
                                Modifier.fillMaxWidth()
                            }
                            // The faders are a fixed-height bank drawn by hand, so the one thing
                            // that must not scale with the system font is the band label inside
                            // them (see EqBandFader). The bank itself grows a little with it.
                            Row(
                                modifier = rowModifier.height(faderBankHeight),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                for (index in 0 until EqBands.COUNT) {
                                    EqBandFader(
                                        index = index,
                                        label = EqBands.LABELS[index],
                                        valueMb = liveBands.getOrElse(index) { 0 },
                                        accent = neo.activeAccent,
                                        secondary = neo.palette.secondary,
                                        slotWidth = slot,
                                        onChange = { newValue ->
                                            liveBands = liveBands.toMutableList().apply {
                                                set(index, newValue)
                                            }
                                            onUpdateBand(index, newValue)
                                        },
                                        modifier = Modifier
                                            .testTag("eq_band_$index")
                                            .semantics {
                                                contentDescription =
                                                    "Band ${EqBands.LABELS[index]} hertz, ${EqBands.formatDb(liveBands.getOrElse(index) { 0 })}"
                                            }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "-12",
                                    style = tabularNumericStyle(10f, MaterialTheme.colorScheme.onSurfaceVariant)
                                )
                            }
                            LiquidGlassChip(selected = false, onClick = onResetEqualizer) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("Reset", fontSize = 11.5.sp)
                            }
                            Text(
                                "+12",
                                style = tabularNumericStyle(10f, MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                        }
                    }
                }

                // iOS-style inset preset selector; reuse the same DSP presets and callbacks.
                LiquidGlassCard(shape = RoundedCornerShape(24.dp)) {
                    Box {
                        Row(Modifier.fillMaxWidth().clickable { presetsExpanded = true }
                            .padding(vertical = 8.dp).testTag("eq_preset_selector"),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Preset", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(preferences.equalizerPreset, color = neo.activeAccent)
                            Icon(Icons.Filled.ExpandMore, "Choose preset", tint = neo.activeAccent)
                        }
                        DropdownMenu(expanded = presetsExpanded, onDismissRequest = { presetsExpanded = false }) {
                            EqPresets.all.forEach { preset ->
                                val selected = preferences.equalizerPreset.equals(preset.name, ignoreCase = true)
                                DropdownMenuItem(
                                    text = { Text(preset.name) },
                                    trailingIcon = { if (selected) Icon(Icons.Filled.Check, "Selected", tint = neo.activeAccent) },
                                    onClick = {
                                        liveBands = EqBands.normalise(preset.bandOffsetsMb)
                                        onSelectPreset(preset)
                                        presetsExpanded = false
                                    },
                                    modifier = Modifier.testTag("eq_preset_${preset.name.lowercase().replace(' ', '_')}")
                                )
                            }
                        }
                    }
                }

                // ---- Bass boost + loudness -------------------------------------------------
                LiquidGlassCard(shape = RoundedCornerShape(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Bass Boost",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "${preferences.bassBoostLevel / 10}%",
                                style = tabularNumericStyle(11.5f, neo.activeAccent)
                            )
                        }
                        FluidTrackSlider(
                            value = preferences.bassBoostLevel.toFloat(),
                            onValueChange = { onSetBassBoost(it.roundToInt()) },
                            valueRange = 0f..1000f,
                            activeTrackColor = neo.activeAccent,
                            inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
                            thumbColor = MaterialTheme.colorScheme.onSurface
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    "Volume Normalization",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    "Measures mono/stereo audio live toward −14 LUFS; settles as each song plays. Peak-limited, not whole-file analysis.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = if (compactWidth) 11.sp else 12.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            NeoFluidSwitch(
                                checked = preferences.volumeNormalization,
                                onCheckedChange = onSetVolumeNormalization
                            )
                        }

                        if (preferences.volumeNormalization) {
                            Text(
                                "Manual gain is bypassed while normalization is on. EQ and bass boost can still change the final loudness.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Gain",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(if (compactWidth) 40.dp else 52.dp)
                            )
                            FluidTrackSlider(
                                value = preferences.loudnessGainMb.toFloat(),
                                onValueChange = { onUpdateLoudnessGain(it.toInt()) },
                                valueRange = 0f..1200f,
                                activeTrackColor = neo.palette.secondary,
                                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
                                thumbColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = EqBands.formatDb(preferences.loudnessGainMb),
                                style = tabularNumericStyle(11f, MaterialTheme.colorScheme.onSurface),
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .width(if (compactWidth) 58.dp else 66.dp),
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }

                // ---- Playback speed & sleep timer ------------------------------------------
                LiquidGlassCard(shape = RoundedCornerShape(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Playback Speed",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            speeds.forEach { spd ->
                                val selected = abs(playbackSpeed - spd) < 0.01f
                                LiquidGlassChip(selected = selected, onClick = { onSelectSpeed(spd) }) {
                                    Text(
                                        text = "${spd}x",
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Sleep Timer",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            if (sleepRemainingSeconds > 0) {
                                Text(
                                    text = "${sleepRemainingSeconds / 60}m ${sleepRemainingSeconds % 60}s left",
                                    style = tabularNumericStyle(11.5f, neo.activeAccent)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SleepTimerOption.entries.forEach { opt ->
                                val selected = sleepTimerOption == opt
                                LiquidGlassChip(selected = selected, onClick = { onSelectSleepTimer(opt) }) {
                                    Text(
                                        text = opt.label,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * One vertical fader: 0 dB tick in the middle, ±12 dB travel, a fill from 0 dB to the current value
 * and a thumb. Dragging anywhere in the column moves it, so a finger does not have to hit a 16dp
 * dot.
 */
@Composable
private fun EqBandFader(
    index: Int,
    label: String,
    valueMb: Int,
    accent: Color,
    secondary: Color,
    slotWidth: androidx.compose.ui.unit.Dp,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val range = (EqBands.MAX_MB - EqBands.MIN_MB).toFloat()
    val animated by animateFloatAsState(
        targetValue = (valueMb - EqBands.MIN_MB) / range,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 900f),
        label = "eqBand$index"
    )
    val dbText = EqBands.shortDb(valueMb)

    var trackHeightPx by remember { mutableStateOf(1f) }

    fun commitFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val mb = (EqBands.MIN_MB + clamped * range).roundToInt()
        // Snap to whole deciBels-per-ten so the readout does not flicker on noise.
        onChange((mb / 10) * 10)
    }

    Column(
        modifier = modifier.width(slotWidth),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = dbText,
            fontSize = readableSp(9.5f),
            fontWeight = FontWeight.SemiBold,
            color = if (abs(valueMb) < 5) MaterialTheme.colorScheme.onSurfaceVariant else accent,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .width(if (slotWidth >= 34.dp) 22.dp else 18.dp)
                .pointerInput(index) {
                    detectTapGestures { offset ->
                        trackHeightPx = size.height.toFloat().coerceAtLeast(1f)
                        commitFraction(1f - (offset.y / trackHeightPx))
                    }
                }
                .pointerInput(index) {
                    detectDragGestures { change, _ ->
                        trackHeightPx = size.height.toFloat().coerceAtLeast(1f)
                        change.consume()
                        commitFraction(1f - (change.position.y / trackHeightPx))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxHeight().fillMaxWidth()) {
                val trackW = 5.dp.toPx()
                val cx = size.width / 2f
                val top = 6.dp.toPx()
                val bottom = size.height - 6.dp.toPx()
                val usable = (bottom - top).coerceAtLeast(1f)
                val centreY = top + usable / 2f
                val valueY = bottom - animated * usable

                // Rail
                drawRoundRect(
                    color = ink.copy(alpha = 0.13f),
                    topLeft = Offset(cx - trackW / 2f, top),
                    size = androidx.compose.ui.geometry.Size(trackW, usable),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackW / 2f)
                )
                // 0 dB centre tick
                drawLine(
                    color = ink.copy(alpha = 0.30f),
                    start = Offset(cx - 9.dp.toPx(), centreY),
                    end = Offset(cx + 9.dp.toPx(), centreY),
                    strokeWidth = 1.2.dp.toPx()
                )
                // Fill from 0 dB towards the current value
                drawRoundRect(
                    color = accent.copy(alpha = 0.30f),
                    topLeft = Offset(cx - trackW / 2f, minOf(centreY, valueY)),
                    size = androidx.compose.ui.geometry.Size(trackW, abs(valueY - centreY).coerceAtLeast(1f)),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackW / 2f)
                )
                // Thumb
                drawCircle(
                    brush = Brush.verticalGradient(listOf(ink, secondary)),
                    radius = 8.dp.toPx(),
                    center = Offset(cx, valueY)
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.22f),
                    radius = 8.dp.toPx(),
                    center = Offset(cx, valueY),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = readableSp(9.5f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

/** Smooth response curve over a subtle dB grid. */
@Composable
private fun EqResponseCurve(
    levelsMb: List<Int>,
    accent: Color,
    secondary: Color,
    modifier: Modifier = Modifier
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val amplitude = h * 0.42f

        // dB grid: -12, -6, 0, +6, +12
        listOf(-1f, -0.5f, 0f, 0.5f, 1f).forEach { level ->
            val y = midY - level * amplitude
            drawLine(
                color = ink.copy(alpha = if (level == 0f) 0.22f else 0.09f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (level == 0f) 1.4f else 1f
            )
        }

        val levels = EqBands.normalise(levelsMb)
        val points = levels.mapIndexed { index, mb ->
            val x = (index.toFloat() / (EqBands.COUNT - 1)) * w
            val y = midY - EqBands.normalised(mb) * amplitude
            Offset(x, y)
        }

        if (points.size >= 2) {
            val curve = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val cx = (p0.x + p1.x) / 2f
                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                }
            }
            // Soft fill under the curve
            val fill = Path().apply {
                addPath(curve)
                lineTo(points.last().x, h)
                lineTo(points.first().x, h)
                close()
            }
            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.22f), Color.Transparent)
                )
            )
            drawPath(
                path = curve,
                brush = Brush.horizontalGradient(listOf(accent, secondary)),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )
            points.forEach { p ->
                drawCircle(color = ink, radius = 4.5f, center = p)
                drawCircle(color = accent, radius = 2.5f, center = p)
            }
        }
    }
}
