package com.neoplayer.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.neoplayer.app.playback.EqBands
import com.neoplayer.app.ui.theme.ScrubberStyle
import com.neoplayer.app.ui.theme.ArtworkMode
import com.neoplayer.app.ui.theme.BackgroundStyle
import com.neoplayer.app.ui.theme.CornerStyle
import com.neoplayer.app.ui.theme.FontPreset
import com.neoplayer.app.ui.theme.GlassPhaserMode
import com.neoplayer.app.ui.theme.GlassStyle
import com.neoplayer.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal val Context.neoDataStore: DataStore<Preferences> by preferencesDataStore(name = "neo_player_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val paletteId: String = "crimson",
    val customAccentHex: Long = 0xFFFF2D55,
    val customSecondaryHex: Long = 0xFF5E5CE6,
    val glassStyle: GlassStyle = GlassStyle.FROSTED,
    val glassPhaserMode: GlassPhaserMode = GlassPhaserMode.PRISM,
    val glassBlurPx: Float = 28f,
    val cornerStyle: CornerStyle = CornerStyle.BALANCED,
    val fontPreset: FontPreset = FontPreset.FIGTREE,
    val artworkMode: ArtworkMode = ArtworkMode.ALBUM_COVER,
    val scrubberStyle: ScrubberStyle = ScrubberStyle.CLASSIC,
    val appBackgroundStyle: BackgroundStyle = BackgroundStyle.NOW_PLAYING_ART,
    val customBackgroundUri: String = "",
    val nowPlayingArtBackground: Boolean = true,
    val bottomMediaPill: Boolean = true,
    val reducedMotion: Boolean = false,
    /** The audio-permission prompt has been shown once; it should never ambush a launch again. */
    val audioPermissionAsked: Boolean = false,
    /** We currently hold READ_MEDIA_AUDIO (re-checked against the system on every launch). */
    val audioPermissionAllowed: Boolean = false,
    val hapticFeedback: Boolean = true,
    val keepScreenAwake: Boolean = true,
    val autoPauseBluetooth: Boolean = true,
    val broadcastBluetoothArt: Boolean = true,
    val liveNotificationPill: Boolean = false,
    val resumeOnLaunch: Boolean = true,
    val volumeNormalization: Boolean = false,
    val showRemainingTime: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val crossfadeSeconds: Int = 0,
    val seekStepSeconds: Int = 15,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0, // 0=Off, 1=All, 2=One
    val lastTrackId: Long = -1L,
    val lastQueueIndex: Int = 0,
    val lastPositionMs: Long = 0L,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: String = "Flat",
    /** Ten bands, index 0 = 31 Hz … index 9 = 16 kHz, in millibels. Always exactly ten. */
    val bandLevels: List<Int> = EqBands.flat(),
    val bassBoostLevel: Int = 0,
    val bassBoostEnabled: Boolean = false,
    val savedEqualizerPresets: String = "[]",
    val eqFrequenciesHz: List<Float> = emptyList(),
    val eqNativeLevelsMb: List<Int> = emptyList(),
    val loudnessGainMb: Int = 0,
    val autoEnrichOnImport: Boolean = false,
    val radarTrendingAlerts: Boolean = true,
    val radarReleaseAlerts: Boolean = true,
    val radarDeviceNotifications: Boolean = false,
    val radarRegion: String = "US",
    val recentSearches: List<String> = emptyList(),
    val sidebarPins: Set<String> = emptySet()
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PALETTE_ID = stringPreferencesKey("palette_id")
        val CUSTOM_ACCENT = longPreferencesKey("custom_accent_hex")
        val CUSTOM_SECONDARY = longPreferencesKey("custom_secondary_hex")
        val GLASS_STYLE = stringPreferencesKey("glass_style")
        val GLASS_PHASER = stringPreferencesKey("glass_phaser_mode")
        val GLASS_BLUR = floatPreferencesKey("glass_blur_px")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val FONT_PRESET = stringPreferencesKey("font_preset")
        val SCRUBBER_STYLE = stringPreferencesKey("scrubber_style")
        val ARTWORK_MODE = stringPreferencesKey("artwork_mode")
        val BG_STYLE = stringPreferencesKey("app_background_style")
        val CUSTOM_BG_URI = stringPreferencesKey("custom_background_uri")
        val NP_ART_BG = booleanPreferencesKey("now_playing_art_background")
        val BOTTOM_PILL = booleanPreferencesKey("bottom_media_pill")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val HAPTICS = booleanPreferencesKey("haptic_feedback")
        val KEEP_AWAKE = booleanPreferencesKey("keep_screen_awake")
        val AUTO_PAUSE_BT = booleanPreferencesKey("auto_pause_bluetooth")
        val BROADCAST_BT = booleanPreferencesKey("broadcast_bluetooth_art")
        val LIVE_PILL = booleanPreferencesKey("live_notification_pill")
        val RESUME_LAUNCH = booleanPreferencesKey("resume_on_launch")
        // Set the first time the listener has been through the audio-permission prompt, whatever
        // they answered. `asked` means "never prompt on launch again"; `allowed` means "we hold
        // READ_MEDIA_AUDIO and can therefore scan without asking".
        val AUDIO_ASKED = booleanPreferencesKey("audio_permission_asked")
        val AUDIO_ALLOWED = booleanPreferencesKey("audio_permission_allowed")
        val VOL_NORM = booleanPreferencesKey("volume_normalization")
        val REMAINING_TIME = booleanPreferencesKey("show_remaining_time")
        val SPEED = floatPreferencesKey("playback_speed")
        val CROSSFADE = intPreferencesKey("crossfade_seconds")
        val SEEK_STEP = intPreferencesKey("seek_step_seconds")
        val SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        val REPEAT = intPreferencesKey("repeat_mode")
        val LAST_TRACK_ID = longPreferencesKey("last_track_id")
        val LAST_QUEUE_INDEX = intPreferencesKey("last_queue_index")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val EQ_SAVED = stringPreferencesKey("eq_saved_presets")
        val BASS_ENABLED = booleanPreferencesKey("bass_effect_enabled")
        val EQ_FREQ = stringPreferencesKey("eq_native_frequencies")
        val EQ_NATIVE = stringPreferencesKey("eq_native_levels")
        val BASS_BOOST = intPreferencesKey("bass_boost_level")
        val LOUDNESS_GAIN = intPreferencesKey("loudness_gain_mb")
        val AUTO_ENRICH = booleanPreferencesKey("auto_enrich_on_import")
        val RADAR_TRENDING = booleanPreferencesKey("radar_trending")
        val RADAR_RELEASES = booleanPreferencesKey("radar_releases")
        val RADAR_PUSH = booleanPreferencesKey("radar_device_notifications")
        val RADAR_REGION = stringPreferencesKey("radar_region")
        val SIDEBAR_PINS = stringSetPreferencesKey("wide_sidebar_pins")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    }

    val preferencesFlow: Flow<UserPreferences> = context.neoDataStore.data.map { p ->
        UserPreferences(
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            paletteId = p[Keys.PALETTE_ID] ?: "crimson",
            customAccentHex = p[Keys.CUSTOM_ACCENT] ?: 0xFFFF2D55,
            customSecondaryHex = p[Keys.CUSTOM_SECONDARY] ?: 0xFF5E5CE6,
            glassStyle = runCatching { GlassStyle.valueOf(p[Keys.GLASS_STYLE] ?: "FROSTED") }.getOrDefault(GlassStyle.FROSTED),
            glassPhaserMode = runCatching { GlassPhaserMode.valueOf(p[Keys.GLASS_PHASER] ?: "PRISM") }.getOrDefault(GlassPhaserMode.PRISM),
            glassBlurPx = p[Keys.GLASS_BLUR] ?: 28f,
            cornerStyle = runCatching { CornerStyle.valueOf(p[Keys.CORNER_STYLE] ?: "BALANCED") }.getOrDefault(CornerStyle.BALANCED),
            fontPreset = runCatching { FontPreset.valueOf(p[Keys.FONT_PRESET] ?: "FIGTREE") }
                .getOrDefault(FontPreset.FIGTREE),
            scrubberStyle = runCatching { ScrubberStyle.valueOf(p[Keys.SCRUBBER_STYLE] ?: "CLASSIC") }.getOrDefault(ScrubberStyle.CLASSIC),
            artworkMode = runCatching { ArtworkMode.valueOf(p[Keys.ARTWORK_MODE] ?: "ALBUM_COVER") }.getOrDefault(ArtworkMode.ALBUM_COVER),
            appBackgroundStyle = runCatching { BackgroundStyle.valueOf(p[Keys.BG_STYLE] ?: "NOW_PLAYING_ART") }.getOrDefault(BackgroundStyle.NOW_PLAYING_ART),
            customBackgroundUri = p[Keys.CUSTOM_BG_URI] ?: "",
            nowPlayingArtBackground = p[Keys.NP_ART_BG] ?: true,
            bottomMediaPill = p[Keys.BOTTOM_PILL] ?: true,
            reducedMotion = p[Keys.REDUCED_MOTION] ?: false,
            audioPermissionAsked = p[Keys.AUDIO_ASKED] ?: false,
            audioPermissionAllowed = p[Keys.AUDIO_ALLOWED] ?: false,
            hapticFeedback = p[Keys.HAPTICS] ?: true,
            keepScreenAwake = p[Keys.KEEP_AWAKE] ?: true,
            autoPauseBluetooth = p[Keys.AUTO_PAUSE_BT] ?: true,
            broadcastBluetoothArt = p[Keys.BROADCAST_BT] ?: true,
            liveNotificationPill = false,
            resumeOnLaunch = p[Keys.RESUME_LAUNCH] ?: true,
            volumeNormalization = p[Keys.VOL_NORM] ?: false,
            showRemainingTime = p[Keys.REMAINING_TIME] ?: true,
            playbackSpeed = p[Keys.SPEED] ?: 1.0f,
            crossfadeSeconds = p[Keys.CROSSFADE] ?: 0,
            seekStepSeconds = p[Keys.SEEK_STEP] ?: 15,
            shuffleEnabled = p[Keys.SHUFFLE] ?: false,
            repeatMode = p[Keys.REPEAT] ?: 0,
            lastTrackId = p[Keys.LAST_TRACK_ID] ?: -1L,
            lastQueueIndex = p[Keys.LAST_QUEUE_INDEX] ?: 0,
            lastPositionMs = p[Keys.LAST_POSITION_MS] ?: 0L,
            equalizerEnabled = p[Keys.EQ_ENABLED] ?: false,
            equalizerPreset = p[Keys.EQ_PRESET] ?: "Flat",
            // Stored curves from older releases hold five bands; EqBands.normalise stretches any
            // size onto the ten-band grid, so an upgrade never resets (or crashes) the setting.
            bandLevels = EqBands.normalise(
                (p[Keys.EQ_BANDS] ?: "")
                    .split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
            ),
            bassBoostLevel = p[Keys.BASS_BOOST] ?: 0,
            savedEqualizerPresets = p[Keys.EQ_SAVED] ?: "[]",
            bassBoostEnabled = p[Keys.BASS_ENABLED] ?: ((p[Keys.BASS_BOOST] ?: 0)>0),
            eqFrequenciesHz = p[Keys.EQ_FREQ]?.split(",")?.mapNotNull { it.toFloatOrNull()?.takeIf { hz -> hz.isFinite() && hz>0 } }.orEmpty(),
            eqNativeLevelsMb = p[Keys.EQ_NATIVE]?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty(),
            loudnessGainMb = p[Keys.LOUDNESS_GAIN] ?: 0,
            autoEnrichOnImport = p[Keys.AUTO_ENRICH] ?: false,
            radarTrendingAlerts = p[Keys.RADAR_TRENDING] ?: true,
            radarReleaseAlerts = p[Keys.RADAR_RELEASES] ?: true,
            radarDeviceNotifications = p[Keys.RADAR_PUSH] ?: false,
            radarRegion = p[Keys.RADAR_REGION] ?: "US",
            sidebarPins = p[Keys.SIDEBAR_PINS].orEmpty(),
            recentSearches = (p[Keys.RECENT_SEARCHES] ?: "")
                .split("||")
                .filter { it.isNotBlank() }
        )
    }

    suspend fun toggleSidebarPin(key: String) = update { prefs ->
        val current = prefs[Keys.SIDEBAR_PINS].orEmpty()
        prefs[Keys.SIDEBAR_PINS] = if (key in current) current - key else current + key
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME_MODE] = mode.name }
    suspend fun setPalette(id: String) = update { it[Keys.PALETTE_ID] = id }
    suspend fun setCustomPalette(accent: Long, secondary: Long) = update {
        it[Keys.PALETTE_ID] = "custom"
        it[Keys.CUSTOM_ACCENT] = accent
        it[Keys.CUSTOM_SECONDARY] = secondary
    }
    suspend fun setGlassStyle(style: GlassStyle) = update {
        it[Keys.GLASS_STYLE] = style.name
    }
    suspend fun setGlassPhaserMode(mode: GlassPhaserMode) = update { it[Keys.GLASS_PHASER] = mode.name }
    suspend fun setGlassBlur(blur: Float) = update { it[Keys.GLASS_BLUR] = blur.coerceIn(0f, 48f) }
    suspend fun setCornerStyle(corner: CornerStyle) = update { it[Keys.CORNER_STYLE] = corner.name }
    suspend fun setFontPreset(preset: FontPreset) = update { it[Keys.FONT_PRESET] = preset.name }
    suspend fun setScrubberStyle(style: ScrubberStyle) = update { it[Keys.SCRUBBER_STYLE] = style.name }
    suspend fun setArtworkMode(mode: ArtworkMode) = update { it[Keys.ARTWORK_MODE] = mode.name }
    suspend fun setBackgroundStyle(style: BackgroundStyle) = update { it[Keys.BG_STYLE] = style.name }
    suspend fun setCustomBackgroundUri(uri: String) = update {
        it[Keys.CUSTOM_BG_URI] = uri
        it[Keys.BG_STYLE] = BackgroundStyle.CUSTOM_IMAGE.name
    }
    suspend fun setNowPlayingArtBackground(enabled: Boolean) = update { it[Keys.NP_ART_BG] = enabled }
    suspend fun setBottomMediaPill(enabled: Boolean) = update { it[Keys.BOTTOM_PILL] = enabled }
    suspend fun setReducedMotion(enabled: Boolean) = update { it[Keys.REDUCED_MOTION] = enabled }
    suspend fun setAudioPermissionAsked(asked: Boolean) = update { it[Keys.AUDIO_ASKED] = asked }
    suspend fun setAudioPermissionAllowed(allowed: Boolean) =
        update {
            it[Keys.AUDIO_ASKED] = true
            it[Keys.AUDIO_ALLOWED] = allowed
        }
    suspend fun setHapticFeedback(enabled: Boolean) = update { it[Keys.HAPTICS] = enabled }
    suspend fun setKeepScreenAwake(enabled: Boolean) = update { it[Keys.KEEP_AWAKE] = enabled }
    suspend fun setAutoPauseBluetooth(enabled: Boolean) = update { it[Keys.AUTO_PAUSE_BT] = enabled }
    suspend fun setBroadcastBluetoothArt(enabled: Boolean) = update { it[Keys.BROADCAST_BT] = enabled }
    suspend fun setLiveNotificationPill(enabled: Boolean) = update { it[Keys.LIVE_PILL] = enabled }
    suspend fun setResumeOnLaunch(enabled: Boolean) = update { it[Keys.RESUME_LAUNCH] = enabled }
    suspend fun setVolumeNormalization(enabled: Boolean) = update { it[Keys.VOL_NORM] = enabled }
    suspend fun setShowRemainingTime(enabled: Boolean) = update { it[Keys.REMAINING_TIME] = enabled }
    suspend fun setPlaybackSpeed(speed: Float) = update { it[Keys.SPEED] = speed.coerceIn(0.5f, 2.5f) }
    suspend fun setCrossfadeSeconds(sec: Int) = update { it[Keys.CROSSFADE] = sec.coerceIn(0, 12) }
    suspend fun setSeekStepSeconds(sec: Int) = update { it[Keys.SEEK_STEP] = sec }
    suspend fun setShuffleEnabled(enabled: Boolean) = update { it[Keys.SHUFFLE] = enabled }
    suspend fun setRepeatMode(mode: Int) = update { it[Keys.REPEAT] = mode.coerceIn(0, 2) }

    suspend fun savePlaybackCheckpoint(trackId: Long, queueIndex: Int, positionMs: Long) = update {
        it[Keys.LAST_TRACK_ID] = trackId
        it[Keys.LAST_QUEUE_INDEX] = queueIndex
        it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
    }

    suspend fun saveEqualizerPresets(json: String) = update { it[Keys.EQ_SAVED]=json }

    suspend fun saveEqualizer(
        enabled: Boolean,
        preset: String,
        bands: List<Int>,
        bassBoost: Int,
        loudnessGainMb: Int,
        bassEnabled: Boolean = bassBoost>0,
        frequenciesHz: List<Float> = emptyList(),
        nativeLevelsMb: List<Int> = emptyList()
    ) = update {
        it[Keys.EQ_ENABLED] = enabled
        it[Keys.EQ_PRESET] = preset
        it[Keys.EQ_BANDS] = EqBands.normalise(bands).joinToString(",")
        it[Keys.BASS_BOOST] = bassBoost.coerceIn(0, 1000)
        it[Keys.BASS_ENABLED] = bassEnabled
        it[Keys.EQ_FREQ] = frequenciesHz.joinToString(",")
        it[Keys.EQ_NATIVE] = nativeLevelsMb.joinToString(",")
        it[Keys.LOUDNESS_GAIN] = loudnessGainMb.coerceIn(-1200, 1200)
    }

    suspend fun setAutoEnrichOnImport(enabled: Boolean) = update { it[Keys.AUTO_ENRICH] = enabled }
    suspend fun setRadarTrendingAlerts(enabled: Boolean) = update { it[Keys.RADAR_TRENDING] = enabled }
    suspend fun setRadarReleaseAlerts(enabled: Boolean) = update { it[Keys.RADAR_RELEASES] = enabled }
    suspend fun setRadarDeviceNotifications(enabled: Boolean) = update { it[Keys.RADAR_PUSH] = enabled }
    suspend fun setRadarRegion(region: String) = update { it[Keys.RADAR_REGION] = region }


    suspend fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        update { prefs ->
            val current = (prefs[Keys.RECENT_SEARCHES] ?: "")
                .split("||")
                .filter { it.isNotBlank() && !it.equals(clean, ignoreCase = true) }
            val updated = (listOf(clean) + current).take(10)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("||")
        }
    }

    suspend fun clearRecentSearches() = update { it[Keys.RECENT_SEARCHES] = "" }

    suspend fun resetThemeDefaults() = update {
        it[Keys.THEME_MODE] = ThemeMode.SYSTEM.name
        it[Keys.PALETTE_ID] = "crimson"
        it[Keys.GLASS_STYLE] = GlassStyle.FROSTED.name
        it[Keys.GLASS_PHASER] = GlassPhaserMode.PRISM.name
        it[Keys.GLASS_BLUR] = 28f
        it[Keys.CORNER_STYLE] = CornerStyle.BALANCED.name
        it[Keys.FONT_PRESET] = FontPreset.FIGTREE.name
        it[Keys.ARTWORK_MODE] = ArtworkMode.ALBUM_COVER.name
        it[Keys.SCRUBBER_STYLE] = ScrubberStyle.CLASSIC.name
        it[Keys.BG_STYLE] = BackgroundStyle.NOW_PLAYING_ART.name
        it[Keys.NP_ART_BG] = true
        it[Keys.BOTTOM_PILL] = true
    }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.neoDataStore.edit(block)
    }
}
