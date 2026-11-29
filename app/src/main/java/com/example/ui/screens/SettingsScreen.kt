package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserPreferences
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalNeoTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.liquidGlass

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
    onSetHaptics: (Boolean) -> Unit,
    onSetKeepAwake: (Boolean) -> Unit
) {
    val neo = LocalNeoTheme.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Column {
                    Text("Settings", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold))
                    Text("Appearance, Bluetooth audio, library tools, and preferences", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Appearance & Personalization Studio card
        item {
            LiquidGlassCard(
                onClick = onOpenPersonalization,
                modifier = Modifier.testTag("open_personalization_studio_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(neo.palette.accent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Palette, null, tint = neo.palette.accent)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Appearance & Personalization", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text("Neo Player · ${neo.palette.name} · ${preferences.fontPreset.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Customize", color = neo.palette.accent, style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = neo.palette.accent)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(14.dp))
                            .padding(4.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = preferences.themeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                                    .clickable { onSetThemeMode(mode) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(mode.label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }

                    ToggleRow("Reduced Motion", "Minimize player transitions and artwork animations", preferences.reducedMotion, onSetReducedMotion)
                }
            }
        }

        // Playback, Bluetooth & Audio
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Bluetooth, null, tint = neo.palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Playback, Bluetooth & Audio", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Active Audio Output Route", style = MaterialTheme.typography.titleSmall)
                            Text(activeAudioOutput, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LiquidGlassButton(onClick = onOpenEqualizer) {
                            Icon(Icons.Filled.Equalizer, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("EQ & FX", fontSize = 12.sp)
                        }
                    }
                    ToggleRow("Auto-Pause on Bluetooth Disconnect", "Automatically pause music when headphones disconnect", preferences.autoPauseBluetooth, onSetAutoPauseBt)
                    ToggleRow("Broadcast Track Info & Art to Bluetooth", "Send song title, artist, album, and cover art to car stereos", preferences.broadcastBluetoothArt, onSetBroadcastBtArt)
                    ToggleRow("Live Pill in Phone Notification Center", "Show album-art MediaStyle controls & 4x1 frosted widget", preferences.liveNotificationPill, onSetLivePill)
                    ToggleRow("In-App Bottom Media Pill", "Render floating bottom mini player with Like and Repeat", preferences.bottomMediaPill, onSetBottomPill)
                    ToggleRow("Resume Playback on Launch", "Restore last track, queue, and timestamp automatically", preferences.resumeOnLaunch, onSetResumeOnLaunch)
                    ToggleRow("Volume Normalization", "Apply LoudnessEnhancer compression to balance track loudness", preferences.volumeNormalization, onSetVolumeNormalization)
                    ToggleRow("Show Remaining Time", "Display negative countdown (-mm:ss) instead of total duration", preferences.showRemainingTime, onSetShowRemainingTime)
                }
            }
        }

        // Library & Storage
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Library & Storage Tools", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidGlassButton(isPrimary = true, onClick = onScanMusic) {
                            Text("Scan Device Music", color = Color.White, fontSize = 12.sp)
                        }
                        LiquidGlassButton(onClick = onExportJson) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export JSON", fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidGlassButton(onClick = onClearCache) { Text("Clear Cache", fontSize = 12.sp) }
                        LiquidGlassButton(onClick = onResetHistory) { Text("Reset History", fontSize = 12.sp) }
                        LiquidGlassButton(onClick = onClearLibrary) {
                            Icon(Icons.Filled.DeleteForever, null, tint = neo.palette.accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear Data", fontSize = 12.sp, color = neo.palette.accent)
                        }
                    }
                    ToggleRow("Auto-Fetch Missing Info on Import", "Fill missing tags, covers, and LRCLIB lyrics on import", preferences.autoEnrichOnImport, onSetAutoEnrich)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Enrich Existing Library", style = MaterialTheme.typography.titleSmall)
                            Text("Scan tracks missing covers, artists, or lyrics", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LiquidGlassButton(isPrimary = true, onClick = onAutoEnrichMissing) {
                            Icon(Icons.Filled.AutoFixHigh, null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isEnriching) "Enriching..." else "Enrich", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Music Radar & App Preferences
        item {
            LiquidGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Music Radar & Notifications", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        LiquidGlassButton(onClick = onSyncRadar) {
                            Icon(Icons.Filled.Radar, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync Radar", fontSize = 12.sp)
                        }
                    }
                    ToggleRow("Trending Song Alerts", "Notify inside Neo Player when songs break regional charts", preferences.radarTrendingAlerts, onSetRadarTrending)
                    ToggleRow("Favourite Artist Release Alerts", "Monitor followed and top artists for new singles", preferences.radarReleaseAlerts, onSetRadarReleases)
                    ToggleRow("Device Notifications", "Post Android system notifications for new drops", preferences.radarDeviceNotifications, onSetRadarDeviceNotifs)
                    ToggleRow("Touch Haptic Feedback", "Subtle tactile feedback on playback controls", preferences.hapticFeedback, onSetHaptics)
                    ToggleRow("Keep Screen Awake During Playback", "Prevent display sleep on Now Playing or lyrics", preferences.keepScreenAwake, onSetKeepAwake)
                }
            }
        }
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
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
