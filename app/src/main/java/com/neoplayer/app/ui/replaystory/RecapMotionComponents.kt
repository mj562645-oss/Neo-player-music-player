package com.neoplayer.app.ui.replaystory

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.neoplayer.app.ui.stats.ReplayRank
import kotlin.math.*

internal fun recapWheelIndex(index: Int,delta: Int,count: Int): Int = if(count<=0) 0 else (index+delta).coerceIn(0,count-1)
internal fun recapDriftOffset(phase: Float,column: Int): Float {
    val raw=(if(column%2==0) phase else -phase)*recapColumnFactor(column)+column*.27f
    return ((raw%1f)+1f)%1f
}
internal fun recapColumnFactor(index: Int): Float = 1f+.45f*(((index*.6180339887f+.35f)%1f)*2f-1f)

/** Native two-sided card. No WebView, hover dependency, or mirrored back-face text. */
@Composable internal fun RecapArtistFlipCard(name: String,image: String?,stats: List<Pair<String,String>>,
    modifier: Modifier=Modifier,paused: Boolean=false,draggable: Boolean=true,onFlip: (Boolean)->Unit={}) {
    var flipped by rememberSaveable(name) { mutableStateOf(false) }
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    val angle by animateFloatAsState(if(flipped) 180f else 0f,
        if(paused) snap() else spring(dampingRatio=.77f,stiffness=170f),label="Artist flip")
    val back=if(paused) flipped else angle>90f
    fun flip() { flipped=!flipped;onFlip(flipped) }
    Box(modifier.testTag("recap_artist_flip").semantics(mergeDescendants=true) {
        stateDescription=if(flipped) "Listening stats" else "Artist image"
        onClick(if(flipped) "Show artist image" else "Show listening stats") { flip();true }
    }.graphicsLayer {
        rotationY=angle+tiltY;rotationX=tiltX;cameraDistance=1100f*density
        shape=RoundedCornerShape(22.dp);clip=true;shadowElevation=if(paused) 0f else 8.dp.toPx()
    }.background(Color(0xFF1C1C1E)).clickable(onClickLabel=if(flipped) "Show artist image" else "Show listening stats") { flip() }
        .pointerInput(paused,draggable) {
            if(!paused && draggable) {
                var travel=0f
                detectDragGestures(onDragStart={travel=0f},onDragCancel={tiltX=0f;tiltY=0f},
                    onDragEnd={tiltX=0f;tiltY=0f;if(abs(travel)>40.dp.toPx()) flip()},onDrag={change,amount ->
                        change.consume();travel+=amount.x
                        tiltY=(travel/size.width*24f).coerceIn(-12f,12f)
                        tiltX=(tiltX-amount.y/size.height*12f).coerceIn(-12f,12f)
                    })
            }
        }) {
        if(!back) {
            AsyncImage(image,null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.8f)))))
            Text(name,Modifier.align(Alignment.BottomStart).padding(22.dp),fontSize=28.sp,lineHeight=31.sp,
                fontWeight=FontWeight.Bold,color=Color.White)
        } else Column(Modifier.fillMaxSize().graphicsLayer { rotationY=180f }.padding(24.dp)
            .verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text(name,fontSize=25.sp,fontWeight=FontWeight.Bold,color=Color.White)
            stats.forEach { (label,value) ->
                Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text(label,fontSize=11.sp,color=Color.White.copy(alpha=.68f))
                    Text(value,fontSize=21.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
                }
            }
        }
        if(!back && !paused) Box(Modifier.matchParentSize().background(Brush.linearGradient(
            listOf(Color.Transparent,Color.White.copy(alpha=(abs(tiltY)/12f*.22f).coerceIn(0f,.22f)),Color.Transparent))))
    }
}

/** Focus-on-tap perspective shelf. Native rigid-card transforms, not claimed optical dispersion. */
@Composable internal fun RecapFlexCarousel(albums: List<ReplayRank>,modifier: Modifier=Modifier,paused: Boolean=false,
    onFocus: (Int)->Unit={}) {
    var focus by rememberSaveable(albums.map { it.title }) { mutableIntStateOf(0) }
    val state=rememberLazyListState()
    LaunchedEffect(focus) { if(albums.isNotEmpty()) { if(paused) state.scrollToItem(focus) else state.animateScrollToItem(focus) } }
    Column(modifier,verticalArrangement=Arrangement.spacedBy(14.dp)) {
        LazyRow(state=state,horizontalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(horizontal=24.dp),
            modifier=Modifier.testTag("recap_album_carousel")) {
            itemsIndexed(albums) { index,album ->
                val target=if(index==focus) 0f else if(index<focus) 24f else -24f
                val turn by animateFloatAsState(target,if(paused) snap() else spring(.8f,170f),label="Album focus")
                Column(Modifier.width(if(index==focus) 220.dp else 174.dp).semantics { selected=index==focus }
                    .clickable { focus=index;onFocus(index) },verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    AsyncImage(album.artwork,album.title,Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer {
                        rotationY=if(paused) 0f else turn;rotationZ=if(paused || index==focus) 0f else -turn*.09f
                        cameraDistance=1100f*density;scaleY=if(index==focus) 1f else .88f
                    }.background(Color(0xFF1C1C1E)),contentScale=ContentScale.Fit)
                    Text(album.title,color=Color.White,fontWeight=FontWeight.Bold)
                    Text("${album.minutes} minutes · ${album.plays} plays",fontSize=12.sp,color=Color.White.copy(alpha=.68f))
                }
            }
        }
        if(albums.isEmpty()) Text("Your albums will appear as you listen.",color=Color.White.copy(alpha=.68f))
    }
}

/** Shared procedural aurora: inexpensive translucent paths, no platform-only blur or pointer mouse API. */
@Composable internal fun RecapSoftAurora(paused: Boolean,modifier: Modifier=Modifier,touch: Offset=Offset(.5f,.3f),pulseSerial: Int=0) {
    val phase=com.neoplayer.app.ui.screens.replayMotion(paused,26000f)
    val pulse=remember { Animatable(0f) }
    LaunchedEffect(pulseSerial,paused) {
        if(pulseSerial>0 && !paused) { pulse.snapTo(1f);pulse.animateTo(0f,tween(900)) }
    }
    val glow=pulse.value
    val grain=remember { val random=kotlin.random.Random(29);List(256) { Offset(random.nextFloat(),random.nextFloat()) } }
    Canvas(modifier) {
        drawRect(Color(0xFF111113))
        repeat(4) { band ->
            val path=Path()
            val base=size.height*(.16f+band*.18f+(touch.x-.5f)*.04f)
            path.moveTo(-size.width*.1f,base)
            for(step in 0..32) {
                val x=step/32f*size.width*1.2f-size.width*.1f
                val y=base+sin(step/32f*6.28f+phase*6.28f+band)*size.height*(.12f+glow*.02f)
                path.lineTo(x,y)
            }
            path.lineTo(size.width*1.1f,base+size.height*.35f);path.lineTo(-size.width*.1f,base+size.height*.35f);path.close()
            drawPath(path,Brush.verticalGradient(listOf(Color.Transparent,
                (if(band%2==0) Color(0xFFE100FF) else Color(0xFFF7F7F7)).copy(alpha=if(band%2==0) .10f else .035f),Color.Transparent),
                startY=base-size.height*.15f,endY=base+size.height*.4f))
        }
        if(glow>0f) drawCircle(Brush.radialGradient(listOf(Color(0xFFE100FF).copy(alpha=glow*.09f),Color.Transparent),
            Offset(touch.x*size.width,touch.y*size.height),size.maxDimension*.6f),size.maxDimension*.6f,Offset(touch.x*size.width,touch.y*size.height))
        grain.forEach { drawCircle(Color.White.copy(alpha=.025f),.6f,Offset(it.x*size.width,it.y*size.height)) }
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha=.12f),Color(0xFF111113).copy(alpha=.60f))))
    }
}

/** Decorative rank-reveal wall uses only actual library artwork. It does not pretend to run a search. */
@Composable internal fun RecapDriftWall(images: List<String>,label: String,paused: Boolean,modifier: Modifier=Modifier) {
    val phase=com.neoplayer.app.ui.screens.replayMotion(paused,24000f)
    BoxWithConstraints(modifier.clipToBounds().testTag("recap_drift_wall")) {
        val wallHeight=maxHeight
        Row(Modifier.fillMaxSize().graphicsLayer { rotationX=if(paused) 0f else 12f;rotationY=if(paused) 0f else -10f
            cameraDistance=1200f*density;scaleX=1.12f;scaleY=1.12f },horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            repeat(3) { column ->
                val tiles=images.take(15).filterIndexed { i,_ -> i%3==column }.ifEmpty { images.take(1) }
                val count=tiles.size.coerceAtLeast(1)
                val cycle=116.dp*count
                val copies=ceil(wallHeight.value/cycle.value).toInt().coerceIn(1,12)+2
                Column(Modifier.weight(1f).graphicsLayer {
                    translationY=-recapDriftOffset(if(paused) 0f else phase,column)*cycle.toPx()
                },verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    repeat(copies*count) { tile ->
                        AsyncImage(tiles.getOrNull(tile%count),null,
                            Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C1E)),contentScale=ContentScale.Crop)
                    }
                }
            }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0xFF060010).copy(alpha=.35f),
            Color(0xFF060010).copy(alpha=.55f),Color(0xFF111113)))))
        Text(label,Modifier.align(Alignment.BottomStart).padding(28.dp),fontSize=34.sp,lineHeight=38.sp,
            fontWeight=FontWeight.Bold,color=Color.White)
    }
}

@Composable internal fun RecapGenreWheel(picks: List<RecapGenrePick>,playingId: Long?,paused: Boolean,
    modifier: Modifier=Modifier,reducedMotion: Boolean=paused,onSelect: (RecapGenrePick)->Unit) {
    var selectedIndex by rememberSaveable(picks.map { it.name }) { mutableIntStateOf(0) }
    val position by animateFloatAsState(selectedIndex.toFloat(),if(reducedMotion) snap() else tween(200),label="Genre wheel")
    val densityProvider=LocalDensity.current
    val fontFactor=densityProvider.fontScale.coerceAtLeast(1f)
    val itemHeight=78.dp*fontFactor
    val rowPx=with(densityProvider) { itemHeight.toPx() }
    fun select(index: Int) { selectedIndex=recapWheelIndex(index,0,picks.size);picks.getOrNull(selectedIndex)?.let(onSelect) }
    Column(modifier,verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().height(330.dp*fontFactor).testTag("recap_genre_wheel").semantics {
            stateDescription=picks.getOrNull(selectedIndex)?.name.orEmpty()
            customActions=listOf(CustomAccessibilityAction("Next genre") { select(selectedIndex+1);true },
                CustomAccessibilityAction("Previous genre") { select(selectedIndex-1);true })
        }.pointerInput(picks) {
            var drag=0f
            detectVerticalDragGestures(onDragStart={drag=0f},onVerticalDrag={change,amount ->
                change.consume();drag+=amount
                if(abs(drag)>rowPx*.6f) { select(selectedIndex+if(drag<0) 1 else -1);drag=0f }
            })
        }) {
            picks.forEachIndexed { index,pick ->
                val distance=index-position
                val angle=(distance*6f).coerceIn(-80f,80f)*PI.toFloat()/180f
                val radius=itemHeight.value/(6f*PI.toFloat()/180f)
                Row(Modifier.align(Alignment.CenterStart).fillMaxWidth().graphicsLayer {
                    translationY=radius*sin(angle)*densityProvider.density
                    translationX=-radius*(1f-cos(angle))*densityProvider.density
                    rotationZ=if(reducedMotion) 0f else distance*2f
                    alpha=(1f-abs(distance)*.25f).coerceIn(.12f,1f)
                }.blur(if(reducedMotion) 0.dp else (abs(distance)*2f).dp).semantics { selected=index==selectedIndex }.clickable { select(index) }
                    .heightIn(min=64.dp*fontFactor).padding(horizontal=24.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(pick.name,Modifier.weight(1f),fontSize=if(index==selectedIndex) 32.sp else 26.sp,
                        color=if(index==selectedIndex) Color.White else Color(0xFFA6A6A6),fontWeight=FontWeight.Bold)
                    if(pick.track!=null && pick.track.id==playingId) RecapMiniEqualizer(paused,Modifier.size(26.dp))
                    else if(pick.track!=null) Icon(Icons.Filled.PlayArrow,"Play ${pick.name}",Modifier.size(24.dp),tint=Color.White)
                }
            }
        }
        picks.getOrNull(selectedIndex)?.let { pick ->
            Text("${pick.percent}% · ${pick.track?.title ?: "No local preview available"}",Modifier.padding(horizontal=24.dp),
                color=Color.White.copy(alpha=.68f),fontSize=14.sp)
        }
        if(picks.isEmpty()) Text("No genre history recorded yet.",color=Color.White.copy(alpha=.68f))
    }
}
