package com.neoplayer.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neoplayer.app.data.media.SongSelection
import com.neoplayer.app.ui.theme.LocalNeoTheme
import com.neoplayer.app.ui.theme.liquidGlass

internal val SelectionCoral = Color(0xFFFA2D48)

/** 22dp drawing within a 48dp accessible target; the parent row exposes the same selected state. */
@Composable
internal fun NeoSelectionCheckbox(checked: Boolean,label: String="Select song",onClick: () -> Unit) {
    val dark=LocalNeoTheme.current.isDark
    Box(Modifier.size(48.dp).semantics { selected=checked;contentDescription=label;toggleableState=if(checked) ToggleableState.On else ToggleableState.Off }.clickable(role=Role.Checkbox,onClick=onClick),contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            drawCircle(if(checked) SelectionCoral else if(dark) Color(0xFF48484A) else Color(0xFFC7C7CC),
                style=if(checked) androidx.compose.ui.graphics.drawscope.Fill else Stroke(1.5.dp.toPx()))
        }
        if(checked) Icon(NeoActionIcons.Check,null,Modifier.size(17.dp),tint=Color.White)
    }
}

@Composable
internal fun SongSelectionHeader(selection: SongSelection,onAll: () -> Unit,onNone: () -> Unit,onClose: () -> Unit) {
    if(!selection.active) return
    val all=selection.sourceIds.isNotEmpty() && selection.selectedIds.size==selection.sourceIds.size
    val actionInk=if(LocalNeoTheme.current.isDark) SelectionCoral else Color(0xFFB51E35)
    Column(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(0.dp),backdropBlur=24f,smokeAlpha=.9f)
        .testTag("song_selection_header")) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=if(all) onNone else onAll,modifier=Modifier.testTag(if(all) "song_deselect_all" else "song_select_all")) {
                Text(if(all) "Deselect All" else "Select All",color=actionInk)
            }
            Text("${selection.selectedIds.size} Selected",Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.SemiBold,
                textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick=onClose) { Text("Done",color=actionInk,fontWeight=FontWeight.SemiBold) }
        }
        HorizontalDivider(thickness=.5.dp,color=MaterialTheme.colorScheme.onSurface.copy(alpha=.1f))
    }
}

@Composable
internal fun SongSelectionDock(enabled: Boolean,allFavourites: Boolean,onNext: () -> Unit,onPlaylist: () -> Unit,
    onFavourite: () -> Unit,onDelete: () -> Unit,onMore: () -> Unit,modifier: Modifier=Modifier) {
    val dark=LocalNeoTheme.current.isDark
    Column(modifier.navigationBarsPadding().padding(horizontal=16.dp,vertical=12.dp)) {
        Row(Modifier.widthIn(max=640.dp).fillMaxWidth().liquidGlass(RoundedCornerShape(28.dp),
            backdropBlur=24f,smokeAlpha=.75f,rimTopAlpha=.16f,elevated=true).padding(horizontal=4.dp,vertical=8.dp)
            .testTag("song_selection_dock"),verticalAlignment=Alignment.CenterVertically) {
            @Composable fun action(label: String,icon: ImageVector,accent: Boolean=false,click: () -> Unit) {
                val ink=if(accent) (if(dark) SelectionCoral else Color(0xFFB51E35)) else MaterialTheme.colorScheme.onSurface
                Column(Modifier.weight(1f).heightIn(min=56.dp).clickable(enabled=enabled,role=Role.Button,onClick=click)
                    .padding(horizontal=2.dp,vertical=4.dp).semantics { if(label=="Favorite") selected=allFavourites },
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Icon(icon,contentDescription=if(label=="Favorite") { if(allFavourites) "Remove selected favourites" else "Favourite selected songs" } else label,
                        modifier=Modifier.size(22.dp),tint=(if(accent) SelectionCoral else ink).copy(alpha=if(enabled) 1f else .38f))
                    Text(label,fontSize=10.sp,lineHeight=13.sp,fontWeight=FontWeight.Medium,color=ink.copy(alpha=if(enabled) 1f else .38f),
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            action("Play Next",NeoActionIcons.PlayNext,click=onNext)
            action("Playlist",NeoActionIcons.Playlist,click=onPlaylist)
            action("Favorite",if(allFavourites) NeoActionIcons.StarFilled else NeoActionIcons.Star,allFavourites,onFavourite)
            action("Delete",NeoActionIcons.Trash,true,onDelete)
            action("More",NeoActionIcons.More,click=onMore)
        }
    }
}
