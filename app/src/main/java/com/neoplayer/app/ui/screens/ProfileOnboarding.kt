package com.neoplayer.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.neoplayer.app.R
import com.neoplayer.app.data.local.PreferencesRepository
import com.neoplayer.app.data.local.UserPreferences
import com.neoplayer.app.data.local.LocalProfile
import com.neoplayer.app.data.local.LocalProfileRepository
import com.neoplayer.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

val LocalListenerProfile = staticCompositionLocalOf<LocalProfile?> { null }
private val LocalProfileStore = staticCompositionLocalOf<LocalProfileRepository?> { null }
private data class LoadedProfile(val profile: LocalProfile?)

@Composable
fun ProfileGate(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { LocalProfileRepository(context) }
    val preferences = remember(context) { PreferencesRepository(context) }
    val prefs by preferences.preferencesFlow.collectAsState(initial = UserPreferences())
    val dark = resolveDarkTheme(prefs.themeMode, androidx.compose.foundation.isSystemInDarkTheme())
    val loaded by produceState<LoadedProfile?>(null, store) {
        store.profile.collect { value = LoadedProfile(it) }
    }
    CompositionLocalProvider(LocalListenerProfile provides loaded?.profile, LocalProfileStore provides store) {
        if (loaded == null) Box(Modifier.fillMaxSize().background(Color(0xFF0E0E12)))
        else if (loaded?.profile == null) NeoPlayerTheme(NeoThemeConfig(darkTheme = dark, reducedMotion = prefs.reducedMotion)) { ProfileWelcome() }
        else content()
    }
}

@Composable
internal fun ProfileAvatar(profile: LocalProfile?, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        .border(androidx.compose.ui.unit.Dp.Hairline, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
        if (profile?.avatarUri != null) AsyncImage(profile.avatarUri, "Profile photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Filled.Person, "Profile", Modifier.size(size * 0.48f), tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun ProfileWelcome() {
    var setup by rememberSaveable { mutableStateOf(false) }
    Crossfade(setup, label = "welcomeProfile") { second ->
        if (second) ProfileSetupForm(onBack = { setup = false }, onFinished = {}, finishLabel = "Enter Neo")
        else BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0A0A0E)).testTag("profile_welcome")) {
            SurfaceSystemBars(false)
            Image(painterResource(R.drawable.neo_welcome_hero), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent,
                0.75f to Color(0xE00A0A0E), 1f to Color(0xFF0A0A0E))))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().safeDrawingPadding().padding(24.dp)) {
                Text("Feel the Music", color = Color.White, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.Black)
                Text("Live the Moment", color = Color(0xFFFA2D48), fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(10.dp))
                Text("Enjoy effortless music, perfectly tuned for every moment.", Modifier.widthIn(max = 290.dp), fontSize = 14.sp, color = Color(0xFFA0A0AB))
                Spacer(Modifier.height(28.dp))
                SwipeWelcome { setup = true }
            }
        }
    }
}

@Composable
private fun SwipeWelcome(onContinue: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(Modifier.fillMaxWidth().height(60.dp).liquidGlass(RoundedCornerShape(30.dp))
        .clickable(onClickLabel = "Start exploring", onClick = onContinue).testTag("welcome_continue")) {
        val range = with(LocalDensity.current) { (maxWidth - 60.dp).toPx() }.coerceAtLeast(1f)
        var drag by remember { mutableFloatStateOf(0f) }
        Text("Swipe to start exploring", Modifier.align(Alignment.Center).padding(start = 40.dp)
            .graphicsLayer { alpha = 1f - drag / range }, fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
        Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp).graphicsLayer { translationX = drag }
            .size(48.dp).clip(CircleShape).background(Color(0xFFFA2D48)).pointerInput(range) {
                detectHorizontalDragGestures(onDragEnd = {
                    if (drag > range * 0.7f) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onContinue() }
                    drag = 0f
                }, onDragCancel = { drag = 0f }, onHorizontalDrag = { change, amount -> change.consume(); drag = (drag + amount).coerceIn(0f, range) })
            }, contentAlignment = Alignment.Center) { Icon(Icons.Filled.KeyboardDoubleArrowRight, null, tint = Color.White) }
    }
}

@Composable
internal fun ProfileSetupForm(onBack: () -> Unit, onFinished: () -> Unit, finishLabel: String = "Save profile") {
    val initial = LocalListenerProfile.current
    val store = LocalProfileStore.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var handle by rememberSaveable { mutableStateOf(initial?.handle.orEmpty()) }
    var handleEdited by rememberSaveable { mutableStateOf(initial != null) }
    var avatar by rememberSaveable { mutableStateOf(initial?.avatarUri) }
    var crop by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> crop = uri?.toString() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()
        .verticalScroll(rememberScrollState()).padding(24.dp).testTag("profile_setup"), horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.Start)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(if (initial == null) "Welcome to Neo" else "Your profile", fontSize = 30.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
        Text("Set up your profile to personalize your library and listening stats", Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        Box(Modifier.clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.testTag("profile_pick_photo")) {
            ProfileAvatar(LocalProfile(name, handle, avatar), 104.dp)
            Icon(Icons.Filled.AddAPhoto, "Choose and crop photo", Modifier.align(Alignment.BottomEnd).size(30.dp)
                .clip(CircleShape).background(Color(0xFFFA2D48)).padding(6.dp), tint = Color.White)
        }
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(name, { name = it.take(80); if (!handleEdited) handle = LocalProfileRepository.suggestedHandle(it) },
            singleLine = true, label = { Text("Display name") }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().testTag("profile_name"))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(handle, { handleEdited = true; handle = it.removePrefix("@").take(30) }, prefix = { Text("@") },
            singleLine = true, label = { Text("Handle") }, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().testTag("profile_handle"))
        Spacer(Modifier.height(28.dp))
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
        Button(enabled = name.isNotBlank() && !saving && store != null, onClick = {
            saving = true
            scope.launch {
                try { store?.save(name, handle, avatar); onFinished() }
                catch (_: Exception) { error = "Could not save your profile. Please try again." }
                finally { saving = false }
            }
        }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFA2D48)),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("profile_save")) { Text(if (saving) "Saving…" else finishLabel, fontWeight = FontWeight.Bold) }
    }
    crop?.let { uri -> AvatarCropDialog(uri, { crop = null }) { path -> avatar = path; crop = null } }
}

@Composable
private fun AvatarCropDialog(uri: String, onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    val pixels = with(LocalDensity.current) { 260.dp.toPx() }
    LaunchedEffect(uri) {
        try { bitmap = withContext(Dispatchers.IO) { ImageLoader(context).execute(ImageRequest.Builder(context).data(uri).size(1024).allowHardware(false).build()).drawable?.toBitmap() }; if (bitmap == null) error = "Could not open this photo. Choose another image." }
        catch (_: Exception) { error = "Could not open this photo. Choose another image." }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Crop your photo") }, text = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (error != null) Text(error!!)
            Box(Modifier.size(260.dp).clip(CircleShape).background(Color.Black).pointerInput(Unit) {
                detectTransformGestures { _, pan, scale, _ ->
                    zoom = (zoom * scale).coerceIn(1f, 4f)
                    x = (x + pan.x).coerceIn(-pixels * (zoom - 1f) / 2, pixels * (zoom - 1f) / 2)
                    y = (y + pan.y).coerceIn(-pixels * (zoom - 1f) / 2, pixels * (zoom - 1f) / 2)
                }
            }) { AsyncImage(uri, "Crop preview: pinch and drag", Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = x; translationY = y }, contentScale = ContentScale.Crop) }
            Text("Pinch to zoom and drag to position", fontSize = 12.sp)
        }
    }, confirmButton = { TextButton(enabled = bitmap != null, onClick = { scope.launch {
        val source = bitmap ?: return@launch
        val path = try { withContext(Dispatchers.IO) {
            val result = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val scale = maxOf(512f / source.width, 512f / source.height) * zoom
            val matrix = android.graphics.Matrix().apply { postScale(scale, scale); postTranslate((512 - source.width * scale) / 2f + x / pixels * 512, (512 - source.height * scale) / 2f + y / pixels * 512) }
            android.graphics.Canvas(result).drawBitmap(source, matrix, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))
            val file = File(context.filesDir, "profile").apply { mkdirs() }.resolve("avatar-${java.util.UUID.randomUUID()}.jpg")
            file.outputStream().use { result.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            result.recycle()
            file.toURI().toString()
        }
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
          catch (_: Exception) { error = "Could not save your photo. Check free storage and try again."; return@launch }
        onSaved(path)
    } }) { Text("Use photo") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsProfileHeader(libraryCount: Int, playlistCount: Int) {
    val profile = LocalListenerProfile.current ?: return
    var edit by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp).testTag("settings_profile"), horizontalAlignment = Alignment.CenterHorizontally) {
        ProfileAvatar(profile, 88.dp)
        Text(profile.name, Modifier.padding(top = 10.dp), fontSize = 24.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurface)
        Text("@${profile.handle}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        Text("$libraryCount in library · $playlistCount playlists", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        TextButton(onClick = { edit = true }, colors = ButtonDefaults.textButtonColors(containerColor = Color(0xFFFA2D48), contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 16.dp), modifier = Modifier.padding(top = 12.dp).height(28.dp).testTag("profile_edit")) {
            Text("EDIT", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        }
    }
    if (edit) ModalBottomSheet(onDismissRequest = { edit = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxHeight(0.96f), dragHandle = null) {
        ProfileSetupForm({ edit = false }, { edit = false })
    }
}
