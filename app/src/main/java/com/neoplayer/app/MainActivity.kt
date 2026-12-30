package com.neoplayer.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import com.neoplayer.app.ui.screens.IntroHost
import com.neoplayer.app.ui.screens.ProfileGate
import com.neoplayer.app.ui.screens.MainAppShell
import com.neoplayer.app.ui.viewmodel.LibraryViewModel
import com.neoplayer.app.ui.viewmodel.PlayerViewModel

class MainActivity : ComponentActivity() {
    private lateinit var playerViewModel: PlayerViewModel
    private var externalDeliveryId: String? = null
    private var externalAudioLaunch by mutableStateOf(false)
    private var openNowPlayingOnLaunch by mutableStateOf(false)
    private var widgetLaunchNonce by mutableIntStateOf(0)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))

        val container = (application as NeoPlayerApplication).container
        playerViewModel = ViewModelProvider(
            this,
            PlayerViewModel.Factory(container)
        )[PlayerViewModel::class.java]
        val libraryViewModel = ViewModelProvider(
            this,
            LibraryViewModel.Factory(container)
        )[LibraryViewModel::class.java]

        openNowPlayingOnLaunch = savedInstanceState?.getBoolean("launch_open_nowplaying", false) ?: false
        widgetLaunchNonce = savedInstanceState?.getInt("launch_nonce", 0) ?: 0
        externalAudioLaunch = savedInstanceState?.getBoolean("external_audio_launch", false) ?: false
        if (savedInstanceState == null) applyLaunchIntent(intent)
        else if (externalAudioLaunch) {
            openNowPlayingOnLaunch = true
            externalDeliveryId = savedInstanceState.getString("external_audio_delivery")
            if (savedInstanceState.getBoolean("external_audio_pending", false)) {
                externalDeliveryId?.let { playerViewModel.openExternalAudio(intent, it) }
            }
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val isWide = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            // The intro draws over the shell rather than before it, so the library is already
            // reading its first frame while the mark plays and the first screen is never a spinner.
            Box(Modifier.fillMaxSize().statusBarsPadding()) { ProfileGate(skipWelcome = externalAudioLaunch) { IntroHost(skipIntro = externalAudioLaunch) {
                MainAppShell(
                    playerViewModel = playerViewModel,
                    libraryViewModel = libraryViewModel,
                    isWideScreen = isWide,
                    initialOpenNowPlaying = openNowPlayingOnLaunch,
                    launchSignal = widgetLaunchNonce
                )
            } } }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("launch_open_nowplaying", openNowPlayingOnLaunch)
        outState.putInt("launch_nonce", widgetLaunchNonce)
        outState.putBoolean("external_audio_launch", externalAudioLaunch)
        outState.putString("external_audio_delivery", externalDeliveryId)
        outState.putBoolean("external_audio_pending", playerViewModel.externalAudioStatus.value.loading)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLaunchIntent(intent)
    }

    private fun applyLaunchIntent(intent: Intent?) {
        when {
            intent?.action == Intent.ACTION_VIEW -> {
                externalAudioLaunch = true
                openNowPlayingOnLaunch = true
                widgetLaunchNonce++
                val delivery = java.util.UUID.randomUUID().toString()
                externalDeliveryId = delivery
                playerViewModel.openExternalAudio(intent, delivery)
            }
            intent?.getBooleanExtra("open_library", false) == true -> {
                openNowPlayingOnLaunch = false
                widgetLaunchNonce++
            }
            intent?.getBooleanExtra("open_now_playing", false) == true -> {
                openNowPlayingOnLaunch = true
                widgetLaunchNonce++
            }
        }
    }
}
