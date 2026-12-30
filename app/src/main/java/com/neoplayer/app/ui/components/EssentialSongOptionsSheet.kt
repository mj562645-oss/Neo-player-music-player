package com.neoplayer.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.ui.stats.replayLabel
import com.neoplayer.app.ui.theme.BrowseBottomSheet
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass

internal val essentialSongGroups=listOf(listOf("play","queue","playback"),listOf("artist","album","edit","fix"),listOf("lyrics_share","share","playlist_remove","remove"))
internal fun essentialSongActions(actions: List<SongSheetAction>,count: Int): List<SongSheetAction> {
    if(count<=0) return emptyList()
    val allowed=if(count==1) essentialSongGroups.flatten().toSet() else setOf("play","queue","playback","share","playlist_remove","remove")
    return actions.filter { it.key in allowed }.distinctBy { it.key }
}
private fun essentialIcon(key: String): ImageVector=when(key) {
    "play"->NeoActionIcons.Play;"queue"->NeoActionIcons.Queue;"playback"->NeoActionIcons.Moon
    "artist"->NeoActionIcons.Person;"album"->NeoActionIcons.Album;"edit"->NeoActionIcons.Edit
    "fix"->NeoActionIcons.Sparkles;"lyrics_share"->NeoActionIcons.Lyrics;"share"->NeoActionIcons.Share
    else->NeoActionIcons.Minus
}

/** The actual More sheet. Existing callbacks retain all playback/provenance/confirmation ownership. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EssentialSongOptionsSheet(tracks: List<TrackEntity>,actions: List<SongSheetAction>,onDismiss: () -> Unit) {
    val visible=essentialSongActions(actions,tracks.size)
    val dark=LocalNeoTheme.current.isDark
    val ink=MaterialTheme.colorScheme.onSurface
    val accent=if(dark) SelectionCoral else Color(0xFFB51E35)
    BrowseBottomSheet(onDismiss,rememberModalBottomSheetState(skipPartiallyExpanded=true),dragHandle=null) {
        Column(Modifier.fillMaxWidth().heightIn(max=(LocalConfiguration.current.screenHeightDp*.88f).dp)
            .liquidGlass(RoundedCornerShape(topStart=28.dp,topEnd=28.dp),backdropBlur=30f,smokeAlpha=.78f,rimTopAlpha=.16f)
            .padding(16.dp).testTag("essential_song_options")) {
            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                Box(Modifier.width(34.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(ink.copy(alpha=.25f)))
            }
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("Song options",Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.SemiBold)
                IconButton(onDismiss,Modifier.size(48.dp).testTag("song_action_close")) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).background(ink.copy(alpha=.08f)),contentAlignment=Alignment.Center) {
                        Icon(NeoActionIcons.Close,"Close song options",Modifier.size(18.dp))
                    }
                }
            }
            if(tracks.isEmpty()) Text("Song is no longer available") else {
                Row(Modifier.fillMaxWidth().padding(bottom=16.dp).testTag("song_action_summary"),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(if(tracks.size>1) 58.dp else 48.dp)) {
                        if(tracks.size>1) NeoAlbumArtwork(tracks[1].artworkUri,"Selection artwork",Modifier.size(44.dp).align(Alignment.TopEnd),cornerRadius=8.dp)
                        NeoAlbumArtwork(tracks[0].artworkUri,"Selection artwork",Modifier.size(48.dp).align(Alignment.BottomStart),cornerRadius=8.dp)
                    }
                    Column(Modifier.weight(1f).padding(start=12.dp)) {
                        Text(if(tracks.size==1) replayLabel(tracks[0].title) else "${tracks.size} Songs Selected",fontSize=17.sp,
                            fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                        if(tracks.size==1) Text(replayLabel(tracks[0].artist),fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
                LazyColumn(Modifier.weight(1f,fill=false).testTag("essential_song_action_list"),verticalArrangement=Arrangement.spacedBy(16.dp),contentPadding=PaddingValues(bottom=16.dp)) {
                    essentialSongGroups.forEachIndexed { group,keys ->
                        val rows=keys.mapNotNull { key->visible.firstOrNull { it.key==key } }
                        if(rows.isNotEmpty()) item(key="essential_group_$group") {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ink.copy(alpha=.055f))) {
                                rows.forEachIndexed { index,action ->
                                    val tint=if(action.key in setOf("remove","playlist_remove")) accent else ink
                                    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clickable(role=Role.Button) { onDismiss();action.run() }
                                        .padding(horizontal=16.dp,vertical=12.dp).testTag("song_action_${action.key}"),verticalAlignment=Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(when(action.key) {"playback"->"Sleep Timer & Speed…";"lyrics_share"->"Share Lyrics…";"share"->"Share Audio File…";"remove"->"Remove from Neo";else->action.label},fontSize=16.sp,color=tint)
                                            if(action.key=="remove") Text("Keep the audio file on your device",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(Modifier.width(12.dp));Icon(essentialIcon(action.key),null,Modifier.size(20.dp),tint=if(action.key in setOf("remove","playlist_remove")) SelectionCoral else ink)
                                    }
                                    if(index<rows.lastIndex) HorizontalDivider(Modifier.padding(start=16.dp),thickness=.5.dp,color=ink.copy(alpha=.1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
