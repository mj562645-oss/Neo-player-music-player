package com.neoplayer.app.ui.screens

import androidx.compose.runtime.Composable
import com.neoplayer.app.data.local.*

/** Source compatibility; navigation enters the separately named dashboard. */
@Composable
internal fun ReplayScreen(history: List<ListeningHistoryEntity>, allTracks: List<TrackEntity>,
    onBack: () -> Unit, onClearHistory: () -> Unit, onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onPauseLibrary: suspend () -> ((Boolean) -> Unit), artistArtwork: Map<String, String?> = emptyMap(),
    playEvents: List<PlayEventEntity>? = null,
    onSaveReplayPlaylist: (suspend (String, List<Long>) -> Boolean)? = null) =
    NeoRecapDashboardScreen(history,allTracks,onBack,onClearHistory,onPlayTracks,onPauseLibrary,artistArtwork,playEvents,onSaveReplayPlaylist)
