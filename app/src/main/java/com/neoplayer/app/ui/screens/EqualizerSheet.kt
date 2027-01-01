package com.neoplayer.app.ui.screens

import com.neoplayer.app.ui.theme.BrowseBottomSheet

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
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
 * drag any of them (straight up and down or sideways through its neighbours), an inset preset selector, reset, and the device's own bass boost.
 *
 * Everything scales off the real window size, so a 320dp-wide / 480dp-tall phone gets the same
 * controls without clipping, scrolling the sheet instead of squashing the controls.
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
    onSetVolumeNormalization: (Boolean) -> Unit = {},
    engineState: com.neoplayer.app.playback.AudioEffectsState? = null,
    onRetryEffects: ()->Unit = {},
    onSetBassEnabled: (Boolean)->Unit = {},
    onSaveUserPreset: (String)->Unit = {},
    onSelectUserPreset: (com.neoplayer.app.playback.SavedEqualizerPreset)->Unit = {}
) {
    val accent = Color(0xFFFA2D48)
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

    var savePresetDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    if(savePresetDialog) androidx.compose.material3.AlertDialog(
        onDismissRequest={ savePresetDialog=false },title={ Text("Save EQ preset") },
        text={ androidx.compose.material3.OutlinedTextField(value=presetName,onValueChange={ presetName=it.take(60) },singleLine=true,label={ Text("Preset name") }) },
        confirmButton={ TextButton(enabled=presetName.isNotBlank(),onClick={ onSaveUserPreset(presetName);savePresetDialog=false }) { Text("Save") } },
        dismissButton={ TextButton(onClick={ savePresetDialog=false }) { Text("Cancel") } })
    val native=engineState?.takeIf { it.eqAvailable && it.frequenciesHz.isNotEmpty() }
    val centres=native?.frequenciesHz ?: EqBands.CENTRE_HZ.map { it.toFloat() }
    val labels=centres.map { hz -> if(hz>=1000f) "${(hz/1000f*10).roundToInt()/10f}K" else hz.roundToInt().toString() }
    val minMb=native?.minMb ?: EqBands.MIN_MB
    val maxMb=native?.maxMb ?: EqBands.MAX_MB
    var liveBands by remember(centres) { mutableStateOf(native?.levelsMb ?: EqBands.normalise(bands)) }
    androidx.compose.runtime.LaunchedEffect(native?.levelsMb,centres,bands) {
        liveBands=native?.levelsMb ?: EqBands.normalise(bands)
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
                                color = accent,
                                maxLines = 1
                            )
                        }
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("eq_done")) {
                        Text("Done", color = accent, fontWeight = FontWeight.SemiBold)
                    }
                }

                EqInsetGroup() {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Equalizer", fontWeight = FontWeight.SemiBold)
                            Text(if (preferences.equalizerEnabled) "Customise your listening" else "Off • Original Sound",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    EqSwitch(
                        checked = engineState?.takeIf { it.attached }?.eqEnabled ?: preferences.equalizerEnabled,
                        onCheckedChange = onToggleEq
                    )
                    }
                }

                if(engineState!=null) {
                    Text(if(engineState.sessionId<=0) "Start playback to attach audio effects" else
                        "Session ${engineState.sessionId} · ${engineState.frequenciesHz.size} device bands · EQ ${if(engineState.eqEnabled) "active" else "off"}",
                        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    engineState.errors.forEach { message -> Text(message,style=MaterialTheme.typography.bodySmall,color=accent) }
                    if(engineState.errors.isNotEmpty()) TextButton(onClick=onRetryEffects) { Text("Retry audio effects") }
                }
                // ---- The ten faders --------------------------------------------------------
                EqInsetGroup() {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        Row(Modifier.fillMaxWidth().clickable { presetsExpanded = true }
                            .padding(vertical = 8.dp).testTag("eq_preset_selector"),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Preset", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(preferences.equalizerPreset, color = accent)
                            Icon(Icons.Filled.ExpandMore, "Choose preset", tint = accent)
                        }
                        com.neoplayer.app.ui.components.NativeMenu(expanded = presetsExpanded, onDismissRequest = { presetsExpanded = false }) {
                            com.neoplayer.app.playback.SavedEqualizerPresets.decode(preferences.savedEqualizerPresets).forEach { preset ->
                                DropdownMenuItem(text={ Text("${preset.name} · Saved") },onClick={ onSelectUserPreset(preset);presetsExpanded=false })
                            }
                            DropdownMenuItem(text={ Text("Save current EQ…") },onClick={ presetsExpanded=false;savePresetDialog=true })
                            EqPresets.all.forEach { preset ->
                                val selected = preferences.equalizerPreset.equals(preset.name, ignoreCase = true)
                                DropdownMenuItem(
                                    text = { Text(preset.name) },
                                    trailingIcon = { if (selected) Icon(Icons.Filled.Check, "Selected", tint = accent) },
                                    onClick = {
                                        liveBands = centres.map { EqBands.valueAt(preset.bandOffsetsMb,it).coerceIn(minMb,maxMb) }
                                        onSelectPreset(preset)
                                        presetsExpanded = false
                                    },
                                    modifier = Modifier.testTag("eq_preset_${preset.name.lowercase().replace(' ', '_')}")
                                )
                            }
                        }
                    }
                        EqInsetDivider()

                        // The fader bank scrolls sideways on narrow phones so the sliders never
                        // become hairline-thin; on a comfortable phone all ten fit at once.
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val slot = when {
                                maxWidth >= 560.dp -> 40.dp
                                maxWidth >= 440.dp -> 32.dp
                                maxWidth >= 360.dp -> 28.dp
                                else -> 30.dp
                            }
                            val needsScroll = slot * centres.size > maxWidth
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
                                for (index in centres.indices) {
                                    EqBandFader(
                                        index = index,
                                        label = labels[index],
                                        valueMb = liveBands.getOrElse(index) { 0 },minMb=minMb,maxMb=maxMb,
                                        accent = accent,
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
                                                    "Band ${labels[index]} hertz, ${EqBands.formatDb(liveBands.getOrElse(index) { 0 })}"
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
                                    EqBands.formatDb(minMb),
                                    style = tabularNumericStyle(10f, MaterialTheme.colorScheme.onSurfaceVariant)
                                )
                            }
                            EqPill(selected = false, onClick = { liveBands = List(centres.size) { 0 }; onResetEqualizer() }) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("Reset", fontSize = 11.5.sp)
                            }
                            Text(
                                EqBands.formatDb(maxMb),
                                style = tabularNumericStyle(10f, MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                        }
                    }
                }

                // ---- Bass boost + loudness -------------------------------------------------
                EqInsetGroup() {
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
                                style = tabularNumericStyle(11.5f, accent)
                            )
                        }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(if(engineState?.bassAvailable==false && engineState.attached) "Bass Boost unavailable on this output" else if(engineState?.bassAdjustable==false && engineState.bassAvailable) "Device supports fixed-strength Bass Boost" else "Bass Boost enabled independently of EQ",
                                Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                            EqSwitch(checked=engineState?.takeIf { it.attached }?.bassEnabled ?: preferences.bassBoostEnabled,
                                onCheckedChange={ value -> if(value && preferences.bassBoostLevel==0) onSetBassBoost(500) else onSetBassEnabled(value) },
                                enabled=engineState==null || !engineState.attached || engineState.bassAvailable)
                        }
                        FluidTrackSlider(
                            value = preferences.bassBoostLevel.toFloat(),
                            onValueChange = { if(engineState==null || !engineState.attached || (engineState.bassAvailable && engineState.bassAdjustable)) onSetBassBoost(it.roundToInt()) },
                            valueRange = 0f..1000f,
                            activeTrackColor = accent,
                            inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
                            thumbRadius = 9.dp,
                            thumbColor = Color.White
                        )

                        EqInsetDivider()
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
                                    "Live loudness balancing · −14 LUFS target",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = if (compactWidth) 11.sp else 12.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            EqSwitch(
                                checked = preferences.volumeNormalization,
                                onCheckedChange = onSetVolumeNormalization
                            )
                        }

                        if (preferences.volumeNormalization) {
                            Text(
                                "Positive gain is bypassed while normalization is on. Negative PCM preamp attenuation remains active; EQ and bass boost can still change the final loudness.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        EqInsetDivider()
                        if(engineState!=null) Text(
                            if(engineState.preampSupported) "PCM preamp ${EqBands.formatDb(engineState.preampMb)} including boost headroom · positive gain uses native Loudness" else "PCM preamp not active on this format; positive gain requires native Loudness",
                            style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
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
                                valueRange = -1200f..1200f,
                                activeTrackColor = accent,
                                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
                                thumbRadius = 9.dp,
                            thumbColor = Color.White,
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
                EqInsetGroup() {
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
                                EqPill(selected = selected, onClick = { onSelectSpeed(spd) }) {
                                    Text(
                                        text = "${spd}x",
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        EqInsetDivider()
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
                                    style = tabularNumericStyle(11.5f, accent)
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
                                EqPill(selected = selected, onClick = { onSelectSleepTimer(opt) }) {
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
    minMb: Int=EqBands.MIN_MB,
    maxMb: Int=EqBands.MAX_MB,
    accent: Color,
    slotWidth: androidx.compose.ui.unit.Dp,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val currentOnChange by rememberUpdatedState(onChange)
    val range = (maxMb - minMb).toFloat()
    val animated by animateFloatAsState(
        targetValue = (valueMb - minMb) / range,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 900f),
        label = "eqBand$index"
    )
    val dbText = EqBands.shortDb(valueMb)

    var trackHeightPx by remember { mutableStateOf(1f) }

    fun commitFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val mb = (minMb + clamped * range).roundToInt()
        // Snap to whole deciBels-per-ten so the readout does not flicker on noise.
        currentOnChange((mb / 10) * 10)
    }

    Column(
        modifier = modifier.width(slotWidth).semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(valueMb.toFloat(), minMb.toFloat()..maxMb.toFloat())
            setProgress { target ->
                currentOnChange(target.roundToInt().coerceIn(minMb, maxMb))
                true
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = dbText,
            style = tabularNumericStyle(9.5f, MaterialTheme.colorScheme.onSurfaceVariant),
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
                .pointerInput(index,minMb,maxMb) {
                    detectTapGestures { offset ->
                        trackHeightPx = size.height.toFloat().coerceAtLeast(1f)
                        commitFraction(1f - (offset.y / trackHeightPx))
                    }
                }
                .pointerInput(index,minMb,maxMb) {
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
                val top = 10.dp.toPx()
                val bottom = size.height - 10.dp.toPx()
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
                    color = accent,
                    topLeft = Offset(cx - trackW / 2f, valueY),
                    size = androidx.compose.ui.geometry.Size(trackW, (bottom - valueY).coerceAtLeast(1f)),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackW / 2f)
                )
                // White tactile thumb with a small offset shadow.
                drawCircle(Color.Black.copy(alpha = 0.22f), 10.dp.toPx(), Offset(cx, valueY + 1.dp.toPx()))
                drawCircle(Color.White, 9.dp.toPx(), Offset(cx, valueY))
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


@Composable
private fun EqInsetGroup(content: @Composable ColumnScope.() -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth()
        .background(ink.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
        .border(1.dp, ink.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
        .padding(16.dp), content = content)
}

@Composable
private fun EqInsetDivider() {
    HorizontalDivider(Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
        thickness = androidx.compose.ui.unit.Dp.Hairline,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
}

@Composable
private fun EqSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit,enabled: Boolean=true) {
    Switch(checked, onCheckedChange, enabled=enabled, colors = SwitchDefaults.colors(
        checkedTrackColor = Color(0xFFFA2D48), checkedThumbColor = Color.White,
        uncheckedThumbColor = Color.White))
}

@Composable
private fun EqPill(selected: Boolean, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.heightIn(min = 32.dp)
        .background(if (selected) Color(0xFFFA2D48) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(50))
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, content = content)
}
