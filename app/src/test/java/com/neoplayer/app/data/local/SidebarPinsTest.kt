package com.neoplayer.app.data.local

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.ui.theme.ScrubberStyle
import com.neoplayer.app.ui.theme.GlassStyle
import com.neoplayer.app.ui.theme.CornerStyle
import com.neoplayer.app.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class SidebarPinsTest {
    @Test fun `scrubber defaults classic and both choices survive repository recreation`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PreferencesRepository(context)
        assertEquals(ScrubberStyle.CLASSIC, repository.getSnapshot().scrubberStyle)
        repository.setThemeMode(ThemeMode.LIGHT)
        for (style in listOf(ScrubberStyle.WAVEFORM, ScrubberStyle.CLASSIC)) {
            repository.setScrubberStyle(style)
            val restored = PreferencesRepository(context).getSnapshot()
            assertEquals(style, restored.scrubberStyle)
            assertEquals(ThemeMode.LIGHT, restored.themeMode)
        }
    }
    @Test fun `unknown scrubber restores classic and reset restores default`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PreferencesRepository(context)
        context.neoDataStore.edit { it[stringPreferencesKey("scrubber_style")] = "future" }
        assertEquals(ScrubberStyle.CLASSIC, repository.getSnapshot().scrubberStyle)
        repository.setScrubberStyle(ScrubberStyle.WAVEFORM)
        repository.resetThemeDefaults()
        assertEquals(ScrubberStyle.CLASSIC, PreferencesRepository(context).getSnapshot().scrubberStyle)
    }
    @Test fun `pin changes persist through repository recreation without changing unrelated preferences`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PreferencesRepository(context)
        repository.setThemeMode(ThemeMode.DARK)
        repository.toggleSidebarPin("playlist:42")
        repository.toggleSidebarPin("folder:ABCD:Music/Live")
        val restored = PreferencesRepository(context).getSnapshot()
        assertEquals(setOf("playlist:42", "folder:ABCD:Music/Live"), restored.sidebarPins)
        assertEquals(ThemeMode.DARK, restored.themeMode)
        repository.toggleSidebarPin("playlist:42")
        assertEquals(setOf("folder:ABCD:Music/Live"), repository.getSnapshot().sidebarPins)
        assertEquals(ThemeMode.DARK, repository.getSnapshot().themeMode)
    }
    @Test fun `removed and unknown saved materials safely restore frosted without changing user geometry`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PreferencesRepository(context)
        repository.setGlassBlur(21f)
        repository.setCornerStyle(CornerStyle.BALANCED)
        for (legacy in listOf("OS_26", "IOS_GLASS", "future_unknown_material")) {
            context.neoDataStore.edit { it[stringPreferencesKey("glass_style")] = legacy }
            val restored = PreferencesRepository(context).getSnapshot()
            assertEquals(GlassStyle.FROSTED, restored.glassStyle)
            assertEquals(21f, restored.glassBlurPx)
            assertEquals(CornerStyle.BALANCED, restored.cornerStyle)
        }
        assertFalse(GlassStyle.entries.any { it.name == "OS_26" })
        repository.setGlassStyle(GlassStyle.CLEAR)
        assertEquals(GlassStyle.CLEAR, repository.getSnapshot().glassStyle)
        assertEquals(21f, repository.getSnapshot().glassBlurPx)
    }
    @Test fun `light dark and system preferences survive recreation and unknown values fall back safely`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (mode in ThemeMode.entries) {
            PreferencesRepository(context).setThemeMode(mode)
            assertEquals(mode, PreferencesRepository(context).getSnapshot().themeMode)
        }
        context.neoDataStore.edit { it[stringPreferencesKey("theme_mode")] = "unknown" }
        assertEquals(ThemeMode.DARK, PreferencesRepository(context).getSnapshot().themeMode)
    }
    @Test fun `connected playlist consent defaults off and persists explicit opt in and opt out`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.neoDataStore.edit { it.clear() }
        val repository = PreferencesRepository(context)
        assertFalse(repository.getSnapshot().allowConnectedPlaylistIntelligence)

        repository.setAllowConnectedPlaylistIntelligence(true)
        assertTrue(PreferencesRepository(context).getSnapshot().allowConnectedPlaylistIntelligence)

        repository.setAllowConnectedPlaylistIntelligence(false)
        assertFalse(PreferencesRepository(context).getSnapshot().allowConnectedPlaylistIntelligence)
    }
}
