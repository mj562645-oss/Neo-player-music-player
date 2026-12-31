package com.neoplayer.app.ui.replaystory

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.neoplayer.app.data.local.NeoPlayerDatabase
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.playback.NeoRecapAudioEngine
import com.neoplayer.app.playback.ReplaySessionHandoff
import com.neoplayer.app.ui.components.NeoActionIcons
import com.neoplayer.app.ui.stats.NeoReplayAnalytics
import com.neoplayer.app.ui.stats.ReplayReport
import com.neoplayer.app.ui.stats.ReplayRange
import com.neoplayer.app.ui.stats.replayLabel
import com.neoplayer.app.ui.theme.LocalNeoTheme
import kotlinx.coroutines.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.sin

/** Twelve automatically soundtracked chapters. The library MediaSession never owns these decks. */
@Composable
internal fun NeoRecapStoryScreen(report: ReplayReport, analytics: NeoReplayAnalytics?,
    pauseLibrary: suspend () -> ((Boolean) -> Unit), onDismiss: () -> Unit,
    artistHistory: List<com.neoplayer.app.data.local.PlayEventEntity>? = null) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val engine=remember { NeoRecapAudioEngine(context,scope) }
    val isPlaying by engine.isPlaying.collectAsState()
    val database=remember { NeoPlayerDatabase.getInstance(context) }
    val snapshot by produceState<NeoRecapContext?>(null,report,analytics,artistHistory) {
        value=withContext(Dispatchers.Default) { neoRecapContext(report,analytics,artistHistory=artistHistory ?: analytics?.events.orEmpty()) }
    }
    var index by rememberSaveable { mutableIntStateOf(0) }
    val slide=NeoRecapSlide.entries[index.coerceIn(0,NeoRecapSlide.entries.lastIndex)]
    var selected by remember { mutableStateOf<TrackEntity?>(null) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var ready by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var auroraTouch by remember { mutableStateOf(Offset(.5f,.3f)) }
    var auroraPulse by remember { mutableIntStateOf(0) }
    var inspecting by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var playingId by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var progress by remember(slide) { mutableFloatStateOf(0f) }
    val handoffRef=remember { arrayOfNulls<ReplaySessionHandoff>(1) }
    val latestPause by rememberUpdatedState(pauseLibrary)
    val latestBlocked by rememberUpdatedState(!ready || !foreground || sharing)
    val reduced=LocalNeoTheme.current.reducedMotion || !android.animation.ValueAnimator.areAnimatorsEnabled() ||
        com.neoplayer.app.ui.theme.LocalNeoColors.current.reduceEffects || com.neoplayer.app.ui.theme.LocalNeoColors.current.highContrast
    val accessibility=remember { context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager }
    var screenReader by remember { mutableStateOf(accessibility.isTouchExplorationEnabled) }
    DisposableEffect(accessibility) {
        val listener=android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener { screenReader=it }
        accessibility.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibility.removeTouchExplorationStateChangeListener(listener) }
    }
    fun move(delta: Int) { inspecting=false;selected=null;index=(index+delta).coerceIn(0,NeoRecapSlide.entries.lastIndex) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { foreground=true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { foreground=false;engine.setPaused(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { foreground=false;engine.setPaused(true) }
    LaunchedEffect(foreground) {
        if(foreground) {
            val handoff=ReplaySessionHandoff();handoffRef[0]=handoff
            try {
                withContext(NonCancellable) { handoff.attach(latestPause()) }
                ensureActive();ready=true;awaitCancellation()
            } catch(cancel: CancellationException) { throw cancel }
            catch(_: Exception) { error="Audio previews unavailable. Your Recap is still ready to view." }
            finally {
                ready=false
                val safe=engine.canRestoreLibrary
                engine.setPaused(true);handoff.close(safe)
            }
        }
    }
    DisposableEffect(engine) { onDispose {
        val safe=engine.canRestoreLibrary
        engine.close();handoffRef[0]?.close(safe)
    } }
    LaunchedEffect(ready,foreground,held,sharing) { engine.setPaused(!ready || !foreground || held || sharing) }
    val hooks=remember { mutableMapOf<Long,ReplayCard>() }
    suspend fun resolve(track: TrackEntity?): ReplayCard? {
        if(track==null) return null
        return hooks[track.id] ?: track.recapCard().let { card ->
            val current=withContext(Dispatchers.IO) { database.trackDao().getTrackById(track.id) }
            if(current==null || !recapPlayable(current) || current.contentUri!=track.contentUri) return null
            val offset=recapHookOffset(track.durationMs,current.catchyStartMs)
            card.copy(startOffsetMs=offset,previewDurationMs=if(track.durationMs>0) minOf(25_000L,(track.durationMs-offset).coerceAtLeast(1)) else 25_000L)
                .also { hooks[track.id]=it }
        }
    }
    LaunchedEffect(snapshot,slide,selected,ready) {
        if(ready) {
            try {
                val track=selected ?: snapshot?.soundtrack(slide)
                engine.onCardChanged(resolve(track));playingId=track?.id
                NeoRecapSlide.entries.getOrNull(index+1)?.let { next ->
                    engine.prebuffer(resolve(snapshot?.soundtrack(next)))
                }
            } catch(cancel: CancellationException) { throw cancel }
            catch(_: Exception) { error="This local preview is unavailable." }
        }
    }
    LaunchedEffect(slide,ready,foreground,held,sharing,reduced,screenReader,snapshot,inspecting) {
        if(!ready || !foreground || held || inspecting || sharing || reduced || screenReader || snapshot==null || slide==NeoRecapSlide.SUMMARY) return@LaunchedEffect
        var previous=withFrameNanos { it }
        while(true) {
            val now=withFrameNanos { it }
            progress=(progress+(now-previous).coerceIn(0,100_000_000)/(slide.durationMs()*1_000_000f)).coerceAtMost(1f)
            previous=now
            if(progress>=1f) { move(1);break }
        }
    }
    val data=snapshot
    val activeTrack=selected ?: data?.soundtrack(slide)
    val art=when(slide) {
        NeoRecapSlide.ARTIST -> report.artists.firstOrNull()?.artwork
        NeoRecapSlide.ALBUMS -> activeTrack?.artworkUri ?: report.albums.firstOrNull()?.artwork
        else -> activeTrack?.artworkUri ?: report.songs.firstOrNull()?.artwork
    }
    val backdrop=rememberReplayBackdrop(art,light=false,retainWhileLoading=true)
    val layer=rememberGraphicsLayer()
    var rendered by remember { mutableStateOf(false) }
    val title=if(report.period.range==ReplayRange.ALL_TIME) "Neo Recap" else "Neo Recap ’${report.period.year%100}"
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        BackHandler(onBack=onDismiss)
        MaterialTheme(colorScheme=darkColorScheme(background=Color(0xFF111113),surface=Color(0xFF1C1C1E),
            onSurface=Color.White,onBackground=Color.White,primary=Color.White,onPrimary=Color.Black)) {
            // The artwork itself, not only the controls, is excluded from the status bar.
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().background(Color(0xFF111113))
                .testTag("neo_recap_story").pointerInput(engine) {
                    // Observe before children: holding a selectable genre/album row pauses too.
                    awaitPointerEventScope {
                        while(true) {
                            val event=awaitPointerEvent(PointerEventPass.Initial)
                            val pressed=event.changes.any { it.pressed }
                            if(pressed && !held) {
                                val point=event.changes.first().position
                                auroraTouch=Offset((point.x/size.width.coerceAtLeast(1)).coerceIn(0f,1f),(point.y/size.height.coerceAtLeast(1)).coerceIn(0f,1f))
                                auroraPulse++;held=true;engine.setPaused(true)
                            }
                            else if(!pressed && held) { held=false;engine.setPaused(latestBlocked) }
                        }
                    }
                }) {
                Box(Modifier.fillMaxSize().drawWithContent {
                    layer.record { this@drawWithContent.drawContent() };drawLayer(layer)
                    if(!rendered) rendered=true
                }) {
                    RecapSoftAurora(reduced || held || !foreground,Modifier.matchParentSize(),auroraTouch,auroraPulse)
                    if(slide==NeoRecapSlide.PERSONALITY) RecapPersonalityScene(data?.personality?.title,reduced || held || !foreground)
                    BoxWithConstraints(Modifier.fillMaxSize().padding(top=88.dp,bottom=68.dp)
                        .semantics {
                            customActions=listOf(CustomAccessibilityAction("Next Recap chapter") { move(1);true },
                                CustomAccessibilityAction("Previous Recap chapter") { move(-1);true })
                        }
                        .pointerInput(slide) {
                            detectTapGestures(onTap={move(if(it.x<size.width*.25f) -1 else 1)})
                        }.pointerInput(slide) {
                            var drag=0f
                            detectHorizontalDragGestures(onDragStart={drag=0f},onHorizontalDrag={_,amount -> drag+=amount},
                                onDragEnd={if(kotlin.math.abs(drag)>64.dp.toPx()) move(if(drag<0) 1 else -1)})
                        }) {
                        val height=maxHeight
                        Crossfade(slide,animationSpec=tween(if(reduced) 0 else 450),label="Recap chapter") { chapter ->
                            if(data!=null) RecapChapter(chapter,data,height,progress,reduced || held || !foreground,
                                playingId,activeTrack,audioPlaying=isPlaying,reducedMotion=reduced,onInspect={inspecting=it},onTrack={ selected=it;progress=0f })
                        }
                    }
                }
                NeoRecapTopChrome(title,index,progress,onDismiss,Modifier.align(Alignment.TopCenter))
                NeoRecapBottomChrome(slide==NeoRecapSlide.INTRO,reduced || held || !foreground,
                    rendered && !sharing,onNext={move(1)},onShare={
                        sharing=true;engine.setPaused(true)
                        scope.launch {
                            try { shareStoryCard(context,exportStoryCard(context,layer.toImageBitmap().asAndroidBitmap(),false)) }
                            catch(cancel: CancellationException) { throw cancel }
                            catch(_: Exception) { error="Could not share this card. Please try again." }
                            finally { sharing=false }
                        }
                    })
                error?.let { Text(it,Modifier.align(Alignment.BottomStart).fillMaxWidth(.75f).padding(16.dp),
                    color=Color.White.copy(alpha=.7f),fontSize=11.sp) }
            }
        }
    }
}

@Composable private fun RecapHeading(label: String,title: String,centered: Boolean=false) {
    Text(label.uppercase(),fontSize=11.sp,letterSpacing=2.sp,color=Color.White.copy(alpha=.68f),
        modifier=Modifier.fillMaxWidth(),textAlign=if(centered) TextAlign.Center else TextAlign.Start)
    Text(title,fontSize=34.sp,lineHeight=37.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1).sp,
        color=Color.White,modifier=Modifier.fillMaxWidth().semantics { heading() },
        textAlign=if(centered) TextAlign.Center else TextAlign.Start)
}

@Composable internal fun RecapChapter(slide: NeoRecapSlide,data: NeoRecapContext,height: Dp,progress: Float,
    paused: Boolean,playingId: Long?,activeTrack: TrackEntity?,audioPlaying: Boolean,reducedMotion: Boolean=false,onInspect: (Boolean)->Unit={},onTrack: (TrackEntity)->Unit) {
    val r=data.report
    val summaryPhase=com.neoplayer.app.ui.screens.replayMotion(paused || slide!=NeoRecapSlide.SUMMARY,12000f)
    val year=if(r.period.range==ReplayRange.ALL_TIME) "All Time" else "’${r.period.year%100}"
    val covers=(r.albums.map { it.artwork }+r.songs.map { it.artwork }).filterNotNull().distinct()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(18.dp)) {
        when(slide) {
            NeoRecapSlide.INTRO -> {
                RecapArtworkStrips(covers,Modifier.fillMaxWidth().height((height*.49f).coerceIn(180.dp,400.dp)),progress,paused)
                Column(Modifier.fillMaxWidth().padding(horizontal=28.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    Spacer(Modifier.height(8.dp))
                    RecapHeading("", "Welcome to your\nNeo Recap $year",centered=true)
                    if(data.welcome==null) Text("Listen to local music to build your own Recap.",color=Color.White.copy(alpha=.7f),textAlign=TextAlign.Center)
                }
            }
            NeoRecapSlide.OVERVIEW -> {
                Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(24.dp)) {
                    RecapHeading("YOUR SOUNDTRACK",if(r.period.range==ReplayRange.ALL_TIME) "Your music, so far" else "Your ${r.period.year}")
                    Text(buildAnnotatedString {
                        append("You listened for ");appendInlineContent("album");append(" ${r.minutes} minutes.\n\n")
                        appendInlineContent("artist");append(" ${r.artists.firstOrNull()?.title ?: "Your favorites"} led the way.\n\nYour soundtrack: ")
                        append(r.genres.take(3).joinToString { it.name }.ifBlank { "still taking shape" });append(".")
                    },fontSize=28.sp,lineHeight=39.sp,fontWeight=FontWeight.SemiBold,color=Color.White,inlineContent=mapOf(
                        "album" to InlineTextContent(Placeholder(36.sp,36.sp,PlaceholderVerticalAlign.Center)) { RecapCover(r.albums.firstOrNull()?.artwork,Modifier.fillMaxSize()) },
                        "artist" to InlineTextContent(Placeholder(36.sp,36.sp,PlaceholderVerticalAlign.Center)) { RecapCover(r.artists.firstOrNull()?.artwork,Modifier.fillMaxSize()) }))
                    Text("${r.songs.size} ranked songs · ${r.artists.size} artists",color=Color.White.copy(alpha=.7f))
                }
            }
            NeoRecapSlide.FIND_SONG,NeoRecapSlide.FIND_ARTIST,NeoRecapSlide.FIND_ALBUM -> {
                RecapDriftWall(covers,when(slide) {
                    NeoRecapSlide.FIND_ARTIST -> "One artist stood above the rest."
                    NeoRecapSlide.FIND_ALBUM -> "The albums you kept coming back to."
                    else -> "One song led the way."
                },paused,Modifier.fillMaxWidth().height(height.coerceAtLeast(320.dp)))
            }
            NeoRecapSlide.TOP_SONG -> {
                RecapCover(r.songs.firstOrNull()?.artwork,Modifier.fillMaxWidth().height((height*.52f).coerceIn(180.dp,400.dp)),radius=0.dp)
                Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
                    RecapHeading("YOUR TOP SONG",r.songs.firstOrNull()?.title ?: "Your next favorite is waiting")
                    r.songs.firstOrNull()?.let { Text("${it.subtitle} · ${it.plays} plays · ${it.minutes} minutes",color=Color.White.copy(alpha=.7f)) }
                }
            }
            NeoRecapSlide.ARTIST -> {
                val artist=r.artists.firstOrNull()
                if(artist!=null) RecapArtistFlipCard(artist.title,artist.artwork,listOf(
                    "Listening time" to "${artist.minutes} minutes", "Total plays" to "${data.artistPlays}",
                    "First retained artist listen" to (data.firstArtistTitle ?: "Not available in retained history"),
                    "Favorite album" to (data.favoriteArtistAlbum ?: "Not enough retained history")),
                    Modifier.padding(horizontal=24.dp).fillMaxWidth().height((height*.78f).coerceIn(280.dp,500.dp)),reducedMotion,onFlip=onInspect)
                else Text("Your artists will appear as you listen.",Modifier.padding(24.dp),color=Color.White)
            }
            NeoRecapSlide.ALBUMS -> {
                Column(Modifier.padding(top=24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.padding(horizontal=24.dp)) { RecapHeading("THE FULL PICTURE","Your top albums") }
                    RecapFlexCarousel(r.albums.take(5),Modifier.fillMaxWidth(),reducedMotion) { index ->
                        data.albumTracks.getOrNull(index)?.let(onTrack)
                    }
                }
            }
            NeoRecapSlide.GENRES -> {
                Column(Modifier.padding(top=24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.padding(horizontal=24.dp)) { RecapHeading("YOUR MUSICAL PALETTE","Five Shades of Me") }
                    RecapGenreWheel(data.genres,playingId,paused || !audioPlaying,Modifier.fillMaxWidth(),reducedMotion=reducedMotion) { pick -> pick.track?.let(onTrack) }
                }
            }
            NeoRecapSlide.RETAINED -> {
                RecapCover(data.retained?.track?.artworkUri,Modifier.fillMaxWidth().height((height*.42f).coerceIn(150.dp,320.dp)),radius=0.dp)
                Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
                    RecapHeading("THE SONG THAT STAYED",data.retained?.track?.let { replayLabel(it.title) } ?: "A story still unfolding")
                    data.retained?.let {
                        Text(replayLabel(it.track.artist),fontSize=22.sp,color=Color.White)
                        RecapStat("First retained listen",Instant.ofEpochMilli(it.firstAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy")))
                        RecapStat("Still on repeat","${it.plays} plays across ${it.months} months")
                    } ?: Text("Not enough retained history to identify a song returning across multiple months. No first-listen date has been guessed.",color=Color.White.copy(alpha=.7f))
                }
            }
            NeoRecapSlide.PERSONALITY -> Column(Modifier.padding(28.dp),verticalArrangement=Arrangement.spacedBy(24.dp)) {
                Spacer(Modifier.height((height*.22f).coerceAtMost(160.dp)))
                RecapHeading("YOUR LISTENING PERSONALITY",data.personality?.title ?: "Your sound is taking shape")
                Text(data.personality?.reason ?: "Keep listening to discover your habits.",fontSize=22.sp,lineHeight=30.sp,color=Color.White.copy(alpha=.7f))
                activeTrack?.let { RecapStat("Your signature track",replayLabel(it.title)) }
            }
            NeoRecapSlide.SUMMARY -> {
                Box(Modifier.fillMaxWidth().height((height*.30f).coerceIn(140.dp,240.dp)).clipToBounds()) {
                    RecapArtworkStrips(covers,Modifier.matchParentSize(),progress,paused)
                    Text(if(r.period.range==ReplayRange.ALL_TIME) "∞" else r.period.year.toString(),fontSize=116.sp,lineHeight=120.sp,
                        fontWeight=FontWeight.Black,color=Color.White.copy(alpha=.8f),modifier=Modifier.align(Alignment.BottomStart).padding(start=16.dp)
                            .graphicsLayer { translationX=sin(summaryPhase*6.283f)*8.dp.toPx() })
                }
                Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    RecapHeading("NEO RECAP $year","${r.minutes} minutes.\nAll yours.")
                    RecapStat("Top Artist",r.artists.firstOrNull()?.title ?: "Not yet recorded")
                    RecapStat("Top Album",r.albums.firstOrNull()?.title ?: "Not yet recorded")
                    RecapStat("Top Song",r.songs.firstOrNull()?.title ?: "Not yet recorded")
                    RecapStat("Listening Personality",data.personality?.title ?: "Still taking shape")
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable internal fun RecapArtworkStrips(covers: List<String>,modifier: Modifier=Modifier,progress: Float=0f,paused: Boolean=true) {
    Box(modifier.clipToBounds().graphicsLayer { compositingStrategy=CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0f to Color.White,.5f to Color.White,1f to Color.Transparent),blendMode=BlendMode.DstIn)
    }) {
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            repeat(3) { row ->
                Row(Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                    translationX=((if(row%2==0) -1 else 1)*progress*14.dp.toPx())
                },horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                    repeat(3) { column ->
                        AsyncImage(covers.getOrNull((row*2+column)%covers.size.coerceAtLeast(1)),null,
                            Modifier.weight(1f).fillMaxHeight().graphicsLayer { scaleX=1.16f;scaleY=1.16f },contentScale=ContentScale.Crop)
                    }
                }
            }
        }
    }
}

@Composable private fun RecapCover(uri: String?,modifier: Modifier,radius: Dp=10.dp) {
    AsyncImage(uri,null,modifier.clip(RoundedCornerShape(radius)).background(Color(0xFF1C1C1E)),contentScale=ContentScale.Crop)
}
@Composable private fun RecapStat(label: String,value: String) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF1C1C1E).copy(alpha=.75f),RoundedCornerShape(18.dp))
        .border(1.dp,Color.White.copy(alpha=.12f),RoundedCornerShape(18.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(label,fontSize=11.sp,color=Color.White.copy(alpha=.68f))
        Text(value,fontSize=20.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
    }
}
@Composable private fun RecapRankRow(rank: Int,title: String,detail: String,art: String?,track: TrackEntity?,
    playingId: Long?,paused: Boolean,onTrack: (TrackEntity)->Unit) {
    val active=track!=null && track.id==playingId
    Row(Modifier.fillMaxWidth().background(Color(0xFF1C1C1E).copy(alpha=.85f),RoundedCornerShape(18.dp))
        .border(1.dp,Color.White.copy(alpha=.12f),RoundedCornerShape(18.dp))
        .clickable(enabled=track!=null) { track?.let(onTrack) }.heightIn(min=72.dp).padding(12.dp)
        .semantics { selected=active },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(rank.toString(),color=Color.White.copy(alpha=.7f),fontSize=20.sp)
        RecapCover(art,Modifier.size(42.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(title,color=Color.White,fontWeight=FontWeight.SemiBold)
            Text(detail,color=Color.White.copy(alpha=.68f),fontSize=12.sp)
        }
        if(active) RecapMiniEqualizer(paused,Modifier.size(24.dp).semantics { contentDescription=if(paused) "Preview paused" else "Playing local preview" })
        else if(track!=null) Icon(Icons.Filled.PlayArrow,"Play $title",Modifier.size(22.dp),tint=Color.White)
    }
}

/** Explicitly requested decorative activity indicator for genre rows only; not an amplitude meter. */
@Composable internal fun RecapMiniEqualizer(paused: Boolean,modifier: Modifier) {
    val phase=com.neoplayer.app.ui.screens.replayMotion(paused,900f)
    Canvas(modifier) {
        repeat(4) { n ->
            val h=size.height*(if(paused) .35f else .3f+.65f*kotlin.math.abs(sin(phase*6.283f+n*1.4f)))
            drawRoundRect(Color.White,Offset(size.width*n/4f,(size.height-h)/2),
                androidx.compose.ui.geometry.Size(size.width/7f,h),androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
        }
    }
}
@Composable private fun RecapPersonalityScene(title: String?,paused: Boolean) {
    val phase=com.neoplayer.app.ui.screens.replayMotion(paused,26000f)
    val stars=remember { val random=kotlin.random.Random(26);List(70) { Offset(random.nextFloat(),random.nextFloat()) } }
    Canvas(Modifier.fillMaxSize()) {
        val night=title=="Midnight Melody Hunter"
        val color=if(title=="Dawn Beat Seeker") Color(0xFF94492D) else if(night) Color(0xFF16254B) else Color(0xFF2D324D)
        drawRect(Brush.verticalGradient(listOf(color.copy(alpha=.9f),Color(0xFF111113))))
        if(night) {
            val drift=phase*size.width*.025f
            stars.forEachIndexed { n,p ->
                drawCircle(Color.White.copy(alpha=if(n%3==0) .65f else .3f),if(n%3==0) 1.5.dp.toPx() else .7.dp.toPx(),
                    Offset(p.x*size.width+drift,p.y*size.height*.7f))
            }
            stars.take(12).zipWithNext().forEach { (a,b) -> drawLine(Color.White.copy(alpha=.08f),
                Offset(a.x*size.width+drift,a.y*size.height*.7f),Offset(b.x*size.width+drift,b.y*size.height*.7f),1.dp.toPx()) }
        }
    }
}

@Composable internal fun NeoRecapTopChrome(title: String,index: Int,progress: Float,onClose: ()->Unit,modifier: Modifier=Modifier) {
                Column(modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp)) {
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        NeoRecapSlide.entries.forEachIndexed { n,_ ->
                            LinearProgressIndicator(progress={when { n<index->1f;n==index->progress;else->0f }},
                                modifier=Modifier.weight(1f).height(2.dp),color=Color.White,trackColor=Color.White.copy(alpha=.24f))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(56.dp)) {
                        Text(title,Modifier.align(Alignment.Center),fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=Color.White)
                        IconButton(onClick=onClose,modifier=Modifier.align(Alignment.CenterEnd).size(48.dp)) {
                            Box(Modifier.size(30.dp).background(Color.White.copy(alpha=.14f),CircleShape)
                                .border(1.dp,Color.White.copy(alpha=.12f),CircleShape),contentAlignment=Alignment.Center) {
                                Icon(NeoActionIcons.Close,"Close Recap",Modifier.size(18.dp),tint=Color.White)
                            }
                        }
                    }
                }

}
@Composable internal fun BoxScope.NeoRecapBottomChrome(intro: Boolean,paused: Boolean,shareEnabled: Boolean,
    onNext: ()->Unit,onShare: ()->Unit) {
    if(intro) {
        val phase=com.neoplayer.app.ui.screens.replayMotion(paused,1800f)
        Column(Modifier.align(Alignment.BottomCenter).clickable(onClick=onNext).heightIn(min=56.dp)
            .padding(horizontal=24.dp,vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text("Get Started",fontSize=12.sp,color=Color.White.copy(alpha=.7f))
            Icon(Icons.Filled.KeyboardArrowDown,null,Modifier.size(20.dp).graphicsLayer {
                translationY=if(paused) 0f else sin(phase*2f*Math.PI.toFloat())*3.dp.toPx()
            },tint=Color.White.copy(alpha=.65f))
        }
    } else IconButton(enabled=shareEnabled,onClick=onShare,
        modifier=Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp)) {
        Icon(NeoActionIcons.Share,"Share Recap",Modifier.size(22.dp),tint=Color.White.copy(alpha=.70f))
    }
}
