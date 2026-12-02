package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserPreferences
import com.example.ui.components.NeoFluidSwitch
import com.example.ui.components.NeoStudioIcons
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.glassmorphicPhaser
import com.example.ui.theme.liquidGlass
import com.example.ui.theme.autoInk

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    activeAudioOutput: String,
    isEnriching: Boolean,
    onBack: () -> Unit,
    onOpenPersonalization: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetReducedMotion: (Boolean) -> Unit,
    onSetAutoPauseBt: (Boolean) -> Unit,
    onSetBroadcastBtArt: (Boolean) -> Unit,
    onSetLivePill: (Boolean) -> Unit,
    onSetBottomPill: (Boolean) -> Unit,
    onSetResumeOnLaunch: (Boolean) -> Unit,
    onSetVolumeNormalization: (Boolean) -> Unit,
    onSetShowRemainingTime: (Boolean) -> Unit,
    onScanMusic: () -> Unit,
    onClearCache: () -> Unit,
    onExportJson: () -> Unit,
    onResetHistory: () -> Unit,
    onClearLibrary: () -> Unit,
    onSetAutoEnrich: (Boolean) -> Unit,
    onAutoEnrichMissing: () -> Unit,
    onSyncRadar: () -> Unit,
    onSetRadarTrending: (Boolean) -> Unit,
    onSetRadarReleases: (Boolean) -> Unit,
    onSetRadarDeviceNotifs: (Boolean) -> Unit,
    onSelectRadarRegion: (String) -> Unit = {},
    onSetHaptics: (Boolean) -> Unit,
    onSetKeepAwake: (Boolean) -> Unit,
    onOpenDownloads: () -> Unit = {},
    onSaveJamendoKey: (String) -> Unit = {}
) {
    val neo = LocalNeoTheme.current
    var showRegionMenu by remember { mutableStateOf(false) }
    var jamendoKeyDraft by remember(preferences.jamendoClientId) {
        mutableStateOf(preferences.jamendoClientId)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 186.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Appearance, Bluetooth audio, library tools, and preferences",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Appearance & Personalization Studio Card
            item {
                LiquidGlassCard(shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenPersonalization)
                                .padding(vertical = 2.dp)
                                .testTag("open_personalization_studio_card"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(neo.palette.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Palette,
                                    contentDescription = null,
                                    tint = neo.palette.accent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Appearance & Personalization",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Neo Player  ",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(neo.palette.accent))
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(neo.palette.secondary))
                                    Text(
                                        "  ${neo.palette.name} · ${preferences.fontPreset.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                "Customize Theme, Colors & Fonts",
                                color = neo.palette.accent,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = neo.palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // Color Mode Row
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val wideMode = maxWidth >= 520.dp

                            @Composable
                            fun ModeCapsule() {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Black.copy(alpha = if (neo.isDark) 0.25f else 0.05f))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
                                        Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
                                        Triple(ThemeMode.SYSTEM, "System", Icons.Filled.Smartphone)
                                    ).forEach { (mode, lbl, icon) ->
                                        val selected = preferences.themeMode == mode
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.surfaceVariant
                                                    else Color.Transparent
                                                )
                                                .clickable { onSetThemeMode(mode) }
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = lbl,
                                                modifier = Modifier.size(13.dp),
                                                tint = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = lbl,
                                                fontSize = 11.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (wideMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text("Color Mode", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text(
                                            "Choose Light, Dark, or follow your device setting",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ModeCapsule()
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column {
                                        Text("Color Mode", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                        Text(
                                            "Choose Light, Dark, or follow your device setting",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ModeCapsule()
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        ToggleRow(
                            title = "Reduced Motion",
                            subtitle = "Minimize player transitions and artwork animations",
                            checked = preferences.reducedMotion,
                            onCheckedChange = onSetReducedMotion
                        )
                    }
                }
            }

            // 2. Playback, Bluetooth & Audio Card (with nested sub-cards matching Screenshot 7)
            item {
                LiquidGlassCard(shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    NeoStudioIcons.SlidersHorizontal,
                                    contentDescription = null,
                                    tint = neo.palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Playback, Bluetooth & Audio",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            LiquidGlassButton(
                                onClick = onOpenEqualizer,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text("Studio EQ & FX", fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }

                        // Nested Sub-Card: Bluetooth & Output Device
                        NestedSettingsSubCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Bluetooth, null, tint = neo.palette.accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Bluetooth & Output Device",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text("Active Audio Output Route", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "$activeAudioOutput · Audio routes automatically to connected device",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.05f))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50))
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Managed by OS", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ToggleRow(
                                title = "Auto-Pause on Bluetooth Disconnect",
                                subtitle = "Automatically pause music when Bluetooth headphones or speakers disconnect",
                                checked = preferences.autoPauseBluetooth,
                                onCheckedChange = onSetAutoPauseBt
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ToggleRow(
                                title = "Broadcast Track Info & Art to Bluetooth",
                                subtitle = "Send song title, artist, album, and cover art to car stereos and Bluetooth displays",
                                checked = preferences.broadcastBluetoothArt,
                                onCheckedChange = onSetBroadcastBtArt
                            )
                        }

                        // Nested Sub-Card: Notification Center, Lockscreen & 4x1 Widget
                        NestedSettingsSubCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.AutoFixHigh, null, tint = neo.palette.accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Phone Notification Center, Lockscreen & 4x1 Widget",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            ToggleRow(
                                title = "Live Pill in Phone Notification Center",
                                subtitle = "Show an album-art Live Notification Pill alongside lockscreen Like/Repeat & 4x1 frosted widget",
                                checked = preferences.liveNotificationPill,
                                onCheckedChange = onSetLivePill
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ToggleRow(
                                title = "In-App Bottom Media Pill",
                                subtitle = "Render the floating bottom mini player as a sleek unified pill with playback controls",
                                checked = preferences.bottomMediaPill,
                                onCheckedChange = onSetBottomPill
                            )
                        }

                        ToggleRow(
                            title = "Resume Playback on Launch",
                            subtitle = "Restore your last track, queue, and timestamp automatically",
                            checked = preferences.resumeOnLaunch,
                            onCheckedChange = onSetResumeOnLaunch
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        ToggleRow(
                            title = "Volume Normalization",
                            subtitle = "Apply gentle dynamic compression to balance track loudness",
                            checked = preferences.volumeNormalization,
                            onCheckedChange = onSetVolumeNormalization
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        ToggleRow(
                            title = "Show Remaining Time",
                            subtitle = "Display negative countdown (-mm:ss) instead of total track duration",
                            checked = preferences.showRemainingTime,
                            onCheckedChange = onSetShowRemainingTime
                        )
                    }
                }
            }

            // 3. Library Tools & Online Enrichment Card (matching Screenshot 6)
            item {
                LiquidGlassCard(shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LiquidGlassButton(
                                isPrimary = true,
                                onClick = onScanMusic,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Icon(Icons.Filled.FolderOpen, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Device Music", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            LiquidGlassButton(
                                onClick = onClearCache,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Clear Cache", fontSize = 12.sp)
                            }
                            LiquidGlassButton(
                                onClick = onExportJson,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp)
                            ) {
                                Icon(Icons.Filled.Download, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Export Metadata JSON", fontSize = 12.sp)
                            }
                            LiquidGlassButton(
                                onClick = onResetHistory,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp)
                            ) {
                                Text("Reset Play History", fontSize = 12.sp)
                            }
                            LiquidGlassButton(
                                onClick = onClearLibrary,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp)
                            ) {
                                Icon(Icons.Filled.DeleteOutline, null, tint = neo.palette.accent, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Clear All Library Data", fontSize = 12.sp, color = neo.palette.accent)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AutoFixHigh, null, tint = neo.palette.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                "Online Tags, Album Covers & Lyrics",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        ToggleRow(
                            title = "Auto-Fetch Missing Info on Import",
                            subtitle = "Automatically fill missing tags, Cover Art Archive artwork, and LRCLIB lyrics when importing new songs",
                            checked = preferences.autoEnrichOnImport,
                            onCheckedChange = onSetAutoEnrich
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Auto-Enrich Existing Library", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium))
                                Text(
                                    "Scan tracks with missing covers, lyrics, or Unknown Artist tags via MusicBrainz & LRCLIB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LiquidGlassButton(
                                isPrimary = true,
                                onClick = onAutoEnrichMissing,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Icon(Icons.Filled.AutoFixHigh, null, tint = MaterialTheme.colorScheme.autoInk, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    if (isEnriching) "Enriching..." else "Auto-Enrich Missing",
                                    color = MaterialTheme.colorScheme.autoInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // 4. Music Radar & Notifications Card (matching Screenshot 6)
            item {
                LiquidGlassCard(shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Notifications, null, tint = neo.palette.accent, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Music Radar & Notifications",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            LiquidGlassButton(
                                onClick = onSyncRadar,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Filled.Radar, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Sync Radar", fontSize = 12.sp)
                            }
                        }

                        ToggleRow(
                            title = "Trending Song Alerts",
                            subtitle = "Notify inside Neo Player when top songs break into the regional charts",
                            checked = preferences.radarTrendingAlerts,
                            onCheckedChange = onSetRadarTrending
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        ToggleRow(
                            title = "Favourite Artist Release Alerts",
                            subtitle = "Monitor followed and most-played artists for new singles and albums",
                            checked = preferences.radarReleaseAlerts,
                            onCheckedChange = onSetRadarReleases
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        ToggleRow(
                            title = "Device / Browser Notifications",
                            subtitle = "Also pop system notifications when new artist drops or trending hits arrive",
                            checked = preferences.radarDeviceNotifications,
                            onCheckedChange = onSetRadarDeviceNotifs
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Trending Chart Region", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium))
                                Text(
                                    "Choose which country's charts to track",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box {
                                val regionLabel = RadarRegions.firstOrNull { it.first == preferences.radarRegion }?.second
                                    ?: preferences.radarRegion
                                Row(
                                    modifier = Modifier
                                        .liquidGlass(shape = RoundedCornerShape(12.dp))
                                        .clickable { showRegionMenu = true }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(regionLabel, fontSize = 12.sp)
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.Filled.KeyboardArrowDown, null, modifier = Modifier.size(15.dp))
                                }
                                DropdownMenu(expanded = showRegionMenu, onDismissRequest = { showRegionMenu = false }) {
                                    RadarRegions.forEach { (code, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = {
                                                onSelectRadarRegion(code)
                                                showRegionMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Licensed catalogue sources — stated plainly, in the app, where users can read it.
            item {
                LiquidGlassCard(
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.glassmorphicPhaser(enabled = true, intensity = 0.45f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Download,
                                contentDescription = null,
                                tint = neo.activeAccent,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Online Music & Downloads",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            "Neo plays music from catalogues that permit third-party streaming. " +
                                "No sign-in, no account and no API key are required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "• Deezer — 30-second previews streamed in-app",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                "• Apple Music — catalogue, artwork and tagging only",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                "• Jamendo & Openverse — Creative Commons, streams and downloads allowed",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Text(
                            "Neo does not extract, download or strip advertisements from any streaming " +
                                "service, and it never saves audio that its licence does not allow.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        // Jamendo is one of the few catalogues that authorises real downloads.
                        // Its client id is free, and users supply it themselves.
                        Text(
                            "Jamendo client ID (free)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(shape = RoundedCornerShape(50), highlightBorder = true)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (jamendoKeyDraft.isEmpty()) {
                                    Text(
                                        "Paste your Jamendo client id…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = jamendoKeyDraft,
                                    onValueChange = { jamendoKeyDraft = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(neo.activeAccent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = { onSaveJamendoKey(jamendoKeyDraft.trim()) }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("jamendo_key_field")
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassButton(
                                onClick = { onSaveJamendoKey(jamendoKeyDraft.trim()) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("Save key", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                "Developer.jamendo.com → register an app → copy the Client ID",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        LiquidGlassButton(
                            onClick = onOpenDownloads,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text("Open Download Manager", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // 5. App Preferences Card (matching Screenshot 6)
            item {
                LiquidGlassCard(shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Smartphone, null, tint = Color(0xFF30D158), modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "App Preferences",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Text(
                                "Android App",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        ToggleRow(
                            title = "Touch Haptic Feedback",
                            subtitle = "Subtle tactile feedback on playback controls and navigation",
                            checked = preferences.hapticFeedback,
                            onCheckedChange = onSetHaptics
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        ToggleRow(
                            title = "Keep Screen Awake During Playback",
                            subtitle = "Prevent display sleep while viewing Now Playing or synchronized lyrics",
                            checked = preferences.keepScreenAwake,
                            onCheckedChange = onSetKeepAwake
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NestedSettingsSubCard(
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        content()
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        NeoFluidSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
