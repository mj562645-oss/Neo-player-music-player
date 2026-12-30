package com.neoplayer.app.ui.screens

import androidx.compose.foundation.background
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableFloatStateOf
import com.neoplayer.app.ui.components.BrowseEditorialHeader
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.neoplayer.app.data.local.TrackEntity
import com.neoplayer.app.data.media.TagEditRequest
import com.neoplayer.app.ui.components.*
import com.neoplayer.app.data.media.SongSelection
import com.neoplayer.app.data.media.SongActionContext
import com.neoplayer.app.ui.components.DockTab
import com.neoplayer.app.ui.components.NeoDrawerContent
import com.neoplayer.app.ui.components.TopSearchHeader
import com.neoplayer.app.ui.components.UnifiedFloatingBottomDock
import com.neoplayer.app.ui.navigation.NeoRoute
import com.neoplayer.app.ui.theme.AmbientChromaticCanvas
import com.neoplayer.app.ui.theme.ArtworkMode
import com.neoplayer.app.ui.theme.DominantColorExtractor
import com.neoplayer.app.ui.theme.LiquidGlassButton
import com.neoplayer.app.ui.theme.liquidGlass
import com.neoplayer.app.ui.theme.LiquidGlassCard
import com.neoplayer.app.ui.theme.NeoPalettes
import com.neoplayer.app.ui.theme.NeoPlayerTheme
import com.neoplayer.app.ui.theme.NeoThemeConfig
import com.neoplayer.app.ui.theme.ThemeMode
import com.neoplayer.app.ui.theme.autoInk
import androidx.compose.ui.graphics.rememberGraphicsLayer
import com.neoplayer.app.ui.theme.WideGlassBackdrop
import com.neoplayer.app.ui.theme.LocalWideGlassBackdrop
import com.neoplayer.app.ui.theme.supportsWideGlassSampling
import com.neoplayer.app.ui.theme.recordWideGlassBackdrop
import com.neoplayer.app.ui.theme.LocalBottomBarHeight
import com.neoplayer.app.ui.viewmodel.LibraryUiEvent
import com.neoplayer.app.ui.viewmodel.LibraryViewModel
import com.neoplayer.app.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MainAppShell(
    playerViewModel: PlayerViewModel,
    libraryViewModel: LibraryViewModel,
    isWideScreen: Boolean,
    initialOpenNowPlaying: Boolean,
    launchSignal: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val prefs by libraryViewModel.preferences.collectAsStateWithLifecycle()
    val playbackState by playerViewModel.playbackState.collectAsStateWithLifecycle()
    val externalAudioStatus by playerViewModel.externalAudioStatus.collectAsStateWithLifecycle()
    val queue by playerViewModel.queue.collectAsStateWithLifecycle()
    val lyrics by playerViewModel.currentLyrics.collectAsStateWithLifecycle()
    val parsedLrc by playerViewModel.parsedLrcLines.collectAsStateWithLifecycle()
    val lrcSearchResults by playerViewModel.lrcSearchResults.collectAsStateWithLifecycle()
    val isFetchingLyrics by playerViewModel.isFetchingLyrics.collectAsStateWithLifecycle()
    val isReadingFileLyrics by playerViewModel.isHydratingEmbeddedLyrics.collectAsStateWithLifecycle()
    val fileLyricsNotice by playerViewModel.embeddedLyricsNotice.collectAsStateWithLifecycle()

    val tracks by libraryViewModel.allTracks.collectAsStateWithLifecycle()
    val albums by libraryViewModel.allAlbums.collectAsStateWithLifecycle()
    val artists by libraryViewModel.allArtists.collectAsStateWithLifecycle()
    val playlists by libraryViewModel.allPlaylists.collectAsStateWithLifecycle()
    val favourites by libraryViewModel.favouriteTracks.collectAsStateWithLifecycle()
    val recentTracks by libraryViewModel.recentTracks.collectAsStateWithLifecycle()
    val heavyRotation by libraryViewModel.heavyRotationTracks.collectAsStateWithLifecycle()
    val history by libraryViewModel.listeningHistory.collectAsStateWithLifecycle()
    val replayEvents by libraryViewModel.replayEvents.collectAsStateWithLifecycle()

    val madeForYouMixes by libraryViewModel.madeForYouMixes.collectAsStateWithLifecycle()
    val radarItems by libraryViewModel.radarItems.collectAsStateWithLifecycle()
    val unreadRadarCount by libraryViewModel.unreadRadarCount.collectAsStateWithLifecycle()
    val isScanning by libraryViewModel.isScanning.collectAsStateWithLifecycle()
    val librarySyncSummary by libraryViewModel.librarySyncSummary.collectAsStateWithLifecycle()
    val isEnriching by libraryViewModel.isEnriching.collectAsStateWithLifecycle()
    val isRadarSyncing by libraryViewModel.isRadarSyncing.collectAsStateWithLifecycle()
    val enrichmentDiff by libraryViewModel.enrichmentDiff.collectAsStateWithLifecycle()
    val isAutoFixingTrack by libraryViewModel.isAutoFixingTrack.collectAsStateWithLifecycle()
    val tracksRewritten by libraryViewModel.tracksRewritten.collectAsStateWithLifecycle()
    val candidateMatches by libraryViewModel.candidateMatches.collectAsStateWithLifecycle()
    val candidateSearchNotice by libraryViewModel.candidateSearchNotice.collectAsStateWithLifecycle()
    val songDescription by libraryViewModel.songDescription.collectAsStateWithLifecycle()
    val isSearchingCandidates by libraryViewModel.isSearchingCandidates.collectAsStateWithLifecycle()
    val artistProfileDetails by libraryViewModel.artistProfileDetails.collectAsStateWithLifecycle()
    val isLoadingArtistProfile by libraryViewModel.isLoadingArtistProfile.collectAsStateWithLifecycle()
    val autoFixBatchState by libraryViewModel.autoFixBatchState.collectAsStateWithLifecycle()
    val selectedDiscographyRelease by libraryViewModel.selectedDiscographyRelease.collectAsStateWithLifecycle()
    val discographyReleaseTracks by libraryViewModel.discographyReleaseTracks.collectAsStateWithLifecycle()
    val isLoadingDiscographyTracks by libraryViewModel.isLoadingDiscographyTracks.collectAsStateWithLifecycle()
    val isResolvingOnlineStream by libraryViewModel.isResolvingOnlineStream.collectAsStateWithLifecycle()
    val resolvingVideoId by libraryViewModel.resolvingVideoId.collectAsStateWithLifecycle()
    val streamingErrors by libraryViewModel.streamingErrors.collectAsStateWithLifecycle()
    val onlineSearchResults by libraryViewModel.onlineSearchResults.collectAsStateWithLifecycle()
    val isSearchingOnline by libraryViewModel.isSearchingOnline.collectAsStateWithLifecycle()
    val artistOnlineResults by libraryViewModel.artistOnlineResults.collectAsStateWithLifecycle()
    val isSearchingArtistOnline by libraryViewModel.isSearchingArtistOnline.collectAsStateWithLifecycle()
    val activeDownloads by libraryViewModel.activeDownloads.collectAsStateWithLifecycle()
    val downloadEntries by libraryViewModel.downloadEntries.collectAsStateWithLifecycle()
    val storageSummary by libraryViewModel.storageSummary.collectAsStateWithLifecycle()

    var showNowPlaying by androidx.compose.runtime.saveable.rememberSaveable(initialOpenNowPlaying, launchSignal) { mutableStateOf(initialOpenNowPlaying) }

    // Lyrics is a mode of Now Playing; the old sheet remains only as the search/import/edit studio.
    var lyricsViewMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    // A genre/browse tile hands its term to Search by setting this; Search reads it as its seed.
    var searchSeed by remember { mutableStateOf("") }
    var showTrackOptionsModal by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showRadarDialog by remember { mutableStateOf(false) }
    var showAudioOutputDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var smartPlaylistMode by remember { mutableStateOf(false) }
    // Long press on Now Playing's fix button: undo and manual search.
    var showFixOptionsSheet by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var pendingPlaylistTrackIds by remember { mutableStateOf<List<Long>?>(null) }
    var editingTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var editingSheetInitialTab by remember { mutableIntStateOf(0) }
    var pendingWriteTagRequest by remember { mutableStateOf<TagEditRequest?>(null) }
    // Delete confirmation + Android 11 media-consent bookkeeping.
    var shellTrackPendingDelete by remember { mutableStateOf<TrackEntity?>(null) }
    var songContext by remember { mutableStateOf<SongActionContext?>(null) }
    var songSelection by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = SongSelectionSaver) { mutableStateOf(SongSelection()) }
    var selectionMore by remember { mutableStateOf(false) }
    var lyricShareRequest by remember { mutableStateOf<Pair<Long,Int>?>(null) }
    // Unconfirmed targets are ephemeral; approved operations are restored by their durable ledger ID.
    var pendingSongFileIds by remember { mutableStateOf<List<Long>?>(null) }
    var pendingLibraryRemovalIds by remember { mutableStateOf<List<Long>?>(null) }
    var pendingPlaylistRemoval by remember { mutableStateOf<Pair<Long, List<Long>>?>(null) }
    val songHost = remember(songSelection) { SongActionHost(songSelection,
        open = { id, ids, playlistId, key -> if(songSelection.active) selectionMore=true else songContext = SongActionContext(id, ids.distinct(), playlistId, key) },
        toggle = { id -> songSelection = songSelection.toggle(id) },
        begin = { id, ids, playlistId, key -> songSelection = songSelection.begin(ids, id, playlistId, key) },
        refreshSource = { key, ids -> if (songSelection.active && songSelection.sourceKey == key) {
            songSelection = songSelection.copy(sourceIds = ids.filter { it > 0 }.distinct(), selectedIds = songSelection.selectedIds.intersect(ids.toSet()))
        } },
        cancelSelection = { songSelection = SongSelection() },
        browse = { title, ids -> scope.launch {
            try { navController.navigate(NeoRoute.SongCollectionRoute(title.take(200),libraryViewModel.snapshotCollection(ids))) }
            catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch(_: Exception) { snackbarHostState.showSnackbar("Unable to open this collection. Try again.") }
        } }
    ) }
    LaunchedEffect(songSelection) {
        val reference = songSelection.restoreReference
        if(reference != null) {
            val restored = libraryViewModel.restoreSelection(reference)
            songSelection = restored ?: SongSelection()
            if(restored == null) snackbarHostState.showSnackbar("Selection reset: its temporary snapshot is unavailable. Select songs again.")
        } else if(songSelection.active) {
            try { libraryViewModel.checkpointSelection(songSelection) }
            catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch(_: Exception) { snackbarHostState.showSnackbar("Selection is usable now but could not be saved for restoration.") }
        }
    }
    val libraryReady by libraryViewModel.libraryReady.collectAsStateWithLifecycle()
    val accessibleSongIds = remember(tracks) { tracks.map { it.id }.toSet() }
    LaunchedEffect(accessibleSongIds, libraryReady, songSelection) {
        if (libraryReady) songSelection = songSelection.reconcile(accessibleSongIds)
    }
    fun selectedSongRows(): List<TrackEntity> {
        val current = tracks.associateBy { it.id }
        return songSelection.orderedIds().mapNotNull { current[it] }
    }

    var pendingFileOperationId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var pendingFileConsentToken by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var showRestoreRemovedConfirmation by remember { mutableStateOf(false) }
    val excludedSongs by libraryViewModel.excludedTracks.collectAsStateWithLifecycle()
    val pendingFileOperations by libraryViewModel.pendingFileOperations.collectAsStateWithLifecycle()
    // Bumped on every resume so the audio-permission grant is re-read from the system - it can be
    // granted or revoked in Settings while the app is in the background.
    var permissionCheckTick by remember { mutableIntStateOf(0) }
    // The dock's own measured height, in pixels, so page content can reserve exactly that much.
    // Screens used to reserve a guessed 32dp, which is why the pill sat on top of the last rows of
    // every list and the bottom of every form.
    var dockHeightPx by remember { mutableIntStateOf(0) }
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            // The whole point: the songs are indexed the instant access is allowed, with no extra
            // tap, and the watcher keeps picking up anything added afterwards.
            libraryViewModel.onAudioAccessGranted()
        } else {
            libraryViewModel.onAudioAccessDenied()
            scope.launch {
                snackbarHostState.showSnackbar(
                    "No audio access, so the library cannot auto-fill. You can still pick songs via Import."
                )
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val safImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            libraryViewModel.importAudioUris(uris)
        }
    }

    val m3uImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            libraryViewModel.importM3uPlaylist(uri)
        }
    }

    val writeRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val req = pendingWriteTagRequest
        pendingWriteTagRequest = null
        if (result.resultCode == Activity.RESULT_OK && req != null) {
            libraryViewModel.saveTagEdit(req, writeToFile = true) { updated ->
                if (updated != null) {
                    editingTrack = null
                    playerViewModel.refreshCurrentTrackMetadata()
                }
            }
        }
    }

    val deleteConsentLauncher = com.neoplayer.app.ui.components.rememberAudioDeleter { granted ->
        val id = pendingFileOperationId
        val token = pendingFileConsentToken
        pendingFileOperationId = null
        pendingFileConsentToken = null
        if (id != null && token != null) libraryViewModel.fileConsentResult(id, granted, token)
    }

    val batchWriteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            libraryViewModel.resumePendingBatchAutoFix()
        } else {
            scope.launch {
                libraryViewModel.declinePendingRepairConsent()
                snackbarHostState.showSnackbar("File write permission cancelled — Auto-Fix skipped")
            }
        }
    }

    fun triggerAudioScanWithPermission() {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            libraryViewModel.onAudioAccessGranted()
        } else {
            // Asking for notification permission here as well used to stack two system dialogs on
            // top of each other before a single song had appeared. Notifications are now requested
            // once, quietly, after the library has been filled.
            audioPermissionLauncher.launch(audioPermission)
        }
    }

    // First run: ask. Every later run: fill the library if we may, and re-sweep on every return to
    // the app, because songs get added while the app is in the background and they should be there
    // by the time it is looked at.
    val audioGranted = remember(permissionCheckTick) {
        ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
    }
    val audioAsked = prefs.audioPermissionAsked

    LaunchedEffect(audioGranted, audioAsked) {
        if (audioGranted) {
            libraryViewModel.onAudioAccessGranted()
        } else if (!audioAsked) {
            libraryViewModel.onAudioAccessUnavailable()
            // Exactly one prompt, on the first launch, rather than a dialog in the middle of using
            // the app. Declining is remembered and never repeated by itself.
            libraryViewModel.rememberAudioPermissionAsked()
            audioPermissionLauncher.launch(audioPermission)
        } else {
            libraryViewModel.onAudioAccessUnavailable()
        }
    }

    // Re-check the grant when the app comes back: Settings can revoke it, and a grant can be made
    // there too.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionCheckTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The quiet sweep: no spinner, no snackbar, just "is the library still the truth?".
    var resumeSweepArmed by remember { mutableStateOf(false) }
    LaunchedEffect(audioGranted, permissionCheckTick) {
        if (!audioGranted) return@LaunchedEffect
        if (!resumeSweepArmed) {
            resumeSweepArmed = true
            return@LaunchedEffect
        }
        libraryViewModel.refreshLibraryQuietly()
    }

    LaunchedEffect(Unit) {
        libraryViewModel.events.collect { event ->
            when (event) {
                is LibraryUiEvent.RequestNotificationPermission -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val notifGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!notifGranted) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }
                is LibraryUiEvent.Message -> {
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(event.text)
                    }
                }
                is LibraryUiEvent.ShareAudioReady -> {
                    try {
                        context.startActivity(Intent.createChooser(event.intent, "Share ${event.sharedCount} audio file(s)"))
                        if (event.skippedCount > 0) scope.launch { snackbarHostState.showSnackbar("${event.skippedCount} file(s) skipped (unavailable, duplicate URI or sharing limit)") }
                    } catch (_: Exception) {
                        scope.launch { snackbarHostState.showSnackbar("No app could receive these audio files") }
                    }
                }
                is LibraryUiEvent.ExportReady -> {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", event.file)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Export Neo Player Metadata JSON"))
                }
                is LibraryUiEvent.WritePermissionNeeded -> {
                    pendingWriteTagRequest = event.pendingRequest
                    writeRequestLauncher.launch(IntentSenderRequest.Builder(event.intentSender).build())
                }
                is LibraryUiEvent.BatchWritePermissionNeeded -> {
                    batchWriteRequestLauncher.launch(IntentSenderRequest.Builder(event.intentSender).build())
                }
                is LibraryUiEvent.DeletePermissionNeeded -> {
                    pendingFileOperationId = event.operationId
                    pendingFileConsentToken = event.requestToken
                    try {
                        deleteConsentLauncher(event.intentSender)
                    } catch (_: Exception) {
                        pendingFileOperationId = null
                        pendingFileConsentToken = null
                        libraryViewModel.fileConsentResult(event.operationId, false, event.requestToken)
                    }
                }
            }
        }
    }

    var notifPromptedThisSession by remember { mutableStateOf(false) }
    LaunchedEffect(playbackState.isPlaying) {
        if (playbackState.isPlaying && !notifPromptedThisSession && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPromptedThisSession = true
            val notifGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Dynamic Chameleon Fluid Glass extraction from the active or featured track's artwork
    val currentTrack = playbackState.currentTrack
    val visualSeedTrack = currentTrack ?: heavyRotation.firstOrNull() ?: recentTracks.firstOrNull() ?: tracks.firstOrNull()
    var liveChameleon by remember(visualSeedTrack?.id, visualSeedTrack?.artworkUri) {
        mutableStateOf(
            DominantColorExtractor.fallbackChameleonSwatches(
                fallbackSeed = "${visualSeedTrack?.album}-${visualSeedTrack?.artist}",
                hintPrimaryArgb = visualSeedTrack?.dominantColorArgb,
                hintSecondaryArgb = visualSeedTrack?.secondaryColorArgb
            )
        )
    }
    LaunchedEffect(visualSeedTrack?.id, visualSeedTrack?.artworkUri) {
        if (visualSeedTrack != null) {
            liveChameleon = DominantColorExtractor.extractChameleonFromUri(
                context = context,
                artworkUri = visualSeedTrack.artworkUri,
                fallbackSeed = "${visualSeedTrack.album}-${visualSeedTrack.artist}",
                hintPrimaryArgb = visualSeedTrack.dominantColorArgb,
                hintSecondaryArgb = visualSeedTrack.secondaryColorArgb
            )
        }
    }

    val resolvedPalette = NeoPalettes.resolve(prefs.paletteId, prefs.customAccentHex, prefs.customSecondaryHex)
    val themeConfig = NeoThemeConfig(
        darkTheme = com.neoplayer.app.ui.theme.resolveDarkTheme(prefs.themeMode, androidx.compose.foundation.isSystemInDarkTheme()),
        palette = resolvedPalette,
        glassStyle = prefs.glassStyle,
        glassPhaserMode = prefs.glassPhaserMode,
        glassBlurPx = prefs.glassBlurPx,
        cornerStyle = prefs.cornerStyle,
        fontPreset = prefs.fontPreset,
        scrubberStyle = prefs.scrubberStyle,
        artworkMode = prefs.artworkMode,
        backgroundStyle = prefs.appBackgroundStyle,
        customBackgroundUri = prefs.customBackgroundUri,
        nowPlayingArtBackground = prefs.nowPlayingArtBackground,
        bottomMediaPill = prefs.bottomMediaPill,
        reducedMotion = prefs.reducedMotion,
        hapticFeedback = prefs.hapticFeedback,
        ambientPrimary = Color(liveChameleon.primaryArgb),
        ambientSecondary = Color(liveChameleon.secondaryArgb),
        ambientBackdrop = Color(liveChameleon.deepBackdropArgb),
        chameleonAccent = Color(liveChameleon.vibrantAccentArgb),
        hasActiveTrackArt = visualSeedTrack != null
    )

    val pagerDockTabs = remember {
        listOf(DockTab.HOME, DockTab.ALBUMS, DockTab.SONGS, DockTab.PLAYLISTS, DockTab.ARTISTS)
    }
    var libraryPage by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(initialPage = libraryPage, pageCount = { pagerDockTabs.size })

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteName = navBackStackEntry?.destination?.route.orEmpty()
    val window = LocalConfiguration.current
    val wideDevice = isWideScreen && useWideLibrary(window.screenWidthDp, window.screenHeightDp)
    // Wide navigation must not wait for an uncomposed HorizontalPager's first layout. One saved
    // section index bridges sidebar navigation and phone swipes, including in-place resizing.
    LaunchedEffect(wideDevice) {
        if (!wideDevice) {
            pagerState.scrollToPage(libraryPage)
            androidx.compose.runtime.snapshotFlow { pagerState.currentPage }.collect { libraryPage = it }
        }
    }
    val memberFlow = libraryViewModel.playlistMembers
    val playlistMembers by memberFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val wideLibraryShell = wideDevice && (currentRouteName.isBlank() || listOf("HomeRoute", "SongsRoute", "AlbumsRoute", "ArtistsRoute",
        "PlaylistsRoute", "FavouritesRoute", "RecentRoute", "AlbumDetailRoute", "ArtistDetailRoute", "PlaylistDetailRoute", "SongCollectionRoute").any(currentRouteName::contains))
    var tabletMixesOnly by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var wideSource by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LibrarySource.ALL) }
    var wideFolderMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var wideOpenCollection by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val hybridTracks = remember(tracks, queue, playbackState.currentTrack, wideDevice) { if (wideDevice) hybridLibraryTracks(tracks, queue, playbackState.currentTrack) else tracks }
    val wideTracks = remember(hybridTracks, wideSource) { hybridTracks.filter(wideSource::accepts) }
    val widePlaylists = remember(playlists, playlistMembers, hybridTracks, wideSource) { libraryPlaylists(playlists, playlistMembers, hybridTracks, wideSource) }
    val wideFolders = remember(wideTracks, wideDevice) { if (wideDevice) libraryFolders(wideTracks) else emptyList() }
    val overviewCollections = remember(albums, artists, tracks, widePlaylists) {
        widePlaylists + albums.map { album -> WideLibraryCollection("album:${album.title}\u0000${album.artist}", album.title, album.artist,
            tracks.filter { it.album == album.title && it.artist == album.artist }, album.artworkUri) } +
            artists.map { artist -> WideLibraryCollection("artist:${artist.name}", artist.name, "${artist.trackCount} songs",
                tracks.filter { it.artist == artist.name }, artist.artworkUri) }
    }
    val widePins = remember(widePlaylists, wideFolders, prefs.sidebarPins) { (widePlaylists + wideFolders).filter { it.key in prefs.sidebarPins } }
    var selectionDestination by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    LaunchedEffect(currentRouteName, libraryPage, wideDevice, wideSource, wideFolderMode, wideOpenCollection) {
        val destination = "$currentRouteName:$libraryPage" +
            if (wideDevice) ":${wideSource.name}:$wideFolderMode:${wideOpenCollection.orEmpty()}" else ""
        if (selectionDestination.isNotEmpty() && selectionDestination != destination) songSelection = SongSelection()
        selectionDestination = destination
        songContext = null
    }
    BackHandler(enabled = songSelection.active) { songSelection = SongSelection() }

    val selectedDockTab = when {
        currentRouteName.contains("AlbumsRoute") || currentRouteName.contains("AlbumDetailRoute") -> DockTab.ALBUMS
        currentRouteName.contains("SongsRoute") -> DockTab.SONGS
        currentRouteName.contains("PlaylistsRoute") || currentRouteName.contains("PlaylistDetailRoute") -> DockTab.PLAYLISTS
        currentRouteName.contains("ArtistsRoute") || currentRouteName.contains("ArtistDetailRoute") -> DockTab.ARTISTS
        currentRouteName.contains("FavouritesRoute") || currentRouteName.contains("RecentRoute") -> DockTab.SONGS
        else -> pagerDockTabs.getOrElse(libraryPage) { DockTab.HOME }
    }

    val wideSection = when {
        currentRouteName.contains("AlbumDetailRoute") || currentRouteName.contains("AlbumsRoute") -> WideLibrarySection.ALBUMS
        currentRouteName.contains("ArtistDetailRoute") || currentRouteName.contains("ArtistsRoute") -> WideLibrarySection.ARTISTS
        currentRouteName.contains("PlaylistDetailRoute") || currentRouteName.contains("PlaylistsRoute") -> WideLibrarySection.PLAYLISTS
        wideFolderMode && (currentRouteName.contains("HomeRoute") || currentRouteName.isBlank()) -> WideLibrarySection.FOLDERS
        else -> when (selectedDockTab) {
            DockTab.ALBUMS -> WideLibrarySection.ALBUMS
            DockTab.ARTISTS -> WideLibrarySection.ARTISTS
            DockTab.PLAYLISTS -> WideLibrarySection.PLAYLISTS
            DockTab.SONGS -> WideLibrarySection.TRACKS
            else -> WideLibrarySection.HOME
        }
    }
    val wideTitle = when {
        currentRouteName.contains("AlbumDetailRoute") -> navBackStackEntry?.toRoute<NeoRoute.AlbumDetailRoute>()?.albumTitle
        currentRouteName.contains("ArtistDetailRoute") -> navBackStackEntry?.toRoute<NeoRoute.ArtistDetailRoute>()?.artistName
        currentRouteName.contains("PlaylistDetailRoute") -> playlists.firstOrNull { it.id == navBackStackEntry?.toRoute<NeoRoute.PlaylistDetailRoute>()?.playlistId }?.name
        currentRouteName.contains("SongCollectionRoute") -> navBackStackEntry?.toRoute<NeoRoute.SongCollectionRoute>()?.title
        else -> wideSection.title
    } ?: wideSection.title

    val browseRoute = currentRouteName.contains("HomeRoute") || listOf("SongsRoute", "AlbumsRoute", "ArtistsRoute", "PlaylistsRoute", "RecentRoute", "FavouritesRoute").any(currentRouteName::contains)
    var browseScroll by remember(currentRouteName, libraryPage, wideFolderMode) { mutableFloatStateOf(0f) }
    val browseScrollConnection = remember(currentRouteName, libraryPage, wideFolderMode) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                browseScroll = (browseScroll - consumed.y).coerceIn(0f, 240f)
                return Offset.Zero
            }
        }
    }
    val browseOptions = remember { LibraryTab.entries.associateWith { BrowseOptionsState() } }
    val homeOptions = remember { BrowseOptionsState() }
    val currentBrowseOptions = when {
        currentRouteName.contains("FavouritesRoute") -> browseOptions.getValue(LibraryTab.FAVOURITES)
        currentRouteName.contains("RecentRoute") -> browseOptions.getValue(LibraryTab.RECENT)
        else -> when (wideSection) {
        WideLibrarySection.TRACKS -> browseOptions.getValue(LibraryTab.SONGS)
        WideLibrarySection.ALBUMS -> browseOptions.getValue(LibraryTab.ALBUMS)
        WideLibrarySection.ARTISTS -> browseOptions.getValue(LibraryTab.ARTISTS)
        WideLibrarySection.PLAYLISTS -> browseOptions.getValue(LibraryTab.PLAYLISTS)
        else -> homeOptions
        }
    }
    LaunchedEffect(currentBrowseOptions) {
        (browseOptions.values + homeOptions).forEach { it.expanded = false }
    }
    @Composable fun BrowseTitle() {
        BrowseEditorialHeader(wideSection.title, when (wideSection) { WideLibrarySection.ALBUMS -> "${albums.size} albums"; WideLibrarySection.ARTISTS -> "${artists.size} artists"; else -> "${tracks.size} songs · ${albums.size} albums · ${artists.size} artists" },
            browseScroll > 24f, playbackState.isPlaying, unreadRadarCount,
            { currentBrowseOptions.expanded = true }, { showRadarDialog = true }, { showNowPlaying = true },
            options = { BrowseOptionsMenu(currentBrowseOptions, { triggerAudioScanWithPermission() },
                { safImportLauncher.launch(arrayOf("audio/*")) }, { libraryViewModel.autoFixAllSongs() }) })
    }

    // Settings now retains the dock; measured clearance is supplied to its grouped feed.
    // Search retains the same floating navigation/playback pills as other browse screens.
    val hideFloatingDock = currentRouteName.contains("PersonalizationRoute")

    // Only the dedicated customization form hides the dock.
    // Other browsing routes keep the pill, including the pager's initially blank route name.
    val showFloatingDock = !hideFloatingDock

    // One rule, read by both the overlay and the content beneath it, so the two can never disagree
    // about whether the pill is on screen.
    //
    // A sheet, dialog or editor is a form someone is filling in: the pill belongs to the navigation
    // layer, not on top of a form, so it steps aside for all of them. It also goes when the keyboard
    // is up, where it would cover the field being typed into.
    val imeVisibleNow = WindowInsets.isImeVisible
    val formIsOpen = showTrackOptionsModal || showQueueSheet || showEqualizerSheet ||
        showRadarDialog || showAudioOutputDialog || showCreatePlaylistDialog ||
        showAboutDialog || showFixOptionsSheet || editingTrack != null ||
        pendingPlaylistTrackIds != null || shellTrackPendingDelete != null || songContext != null ||
        pendingSongFileIds != null || pendingLibraryRemovalIds != null || pendingPlaylistRemoval != null || selectionMore || lyricShareRequest != null
    LaunchedEffect(externalAudioStatus.loading) {
        if (externalAudioStatus.loading) {
            // Dispose Replay's temporary preview/dialog before playing an external document.
            showLyricsSheet = false
            showQueueSheet = false
            showEqualizerSheet = false
            showTrackOptionsModal = false
            navController.popBackStack(NeoRoute.HomeRoute, inclusive = false)
            showNowPlaying = true
        }
    }
    val selectionDockVisible = songSelection.active && !showNowPlaying && !showLyricsSheet && !imeVisibleNow && !formIsOpen
    val pillIsOnScreen = showFloatingDock && !songSelection.active && !showNowPlaying && !showLyricsSheet &&
        !imeVisibleNow && !formIsOpen

    fun navigateToDockTab(tab: DockTab) {
        tabletMixesOnly = false
        wideFolderMode = false
        wideOpenCollection = null
        if (tab == DockTab.SIDE) {
            scope.launch {
                if (drawerState.isOpen) drawerState.close() else drawerState.open()
            }
            return
        }
        val targetPage = pagerDockTabs.indexOf(tab).coerceAtLeast(0)
        if (!currentRouteName.contains("HomeRoute")) {
            navController.popBackStack(NeoRoute.HomeRoute, inclusive = false)
        }
        if (wideDevice) libraryPage = targetPage
        else scope.launch { pagerState.animateScrollToPage(targetPage) }
    }

    fun openWideCollection(item: WideLibraryCollection) {
        when {
            item.key.startsWith("playlist:") -> navController.navigate(NeoRoute.PlaylistDetailRoute(item.key.substringAfter(':').toLong())) { launchSingleTop = true }
            item.key.startsWith("album:") -> {
                val identity = item.key.substringAfter(':').split('\u0000', limit = 2)
                navController.navigate(NeoRoute.AlbumDetailRoute(identity.first(), identity.getOrElse(1) { item.subtitle }))
            }
            item.key.startsWith("artist:") -> navController.navigate(NeoRoute.ArtistDetailRoute(item.key.substringAfter(':')))
            else -> {
                if (!currentRouteName.contains("HomeRoute")) navController.popBackStack(NeoRoute.HomeRoute, false)
                libraryPage = 0
                wideFolderMode = item.key.startsWith("folder:")
                wideOpenCollection = item.key
            }
        }
    }
    fun selectWideSection(section: WideLibrarySection) {
        if (section == WideLibrarySection.FOLDERS) {
            if (!currentRouteName.contains("HomeRoute")) navController.popBackStack(NeoRoute.HomeRoute, false)
            libraryPage = 0
            wideFolderMode = true; wideOpenCollection = null
        } else navigateToDockTab(when(section) {
            WideLibrarySection.HOME -> DockTab.HOME
            WideLibrarySection.ALBUMS -> DockTab.ALBUMS
            WideLibrarySection.ARTISTS -> DockTab.ARTISTS
            WideLibrarySection.PLAYLISTS -> DockTab.PLAYLISTS
            else -> DockTab.SONGS
        })
    }

    // After any fix, the song that is playing is showing stale tags. Re-read its row from the
    // database; the audio is never reloaded, so playback continues exactly where it was while the
    // title, artist and artwork update underneath it.
    LaunchedEffect(tracksRewritten) {
        if (tracksRewritten > 0) playerViewModel.refreshCurrentTrackMetadata()
    }

    LaunchedEffect(playbackState.currentTrack, playbackState.queuePresentation, externalAudioStatus.loading) {
        if (!externalAudioStatus.loading && playbackState.currentTrack == null) {
            showNowPlaying = false
            showLyricsSheet = false
            lyricsViewMode = false
        }
    }

    // Layered BackHandler for full-screen overlays
    BackHandler(enabled = showLyricsSheet || showNowPlaying) {
        if (showLyricsSheet) {
            showLyricsSheet = false
        } else if (showNowPlaying && lyricsViewMode) {
            lyricsViewMode = false
        } else if (showNowPlaying) {
            showNowPlaying = false
        }
    }

    // The height the pill actually occupies, and only while it is on screen. Declared before the
    // theme so every screen beneath it can read it.
    val dockSpacePx = if (selectionDockVisible || (pillIsOnScreen && (!wideDevice || (prefs.bottomMediaPill && currentTrack != null)))) dockHeightPx else 0

    @Composable fun TabletNavigation() {
        val active = when {
            currentRouteName.contains("SearchRoute") -> "search"
            currentRouteName.contains("LibraryOverviewRoute") -> "library"
            currentRouteName.contains("DiscoverRoute") -> "radar"
            currentRouteName.contains("DownloadsRoute") -> "downloads"
            currentRouteName.contains("StatsRoute") -> "stats"
            wideOpenCollection == "quick:added" -> "added"
            wideFolderMode -> "folders"
            wideLibraryShell -> when (wideSection) {
                WideLibrarySection.HOME -> "home"
                WideLibrarySection.TRACKS -> "tracks"
                WideLibrarySection.ALBUMS -> "albums"
                WideLibrarySection.ARTISTS -> "artists"
                WideLibrarySection.PLAYLISTS -> if (tabletMixesOnly) "mixes" else "playlists"
                WideLibrarySection.FOLDERS -> "folders"
            }
            else -> ""
        }
        TabletSidebar(active, unreadRadarCount, prefs.themeMode, libraryViewModel::setThemeMode,
            onNavigate = { destination ->
                when (destination) {
                    "home" -> navigateToDockTab(DockTab.HOME)
                    "search" -> navController.navigate(NeoRoute.SearchRoute) { launchSingleTop = true }
                    "library", "pins" -> navController.navigate(NeoRoute.LibraryOverviewRoute) { launchSingleTop = true }
                    "radar" -> navController.navigate(NeoRoute.DiscoverRoute) { launchSingleTop = true }
                    "tracks" -> navigateToDockTab(DockTab.SONGS)
                    "albums" -> navigateToDockTab(DockTab.ALBUMS)
                    "artists" -> navigateToDockTab(DockTab.ARTISTS)
                    "playlists", "mixes" -> { navigateToDockTab(DockTab.PLAYLISTS); tabletMixesOnly = destination == "mixes" }
                    "folders" -> selectWideSection(WideLibrarySection.FOLDERS)
                    "downloads" -> navController.navigate(NeoRoute.DownloadsRoute) { launchSingleTop = true }
                    "stats" -> navController.navigate(NeoRoute.StatsRoute) { launchSingleTop = true }
                    "added" -> openWideCollection(WideLibraryCollection("quick:added", "Recently Added", "Your latest local files", emptyList()))
                }
            }, onEqualizer = { showEqualizerSheet = true },
            onSettings = { navController.navigate(NeoRoute.SettingsRoute) { launchSingleTop = true } })
    }

    @Composable fun UnifiedDrawer(permanent: Boolean = false) {
        NeoDrawerContent(
            permanent = permanent,
            onOpenNowPlaying = { if (currentTrack != null) showNowPlaying = true },
            currentTrack = currentTrack,
            libraryCount = tracks.size,
            queueCount = queue.size,
            unreadRadarCount = unreadRadarCount,
            themeMode = prefs.themeMode,
            activeRouteKey = when {
                currentRouteName.contains("Settings") ||
                    currentRouteName.contains("Personalization") -> "settings"
                currentRouteName.contains("Discover") -> "discover"
                currentRouteName.contains("Downloads") -> "downloads"
                currentRouteName.contains("Stats") -> "stats"
                currentRouteName.contains("FavouritesRoute") ||
                    currentRouteName.contains("RecentRoute") || currentRouteName.contains("LibraryOverviewRoute") ||
                    (currentRouteName.contains("HomeRoute") && libraryPage > 0) -> "library"
                else -> if (wideLibraryShell || currentRouteName.contains("HomeRoute") || currentRouteName.contains("SongsRoute") || currentRouteName.contains("AlbumsRoute") || currentRouteName.contains("ArtistsRoute") || currentRouteName.contains("PlaylistsRoute")) "library" else ""
            },
            onClose = { if (!permanent) scope.launch { drawerState.close() } },
            onNavigateLibrary = { navController.navigate(NeoRoute.LibraryOverviewRoute) { launchSingleTop = true } },
            onImportFolders = { if (permanent) selectWideSection(WideLibrarySection.FOLDERS) else safImportLauncher.launch(arrayOf("audio/*")) },
            onOpenQueue = { showQueueSheet = true },
            onOpenEqualizer = { showEqualizerSheet = true },
            onNavigateStats = { navController.navigate(NeoRoute.StatsRoute) { launchSingleTop = true } },
            onNavigateDownloads = { navController.navigate(NeoRoute.DownloadsRoute) { launchSingleTop = true } },
            onNavigateRadar = { navController.navigate(NeoRoute.DiscoverRoute) { launchSingleTop = true } },
            onOpenLyrics = { lyricsViewMode = true; showNowPlaying = true },
            onScanMedia = { triggerAudioScanWithPermission() },
            onNavigateSettings = { navController.navigate(NeoRoute.SettingsRoute) { launchSingleTop = true } },
            onShowAbout = { showAboutDialog = true },
            onSelectThemeMode = libraryViewModel::setThemeMode
        )
    }

    NeoPlayerTheme(config = themeConfig) {
        val backgroundLayer = rememberGraphicsLayer()
        val glassBackdrop = remember(backgroundLayer) {
            if (supportsWideGlassSampling(Build.VERSION.SDK_INT)) WideGlassBackdrop(backgroundLayer) else null
        }
        // Handed down so any scrolling screen can reserve the dock's real height at its bottom.
        CompositionLocalProvider(com.neoplayer.app.ui.theme.LocalWideGlass provides true,
            LocalWideGlassBackdrop provides glassBackdrop,
            com.neoplayer.app.ui.theme.LocalBrowseArtwork provides visualSeedTrack?.artworkUri,
            LocalBottomBarHeight provides dockSpacePx, LocalSongActions provides songHost,
            com.neoplayer.app.ui.components.LocalLyricShareRequest provides { id,index -> lyricShareRequest=id to index },
            com.neoplayer.app.ui.components.LocalLyricPlaybackReader provides remember(playerViewModel) { playerViewModel::readLyricPlayback }) {
        ModalNavigationDrawer(
            scrimColor = Color.Black.copy(alpha = 0.48f),
            drawerState = drawerState,
            gesturesEnabled = !wideDevice,
            drawerContent = {
                if (!wideDevice) UnifiedDrawer()
            }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if(songSelection.active) Box(Modifier.fillMaxSize().background(
                    if(com.neoplayer.app.ui.theme.LocalNeoTheme.current.isDark) Color.Black else Color.White).recordWideGlassBackdrop(glassBackdrop))
                else com.neoplayer.app.ui.theme.BrowseBackground(Modifier.fillMaxSize().recordWideGlassBackdrop(glassBackdrop))

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = if (currentRouteName.contains("DetailRoute") || currentRouteName.contains("SettingsRoute") || currentRouteName.contains("ProfileRoute")) WindowInsets(0, 0, 0, 0) else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Column(modifier = if (songSelection.active || currentRouteName.contains("SearchRoute") || currentRouteName.contains("StatsRoute") || currentRouteName.contains("HomeRoute") || currentRouteName.contains("LibraryOverviewRoute") || wideDevice) Modifier.statusBarsPadding() else Modifier) {
                        if(songSelection.active) com.neoplayer.app.ui.components.SongSelectionHeader(songSelection,
                            {songSelection=songSelection.all()},{songSelection=songSelection.none()},
                            {songSelection=SongSelection();selectionMore=false}) else {
                        if (!currentRouteName.contains("SearchRoute") && !currentRouteName.contains("StatsRoute") && !currentRouteName.contains("LibraryOverviewRoute") && !currentRouteName.contains("DetailRoute") && !currentRouteName.contains("SettingsRoute") && !currentRouteName.contains("ProfileRoute") &&
                            !wideDevice) {
                            TopSearchHeader(
                                onOpenProfile = { navController.navigate(NeoRoute.ProfileRoute) { launchSingleTop = true } },
                                unreadRadarCount = unreadRadarCount,
                                isMusicPlaying = playbackState.isPlaying,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenSearch = { navController.navigate(NeoRoute.SearchRoute) { launchSingleTop = true } },
                                onOpenAudioOutput = {
                                    playerViewModel.refreshAudioOutputName()
                                    showAudioOutputDialog = true
                                },
                                onOpenRadarAlerts = { showRadarDialog = true },
                                showMenu = true,
                                showNotifications = !browseRoute,
                                includeStatusBarInsets = !currentRouteName.contains("HomeRoute")
                            )
                        }
                        if (!wideDevice && browseRoute) {
                            BrowseTitle()
                            EditorialHomeCategories(wideSection, ::selectWideSection)
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), thickness = 1.dp)
                        }
                        }

                        }
                    }
                ) { innerPadding ->
                    WideLibraryWorkspace(enabled = wideDevice, section = wideSection, title = wideTitle,
                        source = wideSource, onSource = { wideSource = it; songSelection = SongSelection(); songContext = null },
                        onSection = ::selectWideSection, pins = widePins, onOpen = ::openWideCollection,
                        onSearch = { navController.navigate(NeoRoute.SearchRoute) { launchSingleTop = true } },
                        onMore = { scope.launch { drawerState.open() } },
                        modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
                        sidebar = { TabletNavigation() },
                        utilityHeader = null,
                        showCategories = false,
                        editorialHeader = if (!songSelection.active && browseRoute && wideSection != WideLibrarySection.HOME) ({ BrowseTitle() }) else null,
                        showCompactSourceMenu = !songSelection.active && browseRoute && wideSection != WideLibrarySection.HOME,
                        showSectionHeader = false) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize().nestedScroll(browseScrollConnection)
                            .then(if (!wideDevice) Modifier.padding(innerPadding) else Modifier)
                    ) {
                        val onLibraryTabSelect: (LibraryTab) -> Unit = { newTab ->
                            when (newTab) {
                                LibraryTab.SONGS -> navigateToDockTab(DockTab.SONGS)
                                LibraryTab.ALBUMS -> navigateToDockTab(DockTab.ALBUMS)
                                LibraryTab.ARTISTS -> navigateToDockTab(DockTab.ARTISTS)
                                LibraryTab.PLAYLISTS -> navigateToDockTab(DockTab.PLAYLISTS)
                                LibraryTab.FAVOURITES -> navController.navigate(NeoRoute.FavouritesRoute) { launchSingleTop = true }
                                LibraryTab.RECENT -> navController.navigate(NeoRoute.RecentRoute) { launchSingleTop = true }
                            }
                        }

                        @Composable
                        fun RenderWideContent(section: WideLibrarySection = wideSection, rows: List<TrackEntity> = wideTracks) {
                            WideLibraryContent(section, rows, if (tabletMixesOnly && section == WideLibrarySection.PLAYLISTS)
                                madeForYouMixes.map { WideLibraryCollection("mix:${it.id}", it.title, it.description, it.tracks.filter(wideSource::accepts)) }
                                else widePlaylists, madeForYouMixes, currentTrack?.id, prefs.sidebarPins,
                                wideOpenCollection, ::openWideCollection, { wideOpenCollection = null }, libraryViewModel::toggleSidebarPin,
                                playerViewModel::playTracks, libraryViewModel::toggleFavourite,
                                { navController.navigate(NeoRoute.SearchRoute) { launchSingleTop = true } },
                                { smartPlaylistMode = false; showCreatePlaylistDialog = true }, wideSource,
                                onCreateSmartPlaylist = { smartPlaylistMode = true; showCreatePlaylistDialog = true },
                                onImportFolder = { safImportLauncher.launch(arrayOf("audio/*")) },
                                onImportPlaylist = { m3uImportLauncher.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "text/plain", "*/*")) },
                                onCurate = libraryViewModel::curateMadeForYouByNeo,
                                onSyncArtists = libraryViewModel::syncArtistPortraitsNow,
                                artistProfiles = artists, isFetchingPhotos = isRadarSyncing,
                                libraryNotice = librarySyncSummary?.notice, isScanning = isScanning)
                        }

                        @Composable
                        fun RenderLibraryTabPage(tab: LibraryTab, modifier: Modifier = Modifier) {
                            Box(modifier = modifier.fillMaxSize()) {
                                if (wideLibraryShell) RenderWideContent(when(tab) {
                                    LibraryTab.ALBUMS -> WideLibrarySection.ALBUMS
                                    LibraryTab.ARTISTS -> WideLibrarySection.ARTISTS
                                    LibraryTab.PLAYLISTS -> WideLibrarySection.PLAYLISTS
                                    else -> WideLibrarySection.TRACKS
                                }, if (tab == LibraryTab.FAVOURITES) wideTracks.filter { it.isFavourite } else wideTracks)
                                else LibraryScreen(
                                    initialTab = tab,
                                    tracks = tracks,
                                    albums = albums,
                                    artists = artists,
                                    playlists = playlists,
                                    favourites = favourites,
                                    madeForYouMixes = madeForYouMixes,
                                    autoFixBatchState = autoFixBatchState,
                                    currentTrackId = currentTrack?.id,
                                    isScanning = isScanning,
                                    libraryNotice = librarySyncSummary?.notice,
                                    optionsState = browseOptions.getValue(tab),
                                    onSelectTab = onLibraryTabSelect,
                                    onScanDevice = { triggerAudioScanWithPermission() },
                                    onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                    onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                    onToggleFavourite = libraryViewModel::toggleFavourite,
                                    onPlayNext = playerViewModel::enqueueNext,
                                    onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                    onEditMetadata = {
                                        editingSheetInitialTab = 1
                                        libraryViewModel.clearSongCandidates()
                                        editingTrack = it
                                    },
                                    onEnrichTrack = {
                                        editingSheetInitialTab = 0
                                        libraryViewModel.clearSongCandidates()
                                        editingTrack = it
                                        libraryViewModel.requestEnrichmentDiff(it)
                                    },
                                    onEnrichBatch = libraryViewModel::enrichSelectedTracks,
                                    onAutoFixAllSongs = { libraryViewModel.autoFixAllSongs() },
                                    onCancelAutoFixAll = libraryViewModel::cancelAutoFixAll,
                                    onDeleteTracks = { ids, deleteFiles -> libraryViewModel.deleteTracks(ids, deleteFiles) },
                                    onTrashTracks = libraryViewModel::trashTracks,
                                    onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                    onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                    onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                    onCreatePlaylist = { smartPlaylistMode = false; showCreatePlaylistDialog = true },
                                    onCreateSmartPlaylist = { smartPlaylistMode = true; showCreatePlaylistDialog = true },
                                    onImportM3uPlaylist = {
                                        m3uImportLauncher.launch(
                                            arrayOf(
                                                "audio/x-mpegurl",
                                                "audio/mpegurl",
                                                "application/vnd.apple.mpegurl",
                                                "application/x-mpegurl",
                                                "text/plain",
                                                "*/*"
                                            )
                                        )
                                    },
                                    onCurateByNeo = libraryViewModel::curateMadeForYouByNeo,
                                    onSaveNeoMix = libraryViewModel::saveNeoMixAsPlaylist,
                                    onSyncArtistPortraits = libraryViewModel::syncArtistPortraitsNow,
                                    isFetchingPhotos = isRadarSyncing
                                )
                            }
                        }

                        @Composable fun RenderHomePage() {
                            if (wideDevice) {
                                TabletHomeScreen(tracks, recentTracks, favourites, heavyRotation, madeForYouMixes,
                                    albums.size, artists.size, unreadRadarCount,
                                    onAlerts = { showRadarDialog = true },
                                    onProfile = { navController.navigate(NeoRoute.ProfileRoute) { launchSingleTop = true } },
                                    onPlay = playerViewModel::playTracks,
                                    onImport = { safImportLauncher.launch(arrayOf("audio/*")) },
                                    onRecent = { navController.navigate(NeoRoute.RecentRoute) { launchSingleTop = true } },
                                    onFavourites = { navController.navigate(NeoRoute.FavouritesRoute) { launchSingleTop = true } })
                                return
                            }
                            HomeScreen(
                                tracks = if (wideDevice) hybridTracks else tracks,
                                albums = albums,
                                artists = artists,
                                playlists = playlists,
                                favourites = favourites,
                                recentTracks = recentTracks,
                                heavyRotation = heavyRotation,
                                history = history,
                                madeForYouMixes = madeForYouMixes,
                                isScanning = isScanning,
                                playbackState = playbackState,
                                onScanDevice = { triggerAudioScanWithPermission() },
                                onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                onTogglePlayPause = playerViewModel::togglePlayPause,
                                onNext = playerViewModel::skipNext,
                                onToggleLike = playerViewModel::toggleCurrentFavourite,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                onNavigateSongs = { navigateToDockTab(DockTab.SONGS) },
                                onNavigateAlbums = { navigateToDockTab(DockTab.ALBUMS) },
                                onNavigateArtists = { navigateToDockTab(DockTab.ARTISTS) },
                                onNavigatePlaylists = { navigateToDockTab(DockTab.PLAYLISTS) },
                                onNavigateFavourites = { navController.navigate(NeoRoute.FavouritesRoute) { launchSingleTop = true } },
                                onNavigateRecent = { navController.navigate(NeoRoute.RecentRoute) { launchSingleTop = true } },
                                onOpenStats = { navController.navigate(NeoRoute.StatsRoute) { launchSingleTop = true } },
                                wideLayout = wideDevice, showEditorialHeader = false,
                                onSaveNeoMix = libraryViewModel::saveNeoMixAsPlaylist,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onNotifications = { showRadarDialog = true }, unreadNotifications = unreadRadarCount
                            )
                        }

                        NavHost(
                            navController = navController,
                            startDestination = NeoRoute.HomeRoute
                        ) {
                            composable<NeoRoute.HomeRoute> {
                                BackHandler(enabled = libraryPage != 0 && !showNowPlaying && !showLyricsSheet && !drawerState.isOpen) {
                                    if (wideDevice) libraryPage = 0 else scope.launch { pagerState.animateScrollToPage(0) }
                                }
                                BackHandler(enabled = (wideOpenCollection != null || wideFolderMode) && !showNowPlaying && !showLyricsSheet) {
                                    if (wideOpenCollection != null) wideOpenCollection = null else wideFolderMode = false
                                }
                                if (wideLibraryShell) {
                                    if (wideSection == WideLibrarySection.HOME && wideOpenCollection == null) RenderHomePage()
                                    else RenderWideContent()
                                } else if (wideFolderMode) {
                                    RenderWideContent(WideLibrarySection.FOLDERS)
                                } else HorizontalPager(
                                    state = pagerState,
                                    beyondViewportPageCount = 1,
                                    modifier = Modifier.fillMaxSize()
                                ) { page ->
                                    when (pagerDockTabs[page]) {
                                        DockTab.HOME -> RenderHomePage()
                                        DockTab.ALBUMS -> RenderLibraryTabPage(LibraryTab.ALBUMS)
                                        DockTab.SONGS -> RenderLibraryTabPage(LibraryTab.SONGS)
                                        DockTab.PLAYLISTS -> RenderLibraryTabPage(LibraryTab.PLAYLISTS)
                                        DockTab.ARTISTS -> RenderLibraryTabPage(LibraryTab.ARTISTS)
                                        DockTab.SIDE -> RenderLibraryTabPage(LibraryTab.SONGS)
                                    }
                                }
                            }

                            composable<NeoRoute.LibraryOverviewRoute> {
                                LibraryOverviewScreen(overviewCollections, prefs.sidebarPins, wideDevice,
                                    libraryViewModel::toggleSidebarPin, ::openWideCollection, ::selectWideSection,
                                    { navController.navigate(NeoRoute.SettingsRoute) { launchSingleTop = true } },
                                    { triggerAudioScanWithPermission() }, { safImportLauncher.launch(arrayOf("audio/*")) })
                            }

                            composable<NeoRoute.SongsRoute> { RenderLibraryTabPage(LibraryTab.SONGS) }
                            composable<NeoRoute.AlbumsRoute> { RenderLibraryTabPage(LibraryTab.ALBUMS) }
                            composable<NeoRoute.ArtistsRoute> { RenderLibraryTabPage(LibraryTab.ARTISTS) }
                            composable<NeoRoute.PlaylistsRoute> { RenderLibraryTabPage(LibraryTab.PLAYLISTS) }

                            composable<NeoRoute.FavouritesRoute> {
                                var swipeAccum = 0f
                                RenderLibraryTabPage(
                                    tab = LibraryTab.FAVOURITES,
                                    modifier = Modifier.pointerInput(Unit) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                if (swipeAccum < -95f) onLibraryTabSelect(LibraryTab.RECENT)
                                                else if (swipeAccum > 95f) onLibraryTabSelect(LibraryTab.ARTISTS)
                                                swipeAccum = 0f
                                            },
                                            onDragCancel = { swipeAccum = 0f },
                                            onHorizontalDrag = { _, d -> swipeAccum += d }
                                        )
                                    }
                                )
                            }

                            composable<NeoRoute.RecentRoute> {
                                var swipeAccum = 0f
                                RenderLibraryTabPage(
                                    tab = LibraryTab.RECENT,
                                    modifier = Modifier.pointerInput(Unit) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                if (swipeAccum > 95f) onLibraryTabSelect(LibraryTab.FAVOURITES)
                                                swipeAccum = 0f
                                            },
                                            onDragCancel = { swipeAccum = 0f },
                                            onHorizontalDrag = { _, d -> swipeAccum += d }
                                        )
                                    }
                                )
                            }

                            composable<NeoRoute.SongCollectionRoute> { entry ->
                                val route = entry.toRoute<NeoRoute.SongCollectionRoute>()
                                val collectionIds by produceState<List<Long>?>(initialValue=null,route.snapshotId) {
                                    value = libraryViewModel.loadCollection(route.snapshotId) ?: emptyList()
                                }
                                val currentById = remember(tracks) { tracks.associateBy { it.id } }
                                val songs = remember(collectionIds,currentById) { collectionIds.orEmpty().mapNotNull { currentById[it] } }
                                CollectionDetailScreen(
                                    title = route.title, subtitle = if(collectionIds == null) "Loading local collection…" else if(songs.isEmpty()) "No accessible songs. The temporary collection may have expired; reopen it from your library." else "Local collection · ${songs.size} accessible song(s)",
                                    artworkUri = songs.firstOrNull()?.artworkUri, tracks = if (wideLibraryShell) songs.filter(wideSource::accepts) else songs,
                                    currentTrackId = currentTrack?.id,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = playerViewModel::playTracks,
                                    onShuffleAll = { playerViewModel.playTracks(it.shuffled(), 0) },
                                    onToggleFavourite = libraryViewModel::toggleFavourite,
                                    onPlayNext = playerViewModel::enqueueNext,
                                    onAppendTracks = { playerViewModel.enqueueBatch(it,false) },
                                    onDeleteCollectionTracks = { pendingSongFileIds=it },
                                    onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                    onEditMetadata = { editingSheetInitialTab = 1; editingTrack = it },
                                    onEnrichTrack = { editingSheetInitialTab = 0; editingTrack = it; libraryViewModel.requestEnrichmentDiff(it) },
                                    onDeleteTrack = { id -> pendingSongFileIds = listOf(id) }
                                )
                            }

                            composable<NeoRoute.AlbumDetailRoute> { entry ->
                                val route = entry.toRoute<NeoRoute.AlbumDetailRoute>()
                                val albumTracks by libraryViewModel.observeTracksForAlbum(route.albumTitle, route.artistName)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                CollectionDetailScreen(
                                    title = route.albumTitle,
                                    subtitle = route.artistName,
                                    artworkUri = albumTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                                    tracks = remember(albumTracks, wideLibraryShell, wideTracks, wideSource) {
                                        if (wideLibraryShell) (albumTracks.filter(wideSource::accepts) + wideTracks.filter { it.album == route.albumTitle && it.artist == route.artistName }).distinctBy { it.id }
                                        else albumTracks
                                    },
                                    currentTrackId = currentTrack?.id,
                                    onFixCollection = { ids, progress -> libraryViewModel.repairCollection(ids, null, progress) },
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { list, idx -> playerViewModel.playSource(list, idx, "Album · ${route.albumTitle}") },
                                    onShuffleAll = { list -> playerViewModel.playSource(list, 0, "Album · ${route.albumTitle}") },
                                    onToggleFavourite = libraryViewModel::toggleFavourite,
                                    onPlayNext = playerViewModel::enqueueNext,
                                    onAppendTracks = { playerViewModel.enqueueBatch(it,false) },
                                    onDeleteCollectionTracks = { pendingSongFileIds=it },
                                    onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                    onEditMetadata = { editingTrack = it },
                                    onEnrichTrack = {
                                        editingTrack = it
                                        libraryViewModel.requestEnrichmentDiff(it)
                                    },
                                    onDeleteTrack = { trackId -> shellTrackPendingDelete = tracks.firstOrNull { it.id == trackId } }
                                )
                            }

                            composable<NeoRoute.ArtistDetailRoute> { entry ->
                                val route = entry.toRoute<NeoRoute.ArtistDetailRoute>()
                                val artistTracks by libraryViewModel.observeTracksForArtist(route.artistName)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                val artistRadarReleases by libraryViewModel.observeRadarForArtist(route.artistName)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                val artistEntity = artists.firstOrNull { it.name == route.artistName }
                                val allowRemoteArtist = !wideLibraryShell || wideSource != LibrarySource.LOCAL
                                LaunchedEffect(route.artistName, allowRemoteArtist) {
                                    if (allowRemoteArtist) libraryViewModel.loadArtistProfileAndDiscography(route.artistName)
                                    else libraryViewModel.closeDiscographyRelease()
                                }
                                CollectionDetailScreen(
                                    title = route.artistName,
                                    subtitle = "Artist",
                                    artworkUri = artistEntity?.artworkUri,
                                    isCircularArtwork = true,
                                    allowRemoteArtistContent = allowRemoteArtist,
                                    tracks = remember(artistTracks, wideLibraryShell, wideTracks, wideSource) {
                                        if (wideLibraryShell) (artistTracks.filter(wideSource::accepts) + wideTracks.filter { it.artist == route.artistName }).distinctBy { it.id }
                                        else artistTracks
                                    },
                                    currentTrackId = currentTrack?.id,
                                    onFixCollection = { ids, progress -> libraryViewModel.repairCollection(ids, route.artistName, progress) },
                                    isArtistFollowed = artistEntity?.isFollowed ?: false,
                                    artistProfileDetails = artistProfileDetails?.takeIf { (!wideLibraryShell || wideSource != LibrarySource.LOCAL) &&
                                        it.artistName.equals(route.artistName, ignoreCase = true)
                                    },
                                    isLoadingArtistProfile = isLoadingArtistProfile,
                                    artistRadarReleases = if (wideLibraryShell && wideSource == LibrarySource.LOCAL) emptyList() else artistRadarReleases,
                                    selectedDiscographyRelease = selectedDiscographyRelease?.takeIf {
                                        it.artistName.equals(route.artistName, ignoreCase = true)
                                    },
                                    discographyReleaseTracks = if (wideLibraryShell && wideSource == LibrarySource.LOCAL) emptyList() else discographyReleaseTracks,
                                    isLoadingDiscographyTracks = isLoadingDiscographyTracks,
                                    isResolvingOnlineStream = isResolvingOnlineStream,
                                    artistOnlineResults = if (wideLibraryShell && wideSource == LibrarySource.LOCAL) emptyList() else artistOnlineResults,
                                    isSearchingArtistOnline = isSearchingArtistOnline,
                                    activeDownloads = activeDownloads,
                                    resolvingVideoId = resolvingVideoId,
                                    streamingErrors = streamingErrors,
                                    playbackError = playbackState.playbackError,
                                    onDismissPlaybackError = playerViewModel::clearPlaybackError,
                                    onRetryPlayback = playerViewModel::retryCurrentPlayback,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { list, idx -> playerViewModel.playSource(list, idx, "Artist · ${route.artistName}") },
                                    onShuffleAll = { list -> playerViewModel.playSource(list, 0, "Artist · ${route.artistName}") },
                                    onToggleFollowArtist = {
                                        libraryViewModel.toggleArtistFollow(route.artistName, artistEntity?.isFollowed ?: false)
                                    },
                                    onRefreshArtistProfile = {
                                        libraryViewModel.loadArtistProfileAndDiscography(route.artistName)
                                    },
                                    onOpenAlbumFromDiscography = { albTitle, artName ->
                                        navController.navigate(NeoRoute.AlbumDetailRoute(albTitle, artName))
                                    },
                                    onOpenDiscographyRelease = libraryViewModel::openDiscographyRelease,
                                    onCloseDiscographyRelease = libraryViewModel::closeDiscographyRelease,
                                    onPlayDiscographyTrack = { remoteTrack ->
                                        libraryViewModel.playDiscographyRemoteTrack(remoteTrack) { list, idx ->
                                            playerViewModel.playSource(list, idx, "Artist · ${route.artistName}")
                                        }
                                    },
                                    onPlayEntireDiscographyRelease = { releaseTracks ->
                                        libraryViewModel.playEntireDiscographyRelease(releaseTracks) { playable, idx ->
                                            playerViewModel.playTracks(playable, idx)
                                        }
                                    },
                                    onDownloadDiscographyTrack = libraryViewModel::downloadDiscographyTrackToLocalFiles,
                                    onDownloadEntireDiscographyRelease = libraryViewModel::downloadEntireDiscographyReleaseToLocalFiles,
                                    onSearchArtistOnline = { q ->
                                        libraryViewModel.searchArtistOnline(route.artistName, q)
                                    },
                                    onPlayOnlineItem = { onlineItem ->
                                        libraryViewModel.playOnlineTrack(onlineItem) { streamTrack ->
                                            playerViewModel.playTracks(listOf(streamTrack), 0)
                                        }
                                    },
                                    onDownloadOnlineItem = libraryViewModel::downloadOnlineTrack,
                                    onToggleFavourite = libraryViewModel::toggleFavourite,
                                    onPlayNext = playerViewModel::enqueueNext,
                                    onAppendTracks = { playerViewModel.enqueueBatch(it,false) },
                                    onDeleteCollectionTracks = { pendingSongFileIds=it },
                                    onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                    onEditMetadata = {
                                        editingSheetInitialTab = 1
                                        libraryViewModel.clearSongCandidates()
                                        editingTrack = it
                                    },
                                    onEnrichTrack = {
                                        editingSheetInitialTab = 0
                                        libraryViewModel.clearSongCandidates()
                                        editingTrack = it
                                        libraryViewModel.requestEnrichmentDiff(it)
                                    },
                                    onDeleteTrack = { trackId -> shellTrackPendingDelete = tracks.firstOrNull { it.id == trackId } }
                                )
                            }

                            composable<NeoRoute.PlaylistDetailRoute> { entry ->
                                val route = entry.toRoute<NeoRoute.PlaylistDetailRoute>()
                                val pl by libraryViewModel.observePlaylist(route.playlistId)
                                    .collectAsStateWithLifecycle(initialValue = null)
                                val plTracks by libraryViewModel.observeTracksForPlaylist(route.playlistId)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                CollectionDetailScreen(
                                    title = pl?.name ?: "Playlist",
                                    subtitle = pl?.moodCategory?.takeIf { it.isNotBlank() } ?: "Playlist",
                                    artworkUri = pl?.artworkUri,
                                    tracks = remember(plTracks, wideLibraryShell, wideSource) { if (wideLibraryShell) plTracks.filter(wideSource::accepts) else plTracks },
                                    currentTrackId = currentTrack?.id,
                                    playlist = pl,
                                    onBack = { navController.popBackStack() },
                                    onPlayAll = { list, idx -> playerViewModel.playPlaylist(list, idx, route.playlistId, pl?.name ?: "Playlist") },
                                    onShuffleAll = { list -> playerViewModel.playPlaylist(list, 0, route.playlistId, pl?.name ?: "Playlist") },
                                    onRenamePlaylist = { name, art ->
                                        pl?.let { libraryViewModel.renamePlaylist(it, name, art) }
                                    },
                                    onDeletePlaylist = {
                                        pl?.let { libraryViewModel.deletePlaylist(it) }
                                        navController.popBackStack()
                                    },
                                    onRemoveFromPlaylist = { trackId ->
                                        libraryViewModel.removeTrackFromPlaylist(route.playlistId, trackId)
                                    },
                                    onToggleFavourite = libraryViewModel::toggleFavourite,
                                    onPlayNext = playerViewModel::enqueueNext,
                                    onAppendTracks = { playerViewModel.enqueueBatch(it,false) },
                                    onDeleteCollectionTracks = { pendingSongFileIds=it },
                                    onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                    onEditMetadata = { editingTrack = it },
                                    onEnrichTrack = {
                                        editingTrack = it
                                        libraryViewModel.requestEnrichmentDiff(it)
                                    },
                                    onDeleteTrack = { trackId -> shellTrackPendingDelete = tracks.firstOrNull { it.id == trackId } }
                                )
                            }

                            composable<NeoRoute.DiscoverRoute> {
                                DiscoverScreen(
                                    artists = artists,
                                    tracks = tracks,
                                    radarItems = radarItems,
                                    selectedRegion = prefs.radarRegion,
                                    isSyncing = isRadarSyncing,
                                    onSelectRegion = libraryViewModel::setRadarRegion,
                                    onSyncRadar = libraryViewModel::syncMusicRadar,
                                    onToggleFollowArtist = libraryViewModel::toggleArtistFollow,
                                    onPlaySmartMix = { list -> playerViewModel.playTracks(list, 0) },
                                    onMarkRadarRead = libraryViewModel::markRadarItemRead,
                                    onPlayRadarPreview = { item ->
                                        libraryViewModel.playRadarPreview(item) { preview ->
                                            playerViewModel.playTracks(listOf(preview), 0)
                                        }
                                    },
                                    onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) }
                                )
                            }

                            composable<NeoRoute.SearchRoute> {
                                // Search owns its safe drawing/IME insets; the shell's padding has
                                // already covered navigation bars and any selection toolbar.
                                Box(Modifier.fillMaxSize().consumeWindowInsets(innerPadding)) {
                                SearchScreen(
                                    initialQuery = searchSeed,
                                    tracks = tracks,
                                    albums = albums,
                                    artists = artists,
                                    playlists = playlists,
                                    recentSearches = prefs.recentSearches,
                                    currentTrackId = currentTrack?.id,
                                    onlineResults = onlineSearchResults,
                                    isSearchingOnline = isSearchingOnline,
                                    activeDownloads = activeDownloads,
                                    resolvingVideoId = resolvingVideoId,
                                    isResolvingStream = isResolvingOnlineStream,
                                    streamingErrors = streamingErrors,
                                    playbackError = playbackState.playbackError,
                                    onDismissPlaybackError = playerViewModel::clearPlaybackError,
                                    onRetryPlayback = playerViewModel::retryCurrentPlayback,
                                    onBack = { navController.popBackStack() },
                                    onRecordSearch = libraryViewModel::addRecentSearch,
                                    onClearHistory = libraryViewModel::clearRecentSearches,
                                    onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                    onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                    onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                    onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                    onToggleFavourite = libraryViewModel::toggleFavourite,
                                    onPlayNext = playerViewModel::enqueueNext,
                                    onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                    onEditMetadata = {
                                        editingSheetInitialTab = 1
                                        libraryViewModel.clearSongCandidates()
                                        editingTrack = it
                                    },
                                    onEnrichTrack = {
                                        editingSheetInitialTab = 0
                                        libraryViewModel.clearSongCandidates()
                                        editingTrack = it
                                        libraryViewModel.requestEnrichmentDiff(it)
                                    },
                                    onDeleteTrack = { trackId -> shellTrackPendingDelete = tracks.firstOrNull { it.id == trackId } },
                                    onOpenGenre = { genre ->
                                        // A genre tile is simply a search for that genre: it fills
                                        // this field and shows the same results as typing would.
                                        searchSeed = genre
                                    },
                                    onImportFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                    onOpenDownloads = {
                                        navController.navigate(NeoRoute.DownloadsRoute) { launchSingleTop = true }
                                    },
                                    onOpenPlayer = { showNowPlaying = true },
                                    onSearchOnline = libraryViewModel::searchOnline,
                                    onPlayOnlineItem = { onlineItem ->
                                        libraryViewModel.playOnlineTrack(onlineItem) { streamTrack ->
                                            playerViewModel.playTracks(listOf(streamTrack), 0)
                                        }
                                    },
                                    onDownloadOnlineItem = libraryViewModel::downloadOnlineTrack
                                )
                                }
                            }

                            composable<NeoRoute.DownloadsRoute> {
                                androidx.compose.runtime.LaunchedEffect(Unit) {
                                    libraryViewModel.refreshStorageSummary()
                                }
                                DownloadManagerScreen(
                                    entries = downloadEntries,
                                    storage = storageSummary,
                                    onBack = { navController.popBackStack() },
                                    onPause = { id -> libraryViewModel.pauseDownload(id) },
                                    onResume = { id -> libraryViewModel.resumeDownload(id) },
                                    onCancel = { id -> libraryViewModel.cancelDownload(id) },
                                    onRetry = { id -> libraryViewModel.retryDownload(id) },
                                    onRemove = { id, deleteFile ->
                                        libraryViewModel.removeDownloadFromHistory(id, deleteFile)
                                    },
                                    onClearFinished = { libraryViewModel.clearFinishedDownloads() },
                                    onPlayDownloaded = { id ->
                                        downloadEntries.firstOrNull { it.id == id && it.trackId > 0L }
                                            ?.let { entry ->
                                                tracks.firstOrNull { it.id == entry.trackId }?.let { tr ->
                                                    playerViewModel.playTracks(listOf(tr), 0)
                                                }
                                            }
                                    }
                                )
                            }

                            composable<NeoRoute.StatsRoute> {
                                ReplayScreen(
                                    history = history,
                                    playEvents = replayEvents,
                                    onSaveReplayPlaylist = libraryViewModel::saveReplayPlaylist,
                                    allTracks = tracks,
                                    onPauseLibrary = playerViewModel::pauseForReplay,
                                    artistArtwork = remember(artists) { artists.associate { it.name to it.artworkUri } },
                                    onBack = { navController.popBackStack() },
                                    onClearHistory = libraryViewModel::clearHistory,
                                    onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) }
                                )
                            }

                            composable<NeoRoute.ProfileRoute> {
                                ListenerProfileScreen(
                                    tracks = tracks, playlists = playlists, history = history,
                                    playback = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onOpenPlayer = { showNowPlaying = true },
                                    onOpenStats = { navController.navigate(NeoRoute.StatsRoute) { launchSingleTop = true } },
                                    onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                    onOpenPlaylists = { navController.navigate(NeoRoute.PlaylistsRoute) { launchSingleTop = true } },
                                    onPlayTrack = { playerViewModel.playTracks(listOf(it), 0) }
                                )
                            }

                            composable<NeoRoute.SettingsRoute> {
                                SettingsScreen(
                                    libraryCount = tracks.size,
                                    topArtist = remember(tracks) { tracks.filter { it.playCount > 0 }.groupBy { it.artist }.maxByOrNull { (_, songs) -> songs.sumOf { it.playCount.toLong() } }?.key }, playlistCount = playlists.size,
                                    preferences = prefs,
                                    activeAudioOutput = playbackState.activeAudioOutput,
                                    isEnriching = isEnriching,
                                    onBack = { navController.popBackStack() },
                                    onOpenPersonalization = { navController.navigate(NeoRoute.PersonalizationRoute) },
                                    onOpenEqualizer = { showEqualizerSheet = true },
                                    onSetThemeMode = libraryViewModel::setThemeMode,
                                    onSetReducedMotion = libraryViewModel::setReducedMotion,
                                    onSetAutoPauseBt = libraryViewModel::setAutoPauseBluetooth,
                                    onSetBroadcastBtArt = libraryViewModel::setBroadcastBluetoothArt,
                                    onSetLivePill = libraryViewModel::setLiveNotificationPill,
                                    onSetBottomPill = libraryViewModel::setBottomMediaPill,
                                    onSetResumeOnLaunch = libraryViewModel::setResumeOnLaunch,
                                    onSetVolumeNormalization = libraryViewModel::setVolumeNormalization,
                                    onSetShowRemainingTime = libraryViewModel::setShowRemainingTime,
                                    onScanMusic = { triggerAudioScanWithPermission() },
                                    removedCount = excludedSongs.size,
                                    onRestoreRemoved = { showRestoreRemovedConfirmation = true },
                                    pendingFileCount = pendingFileOperations.size,
                                    onContinueFileOperation = libraryViewModel::continueFileOperation,
                                    onCancelFileOperation = libraryViewModel::cancelFileOperation,
                                    onClearCache = libraryViewModel::clearCache,
                                    onExportJson = libraryViewModel::exportMetadataJson,
                                    onResetHistory = libraryViewModel::clearHistory,
                                    onClearLibrary = libraryViewModel::clearAllLibraryData,
                                    onSetAutoEnrich = libraryViewModel::setAutoEnrichOnImport,
                                    onAutoEnrichMissing = libraryViewModel::autoEnrichMissing,
                                    onSyncRadar = libraryViewModel::syncMusicRadar,
                                    onSetRadarTrending = libraryViewModel::setRadarTrendingAlerts,
                                    onSetRadarReleases = libraryViewModel::setRadarReleaseAlerts,
                                    onSetRadarDeviceNotifs = libraryViewModel::setRadarDeviceNotifications,
                                    onSelectRadarRegion = libraryViewModel::setRadarRegion,
                                    onSetHaptics = libraryViewModel::setHapticFeedback,
                                    onSetKeepAwake = libraryViewModel::setKeepScreenAwake,
                                    onOpenDownloads = {
                                        navController.navigate(NeoRoute.DownloadsRoute) { launchSingleTop = true }
                                    },
                                )
                            }

                            composable<NeoRoute.PersonalizationRoute> {
                                PersonalizationStudioScreen(
                                    preferences = prefs,
                                    onBack = { navController.popBackStack() },
                                    onReset = libraryViewModel::resetThemeDefaults,
                                    onSelectPalette = libraryViewModel::setPalette,
                                    onSaveCustomPalette = libraryViewModel::setCustomPalette,
                                    onSetNowPlayingArtBg = libraryViewModel::setNowPlayingArtBackground,
                                    onSetBottomPill = libraryViewModel::setBottomMediaPill,
                                    onSetBackgroundStyle = libraryViewModel::setBackgroundStyle,
                                    onSetCustomBackgroundUri = libraryViewModel::setCustomBackgroundUri,
                                    onSetGlassStyle = libraryViewModel::setGlassStyle,
                                    onSetGlassPhaserMode = libraryViewModel::setGlassPhaserMode,
                                    onSetGlassBlur = libraryViewModel::setGlassBlur,
                                    onSetCornerStyle = libraryViewModel::setCornerStyle,
                                    onSetArtworkMode = libraryViewModel::setArtworkMode,
                                    onSetScrubberStyle = libraryViewModel::setScrubberStyle,
                                    onSetFontPreset = libraryViewModel::setFontPreset
                                )
                            }
                        }
                    }
                    }
                }

                // Unified Centered Floating Bottom Dock. Whether it shows is decided once, above
                // (`pillIsOnScreen`), and the content beneath reserves its measured height - so the
                // pill can no longer end up on top of a list or a form.
                if (pillIsOnScreen) {
                    if (wideDevice) {
                        if (prefs.bottomMediaPill && currentTrack != null) WideMiniPlayer(
                            playbackState, playerViewModel::togglePlayPause, playerViewModel::skipPrevious, playerViewModel::skipNext,
                            playerViewModel::toggleShuffle, playerViewModel::cycleRepeat,
                            onLyrics = { lyricsViewMode = true; showNowPlaying = true },
                            onQueue = { showQueueSheet = true }, onEqualizer = { showEqualizerSheet = true },
                            onMore = { showTrackOptionsModal = true }, onSeek = playerViewModel::seekTo,
                            onExpand = { showNowPlaying = true },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 270.dp)
                                .onSizeChanged { dockHeightPx = it.height })
                    } else {
                    com.neoplayer.app.ui.components.DockBottomFade(Modifier.align(Alignment.BottomCenter))
                    UnifiedFloatingBottomDock(
                        editorial = true,
                        onRadio = { navController.navigate(NeoRoute.DiscoverRoute) { launchSingleTop = true } },
                        onLibrary = { navController.navigate(NeoRoute.LibraryOverviewRoute) { launchSingleTop = true } },
                        radioSelected = currentRouteName.contains("DiscoverRoute"),
                        onStats = { navController.navigate(NeoRoute.StatsRoute) { launchSingleTop = true } },
                        statsSelected = currentRouteName.contains("StatsRoute"),
                        librarySelected = !currentRouteName.contains("DiscoverRoute") && !currentRouteName.contains("StatsRoute") &&
                            (currentRouteName.contains("LibraryOverviewRoute") || wideFolderMode ||
                            currentRouteName.contains("SongCollectionRoute") || currentRouteName.contains("FavouritesRoute") ||
                            currentRouteName.contains("RecentRoute") || selectedDockTab != DockTab.HOME),
                        onSearch = { navController.navigate(NeoRoute.SearchRoute) { launchSingleTop = true } },
                        playbackState = playbackState,
                        showMiniPlayer = prefs.bottomMediaPill,
                        selectedTab = selectedDockTab,
                        isDrawerOpen = drawerState.isOpen,
                        onSelectTab = ::navigateToDockTab,
                        onOpenDrawer = {
                            scope.launch {
                                if (drawerState.isOpen) drawerState.close() else drawerState.open()
                            }
                        },
                        onOpenNowPlaying = { showNowPlaying = true },
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::skipPrevious,
                        onNext = playerViewModel::skipNext,
                        onToggleLike = playerViewModel::toggleCurrentFavourite,
                        onCycleRepeat = playerViewModel::cycleRepeat,
                        onOpenQueue = { showQueueSheet = true },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .onSizeChanged { dockHeightPx = it.height }
                    )
                    }
                }

                if(selectionDockVisible) {
                    val rows=selectedSongRows()
                    com.neoplayer.app.ui.components.SongSelectionDock(rows.isNotEmpty(),rows.isNotEmpty() && rows.all { it.isFavourite },
                        onNext={playerViewModel.enqueueBatch(rows,true);songSelection=SongSelection()},
                        onPlaylist={pendingPlaylistTrackIds=rows.map { it.id }},
                        onFavourite={libraryViewModel.setSongsFavourite(rows.map { it.id },!rows.all { it.isFavourite })},
                        onDelete={pendingSongFileIds=rows.map { it.id }},onMore={selectionMore=true},
                        modifier=Modifier.align(Alignment.BottomCenter).onSizeChanged { dockHeightPx=it.height })
                }
                if(selectionMore && songSelection.active) {
                    val rows=selectedSongRows()
                    val actions=buildList {
                        add(SongSheetAction("play","Play Now") { playerViewModel.playTracks(rows,0);songSelection=SongSelection() })
                        add(SongSheetAction("queue","Add to Queue") { playerViewModel.enqueueBatch(rows,false);songSelection=SongSelection() })
                        add(SongSheetAction("playback","Sleep Timer & Speed…") { showTrackOptionsModal=true })
                        if(rows.size==1) {
                            val song=rows.single()
                            add(SongSheetAction("artist","Go to Artist") { songSelection=SongSelection();navController.navigate(NeoRoute.ArtistDetailRoute(song.artist)) })
                            add(SongSheetAction("album","Go to Album") { songSelection=SongSelection();navController.navigate(NeoRoute.AlbumDetailRoute(song.album,song.artist)) })
                            add(SongSheetAction("edit","Edit Tags & Artwork…") { editingSheetInitialTab=1;libraryViewModel.clearSongCandidates();editingTrack=song })
                            add(SongSheetAction("lyrics_share","Share Lyrics…") { lyricShareRequest=song.id to 0 })
                            add(SongSheetAction("fix","Auto-Fix Tags") { editingSheetInitialTab=0;libraryViewModel.clearSongCandidates();editingTrack=song;libraryViewModel.requestEnrichmentDiff(song) })
                        }
                        add(SongSheetAction("share","Share Audio File…") { libraryViewModel.shareSongs(rows.map { it.id }) })
                        songSelection.playlistId?.let { pid -> add(SongSheetAction("playlist_remove","Remove from this playlist") { pendingPlaylistRemoval=pid to rows.map { it.id } }) }
                        add(SongSheetAction("remove","Remove from Neo") { pendingLibraryRemovalIds=rows.map { it.id } })
                    }
                    com.neoplayer.app.ui.components.EssentialSongOptionsSheet(rows,actions) { selectionMore=false }
                }

                songContext?.let { request ->
                    val song = tracks.firstOrNull { it.id == request.trackId }
                    val actions = if (song == null) emptyList() else buildList {
                        add(SongSheetAction("play", "Play now") { playerViewModel.playTracks(listOf(song), 0) })
                        add(SongSheetAction("next", "Play next") { playerViewModel.enqueueNext(song) })
                        add(SongSheetAction("queue", "Add to queue") { playerViewModel.enqueueEnd(song) })
                        add(SongSheetAction("playlist", "Add to playlist") { pendingPlaylistTrackIds = listOf(song.id) })
                        add(SongSheetAction("radio", "Start song radio · adaptive offline") {
                            playerViewModel.startRadio("song",song.id.toString())
                        })
                        add(SongSheetAction("why_neo", "Why Neo recommends this · offline") {
                            scope.launch { snackbarHostState.showSnackbar(libraryViewModel.explainSong(song.id)) }
                        })
                        add(SongSheetAction("artist_radio", "Start artist radio · offline") {
                            playerViewModel.startRadio("artist",song.artist)
                        })
                        add(SongSheetAction("album_radio", "Start album radio · offline") {
                            playerViewModel.startRadio("album","${song.artist}\u001f${song.album}")
                        })
                        add(SongSheetAction("artist", "Go to artist") {
                            showNowPlaying = false; navController.navigate(NeoRoute.ArtistDetailRoute(song.artist))
                        })
                        add(SongSheetAction("album", "Go to album") {
                            showNowPlaying = false; navController.navigate(NeoRoute.AlbumDetailRoute(song.album, song.artist))
                        })
                        add(SongSheetAction("edit", "Edit tags & artwork") {
                            editingSheetInitialTab = 1; libraryViewModel.clearSongCandidates(); editingTrack = song
                        })
                        add(SongSheetAction("fix", "Auto-fix tags") {
                            editingSheetInitialTab = 0; libraryViewModel.clearSongCandidates(); editingTrack = song
                            libraryViewModel.requestEnrichmentDiff(song)
                        })
                        add(SongSheetAction("favourite", if (song.isFavourite) "Remove from favourites" else "Add to favourites") {
                            libraryViewModel.toggleFavourite(song.id, song.isFavourite)
                        })
                        add(SongSheetAction("lyrics_share", "Share Lyrics…") { lyricShareRequest=song.id to 0 })
                        add(SongSheetAction("share", "Share audio file") { libraryViewModel.shareSongs(listOf(song.id)) })
                        add(SongSheetAction("select", "Select songs") {
                            showNowPlaying = false
                            songHost.begin(song.id, request.sourceIds, request.playlistId, request.sourceKey)
                        })
                        if (request.sourceIds.distinct().size > 1) add(SongSheetAction("select_all", "Select all ${request.sourceIds.distinct().size} songs in this collection") {
                            showNowPlaying = false
                            songSelection = songSelection.begin(request.sourceIds, song.id, request.playlistId, request.sourceKey).all()
                        })
                        request.playlistId?.let { pid -> add(SongSheetAction("playlist_remove", "Remove from this playlist") {
                            pendingPlaylistRemoval = pid to listOf(song.id)
                        }) }
                        add(SongSheetAction("remove", "Remove from Neo…") { pendingLibraryRemovalIds = listOf(song.id) })
                        add(SongSheetAction("delete", "Delete from device…", destructive = true) { pendingSongFileIds = listOf(song.id) })
                        if (request.sourceKey == "now_playing") {
                            val waveform = prefs.scrubberStyle == com.neoplayer.app.ui.theme.ScrubberStyle.WAVEFORM
                            add(SongSheetAction("scrubber_style", if (waveform) "Use Classic Linear Bar" else "Use Dynamic Waveform") {
                                libraryViewModel.setScrubberStyle(if (waveform) com.neoplayer.app.ui.theme.ScrubberStyle.CLASSIC
                                    else com.neoplayer.app.ui.theme.ScrubberStyle.WAVEFORM)
                            })
                        }
                        add(SongSheetAction("playback", "Current playback settings & sleep timer") { showTrackOptionsModal = true })
                    }
                    SongActionSheet(song, actions, onDismiss = { songContext = null },essentialOnly=true)
                }
                pendingLibraryRemovalIds?.let { ids ->
                    AlertDialog(onDismissRequest={pendingLibraryRemovalIds=null},title={Text("Remove ${ids.size} song(s) from Neo?")},
                        text={Text("Audio files, playlist links and listening history are kept. You can restore hidden songs in Settings.")},
                        confirmButton={TextButton(onClick={libraryViewModel.deleteTracks(ids,false);pendingLibraryRemovalIds=null;songSelection=SongSelection()}) { Text("Remove from Neo") }},
                        dismissButton={TextButton(onClick={pendingLibraryRemovalIds=null}) { Text("Cancel") }})
                }
                pendingSongFileIds?.let { ids ->
                    FileOperationDialog(ids.size, ids.mapNotNull { id -> tracks.firstOrNull { it.id == id }?.title },
                        onRemove = { libraryViewModel.deleteTracks(ids, false); pendingSongFileIds = null; songSelection = SongSelection() },
                        onDelete = { libraryViewModel.deleteTracks(ids, true); pendingSongFileIds = null; songSelection = SongSelection() },
                        onTrash = if (ids.any { id -> tracks.any { it.id == id && it.contentUri.startsWith("content://media/") } }) ({
                            libraryViewModel.trashTracks(ids); pendingSongFileIds = null; songSelection = SongSelection()
                        }) else null,
                        onDismiss = { pendingSongFileIds = null })
                }
                pendingPlaylistRemoval?.let { (pid, ids) ->
                    AlertDialog(onDismissRequest = { pendingPlaylistRemoval = null },
                        title = { Text("Remove ${ids.size} song(s) from this playlist?") },
                        text = { Text("Only playlist membership changes. Audio files and the Neo library are untouched.") },
                        confirmButton = { TextButton(onClick = {
                            pendingPlaylistRemoval = null; libraryViewModel.removeTracksFromPlaylist(pid, ids); songSelection = SongSelection()
                        }) { Text("Remove from playlist") } },
                        dismissButton = { TextButton(onClick = { pendingPlaylistRemoval = null }) { Text("Cancel") } })
                }

                shellTrackPendingDelete?.let { pending ->
                    com.neoplayer.app.ui.components.FileOperationDialog(
                        count = 1, titles = listOf(pending.title),
                        onRemove = { libraryViewModel.deleteTracks(listOf(pending.id), false); shellTrackPendingDelete = null },
                        onDelete = { libraryViewModel.deleteTracks(listOf(pending.id), true); shellTrackPendingDelete = null },
                        onTrash = if (pending.contentUri.startsWith("content://media/")) ({
                            libraryViewModel.trashTracks(listOf(pending.id)); shellTrackPendingDelete = null
                        }) else null,
                        onDismiss = { shellTrackPendingDelete = null }
                    )
                }
                if (showRestoreRemovedConfirmation) AlertDialog(
                    onDismissRequest = { showRestoreRemovedConfirmation = false },
                    title = { Text("Restore ${excludedSongs.size} removed song(s)?") },
                    text = { Text("Unhide songs removed from Neo. This does not recover deleted files or empty the device trash. Only accessible files will be playable.") },
                    confirmButton = { TextButton(onClick = {
                        showRestoreRemovedConfirmation = false
                        libraryViewModel.restoreRemovedTracks()
                    }) { Text("Restore removed songs") } },
                    dismissButton = { TextButton(onClick = { showRestoreRemovedConfirmation = false }) { Text("Cancel") } }
                )

                // Only ambient extends behind the status bar; foreground consumes safe drawing insets inside the player.
                AnimatedVisibility(
                    visible = showNowPlaying,
                    enter = slideInVertically(spring()) { it } + fadeIn(),
                    exit = slideOutVertically(spring()) { it } + fadeOut()
                ) {
                    NowPlayingPanel {
                    NowPlayingScreen(
                        playbackState = playbackState,
                        lyricsMode = lyricsViewMode,
                        lyrics = lyrics,
                        isFetchingLyrics = isFetchingLyrics || isReadingFileLyrics,
                        onFetchLyrics = playerViewModel::fetchLyricsForCurrentTrack,
                        onManageLyrics = { showLyricsSheet = true },
                        showRemainingTime = prefs.showRemainingTime,
                        artworkMode = prefs.artworkMode,
                        onToggleArtworkMode = {
                            val next = if (prefs.artworkMode == ArtworkMode.ALBUM_COVER) {
                                ArtworkMode.SPINNING_VINYL
                            } else {
                                ArtworkMode.ALBUM_COVER
                            }
                            libraryViewModel.setArtworkMode(next)
                        },
                        onDismiss = { showNowPlaying = false; lyricsViewMode = false },
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::skipPrevious,
                        onNext = playerViewModel::skipNext,
                        onSeekTo = playerViewModel::seekTo,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeat,
                        onToggleLike = playerViewModel::toggleCurrentFavourite,
                        onVolumeChange = playerViewModel::setMediaVolumeRatio,
                        onOpenLyrics = { lyricsViewMode = !lyricsViewMode },
                        onOpenEqualizer = { showEqualizerSheet = true },
                        onOpenQueue = { showQueueSheet = true },
                        glassQuickActions = currentTrack?.takeIf { it.id>0 }?.let { song -> listOf(
                            com.neoplayer.app.ui.components.GlassMenuAction("Add",com.neoplayer.app.ui.components.NeoActionIcons.Playlist) { pendingPlaylistTrackIds=listOf(song.id) },
                            com.neoplayer.app.ui.components.GlassMenuAction("Favorite",if(song.isFavourite) com.neoplayer.app.ui.components.NeoActionIcons.StarFilled else com.neoplayer.app.ui.components.NeoActionIcons.Star) { playerViewModel.toggleCurrentFavourite() },
                            com.neoplayer.app.ui.components.GlassMenuAction("Share",com.neoplayer.app.ui.components.NeoActionIcons.Share) { libraryViewModel.shareSongs(listOf(song.id)) }
                        ) }.orEmpty(),
                        glassMenuActions = currentTrack?.takeIf { it.id>0 }?.let { song -> listOf(
                            com.neoplayer.app.ui.components.GlassMenuAction("Add to Playlist",com.neoplayer.app.ui.components.NeoActionIcons.Playlist) { pendingPlaylistTrackIds=listOf(song.id) },
                            com.neoplayer.app.ui.components.GlassMenuAction("Play Next",com.neoplayer.app.ui.components.NeoActionIcons.PlayNext) { playerViewModel.enqueueNext(song) },
                            com.neoplayer.app.ui.components.GlassMenuAction("Play After",com.neoplayer.app.ui.components.NeoActionIcons.Queue) { playerViewModel.enqueueEnd(song) },
                            com.neoplayer.app.ui.components.GlassMenuAction("Edit Tags",com.neoplayer.app.ui.components.NeoActionIcons.Edit) { editingTrack=song },
                            com.neoplayer.app.ui.components.GlassMenuAction("Delete",com.neoplayer.app.ui.components.NeoActionIcons.Trash,true) { pendingSongFileIds=listOf(song.id) }
                        ) }.orEmpty(),
                        onOpenTrackOptions = {
                            val active = currentTrack
                            if (active != null && active.id > 0) songContext = SongActionContext(active.id, tracks.map { it.id }, sourceKey = "now_playing")
                            else showTrackOptionsModal = true
                        },
                        onAutoFix = {
                            val fixTarget = currentTrack ?: return@NowPlayingScreen
                            libraryViewModel.autoFixTrack(
                                track = fixTarget,
                                onUpdated = { playerViewModel.refreshCurrentTrackMetadata() },
                                // No confident match: open the manual picker rather than leaving
                                // the tap looking like it did nothing.
                                onNeedsSearch = { editingTrack = fixTarget }
                            )
                        },
                        onOpenFixSheet = { showFixOptionsSheet = true },
                        isAutoFixing = isAutoFixingTrack,
                        canUndoFix = currentTrack?.let { libraryViewModel.hasUndoSnapshot(it.id) } == true,
                        onOpenEditMetadata = { editingTrack = it },
                        onOpenAudioOutput = {
                            playerViewModel.refreshAudioOutputName()
                            showAudioOutputDialog = true
                        }
                    )
                    }
                }

                // Optional Lyrics Studio (search/import/edit); the pill itself morphs Now Playing.
                AnimatedVisibility(
                    visible = showLyricsSheet,
                    enter = slideInVertically(spring()) { it } + fadeIn(),
                    exit = slideOutVertically(spring()) { it } + fadeOut()
                ) {
                    LyricsSheet(
                        track = currentTrack,
                        playbackState = playbackState,
                        showRemainingTime = prefs.showRemainingTime,
                        lyrics = lyrics,
                        parsedLines = parsedLrc,
                        positionMs = playbackState.positionMs,
                        isFetching = isFetchingLyrics,
                        searchResults = lrcSearchResults,
                        onDismiss = { showLyricsSheet = false },
                        onSeekTo = playerViewModel::seekTo,
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::skipPrevious,
                        onNext = playerViewModel::skipNext,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeat,
                        onToggleLike = playerViewModel::toggleCurrentFavourite,
                        onOpenEqualizer = { showEqualizerSheet = true },
                        onOpenQueue = { showQueueSheet = true },
                        onOpenTrackOptions = {
                            val active = currentTrack
                            if (active != null && active.id > 0) songContext = SongActionContext(active.id, tracks.map { it.id }, sourceKey = "now_playing")
                            else showTrackOptionsModal = true
                        },
                        onAutoFetchLrcLib = playerViewModel::fetchLyricsForCurrentTrack,
                        onSearchLrcLib = playerViewModel::searchLrcLib,
                        onApplyCandidate = playerViewModel::applyLrcCandidate,
                        onSaveManualLyrics = playerViewModel::saveManualLyrics,
                        onReloadEmbeddedLyrics = playerViewModel::reloadLyricsFromFile,
                        isReadingFile = isReadingFileLyrics,
                        fileLyricsNotice = fileLyricsNotice
                    )
                }

                // Track & Playback Options Chameleon Glass Modal
                if (showTrackOptionsModal) {
                    val artistFollowed = artists.firstOrNull {
                        it.name.equals(currentTrack?.artist, ignoreCase = true)
                    }?.isFollowed ?: false

                    TrackOptionsModal(
                        playbackState = playbackState,
                        playlists = playlists,
                        isArtistFollowed = artistFollowed,
                        crossfadeSeconds = prefs.crossfadeSeconds,
                        nowPlayingArtBackground = prefs.nowPlayingArtBackground,
                        artworkMode = prefs.artworkMode,
                        onSetScrubberStyle = libraryViewModel::setScrubberStyle,
                        onDismiss = { showTrackOptionsModal = false },
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeat,
                        onToggleLike = playerViewModel::toggleCurrentFavourite,
                        onToggleFollowArtist = {
                            currentTrack?.let { tr ->
                                libraryViewModel.toggleArtistFollow(tr.artist, artistFollowed)
                            }
                        },
                        onPlayNext = { tr ->
                            playerViewModel.enqueueNext(tr)
                            scope.launch { snackbarHostState.showSnackbar("Queued to play next") }
                        },
                        onAddToQueue = { tr ->
                            playerViewModel.enqueueEnd(tr)
                            scope.launch { snackbarHostState.showSnackbar("Added to end of queue") }
                        },
                        onFetchLyrics = {
                            playerViewModel.fetchLyricsForCurrentTrack()
                            showTrackOptionsModal = false
                            lyricsViewMode = true
                            showNowPlaying = true
                        },
                        onSelectSpeed = playerViewModel::setPlaybackSpeed,
                        onSetCrossfadeSeconds = playerViewModel::setCrossfadeSeconds,
                        onSelectSleepTimer = playerViewModel::setSleepTimer,
                        onAddTrackToPlaylist = { playlistId, trackId ->
                            libraryViewModel.addTracksToPlaylist(playlistId, listOf(trackId))
                        },
                        onCreatePlaylistForTrack = { trackId ->
                            smartPlaylistMode = false
                            pendingPlaylistTrackIds = listOf(trackId)
                            showCreatePlaylistDialog = true
                        },
                        onSetNowPlayingArtBg = libraryViewModel::setNowPlayingArtBackground,
                        onToggleArtworkMode = {
                            val next = if (prefs.artworkMode == ArtworkMode.ALBUM_COVER) {
                                ArtworkMode.SPINNING_VINYL
                            } else {
                                ArtworkMode.ALBUM_COVER
                            }
                            libraryViewModel.setArtworkMode(next)
                        },
                        onOpenAudioOutput = {
                            playerViewModel.refreshAudioOutputName()
                            showAudioOutputDialog = true
                        },
                        onAutoFixTags = { tr ->
                            editingSheetInitialTab = 0
                            libraryViewModel.clearSongCandidates()
                            editingTrack = tr
                            libraryViewModel.requestEnrichmentDiff(tr)
                        },
                        onEditTrackInfo = { tr ->
                            editingSheetInitialTab = 1
                            libraryViewModel.clearSongCandidates()
                            editingTrack = tr
                        }
                    )
                }

                if (showFixOptionsSheet) {
                    FixOptionsSheet(
                        track = currentTrack,
                        canUndo = currentTrack?.let { libraryViewModel.hasUndoSnapshot(it.id) } == true,
                        isFixing = isAutoFixingTrack,
                        onFixNow = {
                            val fixTarget = currentTrack
                            showFixOptionsSheet = false
                            if (fixTarget != null) {
                                libraryViewModel.autoFixTrack(
                                    track = fixTarget,
                                    onUpdated = { playerViewModel.refreshCurrentTrackMetadata() },
                                    onNeedsSearch = { editingTrack = fixTarget }
                                )
                            }
                        },
                        onSearchManually = {
                            val fixTarget = currentTrack
                            showFixOptionsSheet = false
                            if (fixTarget != null) {
                                editingSheetInitialTab = 0
                                libraryViewModel.clearSongCandidates()
                                editingTrack = fixTarget
                                libraryViewModel.requestEnrichmentDiff(fixTarget)
                            }
                        },
                        onUndo = {
                            val fixTarget = currentTrack
                            showFixOptionsSheet = false
                            if (fixTarget != null) {
                                libraryViewModel.undoTagEdit(fixTarget.id) { restored ->
                                    playerViewModel.refreshCurrentTrackMetadata()
                                    if (restored != null) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Tags restored")
                                        }
                                    }
                                }
                            }
                        },
                        onDismiss = { showFixOptionsSheet = false }
                    )
                }

                if (showQueueSheet) {
                    QueueSheet(
                        playbackState = playbackState, crossfade = prefs.crossfadeSeconds,
                        onDismiss = { showQueueSheet = false },
                        onPlay = playerViewModel::playOccurrence, onMove = playerViewModel::moveOccurrence,
                        onRemove = playerViewModel::removeOccurrence, onClearManual = playerViewModel::clearManualUpcoming,
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::skipPrevious, onNext = playerViewModel::skipNext,
                        onSeek = playerViewModel::seekTo, onShuffle = playerViewModel::toggleShuffle,
                        onRepeat = playerViewModel::cycleRepeat, onVolume = playerViewModel::setMediaVolumeRatio,
                        onLike = playerViewModel::toggleCurrentFavourite,
                        onWand = { showFixOptionsSheet = true },
                        onCrossfade = { playerViewModel.setCrossfadeSeconds(if (prefs.crossfadeSeconds > 0) 0 else 5) },
                        onAutoplay = playerViewModel::toggleAutoplay,
                        onLyrics = { showQueueSheet = false; showNowPlaying = true; lyricsViewMode = true },
                        onEqualizer = { showEqualizerSheet = true }, onMore = { showTrackOptionsModal = true }
                    )
                }

                if (externalAudioStatus.loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Opening audio file…", Modifier.liquidGlass(RoundedCornerShape(24.dp)).padding(24.dp))
                }

                externalAudioStatus.error?.let { message ->
                    AlertDialog(onDismissRequest = {
                        playerViewModel.clearExternalAudioError()
                        if (playbackState.currentTrack == null) showNowPlaying = false
                    }, title = { Text("Unable to open audio") }, text = { Text(message) },
                        confirmButton = { TextButton(onClick = {
                            playerViewModel.clearExternalAudioError()
                            if (playbackState.currentTrack == null) showNowPlaying = false
                        }) { Text("Close") } })
                }

                if (showEqualizerSheet) {
                    EqualizerSheet(
                        preferences = prefs,
                        playbackSpeed = playbackState.playbackSpeed,
                        sleepTimerOption = playbackState.sleepTimerOption,
                        sleepRemainingSeconds = playbackState.sleepRemainingSeconds,
                        onDismiss = { showEqualizerSheet = false },
                        onToggleEq = playerViewModel::setEqualizerEnabled,
                        onSelectPreset = playerViewModel::applyEqualizerPreset,
                        onUpdateBand = playerViewModel::updateEqualizerBand,
                        onUpdateLoudnessGain = playerViewModel::setLoudnessGain,
                        onSelectSpeed = playerViewModel::setPlaybackSpeed,
                        onSelectSleepTimer = playerViewModel::setSleepTimer,
                        onResetEqualizer = playerViewModel::resetEqualizer,
                        onSetBassBoost = playerViewModel::setBassBoost,
                        onSetVolumeNormalization = playerViewModel::setVolumeNormalization
                    )
                }

                val targetTrack = editingTrack
                if (targetTrack != null) {
                    val editingTrackLyrics by libraryViewModel.observeLyricsForTrack(targetTrack.id)
                        .collectAsStateWithLifecycle(initialValue = null)
                    TrackMetadataSheet(
                        track = targetTrack,
                        isEnriching = isEnriching,
                        enrichmentDiff = enrichmentDiff,
                        canUndo = libraryViewModel.hasUndoSnapshot(targetTrack.id),
                        candidateMatches = candidateMatches,
                        isSearchingCandidates = isSearchingCandidates,
                        candidateSearchNotice = candidateSearchNotice,
                        songDescription = songDescription,
                        existingLyrics = editingTrackLyrics,
                        initialTabIndex = editingSheetInitialTab,
                        onDismiss = {
                            editingTrack = null
                            libraryViewModel.clearSongCandidates()
                        },
                        onSave = { req ->
                            libraryViewModel.saveTagEdit(req) { updated ->
                                if (updated != null) {
                                    editingTrack = null
                                    libraryViewModel.clearSongCandidates()
                                    playerViewModel.refreshCurrentTrackMetadata()
                                }
                            }
                        },
                        onRequestEnrich = libraryViewModel::requestEnrichmentDiff,
                        onApplyEnrichDiff = { diff ->
                            libraryViewModel.applyEnrichmentDiff(diff) { updated ->
                                if (updated != null) {
                                    editingTrack = null
                                    libraryViewModel.clearSongCandidates()
                                    playerViewModel.refreshCurrentTrackMetadata()
                                }
                            }
                        },
                        onDismissDiff = libraryViewModel::dismissEnrichmentDiff,
                        onUndo = { tid ->
                            libraryViewModel.undoTagEdit(tid) { restored ->
                                if (restored != null) {
                                    editingTrack = restored
                                    playerViewModel.refreshCurrentTrackMetadata()
                                }
                            }
                        },
                        onSearchCandidates = libraryViewModel::searchSongCandidates,
                        onDescribeTrack = libraryViewModel::describeTrackForSheet,
                        onApplyCandidateFix = { tr, cand ->
                            libraryViewModel.applySelectedCandidateFix(tr, cand) { updated ->
                                if (updated != null) {
                                    editingTrack = null
                                    libraryViewModel.clearSongCandidates()
                                    playerViewModel.refreshCurrentTrackMetadata()
                                }
                            }
                        },
                        onFetchLyricsOnline = { tr ->
                            libraryViewModel.fetchAndEmbedLyrics(tr)
                        }
                    )
                }

                if (showRadarDialog) {
                    RadarNotificationsDialog(
                        items = radarItems,
                        tracks = tracks,
                        playbackState = playbackState,
                        onDismiss = { showRadarDialog = false },
                        onMarkAllRead = libraryViewModel::markAllRadarRead,
                        onOpenRadar = { navController.navigate(NeoRoute.DiscoverRoute) { launchSingleTop = true } },
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::skipPrevious,
                        onNext = playerViewModel::skipNext,
                        onToggleLike = playerViewModel::toggleCurrentFavourite,
                        onOpenNowPlaying = { showNowPlaying = true },
                        onTuneIn = { item, matchingTracks ->
                            libraryViewModel.markRadarItemRead(item.id)
                            if (matchingTracks.isNotEmpty()) {
                                playerViewModel.playTracks(matchingTracks, 0)
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("No local file for ${item.title}; opening Radar.")
                                }
                                navController.navigate(NeoRoute.DiscoverRoute)
                            }
                        }
                    )
                }

                if (showCreatePlaylistDialog) {
                    val neoPreview by libraryViewModel.playlistPreviewState.collectAsStateWithLifecycle()
                    val neoHistory by libraryViewModel.generationHistory.collectAsStateWithLifecycle()
                    if (!smartPlaylistMode) CreatePlaylistScreen(
                        tracks = tracks, initialTrackIds = pendingPlaylistTrackIds.orEmpty(),
                        onDismiss = { showCreatePlaylistDialog = false; pendingPlaylistTrackIds = null },
                        onCreate = libraryViewModel::createPlaylistWithSongs
                    ) else CreatePlaylistDialog(
                        smartMode = true,
                        onDismiss = { showCreatePlaylistDialog = false; libraryViewModel.clearPlaylistPreview() },
                        preview = neoPreview.mix,
                        previewLoading = neoPreview.loading,
                        previewError = neoPreview.error,
                        onPromptChanged = libraryViewModel::clearPlaylistPreview,
                        history = neoHistory,
                        onPreview = libraryViewModel::previewPlaylist,
                        onSavePreview = { mix -> libraryViewModel.saveNeoMixAsPlaylist(mix); pendingPlaylistTrackIds=null },
                        onCreate = { name, desc, mood ->
                            libraryViewModel.createPlaylist(name, desc, mood, pendingPlaylistTrackIds.orEmpty())
                            pendingPlaylistTrackIds = null
                        }
                    )
                }

                val plIds = pendingPlaylistTrackIds
                if (plIds != null && !showCreatePlaylistDialog) {
                    AddToPlaylistDialog(
                        playlists = playlists,
                        onDismiss = { pendingPlaylistTrackIds = null },
                        onSelectPlaylist = { pl -> libraryViewModel.addTracksToPlaylist(pl.id, plIds) },
                        onCreateNew = { smartPlaylistMode = false; pendingPlaylistTrackIds = plIds; showCreatePlaylistDialog = true }
                    )
                }

                if (showAudioOutputDialog) {
                    val outputs = remember(showAudioOutputDialog) { playerViewModel.getAvailableAudioOutputs() }
                    AlertDialog(
                        onDismissRequest = { showAudioOutputDialog = false },
                        title = { Text("Audio Output Devices") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                outputs.forEach { dev ->
                                    LiquidGlassCard(shape = RoundedCornerShape(12.dp)) {
                                        Text(dev, style = MaterialTheme.typography.titleSmall)
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Audio routing is managed by Android MediaRouter. Open Bluetooth settings to switch wireless devices.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        confirmButton = {
                            LiquidGlassButton(isPrimary = true, onClick = {
                                showAudioOutputDialog = false
                                runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                            }) {
                                Text("Bluetooth Settings", color = MaterialTheme.colorScheme.autoInk)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAudioOutputDialog = false }) { Text("Close") }
                        }
                    )
                }

                lyricShareRequest?.let { (id,line) ->
                    val target=tracks.firstOrNull { it.id==id }
                    if(target==null) LaunchedEffect(id) { lyricShareRequest=null } else {
                        val sharedLyrics by remember(id) { libraryViewModel.observeLyricsForTrack(id) }.collectAsStateWithLifecycle(initialValue=null)
                        com.neoplayer.app.ui.components.LyricShareDialog(target,sharedLyrics,line) { lyricShareRequest=null }
                    }
                }
                if (showAboutDialog) {
                    AlertDialog(
                        onDismissRequest = { showAboutDialog = false },
                        title = { Text("Neo Player") },
                        text = {
                            Text(
                                "Native Kotlin + Jetpack Compose + AndroidX Media3 local music player featuring the Dynamic Chameleon Fluid Glass design system, 5-band hardware EQ, full-screen synchronized LRCLIB lyrics, JAudioTagger ID3 editing, and a 4x1 frosted home screen widget.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { showAboutDialog = false }) { Text("Close") }
                        }
                    )
                }
            }
        }
        }
    }
}
