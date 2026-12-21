package com.neoplayer.app.ui.screens

import androidx.compose.runtime.CompositionLocalProvider
import com.neoplayer.app.ui.theme.LocalGroupedSurface

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.UserPreferences
import com.neoplayer.app.ui.components.NeoFluidSwitch
import com.neoplayer.app.ui.components.NeoStudioIcons
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.LocalScreenMetrics
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.ThemeMode
import com.neoplayer.app.ui.theme.glassmorphicPhaser
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.autoInk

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
    onSetConnectedPlaylistIntelligence: (Boolean) -> Unit,
    onAutoEnrichMissing: () -> Unit,
    onSyncRadar: () -> Unit,
    onSetRadarTrending: (Boolean) -> Unit,
    onSetRadarReleases: (Boolean) -> Unit,
    onSetRadarDeviceNotifs: (Boolean) -> Unit,
    onSelectRadarRegion: (String) -> Unit = {},
    onSetHaptics: (Boolean) -> Unit,
    onSetKeepAwake: (Boolean) -> Unit,
    libraryCount: Int = 0,
    topArtist: String? = null,
    playlistCount: Int = 0,
    removedCount: Int = 0,
    onRestoreRemoved: () -> Unit = {},
    pendingFileCount: Int = 0,
    onContinueFileOperation: () -> Unit = {},
    onCancelFileOperation: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    connectedPlaylistIntelligenceConfigured: Boolean = false
) {
    CompositionLocalProvider(LocalGroupedSurface provides true) {

    val neo = LocalNeoTheme.current
    var showRegionMenu by remember { mutableStateOf(false) }
    // Anything under ~360dp of usable width is a small phone: shrink type, icons and padding
    // instead of letting labels clip or the mode capsule overflow.
    val metrics = LocalScreenMetrics.current
    val compactWidth = metrics.compactWidth

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize(),
            // Small phones get tighter gutters so cards are not squeezed into ~300dp columns.
            contentPadding = PaddingValues(
                start = 0.dp,
                end = 0.dp,
                top = 0.dp,
                bottom = metrics.bottomContentPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(if (compactWidth) 12.dp else 16.dp)
        ) {
            item { SettingsProfileHeader(libraryCount, playlistCount, onBack, topArtist) }

            // 1. Appearance & Personalization Studio Card
            item {
                LiquidGlassCard(modifier = Modifier.padding(horizontal = metrics.gutter), shape = RoundedCornerShape(22.dp)) {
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
                                    .size(if (compactWidth) 34.dp else 40.dp)
                                    .clip(CircleShape)
                                    .background(neo.activeAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Palette,
                                    contentDescription = null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Spacer(Modifier.width(if (compactWidth) 9.dp else 12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Appearance & Personalization",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (compactWidth) 14.sp else 16.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "Neo Player  ",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(neo.activeAccent))
                                    Box(Modifier.size(9.dp).clip(CircleShape).background(neo.palette.secondary))
                                    Text(
                                        "  ${neo.palette.name} · ${preferences.fontPreset.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!compactWidth) {
                                Text(
                                    "Customize Theme, Colors & Fonts",
                                    color = neo.activeAccent,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = neo.activeAccent,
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
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
                                        Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
                                        Triple(ThemeMode.SYSTEM, "Auto", Icons.Filled.SettingsBrightness)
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
                                                .padding(
                                                    horizontal = if (compactWidth) 8.dp else 12.dp,
                                                    vertical = if (compactWidth) 6.dp else 7.dp
                                                ),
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
                                            "Always dark · Obsidian Chameleon Glass",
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
                                            "Always dark · Obsidian Chameleon Glass",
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
                LiquidGlassCard(modifier = Modifier.padding(horizontal = metrics.gutter), shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // The title takes the slack and ellipsises; the button is never squeezed
                            // to nothing, which is what used to happen on a 320dp phone.
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    NeoStudioIcons.SlidersHorizontal,
                                    contentDescription = null,
                                    tint = neo.activeAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Playback, Bluetooth & Audio",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            LiquidGlassButton(
                                onClick = onOpenEqualizer,
                                contentPadding = PaddingValues(
                                    horizontal = if (compactWidth) 9.dp else 12.dp,
                                    vertical = 7.dp
                                ),
                                modifier = Modifier.testTag("open_equalizer_button")
                            ) {
                                Text(
                                    text = if (compactWidth) "EQ" else "Studio EQ & FX",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }

                        // Nested Sub-Card: Bluetooth & Output Device
                        NestedSettingsSubCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Bluetooth, null, tint = neo.activeAccent, modifier = Modifier.size(16.dp))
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
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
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
                                Icon(Icons.Filled.AutoFixHigh, null, tint = neo.activeAccent, modifier = Modifier.size(16.dp))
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

                        CallDetectionPermission()
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        ToggleRow(
                            title = "Resume Playback on Launch",
                            subtitle = "Restore your last track, queue, and timestamp automatically",
                            checked = preferences.resumeOnLaunch,
                            onCheckedChange = onSetResumeOnLaunch
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        ToggleRow(
                            title = "Volume Normalization",
                            subtitle = "Live measured loudness matching (−14 LUFS) for mono/stereo audio; settles as each song plays",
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
                LiquidGlassCard(modifier = Modifier.padding(horizontal = metrics.gutter), shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (removedCount > 0) LiquidGlassButton(onClick = onRestoreRemoved) {
                            Text("Restore removed songs ($removedCount)")
                        }
                        if (pendingFileCount > 0) {
                            Text("$pendingFileCount file(s) pending. Continue rechecks completed changes and may reopen Android consent. No deletion resumes automatically.")
                            LiquidGlassButton(onClick = onContinueFileOperation) { Text("Continue file operation") }
                            LiquidGlassButton(onClick = onCancelFileOperation) { Text("Cancel remaining operation") }
                        }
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
                                Text("Rescan Music Library", color = MaterialTheme.colorScheme.autoInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            LiquidGlassButton(
                                onClick = onClearCache,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Clear Image Cache", fontSize = 12.sp)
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
                                Icon(Icons.Filled.DeleteOutline, null, tint = neo.activeAccent, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Clear All Library Data", fontSize = 12.sp, color = neo.activeAccent)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AutoFixHigh, null, tint = neo.activeAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                "Online Tags, Album Covers & Lyrics",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        ToggleRow(
                            title = "Auto-Fetch Missing Info on Import",
                            subtitle = "Automatically fill missing tags, album artwork and lyrics from Deezer when importing new songs",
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

            item {
                LiquidGlassCard(modifier = Modifier.padding(horizontal = metrics.gutter), shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Neo Intelligence",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (connectedPlaylistIntelligenceConfigured) {
                            ToggleRow(
                                title = "Connected Neo-int intelligence",
                                subtitle = "Optional: send playlist prompts plus bounded track metadata/listening counts for connected previews, or send the current file's filename and embedded tags to Gemini-assisted tagging. No audio, lyrics, file paths, event-by-event history or cover cache contents are sent. Neo-int currently has no client authentication; only enable this for a host you trust. Turn this off to keep intelligence on-device.",
                                checked = preferences.allowConnectedPlaylistIntelligence,
                                onCheckedChange = onSetConnectedPlaylistIntelligence
                            )
                        } else {
                            Text(
                                "No Neo-int HTTPS service is configured for this build. Playlist generation stays on-device; no library or listening data is sent.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (preferences.allowConnectedPlaylistIntelligence) {
                                TextButton(onClick = { onSetConnectedPlaylistIntelligence(false) }) {
                                    Text("Revoke saved connected-preview consent")
                                }
                            }
                        }
                    }
                }
            }

            // 4. Music Radar & Notifications Card (matching Screenshot 6)
            item {
                LiquidGlassCard(modifier = Modifier.padding(horizontal = metrics.gutter), shape = RoundedCornerShape(22.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Notifications, null, tint = neo.activeAccent, modifier = Modifier.size(17.dp))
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
                                Text("Sync Radar", fontSize = 12.sp, maxLines = 1)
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
                    modifier = Modifier.padding(horizontal = metrics.gutter).glassmorphicPhaser(enabled = true, intensity = 0.45f)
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
                            "Neo sources every song, cover, artist photo, lyric match and release " +
                                "from Deezer. No sign-in, no account and no API key are required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "• Deezer — 30-second previews streamed in-app · catalogue, artwork and tagging",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            "Neo does not extract, download or strip advertisements from any streaming " +
                                "service, and it never saves audio that its licence does not allow.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                LiquidGlassCard(modifier = Modifier.padding(horizontal = metrics.gutter), shape = RoundedCornerShape(22.dp)) {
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
}

@Composable
private fun NestedSettingsSubCard(
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))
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
    val compact = LocalScreenMetrics.current.compactWidth
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = if (compact) 8.dp else 14.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (compact) 13.sp else 14.sp
                )
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = if (compact) 11.sp else 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        NeoFluidSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Deliberately optional and requested only by an explicit user action. */
@Composable
private fun CallDetectionPermission() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context,
        Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Pause for calls", style = MaterialTheme.typography.titleSmall)
        Text(if (granted) "Phone-state detection enabled. Call and communication audio modes are also monitored."
            else "Call audio modes are monitored. Allow Phone permission for earlier incoming-call detection. No phone numbers or call history are read.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!granted) LiquidGlassButton(onClick = { launcher.launch(Manifest.permission.READ_PHONE_STATE) },
            modifier = Modifier.testTag("enable_call_detection")) { Text("Enable incoming-call detection") }
    }
}
