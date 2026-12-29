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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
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
import com.neoplayer.app.playback.ReplayStoryPreview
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
    val audio=remember { ReplayStoryPreview(context,scope,vm::previewing) }
    val handoff=remember { ReplaySessionHandoff() }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var ready by remember { mutableStateOf(false) }
    var audioError by remember { mutableStateOf<String?>(null) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val latestPause by rememberUpdatedState(pauseLibrary)
    LaunchedEffect(handoff) {
        try {
            withContext(NonCancellable) { handoff.attach(latestPause()) }
            ensureActive();ready=true
        } catch(cancel: CancellationException) { throw cancel }
        catch(_: Exception) { audioError="Previews unavailable. Your Replay still works offline." }
    }
    DisposableEffect(audio,lifecycle) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_RESUME) foreground=true
            if(event==Lifecycle.Event.ON_PAUSE) { foreground=false;audio.stop() }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            val restore=foreground && audio.canRestore
            audio.close();handoff.close(restore);owner.viewModelStore.clear()
        }
    }
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        BackHandler(onBack=onDismiss)
        ReplayStoryCanvas(vm,ready && foreground,{ audio.play(it.previewUrl.orEmpty(),it.durationMs) },audio::stop,onDismiss,
            blocked=!foreground,audioError=audioError)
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
    onStop: ()->Unit,onClose: ()->Unit,blocked: Boolean=false,audioError: String?=null) {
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
    LaunchedEffect(state.index) { onStop();view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
    fun next() { onStop();vm.next() }
    fun previous() { onStop();vm.previous() }
    val accent=ReplayTokens.accents[state.index%ReplayTokens.accents.size]
    val motion=rememberInfiniteTransition(label="replayBackground")
    val phase=if(reduced) 0f else motion.animateFloat(0f,1f,infiniteRepeatable(tween(14000,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="gradientDrift").value
    MaterialTheme(colorScheme=darkColorScheme(primary=accent[0],background=ReplayTokens.base,surface=Color(0xFF19191F),onSurface=Color.White,onBackground=Color.White)) {
        Column(Modifier.fillMaxSize().background(ReplayTokens.base).statusBarsPadding().navigationBarsPadding()
            .background(Brush.linearGradient(listOf(accent[0].copy(alpha=.18f),ReplayTokens.base,accent[1].copy(alpha=.12f)),
                start=Offset(-200f+phase*200f,0f),end=Offset(900f,1800f)))) {
            Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                state.slides.forEachIndexed { index,_ -> LinearProgressIndicator(progress={when { index<state.index->1f;index==state.index->state.progress;else->0f }},
                    modifier=Modifier.weight(1f).height(3.dp),color=Color.White,trackColor=Color.White.copy(alpha=.18f)) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("NEO REPLAY · ${state.data.periodLabel}",Modifier.weight(1f),fontSize=ReplayTokens.label)
                TextButton(onClick=onClose,modifier=Modifier.heightIn(min=48.dp)) { Text("Close",color=Color.White) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().pointerInput(state.index) {
                detectTapGestures(onPress={held=true;try { tryAwaitRelease() } finally { held=false }},onTap={
                    if(state.slide!=ReplaySlide.INTRO && state.slide!=ReplaySlide.FINALE) {
                        if((it.x<size.width/2) != rtl) previous() else next()
                    }
                })
            }.pointerInput(state.index,rtl) {
                var distance=0f
                detectHorizontalDragGestures(onDragStart={distance=0f;held=true},onDragCancel={held=false},onDragEnd={
                    held=false
                    if(kotlin.math.abs(distance)>48.dp.toPx() && state.slide!=ReplaySlide.INTRO) {
                        if((distance<0) != rtl) next() else previous()
                    }
                }) { change,amount -> change.consume();distance+=amount }
            }) {
                AnimatedContent(targetState=state.slide,transitionSpec={
                    (fadeIn(tween(if(reduced) 0 else 350))+scaleIn(initialScale=.97f,animationSpec=tween(if(reduced) 0 else 350,easing=LinearOutSlowInEasing))) togetherWith fadeOut(tween(if(reduced) 0 else 200))
                },label="replaySlide") { slide ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                        ReplaySlideContent(slide,state,reduced,accent,
                            canPreview={ previewEnabled && (it.previewUrl?.let { uri -> uri.startsWith("content://") || uri.startsWith("file://") || (online && uri.startsWith("https://")) }==true) },
                            onPreview=onPreview,onStart=vm::start,onExporting={exporting=it})
                    }
                }
                if(state.slide==ReplaySlide.FINALE && !reduced) FinaleConfetti(Modifier.matchParentSize())
            }
            if(state.previewing) TextButton(onClick={onStop();vm.previewing(false)},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) { Text("Stop preview",color=Color.White) }
            audioError?.let { Text(it,Modifier.padding(horizontal=24.dp),fontSize=12.sp) }
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton(onClick=::previous,enabled=state.index>0,modifier=Modifier.heightIn(min=48.dp)) { Text("Previous",color=Color.White) }
                TextButton(onClick=if(state.slide==ReplaySlide.INTRO) vm::start else ::next,enabled=state.slide!=ReplaySlide.FINALE,modifier=Modifier.heightIn(min=48.dp)) { Text("Next",color=Color.White) }
            }
        }
    }
}

@Composable private fun StoryHeading(label: String,title: String) {
    Text(label.uppercase(java.util.Locale.getDefault()),fontSize=12.sp,letterSpacing=2.sp,color=Color.White.copy(alpha=.8f))
    Text(title,modifier=Modifier.semantics { heading() },fontSize=if(title.length>32) 25.sp else 28.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis,color=Color.White)
}
@Composable private fun Cover(uri: String?,label: String?,modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(ReplayTokens.accents[1]),RoundedCornerShape(24.dp))) {
        AsyncImage(uri,label,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
    }
}
@Composable
private fun ReplaySlideContent(slide: ReplaySlide,state: ReplayUiState,reduced: Boolean,accent: List<Color>,
    canPreview: (ReplaySong)->Boolean,onPreview: (ReplaySong)->Unit,onStart: ()->Unit,onExporting: (Boolean)->Unit) {
    val d=state.data
    when(slide) {
        ReplaySlide.INTRO -> {
            StoryHeading("NEO",if(state.empty) "Your music story starts here" else "Your year in music is ready")
            val vinylMotion=rememberInfiniteTransition(label="introVinyl")
            val rotation=if(reduced) 0f else vinylMotion.animateFloat(0f,360f,infiniteRepeatable(tween(12000,easing=LinearEasing)),label="vinylRotation").value
            Canvas(Modifier.fillMaxWidth().height(180.dp).graphicsLayer { rotationZ=rotation }) {
                val center=Offset(size.width/2,size.height/2)
                repeat(6) { drawCircle(accent[0].copy(alpha=.5f),size.minDimension*(.12f+it*.055f),center,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
                drawCircle(Color.White,5.dp.toPx(),center+Offset(0f,-size.minDimension*.25f))
            }
            Text(if(state.empty) "Listen to a few songs and come back. Your private Replay grows on this device." else "A little time travel through the sounds that stayed with you.",color=Color.White)
            Button(onClick=onStart,modifier=Modifier.heightIn(min=48.dp)) { Text("Start",color=Color.Black) }
        }
        ReplaySlide.TOTAL -> {
            StoryHeading("TIME WELL SPENT","Your listening, in numbers")
            val target=d.totalMinutes.coerceIn(0,Int.MAX_VALUE.toLong()).toInt()
            var begun by remember { mutableStateOf(reduced) }
            LaunchedEffect(Unit) { begun=true }
            val count by animateIntAsState(if(begun) target else 0,tween(if(reduced) 0 else 1000),label="minutesCount")
            Text(java.text.NumberFormat.getIntegerInstance().format(count),fontSize=56.sp,fontWeight=FontWeight.Bold,color=Color.White)
            Text("MINUTES",fontSize=12.sp,color=Color.White)
            Text("${d.totalSongs} songs\n${d.totalArtists} artists",fontSize=28.sp,color=Color.White)
        }
        ReplaySlide.ARTIST -> d.topArtist?.let {
            StoryHeading("YOUR TOP ARTIST",it.name)
            Cover(it.imageUrl,null,Modifier.fillMaxWidth().aspectRatio(1f))
            Text("${it.plays} plays",fontSize=28.sp,color=Color.White)
            it.percentile?.takeIf { percentile -> percentile>0 && percentile<=100 }?.let { percentile -> Text("Top $percentile% of fans",color=Color.White) }
        }
        ReplaySlide.SONGS -> {
            StoryHeading("ON REPEAT","Your top five songs")
            d.topSongs.take(5).forEachIndexed { index,song ->
                Surface(shape=RoundedCornerShape(24.dp),color=Color.White.copy(alpha=.08f)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text("${index+1}",Modifier.width(24.dp),color=Color.White)
                        Cover(song.coverUrl,null,Modifier.size(52.dp))
                        Column(Modifier.weight(1f).padding(horizontal=8.dp)) {
                            Text(song.title,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold,color=Color.White)
                            Text("${song.artist} · ${song.plays} plays",maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=12.sp,color=Color.White)
                        }
                        if(canPreview(song)) TextButton(onClick={onPreview(song)},modifier=Modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).semantics { contentDescription="Preview ${song.title}" }) { Text("Play",color=Color.White) }
                    }
                }
            }
        }
        ReplaySlide.ALBUMS -> {
            StoryHeading("THE FULL PICTURE","Your top albums")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                d.topAlbums.take(5).forEachIndexed { index,album -> Column(Modifier.width(180.dp)) {
                    Cover(album.coverUrl,null,Modifier.size(180.dp))
                    Text("#${index+1} · ${album.title}",maxLines=2,overflow=TextOverflow.Ellipsis,color=Color.White,fontSize=20.sp)
                    Text(album.artist,maxLines=2,overflow=TextOverflow.Ellipsis,color=Color.White)
                } }
            }
        }
        ReplaySlide.GENRES -> {
            StoryHeading("YOUR MUSICAL PALETTE","Five shades of you")
            var entered by remember { mutableStateOf(reduced) }
            LaunchedEffect(Unit) { entered=true }
            val growth by animateFloatAsState(if(entered) 1f else 0f,tween(if(reduced) 0 else 800,easing=LinearOutSlowInEasing),label="genreReveal")
            d.topGenres.forEach {
                Text("${it.name} · ${it.percent}%",fontSize=20.sp,color=Color.White)
                LinearProgressIndicator(progress={it.percent.coerceIn(0,100)/100f*growth},modifier=Modifier.fillMaxWidth().height(12.dp),color=accent[0],trackColor=Color.White.copy(alpha=.12f))
            }
        }
        ReplaySlide.MONTHS -> {
            StoryHeading("THE RHYTHM OF YOUR YEAR","Listening over time")
            val peak=d.monthly.maxByOrNull { it.minutes }
            val max=peak?.minutes?.coerceAtLeast(1) ?: 1
            Row(Modifier.fillMaxWidth().height(180.dp),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.Bottom) {
                d.monthly.forEach { month ->
                    Box(Modifier.weight(1f).height((12+150f*month.minutes/max).dp).background(if(month==peak) accent[0] else Color.White.copy(alpha=.45f),RoundedCornerShape(4.dp))
                        .semantics { contentDescription="${java.time.Month.of(month.month).name}: ${month.minutes} minutes" })
                }
            }
            peak?.let { Text("Peak month · ${java.time.Month.of(it.month).name.lowercase().replaceFirstChar(Char::uppercase)}\n${it.minutes} minutes",color=Color.White,fontSize=20.sp) }
        }
        ReplaySlide.MILESTONES -> {
            StoryHeading("LITTLE MOMENTS, BIG MEANING","Your milestones")
            d.milestones.forEach { StoryHeading(it.label,it.value);Text(it.detail,color=Color.White) }
        }
        ReplaySlide.PERSONALITY -> d.personality?.let { StoryHeading("YOUR LISTENING PERSONALITY",it.title);Text(it.reason,color=Color.White,fontSize=20.sp) }
        ReplaySlide.FINALE -> FinaleCard(d,onExporting)
    }
}

@Composable private fun FinaleCard(data: ReplayData,onExporting: (Boolean)->Unit) {
    val layer=rememberGraphicsLayer()
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val latestExporting by rememberUpdatedState(onExporting)
    Column(Modifier.fillMaxWidth().drawWithContent {
        layer.record(size=IntSize(1080,1920)) {
            drawRect(ReplayTokens.base)
            val factor=min(1080f/this@drawWithContent.size.width.coerceAtLeast(1f),1920f/this@drawWithContent.size.height.coerceAtLeast(1f))
            translate((1080-this@drawWithContent.size.width*factor)/2,(1920-this@drawWithContent.size.height*factor)/2) {
                scale(factor,factor,pivot=Offset.Zero) { this@drawWithContent.drawContent() }
            }
        }
        drawContent();if(!ready) ready=true
    }.background(ReplayTokens.base).padding(24.dp),verticalArrangement=Arrangement.spacedBy(24.dp)) {
        Text("NEO REPLAY · ${data.year}",fontSize=12.sp,letterSpacing=3.sp,color=Color.White)
        Text(data.periodLabel,fontSize=56.sp,fontWeight=FontWeight.Bold,color=Color.White)
        Cover(data.topArtist?.imageUrl ?: data.topSongs.firstOrNull()?.coverUrl,null,Modifier.fillMaxWidth().aspectRatio(1f))
        StoryHeading("TOTAL MINUTES",java.text.NumberFormat.getIntegerInstance().format(data.totalMinutes))
        data.topArtist?.let { StoryHeading("TOP ARTIST",it.name) }
        data.topSongs.firstOrNull()?.let { StoryHeading("TOP SONG",it.title) }
        if(data.totalSongs==0) Text("Your next great music story is waiting.",color=Color.White)
        Text("Your music. Your Neo.",fontSize=12.sp,color=Color.White)
    }
    fun export(gallery: Boolean) {
        if(busy || !ready) return
        busy=true;latestExporting(true);message=null
        scope.launch {
            try {
                val bitmap=layer.toImageBitmap().asAndroidBitmap()
                val uri=exportStoryCard(context,bitmap,gallery)
                if(gallery) message="Saved to Pictures/Neo Replay" else shareStoryCard(context,uri)
            } catch(cancel: CancellationException) { throw cancel }
            catch(_: Exception) { message="Couldn't export. Please try again." }
            finally { busy=false;latestExporting(false) }
        }
    }
    Button(onClick={export(false)},enabled=ready && !busy,modifier=Modifier.heightIn(min=48.dp)) { Text("Share") }
    OutlinedButton(onClick={export(true)},enabled=ready && !busy,modifier=Modifier.heightIn(min=48.dp)) { Text("Save to gallery",color=Color.White) }
    message?.let { Text(it,color=Color.White,modifier=Modifier.semantics { liveRegion=LiveRegionMode.Polite }) }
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
