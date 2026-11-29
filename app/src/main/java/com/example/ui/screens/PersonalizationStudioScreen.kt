package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserPreferences
import com.example.ui.theme.ArtworkMode
import com.example.ui.theme.BackgroundStyle
import com.example.ui.theme.CornerStyle
import com.example.ui.theme.FontPreset
import com.example.ui.theme.GlassPhaserMode
import com.example.ui.theme.GlassStyle
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassChip
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.NeoPalettes
import com.example.ui.theme.fontFamilyFor
import com.example.ui.theme.tabularNumericStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalizationStudioScreen(
    preferences: UserPreferences,
    onBack: () -> Unit,
    onReset: () -> Unit,
    onSelectPalette: (String) -> Unit,
    onSaveCustomPalette: (Long, Long) -> Unit,
    onSetNowPlayingArtBg: (Boolean) -> Unit,
    onSetBottomPill: (Boolean) -> Unit,
    onSetBackgroundStyle: (BackgroundStyle) -> Unit,
    onSetCustomBackgroundUri: (String) -> Unit,
    onSetGlassStyle: (GlassStyle) -> Unit,
    onSetGlassPhaserMode: (GlassPhaserMode) -> Unit,
    onSetGlassBlur: (Float) -> Unit,
    onSetCornerStyle: (CornerStyle) -> Unit,
    onSetArtworkMode: (ArtworkMode) -> Unit,
    onSetFontPreset: (FontPreset) -> Unit
) {
    val neo = LocalNeoTheme.current
    var showCustomPaletteModal by remember { mutableStateOf(false) }

    val bgPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSetCustomBackgroundUri(uri.toString())
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Column {
                        Text("Appearance & Design", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
                        Text("Color palettes, glass surfaces, fonts & backgrounds", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TextButton(onClick = onReset) {
                    Icon(Icons.Filled.RestartAlt, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }
            }
        }

        // Live Interactive Preview Card
        item {
            LiquidGlassCard(highlightBorder = true) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(neo.palette.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Album, null, tint = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Neo Player · ${neo.palette.name}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${preferences.fontPreset.label} · ${preferences.cornerStyle.label.lowercase()} corners",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LiquidGlassButton(isPrimary = true, onClick = {}) {
                        Text("Preview", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }

        // Neo Player Palettes + Create Palette
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Neo Player Palettes", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text("Curated Liquid Glass accent & surface palettes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LiquidGlassButton(onClick = { showCustomPaletteModal = true }) {
                            Icon(Icons.Filled.Add, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Create Palette", fontSize = 11.sp)
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NeoPalettes.presets.forEach { pal ->
                            val selected = preferences.paletteId == pal.id
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) pal.accent else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectPalette(pal.id) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(14.dp).clip(CircleShape).background(pal.accent))
                                Spacer(Modifier.width(4.dp))
                                Box(Modifier.size(14.dp).clip(CircleShape).background(pal.secondary))
                                Spacer(Modifier.width(8.dp))
                                Text(pal.name, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                if (selected) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Filled.Check, null, tint = pal.accent, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Background & Media Pill Switches
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Now Playing Album Art Background", style = MaterialTheme.typography.titleSmall)
                            Text("Use playing track's artwork behind Now Playing", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = preferences.nowPlayingArtBackground, onCheckedChange = onSetNowPlayingArtBg)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bottom Media Pill", style = MaterialTheme.typography.titleSmall)
                            Text("Float a compact pill mini player with Like and Repeat", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = preferences.bottomMediaPill, onCheckedChange = onSetBottomPill)
                    }
                }
            }
        }

        // App Background Style
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("App Background Style", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BackgroundStyle.entries.forEach { style ->
                            val selected = preferences.appBackgroundStyle == style
                            LiquidGlassChip(
                                selected = selected,
                                onClick = {
                                    if (style == BackgroundStyle.CUSTOM_IMAGE) {
                                        bgPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    } else {
                                        onSetBackgroundStyle(style)
                                    }
                                }
                            ) {
                                Text(style.label, fontSize = 12.sp, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        // Glass Surface Material, Blur, Corner Geometry, Player Artwork
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Glass Surface Material & Shaders", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassStyle.entries.forEach { gs ->
                            val selected = preferences.glassStyle == gs
                            LiquidGlassChip(selected = selected, onClick = { onSetGlassStyle(gs) }) {
                                Text(gs.label, fontSize = 12.sp, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Text("Glassmorphic Phasers", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPhaserMode.entries.forEach { pm ->
                            val selected = preferences.glassPhaserMode == pm
                            LiquidGlassChip(selected = selected, onClick = { onSetGlassPhaserMode(pm) }) {
                                Text(pm.label, fontSize = 12.sp, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Glass Blur", style = MaterialTheme.typography.labelLarge)
                        Text("${preferences.glassBlurPx.toInt()}px", style = tabularNumericStyle(12f, neo.palette.accent))
                    }
                    Slider(
                        value = preferences.glassBlurPx,
                        onValueChange = onSetGlassBlur,
                        valueRange = 0f..48f,
                        colors = SliderDefaults.colors(thumbColor = neo.palette.accent, activeTrackColor = neo.palette.accent)
                    )

                    Text("Corner Geometry", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CornerStyle.entries.forEach { cs ->
                            val selected = preferences.cornerStyle == cs
                            LiquidGlassChip(selected = selected, onClick = { onSetCornerStyle(cs) }) {
                                Text(cs.label, fontSize = 12.sp, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Text("Player Artwork Display", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArtworkMode.entries.forEach { am ->
                            val selected = preferences.artworkMode == am
                            LiquidGlassChip(selected = selected, onClick = { onSetArtworkMode(am) }) {
                                Text(am.label, fontSize = 12.sp, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        // Typography & Modern Fonts
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Typography & Modern Fonts", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text(preferences.fontPreset.label, style = MaterialTheme.typography.bodySmall, color = neo.palette.accent)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FontPreset.entries.forEach { preset ->
                            val selected = preferences.fontPreset == preset
                            val (dispFamily, _) = fontFamilyFor(preset)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) neo.palette.accent else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSetFontPreset(preset) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.label, fontFamily = dispFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (selected) {
                                    Icon(Icons.Filled.Check, null, tint = neo.palette.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomPaletteModal) {
        CustomPaletteDialog(
            initialAccent = preferences.customAccentHex,
            initialSecondary = preferences.customSecondaryHex,
            onDismiss = { showCustomPaletteModal = false },
            onSave = { a, s ->
                onSaveCustomPalette(a, s)
                showCustomPaletteModal = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomPaletteDialog(
    initialAccent: Long,
    initialSecondary: Long,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit
) {
    val swatches = listOf(
        0xFFFF2D55L, 0xFF0A84FFL, 0xFF30D158L, 0xFFFF9F0AL,
        0xFFBF5AF2L, 0xFF5E5CE6L, 0xFFFF375FL, 0xFF64D2FFL,
        0xFFFFD60AL, 0xFF00C7BEL
    )
    var accent by remember { mutableLongStateOf(initialAccent) }
    var secondary by remember { mutableLongStateOf(initialSecondary) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Custom Palette") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Accent Color", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEach { hex ->
                        val selected = accent == hex
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt() or 0xFF000000.toInt()))
                                .border(if (selected) 2.5.dp else 0.dp, Color.White, CircleShape)
                                .clickable { accent = hex }
                        )
                    }
                }
                Text("Secondary Color", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEach { hex ->
                        val selected = secondary == hex
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt() or 0xFF000000.toInt()))
                                .border(if (selected) 2.5.dp else 0.dp, Color.White, CircleShape)
                                .clickable { secondary = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            LiquidGlassButton(isPrimary = true, onClick = { onSave(accent, secondary) }) {
                Text("Apply Palette", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
