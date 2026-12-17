package com.neoplayer.app.data.local

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
    @Test fun `pin changes persist through repository recreation without changing unrelated preferences`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PreferencesRepository(context)
        repository.setThemeMode(ThemeMode.LIGHT)
        repository.toggleSidebarPin("playlist:42")
        repository.toggleSidebarPin("folder:ABCD:Music/Live")
        val restored = PreferencesRepository(context).getSnapshot()
        assertEquals(setOf("playlist:42", "folder:ABCD:Music/Live"), restored.sidebarPins)
        assertEquals(ThemeMode.LIGHT, restored.themeMode)
        repository.toggleSidebarPin("playlist:42")
        assertEquals(setOf("folder:ABCD:Music/Live"), repository.getSnapshot().sidebarPins)
        assertEquals(ThemeMode.LIGHT, repository.getSnapshot().themeMode)
    }
    @Test fun `OS 26 material persists atomic defaults and permits manual blur geometry overrides`() = runBlocking {
        val repository = PreferencesRepository(ApplicationProvider.getApplicationContext<Context>())
        repository.setGlassStyle(GlassStyle.OS_26)
        val selected = repository.getSnapshot()
        assertEquals(GlassStyle.OS_26, selected.glassStyle)
        assertEquals(32f, selected.glassBlurPx)
        assertEquals(CornerStyle.PILLOWY, selected.cornerStyle)
        repository.setGlassBlur(21f)
        repository.setCornerStyle(CornerStyle.BALANCED)
        val restored = PreferencesRepository(ApplicationProvider.getApplicationContext<Context>()).getSnapshot()
        assertEquals(GlassStyle.OS_26, restored.glassStyle)
        assertEquals(21f, restored.glassBlurPx)
        assertEquals(CornerStyle.BALANCED, restored.cornerStyle)
        repository.setGlassStyle(GlassStyle.FROSTED)
        assertEquals(21f, repository.getSnapshot().glassBlurPx)
    }

}
