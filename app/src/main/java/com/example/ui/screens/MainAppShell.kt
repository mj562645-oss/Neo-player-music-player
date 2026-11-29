package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.TrackEntity
import com.example.data.media.TagEditRequest
import com.example.ui.components.DockTab
import com.example.ui.components.NeoDrawerContent
import com.example.ui.components.TopSearchHeader
import com.example.ui.components.UnifiedFloatingBottomDock
import com.example.ui.navigation.NeoRoute
import com.example.ui.theme.AmbientChromaticCanvas
import com.example.ui.theme.ArtworkMode
import com.example.ui.theme.LiquidGlassButton
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.NeoPalettes
import com.example.ui.theme.NeoPlayerTheme
import com.example.ui.theme.NeoThemeConfig
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.LibraryUiEvent
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.launch

@Composable
fun MainAppShell(
    playerViewModel: PlayerViewModel,
    libraryViewModel: LibraryViewModel,
    isWideScreen: Boolean,
    initialOpenNowPlaying: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val prefs by libraryViewModel.preferences.collectAsStateWithLifecycle()
    val playbackState by playerViewModel.playbackState.collectAsStateWithLifecycle()
    val queue by playerViewModel.queue.collectAsStateWithLifecycle()
    val lyrics by playerViewModel.currentLyrics.collectAsStateWithLifecycle()
    val parsedLrc by playerViewModel.parsedLrcLines.collectAsStateWithLifecycle()
    val lrcSearchResults by playerViewModel.lrcSearchResults.collectAsStateWithLifecycle()
    val isFetchingLyrics by playerViewModel.isFetchingLyrics.collectAsStateWithLifecycle()

    val tracks by libraryViewModel.allTracks.collectAsStateWithLifecycle()
    val albums by libraryViewModel.allAlbums.collectAsStateWithLifecycle()
    val artists by libraryViewModel.allArtists.collectAsStateWithLifecycle()
    val playlists by libraryViewModel.allPlaylists.collectAsStateWithLifecycle()
    val favourites by libraryViewModel.favouriteTracks.collectAsStateWithLifecycle()
    val recentTracks by libraryViewModel.recentTracks.collectAsStateWithLifecycle()
    val heavyRotation by libraryViewModel.heavyRotationTracks.collectAsStateWithLifecycle()
    val history by libraryViewModel.listeningHistory.collectAsStateWithLifecycle()
    val radarItems by libraryViewModel.radarItems.collectAsStateWithLifecycle()
    val unreadRadarCount by libraryViewModel.unreadRadarCount.collectAsStateWithLifecycle()
    val isScanning by libraryViewModel.isScanning.collectAsStateWithLifecycle()
    val isEnriching by libraryViewModel.isEnriching.collectAsStateWithLifecycle()
    val isRadarSyncing by libraryViewModel.isRadarSyncing.collectAsStateWithLifecycle()
    val enrichmentDiff by libraryViewModel.enrichmentDiff.collectAsStateWithLifecycle()

    var showNowPlaying by remember(initialOpenNowPlaying) { mutableStateOf(initialOpenNowPlaying) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showRadarDialog by remember { mutableStateOf(false) }
    var showAudioOutputDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var pendingPlaylistTrackIds by remember { mutableStateOf<List<Long>?>(null) }
    var editingTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var pendingWriteTagRequest by remember { mutableStateOf<TagEditRequest?>(null) }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            libraryViewModel.scanMediaStore()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Audio permission denied. You can still pick songs via SAF Import.")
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

    fun triggerAudioScanWithPermission() {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            libraryViewModel.scanMediaStore()
        } else {
            audioPermissionLauncher.launch(audioPermission)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED && tracks.isEmpty()) {
            libraryViewModel.scanMediaStore()
        }
    }

    LaunchedEffect(Unit) {
        libraryViewModel.events.collect { event ->
            when (event) {
                is LibraryUiEvent.Message -> snackbarHostState.showSnackbar(event.text)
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
            }
        }
    }

    val isSystemDark = isSystemInDarkTheme()
    val resolvedDark = when (prefs.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemDark
    }
    val resolvedPalette = NeoPalettes.resolve(prefs.paletteId, prefs.customAccentHex, prefs.customSecondaryHex)
    val currentTrack = playbackState.currentTrack
    val themeConfig = NeoThemeConfig(
        isDark = resolvedDark,
        palette = resolvedPalette,
        glassStyle = prefs.glassStyle,
        glassBlurPx = prefs.glassBlurPx,
        cornerStyle = prefs.cornerStyle,
        fontPreset = prefs.fontPreset,
        artworkMode = prefs.artworkMode,
        backgroundStyle = prefs.appBackgroundStyle,
        customBackgroundUri = prefs.customBackgroundUri,
        nowPlayingArtBackground = prefs.nowPlayingArtBackground,
        bottomMediaPill = prefs.bottomMediaPill,
        reducedMotion = prefs.reducedMotion,
        ambientPrimary = Color(currentTrack?.dominantColorArgb ?: 0xFF2B1B24.toInt()),
        ambientSecondary = Color(currentTrack?.secondaryColorArgb ?: 0xFF1A1E2E.toInt())
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteName = navBackStackEntry?.destination?.route.orEmpty()
    val selectedDockTab = when {
        currentRouteName.contains("AlbumsRoute") -> DockTab.ALBUMS
        currentRouteName.contains("SongsRoute") -> DockTab.SONGS
        currentRouteName.contains("PlaylistsRoute") -> DockTab.PLAYLISTS
        currentRouteName.contains("ArtistsRoute") -> DockTab.ARTISTS
        else -> DockTab.HOME
    }

    fun navigateToDockTab(tab: DockTab) {
        when (tab) {
            DockTab.HOME -> navController.navigate(NeoRoute.HomeRoute) { launchSingleTop = true }
            DockTab.ALBUMS -> navController.navigate(NeoRoute.AlbumsRoute) { launchSingleTop = true }
            DockTab.SONGS -> navController.navigate(NeoRoute.SongsRoute) { launchSingleTop = true }
            DockTab.PLAYLISTS -> navController.navigate(NeoRoute.PlaylistsRoute) { launchSingleTop = true }
            DockTab.ARTISTS -> navController.navigate(NeoRoute.ArtistsRoute) { launchSingleTop = true }
            DockTab.SIDE -> scope.launch { drawerState.open() }
        }
    }

    NeoPlayerTheme(config = themeConfig) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                NeoDrawerContent(
                    currentTrack = currentTrack,
                    libraryCount = tracks.size,
                    queueCount = queue.size,
                    unreadRadarCount = unreadRadarCount,
                    themeMode = prefs.themeMode,
                    activeRouteKey = when {
                        currentRouteName.contains("Settings") -> "settings"
                        currentRouteName.contains("Discover") -> "discover"
                        currentRouteName.contains("Stats") -> "stats"
                        currentRouteName.contains("Songs") -> "library"
                        else -> ""
                    },
                    onClose = { scope.launch { drawerState.close() } },
                    onNavigateLibrary = { navController.navigate(NeoRoute.SongsRoute) { launchSingleTop = true } },
                    onImportFolders = { safImportLauncher.launch(arrayOf("audio/*")) },
                    onOpenQueue = { showQueueSheet = true },
                    onOpenEqualizer = { showEqualizerSheet = true },
                    onNavigateStats = { navController.navigate(NeoRoute.StatsRoute) { launchSingleTop = true } },
                    onNavigateRadar = { navController.navigate(NeoRoute.DiscoverRoute) { launchSingleTop = true } },
                    onOpenLyrics = { showLyricsSheet = true },
                    onScanMedia = { triggerAudioScanWithPermission() },
                    onNavigateSettings = { navController.navigate(NeoRoute.SettingsRoute) { launchSingleTop = true } },
                    onShowAbout = { showAboutDialog = true },
                    onSelectThemeMode = libraryViewModel::setThemeMode
                )
            }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AmbientChromaticCanvas(
                    modifier = Modifier.fillMaxSize(),
                    artworkUri = currentTrack?.artworkUri
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    if (isWideScreen) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxHeight().statusBarsPadding()
                        ) {
                            DockTab.entries.forEach { tab ->
                                val selected = tab == selectedDockTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToDockTab(tab) },
                                    icon = {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            if (!currentRouteName.contains("SearchRoute")) {
                                TopSearchHeader(
                                    unreadRadarCount = unreadRadarCount,
                                    onOpenDrawer = { scope.launch { drawerState.open() } },
                                    onOpenSearch = { navController.navigate(NeoRoute.SearchRoute) { launchSingleTop = true } },
                                    onOpenAudioOutput = {
                                        playerViewModel.refreshAudioOutputName()
                                        showAudioOutputDialog = true
                                    },
                                    onOpenRadarAlerts = { showRadarDialog = true }
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = NeoRoute.HomeRoute
                            ) {
                                composable<NeoRoute.HomeRoute> {
                                    HomeScreen(
                                        tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        favourites = favourites,
                                        recentTracks = recentTracks,
                                        heavyRotation = heavyRotation,
                                        history = history,
                                        isScanning = isScanning,
                                        onScanDevice = { triggerAudioScanWithPermission() },
                                        onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                        onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                        onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                        onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                        onNavigateSongs = { navController.navigate(NeoRoute.SongsRoute) },
                                        onNavigateAlbums = { navController.navigate(NeoRoute.AlbumsRoute) },
                                        onNavigateArtists = { navController.navigate(NeoRoute.ArtistsRoute) },
                                        onNavigatePlaylists = { navController.navigate(NeoRoute.PlaylistsRoute) },
                                        onNavigateFavourites = { navController.navigate(NeoRoute.FavouritesRoute) },
                                        onOpenStats = { navController.navigate(NeoRoute.StatsRoute) }
                                    )
                                }

                                val onLibraryTabSelect: (LibraryTab) -> Unit = { newTab ->
                                    when (newTab) {
                                        LibraryTab.SONGS -> navController.navigate(NeoRoute.SongsRoute) { launchSingleTop = true }
                                        LibraryTab.ALBUMS -> navController.navigate(NeoRoute.AlbumsRoute) { launchSingleTop = true }
                                        LibraryTab.ARTISTS -> navController.navigate(NeoRoute.ArtistsRoute) { launchSingleTop = true }
                                        LibraryTab.PLAYLISTS -> navController.navigate(NeoRoute.PlaylistsRoute) { launchSingleTop = true }
                                        LibraryTab.FAVOURITES -> navController.navigate(NeoRoute.FavouritesRoute) { launchSingleTop = true }
                                        LibraryTab.RECENT -> navController.navigate(NeoRoute.RecentRoute) { launchSingleTop = true }
                                    }
                                }

                                val libraryRoutes = listOf(
                                    NeoRoute.SongsRoute to LibraryTab.SONGS,
                                    NeoRoute.AlbumsRoute to LibraryTab.ALBUMS,
                                    NeoRoute.ArtistsRoute to LibraryTab.ARTISTS,
                                    NeoRoute.PlaylistsRoute to LibraryTab.PLAYLISTS,
                                    NeoRoute.FavouritesRoute to LibraryTab.FAVOURITES,
                                    NeoRoute.RecentRoute to LibraryTab.RECENT
                                )

                                composable<NeoRoute.SongsRoute> {
                                    LibraryScreen(
                                        initialTab = LibraryTab.SONGS,
                                        tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        favourites = favourites,
                                        currentTrackId = currentTrack?.id,
                                        isScanning = isScanning,
                                        onSelectTab = onLibraryTabSelect,
                                        onScanDevice = { triggerAudioScanWithPermission() },
                                        onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                        onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onToggleFavourite = libraryViewModel::toggleFavourite,
                                        onPlayNext = playerViewModel::enqueueNext,
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = { editingTrack = it; libraryViewModel.requestEnrichmentDiff(it) },
                                        onEnrichBatch = libraryViewModel::enrichSelectedTracks,
                                        onDeleteTracks = libraryViewModel::deleteTracks,
                                        onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                        onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                        onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                        onCreatePlaylist = { showCreatePlaylistDialog = true }
                                    )
                                }
                                composable<NeoRoute.AlbumsRoute> {
                                    LibraryScreen(
                                        initialTab = LibraryTab.ALBUMS,
                                        tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        favourites = favourites,
                                        currentTrackId = currentTrack?.id,
                                        isScanning = isScanning,
                                        onSelectTab = onLibraryTabSelect,
                                        onScanDevice = { triggerAudioScanWithPermission() },
                                        onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                        onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onToggleFavourite = libraryViewModel::toggleFavourite,
                                        onPlayNext = playerViewModel::enqueueNext,
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = { editingTrack = it; libraryViewModel.requestEnrichmentDiff(it) },
                                        onEnrichBatch = libraryViewModel::enrichSelectedTracks,
                                        onDeleteTracks = libraryViewModel::deleteTracks,
                                        onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                        onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                        onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                        onCreatePlaylist = { showCreatePlaylistDialog = true }
                                    )
                                }
                                composable<NeoRoute.ArtistsRoute> {
                                    LibraryScreen(
                                        initialTab = LibraryTab.ARTISTS,
                                        tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        favourites = favourites,
                                        currentTrackId = currentTrack?.id,
                                        isScanning = isScanning,
                                        onSelectTab = onLibraryTabSelect,
                                        onScanDevice = { triggerAudioScanWithPermission() },
                                        onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                        onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onToggleFavourite = libraryViewModel::toggleFavourite,
                                        onPlayNext = playerViewModel::enqueueNext,
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = { editingTrack = it; libraryViewModel.requestEnrichmentDiff(it) },
                                        onEnrichBatch = libraryViewModel::enrichSelectedTracks,
                                        onDeleteTracks = libraryViewModel::deleteTracks,
                                        onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                        onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                        onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                        onCreatePlaylist = { showCreatePlaylistDialog = true }
                                    )
                                }
                                composable<NeoRoute.PlaylistsRoute> {
                                    LibraryScreen(
                                        initialTab = LibraryTab.PLAYLISTS,
                                        tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        favourites = favourites,
                                        currentTrackId = currentTrack?.id,
                                        isScanning = isScanning,
                                        onSelectTab = onLibraryTabSelect,
                                        onScanDevice = { triggerAudioScanWithPermission() },
                                        onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                        onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onToggleFavourite = libraryViewModel::toggleFavourite,
                                        onPlayNext = playerViewModel::enqueueNext,
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = { editingTrack = it; libraryViewModel.requestEnrichmentDiff(it) },
                                        onEnrichBatch = libraryViewModel::enrichSelectedTracks,
                                        onDeleteTracks = libraryViewModel::deleteTracks,
                                        onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                        onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                        onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                        onCreatePlaylist = { showCreatePlaylistDialog = true }
                                    )
                                }
                                composable<NeoRoute.FavouritesRoute> {
                                    LibraryScreen(
                                        initialTab = LibraryTab.FAVOURITES,
                                        tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        favourites = favourites,
                                        currentTrackId = currentTrack?.id,
                                        isScanning = isScanning,
                                        onSelectTab = onLibraryTabSelect,
                                        onScanDevice = { triggerAudioScanWithPermission() },
                                        onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                        onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onToggleFavourite = libraryViewModel::toggleFavourite,
                                        onPlayNext = playerViewModel::enqueueNext,
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = { editingTrack = it; libraryViewModel.requestEnrichmentDiff(it) },
                                        onEnrichBatch = libraryViewModel::enrichSelectedTracks,
                                        onDeleteTracks = libraryViewModel::deleteTracks,
                                        onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                        onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                        onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                        onCreatePlaylist = { showCreatePlaylistDialog = true }
                                    )
                                }
                                composable<NeoRoute.RecentRoute> {
                                    LibraryScreen(
                                        initialTab = LibraryTab.RECENT,
                                        tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        favourites = favourites,
                                        currentTrackId = currentTrack?.id,
                                        isScanning = isScanning,
                                        onSelectTab = onLibraryTabSelect,
                                        onScanDevice = { triggerAudioScanWithPermission() },
                                        onPickSafFiles = { safImportLauncher.launch(arrayOf("audio/*")) },
                                        onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onToggleFavourite = libraryViewModel::toggleFavourite,
                                        onPlayNext = playerViewModel::enqueueNext,
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = { editingTrack = it; libraryViewModel.requestEnrichmentDiff(it) },
                                        onEnrichBatch = libraryViewModel::enrichSelectedTracks,
                                        onDeleteTracks = libraryViewModel::deleteTracks,
                                        onOpenAlbum = { navController.navigate(NeoRoute.AlbumDetailRoute(it.title, it.artist)) },
                                        onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) },
                                        onOpenPlaylist = { navController.navigate(NeoRoute.PlaylistDetailRoute(it.id)) },
                                        onCreatePlaylist = { showCreatePlaylistDialog = true }
                                    )
                                }

                                composable<NeoRoute.AlbumDetailRoute> { entry ->
                                    val route = entry.toRoute<NeoRoute.AlbumDetailRoute>()
                                    val albumTracks by libraryViewModel.observeTracksForAlbum(route.albumTitle)
                                        .collectAsStateWithLifecycle(initialValue = emptyList())
                                    CollectionDetailScreen(
                                        title = route.albumTitle,
                                        subtitle = route.artistName,
                                        artworkUri = albumTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                                        tracks = albumTracks,
                                        currentTrackId = currentTrack?.id,
                                        onBack = { navController.popBackStack() },
                                        onPlayAll = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onShuffleAll = { list -> playerViewModel.playTracks(list, 0) },
                                        onToggleFavourite = libraryViewModel::toggleFavourite,
                                        onPlayNext = playerViewModel::enqueueNext,
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = {
                                            editingTrack = it
                                            libraryViewModel.requestEnrichmentDiff(it)
                                        },
                                        onDeleteTrack = { libraryViewModel.deleteTracks(listOf(it)) }
                                    )
                                }

                                composable<NeoRoute.ArtistDetailRoute> { entry ->
                                    val route = entry.toRoute<NeoRoute.ArtistDetailRoute>()
                                    val artistTracks by libraryViewModel.observeTracksForArtist(route.artistName)
                                        .collectAsStateWithLifecycle(initialValue = emptyList())
                                    val artistEntity = artists.firstOrNull { it.name == route.artistName }
                                    CollectionDetailScreen(
                                        title = route.artistName,
                                        subtitle = "Artist",
                                        artworkUri = artistEntity?.artworkUri,
                                        isCircularArtwork = true,
                                        tracks = artistTracks,
                                        currentTrackId = currentTrack?.id,
                                        isArtistFollowed = artistEntity?.isFollowed ?: false,
                                        onBack = { navController.popBackStack() },
                                        onPlayAll = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onShuffleAll = { list -> playerViewModel.playTracks(list, 0) },
                                        onToggleFollowArtist = {
                                            libraryViewModel.toggleArtistFollow(route.artistName, artistEntity?.isFollowed ?: false)
                                        },
                                        onToggleFavourite = libraryViewModel::toggleFavourite,
                                        onPlayNext = playerViewModel::enqueueNext,
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = {
                                            editingTrack = it
                                            libraryViewModel.requestEnrichmentDiff(it)
                                        },
                                        onDeleteTrack = { libraryViewModel.deleteTracks(listOf(it)) }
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
                                        tracks = plTracks,
                                        currentTrackId = currentTrack?.id,
                                        playlist = pl,
                                        onBack = { navController.popBackStack() },
                                        onPlayAll = { list, idx -> playerViewModel.playTracks(list, idx) },
                                        onShuffleAll = { list -> playerViewModel.playTracks(list, 0) },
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
                                        onAddToPlaylist = { pendingPlaylistTrackIds = it },
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = {
                                            editingTrack = it
                                            libraryViewModel.requestEnrichmentDiff(it)
                                        },
                                        onDeleteTrack = { libraryViewModel.deleteTracks(listOf(it)) }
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
                                        onOpenArtist = { navController.navigate(NeoRoute.ArtistDetailRoute(it.name)) }
                                    )
                                }

                                composable<NeoRoute.SearchRoute> {
                                    SearchScreen(
                                        tracks = tracks,
                                        albums = albums,
                                        artists = artists,
                                        playlists = playlists,
                                        recentSearches = prefs.recentSearches,
                                        currentTrackId = currentTrack?.id,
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
                                        onEditMetadata = { editingTrack = it },
                                        onEnrichTrack = {
                                            editingTrack = it
                                            libraryViewModel.requestEnrichmentDiff(it)
                                        },
                                        onDeleteTrack = { libraryViewModel.deleteTracks(listOf(it)) }
                                    )
                                }

                                composable<NeoRoute.StatsRoute> {
                                    StatsScreen(
                                        history = history,
                                        allTracks = tracks,
                                        onBack = { navController.popBackStack() },
                                        onClearHistory = libraryViewModel::clearHistory,
                                        onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) }
                                    )
                                }

                                composable<NeoRoute.SettingsRoute> {
                                    SettingsScreen(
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
                                        onSetHaptics = libraryViewModel::setHapticFeedback,
                                        onSetKeepAwake = libraryViewModel::setKeepScreenAwake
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
                                        onSetGlassBlur = libraryViewModel::setGlassBlur,
                                        onSetCornerStyle = libraryViewModel::setCornerStyle,
                                        onSetArtworkMode = libraryViewModel::setArtworkMode,
                                        onSetFontPreset = libraryViewModel::setFontPreset
                                    )
                                }
                            }
                        }
                    }
                }

                // Unified Floating Bottom Dock
                if (!showNowPlaying && !isWideScreen) {
                    UnifiedFloatingBottomDock(
                        playbackState = playbackState,
                        showMiniPlayer = prefs.bottomMediaPill,
                        selectedTab = selectedDockTab,
                        onSelectTab = ::navigateToDockTab,
                        onOpenNowPlaying = { showNowPlaying = true },
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::skipPrevious,
                        onNext = playerViewModel::skipNext,
                        onToggleLike = playerViewModel::toggleCurrentFavourite,
                        onCycleRepeat = playerViewModel::cycleRepeat,
                        onOpenQueue = { showQueueSheet = true },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                } else if (!showNowPlaying && isWideScreen && prefs.bottomMediaPill && currentTrack != null) {
                    // On wide screens with NavigationRail, float compact mini player at bottom center
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 96.dp, end = 24.dp, bottom = 12.dp)
                            .navigationBarsPadding()
                    ) {
                        UnifiedFloatingBottomDock(
                            playbackState = playbackState,
                            showMiniPlayer = true,
                            selectedTab = selectedDockTab,
                            onSelectTab = ::navigateToDockTab,
                            onOpenNowPlaying = { showNowPlaying = true },
                            onTogglePlayPause = playerViewModel::togglePlayPause,
                            onPrevious = playerViewModel::skipPrevious,
                            onNext = playerViewModel::skipNext,
                            onToggleLike = playerViewModel::toggleCurrentFavourite,
                            onCycleRepeat = playerViewModel::cycleRepeat,
                            onOpenQueue = { showQueueSheet = true }
                        )
                    }
                }

                // Full-screen Now Playing Modal
                AnimatedVisibility(
                    visible = showNowPlaying,
                    enter = slideInVertically(spring()) { it } + fadeIn(),
                    exit = slideOutVertically(spring()) { it } + fadeOut()
                ) {
                    NowPlayingScreen(
                        playbackState = playbackState,
                        showRemainingTime = prefs.showRemainingTime,
                        artworkMode = prefs.artworkMode,
                        onToggleArtworkMode = {
                            val next = if (prefs.artworkMode == ArtworkMode.ALBUM_COVER) ArtworkMode.SPINNING_VINYL else ArtworkMode.ALBUM_COVER
                            libraryViewModel.setArtworkMode(next)
                        },
                        onDismiss = { showNowPlaying = false },
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::skipPrevious,
                        onNext = playerViewModel::skipNext,
                        onSeekTo = playerViewModel::seekTo,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeat,
                        onToggleLike = playerViewModel::toggleCurrentFavourite,
                        onVolumeChange = playerViewModel::setMediaVolumeRatio,
                        onOpenLyrics = { showLyricsSheet = true },
                        onOpenEqualizer = { showEqualizerSheet = true },
                        onOpenQueue = { showQueueSheet = true },
                        onOpenEditMetadata = { editingTrack = it },
                        onOpenAudioOutput = {
                            playerViewModel.refreshAudioOutputName()
                            showAudioOutputDialog = true
                        }
                    )
                }

                // Sheets & Modals
                if (showLyricsSheet) {
                    LyricsSheet(
                        track = currentTrack,
                        lyrics = lyrics,
                        parsedLines = parsedLrc,
                        positionMs = playbackState.positionMs,
                        isFetching = isFetchingLyrics,
                        searchResults = lrcSearchResults,
                        onDismiss = { showLyricsSheet = false },
                        onSeekTo = playerViewModel::seekTo,
                        onAutoFetchLrcLib = playerViewModel::fetchLyricsForCurrentTrack,
                        onSearchLrcLib = playerViewModel::searchLrcLib,
                        onApplyCandidate = playerViewModel::applyLrcCandidate,
                        onSaveManualLyrics = playerViewModel::saveManualLyrics
                    )
                }

                if (showQueueSheet) {
                    QueueSheet(
                        queue = queue,
                        currentTrackId = currentTrack?.id,
                        onDismiss = { showQueueSheet = false },
                        onPlayIndex = playerViewModel::playQueueIndex,
                        onMoveItem = playerViewModel::moveQueueItem,
                        onRemoveIndex = playerViewModel::removeFromQueue,
                        onShuffleUpcoming = playerViewModel::shuffleUpcomingQueue,
                        onClearQueue = playerViewModel::clearQueue
                    )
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
                        onSelectSleepTimer = playerViewModel::setSleepTimer
                    )
                }

                val targetTrack = editingTrack
                if (targetTrack != null) {
                    TrackMetadataSheet(
                        track = targetTrack,
                        isEnriching = isEnriching,
                        enrichmentDiff = enrichmentDiff,
                        canUndo = libraryViewModel.hasUndoSnapshot(targetTrack.id),
                        onDismiss = { editingTrack = null },
                        onSave = { req ->
                            libraryViewModel.saveTagEdit(req) { updated ->
                                if (updated != null) {
                                    editingTrack = null
                                    playerViewModel.refreshCurrentTrackMetadata()
                                }
                            }
                        },
                        onRequestEnrich = libraryViewModel::requestEnrichmentDiff,
                        onApplyEnrichDiff = { diff ->
                            libraryViewModel.applyEnrichmentDiff(diff) { updated ->
                                if (updated != null) {
                                    editingTrack = updated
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
                        }
                    )
                }

                if (showRadarDialog) {
                    RadarNotificationsDialog(
                        items = radarItems,
                        tracks = tracks,
                        onDismiss = { showRadarDialog = false },
                        onMarkAllRead = libraryViewModel::markAllRadarRead,
                        onOpenRadar = { navController.navigate(NeoRoute.DiscoverRoute) { launchSingleTop = true } },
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
                    CreatePlaylistDialog(
                        onDismiss = { showCreatePlaylistDialog = false },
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
                        onCreateNew = { showCreatePlaylistDialog = true }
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
                                Text("Bluetooth Settings", color = Color.White)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAudioOutputDialog = false }) { Text("Close") }
                        }
                    )
                }

                if (showAboutDialog) {
                    AlertDialog(
                        onDismissRequest = { showAboutDialog = false },
                        title = { Text("Neo Player") },
                        text = {
                            Text(
                                "Native Kotlin + Jetpack Compose + AndroidX Media3 local music player featuring the Neo Liquid Glass design system, 5-band hardware EQ, synced LRCLIB lyrics, JAudioTagger ID3 editing, and a 4x1 frosted home screen widget.",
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
