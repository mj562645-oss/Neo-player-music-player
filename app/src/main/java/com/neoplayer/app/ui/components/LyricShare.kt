package com.neoplayer.app.ui.components

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.FileProvider
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.local.LyricsEntity
import com.neoplayer.app.data.media.LrcParser
import com.neoplayer.app.ui.stats.replayLabel
import com.neoplayer.app.ui.theme.LocalNeoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal val LocalLyricShareRequest=staticCompositionLocalOf<((Long,Int)->Unit)?> { null }
internal data class ShareLyricLine(val text: String,val timestampMs: Long?)
internal fun lyricShareLines(trackId: Long,lyrics: LyricsEntity?): List<ShareLyricLine> {
    val current=lyrics?.takeIf { it.trackId==trackId } ?: return emptyList()
    val synced=LrcParser.parse(current.syncedLrc.orEmpty())
    return if(synced.isNotEmpty()) synced.map { ShareLyricLine(it.text,it.timeMs) }
        else current.plainLyrics.orEmpty().lineSequence().filter { it.isNotBlank() }.map { ShareLyricLine(it,null) }.toList()
}
/** Extends only a contiguous range; tapping inside starts a new one-line selection. */
internal fun selectLyricRange(current: IntRange,index: Int,count: Int): IntRange {
    if(index !in 0 until count) return current
    if(current.isEmpty()) return index..index
    return when {
        index==current.first-1 && current.count()<4 -> index..current.last
        index==current.last+1 && current.count()<4 -> current.first..index
        index==current.first-1 || index==current.last+1 -> current
        index in current -> index..index
        else -> index..index
    }
}

@Composable
internal fun LyricShareDialog(track: TrackEntity,lyrics: LyricsEntity?,initialLine: Int,onDismiss: ()->Unit) {
    val lines=remember(track.id,lyrics) { lyricShareLines(track.id,lyrics) }
    var selection by remember(track.id,lines) { mutableStateOf(if(lines.isEmpty()) IntRange.EMPTY else initialLine.coerceIn(lines.indices).let { it..it }) }
    val selected=lines.slice(selection)
    val context=LocalContext.current
    val haptics=LocalHapticFeedback.current
    val scope=rememberCoroutineScope()
    val layer=rememberGraphicsLayer()
    var ready by remember(track.id,selection) { mutableStateOf(false) }
    var fits by remember(track.id,selection) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val dark=LocalNeoTheme.current.isDark
    Dialog(onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().clipToBounds()) {
            // Draw behind an opaque selection pane. The card has its own exact-size graphics layer,
            // not a screenshot of controls, and remains measured even on a short landscape window.
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1f)) {
                LyricShareCard(track,selected,Modifier.requiredSize(360.dp,640.dp).clearAndSetSemantics {}.drawWithContent {
                    layer.record(size=IntSize(1080,1920)) {
                        scale(1080f/this@drawWithContent.size.width,1920f/this@drawWithContent.size.height,pivot=androidx.compose.ui.geometry.Offset.Zero) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    drawContent(); if(!ready) ready=true
                },onFits={fits=it})
            }
            Column(Modifier.fillMaxSize().background(if(dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)).testTag("lyric_selection")) {
                Text("Select up to 4 consecutive lines",Modifier.padding(20.dp),style=MaterialTheme.typography.titleLarge)
                if(lines.isEmpty()) Text("No lyrics to share for this song yet.",Modifier.padding(20.dp))
                LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(lines) { index,line ->
                        val chosen=index in selection
                        Text(line.text,fontSize=24.sp,lineHeight=32.sp,fontWeight=FontWeight.Bold,
                            color=MaterialTheme.colorScheme.onSurface.copy(alpha=if(chosen) 1f else .3f),
                            modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).semantics { this.selected=chosen }
                                .clickable(enabled=!busy) {
                                    val next=selectLyricRange(selection,index,lines.size)
                                    if(next!=selection) { selection=next;haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                }.testTag("lyric_share_line_$index"))
                    }
                }
                if(!fits) Text("These lines are too long for a readable card. Select fewer lines.",Modifier.padding(horizontal=20.dp))
                error?.let { Text(it,Modifier.padding(horizontal=20.dp)) }
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    TextButton(onDismiss,enabled=!busy) { Text("Cancel") }
                    Text("${selected.size} / 4 lines")
                    Button(enabled=selected.any { it.text.isNotBlank() } && ready && fits && !busy,
                        colors=ButtonDefaults.buttonColors(containerColor=SelectionCoral,contentColor=Color(0xFF0B0B0F)),onClick={
                            busy=true;error=null
                            scope.launch {
                                try {
                                    val bitmap=layer.toImageBitmap().asAndroidBitmap()
                                    val uri=withContext(Dispatchers.IO) {
                                        val dir=File(context.cacheDir,"lyric-shares").apply { mkdirs() }
                                        dir.listFiles()?.filter { it.lastModified()<System.currentTimeMillis()-86400000 }?.forEach { it.delete() }
                                        val file=File(dir,"neo-lyrics-${UUID.randomUUID()}.png")
                                        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
                                        FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file)
                                    }
                                    val intent=Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri)
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData=ClipData.newUri(context.contentResolver,"Neo Player lyrics",uri) }
                                    context.startActivity(Intent.createChooser(intent,"Share lyrics"))
                                } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                                catch(_: Exception) { error="Couldn't share these lyrics. Please try again." }
                                finally { busy=false }
                            }
                        }) { Text(if(busy) "Preparing…" else "Share") }
                }
            }
        }
    }
}

@Composable
private fun LyricShareCard(track: TrackEntity,lines: List<ShareLyricLine>,modifier: Modifier,onFits: (Boolean)->Unit) {
    val tone=Color(track.dominantColorArgb).let { lerp(Color.Black,it,.24f) }
    val text=lines.joinToString("\n") { it.text }
    val measurer=rememberTextMeasurer()
    val density=LocalDensity.current
    Column(modifier.background(tone)) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AsyncImage(track.artworkUri,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,.68f to Color.Transparent,1f to tone)))
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal=24.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(replayLabel(track.title),fontSize=20.sp,lineHeight=24.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(replayLabel(track.artist),fontSize=14.sp,lineHeight=18.sp,color=Color.White,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text("Neo Player ▶",Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha=.1f)).padding(horizontal=10.dp,vertical=4.dp),fontSize=11.sp,lineHeight=14.sp,color=Color.White)
            val time=lines.firstOrNull()?.timestampMs
            if(time!=null && track.durationMs>0) LinearProgressIndicator(progress={ (time.toFloat()/track.durationMs).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth(),color=Color.White,trackColor=Color.White.copy(alpha=.2f))
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1C1C1E)).padding(16.dp)) {
                val width=with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
                val height=with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
                val font=remember(text,width,height,density) {
                    (24 downTo 12).firstOrNull { value ->
                        !measurer.measure(AnnotatedString(text),TextStyle(fontSize=value.sp,lineHeight=(value*1.3f).sp,fontWeight=FontWeight.Bold),
                            constraints=Constraints(maxWidth=width,maxHeight=height)).hasVisualOverflow
                    }
                }
                SideEffect { onFits(font!=null) }
                Text(text,fontSize=(font ?: 12).sp,lineHeight=((font ?: 12)*1.3f).sp,fontWeight=FontWeight.Bold,color=Color.White)
            }
        }
    }
}
