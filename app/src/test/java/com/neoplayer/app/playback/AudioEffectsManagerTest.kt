package com.neoplayer.app.playback

import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.flow.first
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],application=android.app.Application::class)
class AudioEffectsManagerTest {
    private open class Effect : NativeEffect {
        override var hasControl=true
        override var enabled=false
        var closed=false
        var callback: (()->Unit)?=null
        override fun enable(value: Boolean) { check(!closed);enabled=value }
        override fun onControlChanged(callback: ()->Unit) { this.callback=callback }
        override fun close() { closed=true }
    }
    private class Eq : Effect(),NativeEqualizer {
        override val centres=listOf(60f,230f,910f,3600f,14000f)
        override val range=-700..900
        val levels=MutableList(5) { 0 }
        override fun level(index: Int)=levels[index]
        override fun setLevel(index: Int,mb: Int) { check(!closed);levels[index]=mb }
    }
    private class Bass : Effect(),NativeBass {
        override var adjustable=true
        override var strength=0
        override fun strength(value: Int) { strength=value }
    }
    private class Loud : Effect(),NativeLoudness { var mb=0;override fun gain(mb: Int) { this.mb=mb } }
    private class Factory : AudioEffectFactory {
        val eqs=mutableListOf<Eq>();val basses=mutableListOf<Bass>();val louds=mutableListOf<Loud>()
        val sessions=mutableListOf<Int>()
        var fail=false
        override fun equalizer(session: Int): NativeEqualizer { sessions+=session;check(!fail) { "unsupported" };return Eq().also { eqs+=it } }
        override fun bass(session: Int): NativeBass { check(!fail);return Bass().also { basses+=it } }
        override fun loudness(session: Int): NativeLoudness { check(!fail);return Loud().also { louds+=it } }
    }
    @Test fun `bass is independent and native readback is published`() {
        val f=Factory();val manager=AudioEffectsManager(f) { 0L }
        manager.updateSettings(AudioEffectSettings(bassStrength=650,bassEnabled=true))
        manager.attachToAudioSession(42)
        assertFalse(f.eqs.single().enabled)
        assertTrue(f.basses.single().enabled)
        assertEquals(650,manager.state.value.bassStrength)
        manager.updateSettings(AudioEffectSettings(bassStrength=650,bassEnabled=false))
        assertFalse(f.basses.single().enabled)
    }
    @Test fun `all device bands use supported range and exact native frequency curve`() {
        val f=Factory();val manager=AudioEffectsManager(f) { 0L }
        manager.attachToAudioSession(42)
        manager.updateSettings(AudioEffectSettings(eqEnabled=true,frequenciesHz=f.eqs.single().centres,
            nativeLevelsMb=listOf(-1500,200,300,400,1800)))
        assertEquals(listOf(-700,200,300,400,900),manager.state.value.levelsMb)
        assertEquals(5,manager.state.value.frequenciesHz.size)
    }
    @Test fun `same healthy session does not duplicate and invalid session releases`() {
        val f=Factory();val manager=AudioEffectsManager(f) { 0L }
        manager.attachToAudioSession(42);manager.attachToAudioSession(42)
        assertEquals(1,f.eqs.size)
        manager.attachToAudioSession(0)
        assertTrue(f.eqs.single().closed);assertTrue(f.basses.single().closed);assertTrue(f.louds.single().closed)
        assertEquals(0,manager.state.value.sessionId)
        manager.attachToAudioSession(43)
        assertEquals(listOf(42,43),f.sessions)
    }
    @Test fun `failed same session can retry without hot looping`() {
        val f=Factory();var time=0L;f.fail=true
        val manager=AudioEffectsManager(f) { time }
        manager.attachToAudioSession(42)
        assertTrue(manager.state.value.errors.isNotEmpty())
        manager.attachToAudioSession(42);assertEquals(1,f.sessions.size)
        f.fail=false;time=5001;manager.attachToAudioSession(42)
        assertTrue(manager.state.value.eqAvailable);assertTrue(manager.state.value.errors.isEmpty())
    }
    @Test fun `control recovery reapplies desired configuration`() {
        val f=Factory();val manager=AudioEffectsManager(f) { 0L }
        manager.attachToAudioSession(42)
        val eq=f.eqs.single();eq.hasControl=false;eq.callback!!()
        manager.updateSettings(AudioEffectSettings(eqEnabled=true,bandsMb=List(10) { 300 }))
        assertFalse(manager.state.value.eqEnabled)
        assertTrue(manager.state.value.errors.any { it.contains("Control unavailable") })
        eq.hasControl=true;eq.callback!!()
        assertTrue(manager.state.value.eqEnabled);assertEquals(List(5) { 300 },eq.levels)
    }
    @Test fun `session recreation preserves desired state and releases obsolete handles`() {
        val f=Factory();val manager=AudioEffectsManager(f) { 0L }
        manager.updateSettings(AudioEffectSettings(eqEnabled=true,bassEnabled=true,bassStrength=400))
        manager.attachToAudioSession(42);manager.attachToAudioSession(99)
        assertTrue(f.eqs.first().closed);assertTrue(f.basses.first().closed)
        assertTrue(f.eqs.last().enabled);assertEquals(400,f.basses.last().strength)
        manager.release();manager.release()
        assertTrue(f.eqs.last().closed)
    }
    @Test fun `persisted native curve bass enable and negative gain restore from repository`() = kotlinx.coroutines.runBlocking {
        val context=org.robolectric.RuntimeEnvironment.getApplication()
        val repository=com.neoplayer.app.data.local.PreferencesRepository(context)
        repository.saveEqualizer(true,"My headphones",EqBands.flat(),750,-600,true,listOf(80f,1000f,12000f),listOf(-200,100,400))
        val restored=com.neoplayer.app.data.local.PreferencesRepository(context).preferencesFlow.first()
        assertTrue(restored.bassBoostEnabled)
        assertEquals(750,restored.bassBoostLevel)
        assertEquals(-600,restored.loudnessGainMb)
        assertEquals(listOf(80f,1000f,12000f),restored.eqFrequenciesHz)
        assertEquals(listOf(-200,100,400),restored.eqNativeLevelsMb)
        assertEquals("My headphones",restored.equalizerPreset)
    }
    @Test fun `named user preset survives serialization with source bands`() {
        val item=SavedEqualizerPreset("My headphones",listOf(100f,1000f,10000f),listOf(-100,200,-300))
        assertEquals(listOf(item),SavedEqualizerPresets.decode(SavedEqualizerPresets.encode(listOf(item))))
        assertTrue(SavedEqualizerPresets.decode("not json").isEmpty())
    }
    @Test fun `controller prevents stale persistence echo from undoing immediate gesture`() {
        val bridge=AudioEffectsController();val token=Any();val seen=mutableListOf<AudioEffectSettings>()
        bridge.bind(token,{ seen+=it },{})
        val desired=AudioEffectSettings(eqEnabled=true)
        bridge.submit(desired);bridge.acceptPersisted(AudioEffectSettings())
        assertEquals(desired,seen.last())
        bridge.acceptPersisted(desired)
        bridge.unbind(Any());bridge.publish(token,AudioEffectsState(sessionId=42))
        assertEquals(42,bridge.state.value.sessionId)
        bridge.unbind(token);assertEquals(0,bridge.state.value.sessionId)
    }
    @Test fun `native curve interpolates in log frequency and headroom ignores disabled boosts`() {
        val settings=AudioEffectSettings(frequenciesHz=listOf(100f,10000f),nativeLevelsMb=listOf(-600,600))
        assertEquals(0,effectCurveAt(settings,1000f))
        assertEquals(-600,effectCurveAt(settings,20f))
        assertEquals(0,effectHeadroomMb(settings))
        assertEquals(1200,effectHeadroomMb(settings.copy(eqEnabled=true,bassEnabled=true,bassStrength=800)))
    }
}
