package com.neoplayer.app.ui.replaystory

import android.animation.ValueAnimator
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.neoplayer.app.playback.ReplaySessionHandoff
import com.neoplayer.app.playback.NeoRecapAudioEngine
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import com.neoplayer.app.ui.stats.NeoReplayAnalytics
import com.neoplayer.app.ui.stats.ReplayReport
import com.neoplayer.app.ui.theme.LocalNeoTheme
import kotlinx.coroutines.*
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun MinimalReplayScreen(report: ReplayReport, analytics: NeoReplayAnalytics?,
    pauseLibrary: suspend () -> ((Boolean) -> Unit),onDismiss: () -> Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val snapshot by produceState<ReplayData?>(null,report,analytics) {
        value=withContext(Dispatchers.Default) { replayStoryData(report,analytics) }
    }
    val data=snapshot
    if(data==null) {
        Dialog(onDismissRequest=onDismiss) { CircularProgressIndicator() }
        return
    }
    val owner=remember { object : ViewModelStoreOwner { override val viewModelStore=ViewModelStore() } }
    val repository=remember { LocalReplayRepository(data) }
    val vm: ReplayStoryViewModel=viewModel(viewModelStoreOwner=owner,factory=object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ReplayStoryViewModel(repository) as T
        }
    })
    val audio=remember { NeoRecapAudioEngine(context,scope) }
    val story by vm.uiState.collectAsStateWithLifecycle()
    val muted by audio.isMuted.collectAsStateWithLifecycle()
    var overrideSong by remember { mutableStateOf<ReplaySong?>(null) }
    var previewPaused by remember { mutableStateOf(false) }
    LaunchedEffect(story.index) { overrideSong=null;previewPaused=false;vm.previewing(false) }
    val database=remember { com.neoplayer.app.data.local.NeoPlayerDatabase.getInstance(context) }
    val detector=remember { com.neoplayer.app.playback.HookDetector(context,database) }
    suspend fun resolve(card: ReplayCard?): ReplayCard? {
        if(card?.trackUri==null) return card
        val track=withContext(Dispatchers.IO) { database.trackDao().getTrackByUri(card.trackUri) } ?: return card
        val start=detector.detect(track)
        return card.copy(startOffsetMs=start,previewDurationMs=minOf(25_000L,(track.durationMs-start).coerceAtLeast(1)))
    }
    var ready by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    var audioError by remember { mutableStateOf<String?>(null) }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val currentHandoff=remember { arrayOfNulls<ReplaySessionHandoff>(1) }
    val latestPause by rememberUpdatedState(pauseLibrary)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { foreground=true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { foreground=false;audio.setPaused(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { foreground=false;audio.setPaused(true) }
    LaunchedEffect(foreground) {
        if(foreground) {
            val handoff=ReplaySessionHandoff()
            currentHandoff[0]=handoff
            try {
                withContext(NonCancellable) { handoff.attach(latestPause()) }
                ensureActive();ready=true
                awaitCancellation()
            } catch(cancel: CancellationException) { throw cancel }
            catch(_: Exception) { audioError="Previews unavailable. Your Recap still works offline." }
            finally {
                ready=false
                val restore=audio.canRestoreLibrary
                audio.setPaused(true)
                handoff.close(restore)
            }
        }
    }
    LaunchedEffect(story.slide,overrideSong,ready) {
        if(ready) {
            audio.onCardChanged(resolve(overrideSong?.soundtrackCard() ?: replaySoundtrack(data,story.slide)))
            val next=story.slides.getOrNull(story.index+1)
            next?.let { audio.prebuffer(resolve(replaySoundtrack(data,it))) }
        }
    }
    LaunchedEffect(ready,foreground,previewPaused,holding) { audio.setPaused(!ready || !foreground || previewPaused || holding) }
    DisposableEffect(audio) { onDispose {
        val restore=audio.canRestoreLibrary
        audio.close();currentHandoff[0]?.close(restore);owner.viewModelStore.clear()
    } }
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        BackHandler(onBack=onDismiss)
        ReplayStoryCanvas(vm,ready && foreground,{ overrideSong=it;previewPaused=false;vm.previewing(true) },
            { previewPaused=true;vm.previewing(false) },onDismiss,
            blocked=!foreground,audioError=audioError,isMuted=muted,onToggleMute=audio::toggleMute,previewUri=overrideSong?.previewUrl,onHold={ holding=it;audio.setPaused(it || !ready || !foreground || previewPaused) })
    }
}

@Composable
private fun rememberOnline(): Boolean {
    val context=LocalContext.current
    val manager=remember { context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
    var online by remember { mutableStateOf(false) }
    DisposableEffect(manager) {
        fun update() { online=manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true }
        val callback=object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { update() }
            override fun onLost(network: Network) { update() }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) { update() }
        }
        update();runCatching { manager.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }
    return online
}

@Composable
internal fun ReplayStoryCanvas(vm: ReplayStoryViewModel,previewEnabled: Boolean,onPreview: (ReplaySong)->Unit,
    onStop: ()->Unit,onClose: ()->Unit,blocked: Boolean=false,audioError: String?=null,
    isMuted: Boolean=false,onToggleMute: ()->Unit={},previewUri: String?=null,onHold: (Boolean)->Unit={}) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context=LocalContext.current
    val view=LocalView.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var systemMotion by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(context) {
        val observer=object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { systemMotion=ValueAnimator.areAnimatorsEnabled() }
        }
        context.contentResolver.registerContentObserver(android.provider.Settings.Global.getUriFor(android.provider.Settings.Global.ANIMATOR_DURATION_SCALE),false,observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    val reduced=LocalNeoTheme.current.reducedMotion || !systemMotion
    val online=rememberOnline()
    val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
    var held by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var shareRequest by remember { mutableIntStateOf(0) }
    val accessibility=remember { context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager }
    var screenReader by remember { mutableStateOf(accessibility.isTouchExplorationEnabled) }
    DisposableEffect(accessibility) {
        val listener=android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener { screenReader=it }
        accessibility.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibility.removeTouchExplorationStateChangeListener(listener) }
    }
    LaunchedEffect(vm,state.slide,state.started,state.previewing,blocked,held,exporting,screenReader) {
        if(blocked || held || exporting || screenReader || !state.started || state.previewing ||
            state.slide==ReplaySlide.INTRO || state.slide==ReplaySlide.FINALE) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var previous=withFrameNanos { it }
            while(isActive) {
                val now=withFrameNanos { it }
                vm.tick((now-previous)/1000000,false)
                previous=now
            }
        }
    }
    LaunchedEffect(state.index) { view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
    fun next() { vm.next() }
    fun previous() { vm.previous() }
    val artwork=replayArtwork(state.data,state.slide)
    val backdrop=rememberReplayBackdrop(artwork,light=false)
    val ink=backdrop.ink
    val accent=backdrop.colors
    val preferences=remember { context.getSharedPreferences("replay_appearance",Context.MODE_PRIVATE) }
    var solid by remember { mutableStateOf(preferences.getBoolean("reduce_transparency",false)) }
    var appearance by remember { mutableStateOf(false) }
    ReplayBackdropProvider(backdrop,solid) {
    MaterialTheme(colorScheme=if(backdrop.light) lightColorScheme(primary=Color(0xFFB51E35),background=backdrop.canvas,onSurface=ink,onBackground=ink)
        else darkColorScheme(primary=Color(0xFFFA2D48),background=backdrop.canvas,onSurface=ink,onBackground=ink)) {
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
        ReplayArtworkBackground(backdrop,Modifier.matchParentSize(),reduced=reduced || blocked || state.previewing || held,
            allTime=false,slideProgress=if(reduced) 0f else state.progress)
        ReplayAdaptiveFrame(Modifier.fillMaxSize().navigationBarsPadding(),main={
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                state.slides.forEachIndexed { index,_ -> LinearProgressIndicator(progress={when { index<state.index->1f;index==state.index->state.progress;else->0f }},
                    modifier=Modifier.weight(1f).height(3.dp),color=ink,trackColor=ink.copy(alpha=.18f)) }
            }
            Box(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=16.dp)) {
                Text("Neo Recap ’26",Modifier.align(Alignment.Center),fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=ink)
                IconButton(onClick=onToggleMute,modifier=Modifier.align(Alignment.CenterEnd).size(48.dp)) {
                    Icon(if(isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        if(isMuted) "Unmute Recap" else "Mute Recap",tint=Color.White)
                }
                IconButton(onClick=onClose,modifier=Modifier.align(Alignment.CenterStart).size(48.dp)) {
                    Box(Modifier.size(28.dp).liquidGlass(),contentAlignment=Alignment.Center) {
                        Icon(com.neoplayer.app.ui.components.NeoActionIcons.Close,"Close Recap",Modifier.size(18.dp),tint=ink)
                    }
                }
            }
            val pagerState=rememberPagerState(initialPage=state.index,pageCount={state.slides.size})
            LaunchedEffect(state.index) {
                if(pagerState.currentPage!=state.index) pagerState.scrollToPage(state.index)
            }
            LaunchedEffect(pagerState.currentPage) {
                if(pagerState.isScrollInProgress && state.started) vm.goTo(pagerState.currentPage)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                HorizontalPager(state=pagerState,userScrollEnabled=state.started,
                    modifier=Modifier.fillMaxSize().testTag("replayStoryPager").semantics {
                        customActions=listOf(
                            CustomAccessibilityAction("Previous recap card") { previous();true },
                            CustomAccessibilityAction("Next recap card") { if(state.slide==ReplaySlide.INTRO) vm.start() else next();true })
                    },key={state.slides[it].name}) { page ->
                    val slide=state.slides[page]
                    Column(Modifier.widthIn(max=680.dp).fillMaxSize()
                        .pointerInput(page,rtl) {
                            detectTapGestures(onPress={held=true;onHold(true);try { tryAwaitRelease() } finally { held=false;onHold(false) }},onTap={
                                if(slide!=ReplaySlide.INTRO && slide!=ReplaySlide.FINALE) {
                                    if((it.x<size.width/2) != rtl) previous() else next()
                                }
                            })
                        }.verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                        ReplaySlideContent(slide,state,reduced,accent,
                            canPreview={ previewEnabled && (it.previewUrl?.let { uri -> uri.startsWith("content://") || uri.startsWith("file://") || (online && uri.startsWith("https://")) }==true) },
                            onPreview={ song -> if(state.previewing && song.previewUrl==previewUri) { onStop();vm.previewing(false) } else onPreview(song) },onStart=vm::start,onExporting={exporting=it},
                            shareRequest=if(page==state.index) shareRequest else 0,onShareConsumed={shareRequest=0},previewUri=previewUri)
                    }
                }
                if(state.slide==ReplaySlide.FINALE && !reduced) FinaleConfetti(Modifier.matchParentSize())
            }
            audioError?.let { Text(it,Modifier.padding(horizontal=24.dp),fontSize=12.sp) }
            Box(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),contentAlignment=Alignment.CenterEnd) {
                IconButton(onClick={ vm.goTo(state.slides.lastIndex);shareRequest++ },modifier=Modifier.size(48.dp)) {
                    Icon(com.neoplayer.app.ui.components.NeoActionIcons.Share,"Share Recap",Modifier.size(22.dp),tint=ink.copy(alpha=.85f))
                }
            }
        }
        },supporting={ ReplaySupportingList(state.data) })
        }
    }
    }
}

@Composable private fun StoryHeading(label: String,title: String) {
    val ink=LocalReplayBackdrop.current.ink
    Text(label.uppercase(java.util.Locale.getDefault()),fontSize=12.sp,letterSpacing=2.sp,color=ink.copy(alpha=.70f))
    Text(title,modifier=Modifier.semantics { heading() },fontSize=if(title.length>32) 25.sp else 28.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis,color=ink)
}
@Composable private fun Cover(uri: String?,label: String?,modifier: Modifier) {
    val context=LocalContext.current
    val request=remember(context,uri) { coil.request.ImageRequest.Builder(context).data(uri).memoryCachePolicy(coil.request.CachePolicy.ENABLED).diskCachePolicy(coil.request.CachePolicy.ENABLED).build() }
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(LocalReplayBackdrop.current.colors),RoundedCornerShape(24.dp))
        .border(androidx.compose.foundation.BorderStroke(1.dp,Color.White.copy(alpha=.2f)),RoundedCornerShape(24.dp))) {
        AsyncImage(request,label,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
    }
}
@Composable
private fun ReplaySlideContent(slide: ReplaySlide,state: ReplayUiState,reduced: Boolean,accent: List<Color>,
    canPreview: (ReplaySong)->Boolean,onPreview: (ReplaySong)->Unit,onStart: ()->Unit,onExporting: (Boolean)->Unit,
    shareRequest: Int=0,onShareConsumed: ()->Unit={},previewUri: String?=null) {
    val d=state.data
    val ink=LocalReplayBackdrop.current.ink
    when(slide) {
        ReplaySlide.INTRO -> {
            StoryHeading("NEO",if(state.empty) "Your music story starts here" else "Your year in music is ready")
            if(!state.empty) ReplayIntroArtwork(d,reduced)
            else Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                val center=Offset(size.width/2,size.height/2)
                repeat(6) { drawCircle(accent[0].copy(alpha=.5f),size.minDimension*(.12f+it*.055f),center,
                    style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
                drawCircle(ink,5.dp.toPx(),center)
            }
            Text(if(state.empty) "Listen to a few songs and come back. Your private Recap grows on this device." else "A little time travel through the sounds that stayed with you.",color=ink)
            Button(onClick=onStart,colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFFA2D48),contentColor=Color(0xFF0B0B0F)),modifier=Modifier.heightIn(min=56.dp)) { Text("Start",color=Color(0xFF0B0B0F)) }
        }
        ReplaySlide.TOTAL -> {
            StoryHeading("TIME WELL SPENT","Your listening, in numbers")
            val target=d.totalMinutes.coerceIn(0,Int.MAX_VALUE.toLong()).toInt()
            var begun by remember { mutableStateOf(reduced) }
            LaunchedEffect(Unit) { begun=true }
            val count by animateIntAsState(if(begun) target else 0,tween(if(reduced) 0 else 1000),label="minutesCount")
            ReplayHeroNumber(java.text.NumberFormat.getIntegerInstance().format(count),"${d.totalMinutes} minutes",java.text.NumberFormat.getIntegerInstance().format(d.totalMinutes))
            Text("MINUTES",fontSize=12.sp,color=ink)
            Text(buildAnnotatedString {
                append("You found ");appendInlineContent("song")
                append(" ${d.totalSongs} songs and ");appendInlineContent("artist")
                append(" ${d.totalArtists} artists.")
            },fontSize=ReplayTokens.title,lineHeight=38.sp,color=ink,inlineContent=mapOf(
                "song" to InlineTextContent(Placeholder(28.sp,28.sp,PlaceholderVerticalAlign.Center)) {
                    Cover(d.topSongs.firstOrNull()?.coverUrl,null,Modifier.fillMaxSize()) },
                "artist" to InlineTextContent(Placeholder(28.sp,28.sp,PlaceholderVerticalAlign.Center)) {
                    Cover(d.topArtist?.imageUrl,null,Modifier.fillMaxSize()) }))
        }
        ReplaySlide.ARTIST -> d.topArtist?.let {
            StoryHeading("YOUR TOP ARTIST",it.name)
            Box(Modifier.fillMaxWidth()) {
                Text("1",fontSize=180.sp,fontWeight=FontWeight.ExtraBold,color=ink.copy(alpha=.18f),modifier=Modifier.align(Alignment.TopStart))
                Cover(it.imageUrl,null,Modifier.fillMaxWidth().padding(start=28.dp,top=40.dp).aspectRatio(1f))
            }
            Text("${it.plays} plays",fontSize=28.sp,color=ink)
            it.percentile?.takeIf { percentile -> percentile>0 && percentile<=100 }?.let { percentile -> Text("Top $percentile% of fans",color=ink) }
        }
        ReplaySlide.SONGS -> {
            StoryHeading("ON REPEAT","Your top five songs")
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            d.topSongs.take(5).forEachIndexed { index,song ->
                Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha=.35f),RoundedCornerShape(18.dp))
                    .border(1.dp,Color.White.copy(alpha=.12f),RoundedCornerShape(18.dp)).padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("${index+1}",Modifier.width(24.dp),color=ink.copy(alpha=.7f))
                    Cover(song.coverUrl,null,Modifier.size(56.dp))
                    Column(Modifier.weight(1f).padding(horizontal=8.dp)) {
                        Text(song.title,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold,color=ink)
                        Text("${song.artist} · ${song.plays} plays",maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=13.sp,color=ink.copy(alpha=.70f))
                    }
                    if(canPreview(song)) IconButton(onClick={onPreview(song)},modifier=Modifier.size(48.dp).liquidGlass()) {
                        Icon(if(state.previewing && song.previewUrl==previewUri) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription=if(state.previewing && song.previewUrl==previewUri) "Pause preview ${song.title}" else "Preview ${song.title}",tint=ink)
                    }
                }
            }
            }
        }
        ReplaySlide.ALBUMS -> {
            StoryHeading("THE FULL PICTURE","Your top albums")
            ReplayAlbumShelf(d.topAlbums)
        }
        ReplaySlide.GENRES -> {
            StoryHeading("YOUR MUSICAL PALETTE","Five shades of you")
            var entered by remember { mutableStateOf(reduced) }
            LaunchedEffect(Unit) { entered=true }
            val growth by animateFloatAsState(if(entered) 1f else 0f,tween(if(reduced) 0 else 800,easing=LinearOutSlowInEasing),label="genreReveal")
            d.topGenres.forEach {
                Text("${it.name} · ${it.percent}%",fontSize=20.sp,color=ink)
                LinearProgressIndicator(progress={it.percent.coerceIn(0,100)/100f*growth},modifier=Modifier.fillMaxWidth().height(12.dp),color=accent[0],trackColor=ink.copy(alpha=.12f))
            }
        }
        ReplaySlide.MONTHS -> {
            StoryHeading("THE RHYTHM OF YOUR YEAR","Listening over time")
            val peak=d.monthly.maxByOrNull { it.minutes }
            val max=peak?.minutes?.coerceAtLeast(1) ?: 1
            Row(Modifier.fillMaxWidth().height(180.dp),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.Bottom) {
                d.monthly.forEach { month ->
                    Box(Modifier.weight(1f).height((12+150f*month.minutes/max).dp).background(if(month==peak) accent[0] else ink.copy(alpha=.45f),RoundedCornerShape(4.dp))
                        .semantics { contentDescription="${java.time.Month.of(month.month).name}: ${month.minutes} minutes" })
                }
            }
            peak?.let { Text("Peak month · ${java.time.Month.of(it.month).name.lowercase().replaceFirstChar(Char::uppercase)}\n${it.minutes} minutes",color=ink,fontSize=20.sp) }
        }
        ReplaySlide.MILESTONES -> {
            StoryHeading("LITTLE MOMENTS, BIG MEANING","Your milestones")
            Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(20.dp),contentAlignment=Alignment.Center) {
                Canvas(Modifier.matchParentSize()) { drawCircle(ink.copy(alpha=.8f),size.minDimension/2-8.dp.toPx(),style=androidx.compose.ui.graphics.drawscope.Stroke(8.dp.toPx())) }
                Column(Modifier.padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    ReplayHeroNumber(d.totalMinutes.toString())
                    Text("MINUTES",fontSize=12.sp,color=ink)
                }
            }
            d.milestones.forEach { StoryHeading(it.label,it.value);Text(it.detail,color=ink) }
        }
        ReplaySlide.PERSONALITY -> d.personality?.let { StoryHeading("YOUR LISTENING PERSONALITY",it.title);Text(it.reason,color=ink,fontSize=20.sp) }
        ReplaySlide.FINALE -> FinaleCard(d,onExporting,shareRequest,onShareConsumed)
    }
}

@Composable private fun FinaleCard(data: ReplayData,onExporting: (Boolean)->Unit,shareRequest: Int,onShareConsumed: ()->Unit) {
    val backdrop=LocalReplayBackdrop.current
    val ink=backdrop.ink
    val landscape=LocalConfiguration.current.screenWidthDp>LocalConfiguration.current.screenHeightDp
    val exportSize=if(landscape) IntSize(1920,1080) else IntSize(1080,1920)
    val layer=rememberGraphicsLayer()
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val latestExporting by rememberUpdatedState(onExporting)
    Column(Modifier.fillMaxWidth().drawWithContent {
        layer.record(size=exportSize) {
            drawRect(Brush.linearGradient(backdrop.colors.map { color ->
                androidx.compose.ui.graphics.lerp(backdrop.canvas,color,if(backdrop.light) .18f else .35f)
            }))
            val factor=min(exportSize.width/this@drawWithContent.size.width.coerceAtLeast(1f),exportSize.height/this@drawWithContent.size.height.coerceAtLeast(1f))
            translate((exportSize.width-this@drawWithContent.size.width*factor)/2,(exportSize.height-this@drawWithContent.size.height*factor)/2) {
                scale(factor,factor,pivot=Offset.Zero) { this@drawWithContent.drawContent() }
            }
        }
        drawContent();if(!ready) ready=true
    }.background(Brush.linearGradient(backdrop.colors.map { color ->
        androidx.compose.ui.graphics.lerp(backdrop.canvas,color,if(backdrop.light) .18f else .35f)
    })).padding(24.dp),verticalArrangement=Arrangement.spacedBy(24.dp)) {

        Column(Modifier.fillMaxWidth().height(104.dp).clipToBounds().clearAndSetSemantics {}) {
            repeat(3) { index -> Text(data.periodLabel,fontSize=ReplayTokens.title,lineHeight=32.sp,
                fontWeight=FontWeight.ExtraBold,color=ink.copy(alpha=.18f/(index+1)),maxLines=1) }
        }
        Text(data.periodLabel,fontSize=ReplayTokens.title,fontWeight=FontWeight.Bold,color=ink)
        Text("TOTAL MINUTES",fontSize=ReplayTokens.label,letterSpacing=2.sp,color=ink)
        ReplayHeroNumber(java.text.NumberFormat.getIntegerInstance().format(data.totalMinutes),"${data.totalMinutes} minutes")
        Text("${data.totalSongs} songs · ${data.totalArtists} artists",fontSize=ReplayTokens.body,color=ink)
        data.topArtist?.let { ReplaySummaryRow("TOP ARTIST",it.name,null,it.imageUrl) }
        data.topSongs.firstOrNull()?.let { ReplaySummaryRow("TOP SONG",it.title,it.artist,it.coverUrl) }
        data.topAlbums.firstOrNull()?.let { ReplaySummaryRow("TOP ALBUM",it.title,it.artist,it.coverUrl) }
        if(data.totalSongs==0) Text("Your next great music story is waiting.",color=ink)
        Text("Your music. Your Neo.",fontSize=12.sp,color=ink)
    }
    fun export(gallery: Boolean) {
        if(busy || !ready) return
        busy=true;latestExporting(true);message=null
        scope.launch {
            try {
                val bitmap=layer.toImageBitmap().asAndroidBitmap()
                val uri=exportStoryCard(context,bitmap,gallery)
                if(gallery) message="Saved to Pictures/Neo Recap" else shareStoryCard(context,uri)
            } catch(cancel: CancellationException) { throw cancel }
            catch(_: Exception) { message="Couldn't export. Please try again." }
            finally { busy=false;latestExporting(false) }
        }
    }
    LaunchedEffect(shareRequest,ready,busy) {
        if(shareRequest>0 && ready && !busy) { onShareConsumed();export(false) }
    }
    OutlinedButton(onClick={export(true)},enabled=ready && !busy,modifier=Modifier.heightIn(min=48.dp).liquidGlass()) { Text("Save to gallery",color=ink) }
    message?.let { Text(it,color=ink,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite }) }
}
@Composable
private fun ReplayHeroNumber(value: String,announcement: String=value,fitValue: String=value) {
    val measurer=androidx.compose.ui.text.rememberTextMeasurer()
    val density=LocalDensity.current
    val ink=LocalReplayBackdrop.current.ink
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val px=with(density) { maxWidth.toPx() }
        val font=remember(fitValue,px,density.fontScale) {
            var low=16f;var high=ReplayTokens.display.value
            repeat(9) {
                val mid=(low+high)/2
                val measured=measurer.measure(androidx.compose.ui.text.AnnotatedString(fitValue),
                    style=androidx.compose.ui.text.TextStyle(fontSize=mid.sp,fontWeight=FontWeight.ExtraBold,fontFeatureSettings="tnum",letterSpacing=(-.045).em),softWrap=false,maxLines=1)
                if(measured.size.width<=px) low=mid else high=mid
            }
            low
        }
        Text(value,fontSize=font.sp,lineHeight=(font*1.2f).sp,fontWeight=FontWeight.ExtraBold,letterSpacing=(-.045).em,maxLines=1,softWrap=false,color=ink,
            style=androidx.compose.ui.text.TextStyle(fontFeatureSettings="tnum"),modifier=Modifier.clearAndSetSemantics { contentDescription=announcement })
    }
}
/** The terminal gutter remains scrollable so the last cover and its rim never clip at the edge. */
@Composable private fun ReplayAlbumShelf(albums: List<ReplayAlbum>) {
    val ink=LocalReplayBackdrop.current.ink
    val decorativeScale=LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth=(maxWidth-24.dp).coerceIn(144.dp,240.dp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(end=24.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            albums.take(5).forEachIndexed { index,album ->
                Column(Modifier.width(cardWidth),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth()) {
                        Text("${index+1}",modifier=Modifier.clearAndSetSemantics {},fontSize=(196f/decorativeScale).sp,lineHeight=(216f/decorativeScale).sp,fontWeight=FontWeight.ExtraBold,color=ink.copy(alpha=.24f))
                        Cover(album.coverUrl,null,Modifier.fillMaxWidth().padding(start=24.dp,top=32.dp,end=8.dp).aspectRatio(1f))
                    }
                    Text("#${index+1} · ${album.title}",maxLines=2,overflow=TextOverflow.Ellipsis,color=ink,fontSize=20.sp,lineHeight=26.sp,fontWeight=FontWeight.Bold)
                    Text(album.artist,maxLines=2,overflow=TextOverflow.Ellipsis,color=ink)
                    Text("${album.plays} plays",fontSize=ReplayTokens.label,color=ink)
                }
            }
        }
    }
}

/** Transform-only filmstrip. Samples and empty states never manufacture artist photographs. */
@Composable private fun ReplayIntroArtwork(data: ReplayData,reduced: Boolean) {
    val images=remember(data) {
        (listOfNotNull(data.topArtist?.imageUrl)+data.topAlbums.mapNotNull { it.coverUrl }+
            data.topSongs.mapNotNull { it.coverUrl }).distinct().take(3)
    }
    val motion=rememberInfiniteTransition(label="introFilmstrip")
    val drift=if(reduced) 0f else motion.animateFloat(0f,1f,infiniteRepeatable(tween(20000,easing=LinearEasing),RepeatMode.Reverse),label="filmstripDrift").value
    Box(Modifier.fillMaxWidth().height(260.dp).clipToBounds()) {
        Row(Modifier.wrapContentWidth(unbounded=true).graphicsLayer { translationX=-drift*120.dp.toPx() },horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            repeat(6) { index -> Cover(images.getOrNull(index%3),null,Modifier.width(144.dp).height(260.dp)) }
        }
        Column(Modifier.align(Alignment.CenterEnd).clearAndSetSemantics {}) {
            repeat(3) { Text(data.periodLabel,fontSize=56.sp,lineHeight=58.sp,fontWeight=FontWeight.ExtraBold,
                color=LocalReplayBackdrop.current.ink.copy(alpha=.55f),maxLines=1) }
        }
    }
}

@Composable private fun ReplaySummaryRow(label: String,title: String,subtitle: String?,artwork: String?) {
    val ink=LocalReplayBackdrop.current.ink
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
        Cover(artwork,null,Modifier.size(64.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(label,fontSize=ReplayTokens.label,color=ink)
            Text(title,fontSize=if(title.length>32) 18.sp else 20.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis,color=ink)
            subtitle?.let { Text(it,fontSize=ReplayTokens.body,maxLines=2,overflow=TextOverflow.Ellipsis,color=ink) }
        }
    }
}

@Composable private fun ReplaySupportingList(data: ReplayData) {
    val ink=LocalReplayBackdrop.current.ink
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter) {
        Column(Modifier.widthIn(max=680.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(32.dp),verticalArrangement=Arrangement.spacedBy(24.dp)) {
            StoryHeading("${data.periodLabel} · YOUR LIBRARY","Your most-played soundtrack")
            data.topSongs.take(5).forEachIndexed { index,song ->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Cover(song.coverUrl,null,Modifier.size(56.dp))
                    Column(Modifier.padding(start=16.dp).weight(1f)) {
                        Text("${index+1}. ${song.title}",maxLines=2,overflow=TextOverflow.Ellipsis,color=ink,fontWeight=FontWeight.SemiBold)
                        Text("${song.artist} · ${song.plays} plays",color=ink.copy(alpha=.70f),maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
            StoryHeading("TOTAL MINUTES",java.text.NumberFormat.getIntegerInstance().format(data.totalMinutes))
            Text("${data.totalSongs} songs · ${data.totalArtists} artists",color=ink)
        }
    }
}
@Composable private fun FinaleConfetti(modifier: Modifier) {
    val progress=remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f,tween(1200,easing=LinearOutSlowInEasing)) }
    Canvas(modifier) {
        if(progress.value<1f) repeat(24) { i ->
            val x=size.width*((i*37%100)/100f)
            val y=size.height*progress.value-(i%5)*40f
            drawCircle(ReplayTokens.accents[i%4][0].copy(alpha=1-progress.value),3.dp.toPx(),Offset(x,y))
        }
    }
}


/** Fictional offline design harness; production always supplies its own history repository. */
@androidx.compose.ui.tooling.preview.Preview(showBackground=true,widthDp=390,heightDp=844)
@Composable
internal fun SampleReplayStoryPreview() {
    val vm=remember { ReplayStoryViewModel(SampleReplayRepository()) }
    ReplayStoryCanvas(vm,false,{},{},{},blocked=true)
}
