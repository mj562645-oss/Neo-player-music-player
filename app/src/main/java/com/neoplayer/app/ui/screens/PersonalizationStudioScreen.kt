package com.neoplayer.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.UserPreferences
import com.neoplayer.app.ui.components.FluidTrackSlider
import com.neoplayer.app.ui.components.NeoFluidSwitch
import com.neoplayer.app.ui.theme.ArtworkMode
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.BackgroundStyle
import com.neoplayer.app.ui.theme.CornerStyle
import com.neoplayer.app.ui.theme.FontPreset
import com.neoplayer.app.ui.theme.GlassPhaserMode
import com.neoplayer.app.ui.theme.GlassStyle
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.NeoPalettes
import com.neoplayer.app.ui.theme.fontFamilyFor
import com.neoplayer.app.ui.theme.tabularNumericStyle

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
    onSetFontPreset: (FontPreset) -> Unit,
    onSetScrubberStyle: (com.neoplayer.app.ui.theme.ScrubberStyle) -> Unit = {},
    onSetThemeMode: (com.neoplayer.app.ui.theme.ThemeMode) -> Unit = {}
) {
    val neo = LocalNeoTheme.current
    // < 380dp usable width means a small phone: tighten gutters and drop the studio subtitle so
    // the header row and the pill grids keep their breathing room.
    val metrics = LocalScreenMetrics.current
    val compactWidth = metrics.compactWidth
    var showCustomPaletteModal by remember { mutableStateOf(false) }
    var showArtworkMenu by remember { mutableStateOf(false) }

    val bgPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSetCustomBackgroundUri(uri.toString())
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = metrics.gutter,
                end = metrics.gutter,
                top = 4.dp,
                bottom = metrics.bottomContentPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(if (compactWidth) 12.dp else 16.dp)
        ) {
            // Top Page Title
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Appearance & Design",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compactWidth) 26.sp else 32.sp
                        )
                    )
                    Text(
                        text = "Color palettes, glass surfaces, modern fonts, and custom backgrounds",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                com.neoplayer.app.ui.components.ThemeModeSetting(preferences.themeMode, onSetThemeMode)
            }
            item {
                com.neoplayer.app.ui.components.ScrubberStyleSetting(preferences.scrubberStyle, onSetScrubberStyle)
            }

            // Unified Personalization Studio Card (matching Screenshots 9 & 140126)
            item {
                LiquidGlassCard(shape = RoundedCornerShape(24.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        // Studio Header Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(onClick = onBack)
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Settings",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        "Settings",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Icon(Icons.Filled.Palette, null, tint = neo.activeAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        "Personalization Studio",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (compactWidth) 14.sp else 16.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!compactWidth) {
                                        Text(
                                            "Color palettes, glass surfaces, modern fonts, and custom backgrounds",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onReset)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.RestartAlt,
                                    contentDescription = "Reset",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "Reset",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Live Ambient Preview Banner Card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            neo.activeAccent.copy(alpha = 0.22f),
                                            neo.palette.secondary.copy(alpha = 0.24f),
                                            Color(0xFF131520)
                                        )
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black.copy(alpha = 0.28f))
                                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(neo.activeAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.size(22.dp)) {
                                        drawCircle(Color.White, radius = size.minDimension * 0.45f, style = Stroke(width = 2.2f))
                                        drawCircle(Color.White, radius = size.minDimension * 0.18f, style = Stroke(width = 2f))
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Neo Player · ${neo.palette.name}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${preferences.fontPreset.label} · ${preferences.cornerStyle.label.lowercase()} corners",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.68f)
                                    )
                                }
                                LiquidGlassButton(
                                    isPrimary = true,
                                    onClick = {},
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text("Preview", color = com.neoplayer.app.ui.theme.LocalNeoColors.current.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // Neo Player Palettes (3x2 on tablets, 2x3 on phones)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Neo Player Palettes",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        "Curated Liquid Glass accent & surface palettes for Neo Player",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LiquidGlassButton(
                                    onClick = { showCustomPaletteModal = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Create Palette", fontSize = 11.5.sp)
                                }
                            }

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val cols = when {
                                    maxWidth >= 560.dp -> 3
                                    compactWidth -> 1
                                    else -> 2
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NeoPalettes.presets.chunked(cols).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { pal ->
                                                val selected = preferences.paletteId == pal.id
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                            if (selected) pal.accent.copy(alpha = 0.12f)
                                                            else com.neoplayer.app.ui.theme.LocalNeoColors.current.surface
                                                        )
                                                        .border(
                                                            width = if (selected) 1.5.dp else 1.dp,
                                                            color = if (selected) pal.accent else MaterialTheme.colorScheme.outline,
                                                            shape = RoundedCornerShape(14.dp)
                                                        )
                                                        .clickable { onSelectPalette(pal.id) }
                                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(modifier = Modifier.width(30.dp).height(18.dp)) {
                                                        Box(
                                                            Modifier
                                                                .size(18.dp)
                                                                .clip(CircleShape)
                                                                .background(pal.accent)
                                                        )
                                                        Box(
                                                            Modifier
                                                                .offset(x = 12.dp)
                                                                .size(18.dp)
                                                                .clip(CircleShape)
                                                                .background(pal.secondary)
                                                                .border(1.dp, Color(0xFF14161F), CircleShape)
                                                        )
                                                    }
                                                    Spacer(Modifier.width(10.dp))
                                                    Text(
                                                        text = pal.name + if (selected) " · Active" else "",
                                                        fontSize = 12.5.sp,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (selected) {
                                                        Icon(
                                                            Icons.Filled.Check,
                                                            contentDescription = null,
                                                            tint = pal.accent,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            repeat(cols - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Switch Cards: Now Playing Album Art Background & Bottom Media Pill
                        StudioSwitchBox(
                            title = "Now Playing Album Art Background",
                            subtitle = "Use the playing track's album artwork behind Now Playing, adapted to the dark Chameleon palette",
                            checked = preferences.nowPlayingArtBackground,
                            onCheckedChange = onSetNowPlayingArtBg
                        )

                        StudioSwitchBox(
                            title = "Bottom Media Pill",
                            subtitle = "Float a compact pill mini player with Like and Repeat controls",
                            checked = preferences.bottomMediaPill,
                            onCheckedChange = onSetBottomPill
                        )

                        // App Background Style 4-Column Row
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(
                                "App Background Style",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val cols = when {
                                    maxWidth >= 520.dp -> 4
                                    compactWidth -> 1
                                    else -> 2
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BackgroundStyle.entries.chunked(cols).forEach { group ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            group.forEach { style ->
                                                val selected = preferences.appBackgroundStyle == style
                                                StudioSelectPill(
                                                    label = style.label,
                                                    selected = selected,
                                                    onClick = {
                                                        if (style == BackgroundStyle.CUSTOM_IMAGE) {
                                                            bgPhotoPicker.launch(
                                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                            )
                                                        } else {
                                                            onSetBackgroundStyle(style)
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // Adaptive 2-Column Glass Material & Corner Geometry Section
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val sideBySide = maxWidth >= 560.dp

                            @Composable
                            fun LeftMaterialColumn(modifier: Modifier) {
                                Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.AutoFixHigh, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Glass Surface Material & Shaders", style = MaterialTheme.typography.labelLarge)
                                    }
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        GlassStyle.entries.forEach { gs ->
                                            StudioSelectPill(
                                                label = gs.label,
                                                selected = preferences.glassStyle == gs,
                                                onClick = { onSetGlassStyle(gs) },
                                                modifier = Modifier.testTag("glass_material_${gs.name}")
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Glass Blur", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            "${preferences.glassBlurPx.toInt()}px",
                                            style = tabularNumericStyle(12f, MaterialTheme.colorScheme.onSurface)
                                        )
                                    }
                                    FluidTrackSlider(
                                        value = preferences.glassBlurPx,
                                        valueRange = 0f..48f,
                                        onValueChange = onSetGlassBlur,
                                        activeTrackColor = MaterialTheme.colorScheme.onSurface,
                                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                                        thumbColor = MaterialTheme.colorScheme.onSurface
                                    )

                                    Text("Ambient Motion Shaders", style = MaterialTheme.typography.labelLarge)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        GlassPhaserMode.entries.forEach { pm ->
                                            StudioSelectPill(
                                                label = pm.label,
                                                selected = preferences.glassPhaserMode == pm,
                                                onClick = { onSetGlassPhaserMode(pm) }
                                            )
                                        }
                                    }
                                }
                            }

                            @Composable
                            fun RightGeometryColumn(modifier: Modifier) {
                                Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Corner Geometry", style = MaterialTheme.typography.labelLarge)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CornerStyle.entries.forEach { cs ->
                                            StudioSelectPill(
                                                label = cs.label,
                                                selected = preferences.cornerStyle == cs,
                                                onClick = { onSetCornerStyle(cs) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Album, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Player Artwork", style = MaterialTheme.typography.labelLarge)
                                    }
                                    Box {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(com.neoplayer.app.ui.theme.LocalNeoColors.current.backgroundGrouped)
                                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                                .clickable { showArtworkMenu = true }
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(preferences.artworkMode.label, fontSize = 12.5.sp)
                                            Icon(Icons.Filled.KeyboardArrowDown, null, modifier = Modifier.size(16.dp))
                                        }
                                        com.neoplayer.app.ui.components.NativeMenu(
                                            expanded = showArtworkMenu,
                                            onDismissRequest = { showArtworkMenu = false }
                                        ) {
                                            ArtworkMode.entries.forEach { am ->
                                                DropdownMenuItem(
                                                    text = { Text(am.label) },
                                                    onClick = {
                                                        onSetArtworkMode(am)
                                                        showArtworkMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (sideBySide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    LeftMaterialColumn(Modifier.weight(1f))
                                    RightGeometryColumn(Modifier.weight(1f))
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    LeftMaterialColumn(Modifier.fillMaxWidth())
                                    RightGeometryColumn(Modifier.fillMaxWidth())
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // Typography & Modern Fonts (2-column grid on tablets, 1-column on phones)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "T",
                                            color = neo.activeAccent,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            "Typography & Modern Fonts",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    Text(
                                        "Select a modern font family across headings, lyrics, and interface labels",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    preferences.fontPreset.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val cols = if (maxWidth >= 520.dp) 2 else 1
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FontPreset.entries.chunked(cols).forEach { rowPresets ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowPresets.forEach { preset ->
                                                val selected = preferences.fontPreset == preset
                                                val (dispFamily, _) = fontFamilyFor(preset)
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                            if (selected) neo.activeAccent.copy(alpha = 0.10f)
                                                            else com.neoplayer.app.ui.theme.LocalNeoColors.current.surface
                                                        )
                                                        .border(
                                                            width = if (selected) 1.5.dp else 1.dp,
                                                            color = if (selected) neo.activeAccent else MaterialTheme.colorScheme.outline,
                                                            shape = RoundedCornerShape(14.dp)
                                                        )
                                                        .clickable { onSetFontPreset(preset) }
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            preset.label,
                                                            fontFamily = dispFamily,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 15.sp
                                                        )
                                                        Spacer(Modifier.height(2.dp))
                                                        Text(
                                                            preset.subtitle,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (selected) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(20.dp)
                                                                .clip(CircleShape)
                                                                .background(neo.activeAccent),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                Icons.Filled.Check,
                                                                contentDescription = null,
                                                                tint = Color.White,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            repeat(cols - rowPresets.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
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

@Composable
private fun StudioSwitchBox(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(com.neoplayer.app.ui.theme.LocalNeoColors.current.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        NeoFluidSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StudioSelectPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val neo = LocalNeoTheme.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) neo.activeAccent else com.neoplayer.app.ui.theme.LocalNeoColors.current.backgroundGrouped)
            .border(
                1.dp,
                if (selected) neo.activeAccent else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(11.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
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

    com.neoplayer.app.ui.components.NativeAlertDialog(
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
