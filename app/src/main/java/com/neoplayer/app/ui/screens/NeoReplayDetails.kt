package com.neoplayer.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.neoplayer.app.ui.stats.*

/** Exact local receipts are separate from playback actions: inspecting an item never starts audio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NeoReplayDetails(analytics: NeoReplayAnalytics) {
    var selected by remember(analytics) { mutableStateOf<ReplayItem?>(null) }
    var kind by remember { mutableStateOf(ReplayItemKind.SONG) }
    var menu by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your listening signature", style = MaterialTheme.typography.titleLarge)
        Text("${analytics.uniqueTracks} tracks · ${analytics.uniqueArtists} artists · ${analytics.uniqueAlbums} albums · ${analytics.uniquePlaylists} playlists")
        analytics.intro?.let { Text("Year's opening track · ${replayLabel(it.title)} — ${replayLabel(it.artist)}") }
        analytics.soundStatus?.let { Text(it, fontWeight = FontWeight.Bold) }
        analytics.releaseEra?.let { Text("Most-played release era · ${it.first}–${it.last}") }
        analytics.listeningPlace?.let { Text("Your mood environment · $it", style = MaterialTheme.typography.bodyMedium) }
        Text("Mood and era are local listening heuristics, not your age or physical location.", style = MaterialTheme.typography.bodySmall)
        analytics.busiestDay?.let { Text("Most active day · $it") }
        analytics.busiestMonth?.let { Text("Most active month · $it") }
        analytics.peakHour?.let { Text("Peak hour · %02d:00".format(it)) }
        analytics.timeMachine?.let { machine ->
            HorizontalDivider()
            Text("Time Machine", style = MaterialTheme.typography.titleMedium)
            Text("Previous period: ${machine.previousMinutes} minutes · Change: ${if (machine.minutesDelta >= 0) "+" else ""}${machine.minutesDelta} minutes")
            machine.previousTopArtist?.let { Text("Previous #1 · ${replayLabel(it)}") }
            if (machine.newTopArtists.isNotEmpty()) Text("New to your top five · ${machine.newTopArtists.joinToString { replayLabel(it) }}")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Listening Receipts", style = MaterialTheme.typography.titleLarge)
        Text("Tap a ranked item for exact plays, listening time and monthly receipts.", style = MaterialTheme.typography.bodySmall)
        Box {
            TextButton(onClick = { menu = true }) { Text("Top 20 · ${kind.name.lowercase().replaceFirstChar { it.uppercase() }} ⌄") }
            com.neoplayer.app.ui.components.NativeMenu(expanded = menu, onDismissRequest = { menu = false }) {
                ReplayItemKind.entries.forEach { item -> DropdownMenuItem(text = { Text(item.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    onClick = { kind = item; menu = false }) }
            }
        }
        val items = analytics.rankings[kind].orEmpty()
        if (items.isEmpty()) Text(if (kind == ReplayItemKind.PLAYLIST) "No qualifying playlist-page provenance has been recorded." else "No qualifying items in this period.")
        items.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth().clickable { selected = item }.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${index + 1}")
                Column(Modifier.weight(1f)) {
                    Text(replayLabel(item.title), fontWeight = FontWeight.SemiBold)
                    if (item.subtitle.isNotBlank()) Text(replayLabel(item.subtitle), style = MaterialTheme.typography.bodySmall)
                }
                Text("${item.millis / 60_000} min")
            }
        }
    }
    selected?.let { item ->
        com.neoplayer.app.ui.theme.BrowseBottomSheet(onDismissRequest = { selected = null },sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(replayLabel(item.title), style = MaterialTheme.typography.headlineSmall)
                Text("${item.plays} plays · ${item.millis / 60_000}m ${(item.millis / 1000) % 60}s")
                analytics.receipts(item).forEach { receipt ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(receipt.month.toString())
                        Text("${receipt.plays} plays · ${receipt.millis / 60_000}m ${(receipt.millis / 1000) % 60}s")
                    }
                }
                Text("Only retained, qualified listening is shown. Missing months contain no recorded plays.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
