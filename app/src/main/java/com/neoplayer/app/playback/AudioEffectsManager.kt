package com.neoplayer.app.playback

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ln
import kotlin.math.roundToInt

/** Persisted intent, separate from native acknowledgement. Empty native curve means legacy preset. */
data class AudioEffectSettings(
    val eqEnabled: Boolean=false, val bandsMb: List<Int> = EqBands.flat(),
    val bassStrength: Int=0, val bassEnabled: Boolean=false, val loudnessMb: Int=0,
    val frequenciesHz: List<Float> = emptyList(), val nativeLevelsMb: List<Int> = emptyList()
)
data class AudioEffectsState(
    val sessionId: Int=0, val attached: Boolean=false,
    val frequenciesHz: List<Float> = emptyList(), val levelsMb: List<Int> = emptyList(),
    val minMb: Int=0, val maxMb: Int=0, val eqAvailable: Boolean=false, val eqEnabled: Boolean=false,
    val bassAvailable: Boolean=false, val bassAdjustable: Boolean=false, val bassEnabled: Boolean=false,
    val bassStrength: Int=0, val loudnessAvailable: Boolean=false, val loudnessEnabled: Boolean=false,
    val errors: List<String> = emptyList(),val preampSupported: Boolean=false,val preampMb: Int=0
)
internal fun effectCurveAt(settings: AudioEffectSettings,frequency: Float): Int {
    val points=settings.frequenciesHz.zip(settings.nativeLevelsMb).filter { it.first.isFinite() && it.first>0 }
        .distinctBy { it.first }.sortedBy { it.first }
    if(points.isEmpty()) return EqBands.valueAt(settings.bandsMb,frequency)
    if(frequency<=points.first().first) return points.first().second
    if(frequency>=points.last().first) return points.last().second
    val pair=points.zipWithNext().first { frequency>=it.first.first && frequency<=it.second.first }
    val t=(ln(frequency.toDouble())-ln(pair.first.first.toDouble()))/(ln(pair.second.first.toDouble())-ln(pair.first.first.toDouble()))
    return (pair.first.second+(pair.second.second-pair.first.second)*t).roundToInt()
}

/** Narrow ports make ownership/failure/session tests independent of vendor DSP and Robolectric stubs. */
internal interface NativeEffect : AutoCloseable {
    val hasControl: Boolean
    val enabled: Boolean
    fun enable(value: Boolean)
    fun onControlChanged(callback: ()->Unit)
}
internal interface NativeEqualizer : NativeEffect {
    val centres: List<Float>
    val range: IntRange
    fun level(index: Int): Int
    fun setLevel(index: Int,mb: Int)
}
internal interface NativeBass : NativeEffect {
    val adjustable: Boolean
    val strength: Int
    fun strength(value: Int)
}
internal interface NativeLoudness : NativeEffect { fun gain(mb: Int) }
internal interface AudioEffectFactory {
    fun equalizer(session: Int): NativeEqualizer
    fun bass(session: Int): NativeBass
    fun loudness(session: Int): NativeLoudness
}
private open class AndroidEffect(private val effect: AudioEffect) : NativeEffect {
    override val hasControl get()=effect.hasControl()
    override val enabled get()=effect.enabled
    override fun enable(value: Boolean) { check(effect.setEnabled(value)==AudioEffect.SUCCESS) { "Native enable rejected" } }
    override fun onControlChanged(callback: ()->Unit) { effect.setControlStatusListener { _,_ -> callback() } }
    override fun close() { effect.setControlStatusListener(null);effect.release() }
}
private object AndroidEffectFactory : AudioEffectFactory {
    override fun equalizer(session: Int): NativeEqualizer {
        val eq=Equalizer(0,session)
        return object : AndroidEffect(eq),NativeEqualizer {
            override val centres get()=(0 until eq.numberOfBands.toInt()).map { eq.getCenterFreq(it.toShort())/1000f }
            override val range get()=eq.bandLevelRange.let { require(it.size>=2 && it[0]<it[1]);it[0].toInt()..it[1].toInt() }
            override fun level(index: Int)=eq.getBandLevel(index.toShort()).toInt()
            override fun setLevel(index: Int,mb: Int) { eq.setBandLevel(index.toShort(),mb.toShort()) }
        }
    }
    override fun bass(session: Int): NativeBass {
        val bb=BassBoost(0,session)
        return object : AndroidEffect(bb),NativeBass {
            override val adjustable get()=bb.strengthSupported
            override val strength get()=bb.roundedStrength.toInt()
            override fun strength(value: Int) { bb.setStrength(value.toShort()) }
        }
    }
    override fun loudness(session: Int): NativeLoudness {
        val le=LoudnessEnhancer(session)
        return object : AndroidEffect(le),NativeLoudness { override fun gain(mb: Int) { le.setTargetGain(mb) } }
    }
}

/** One owner per decoder session. Never creates a global/session-zero effect or a Stage effect. */
class AudioEffectsManager internal constructor(private val factory: AudioEffectFactory,private val clock: ()->Long) {
    constructor(): this(AndroidEffectFactory,SystemClock::elapsedRealtime)
    data class HardwareInfo(val available: Boolean=false,val hardwareCentreHz: List<Float> = emptyList(),val minMb: Int=0,val maxMb: Int=0)
    private val mutable=MutableStateFlow(AudioEffectsState())
    val state=mutable.asStateFlow()
    val hardware get()=state.value.let { HardwareInfo(it.eqAvailable,it.frequenciesHz,it.minMb,it.maxMb) }
    private var eq: NativeEqualizer?=null
    private var bass: NativeBass?=null
    private var loudness: NativeLoudness?=null
    private var session=0
    private var settings=AudioEffectSettings()
    private var lastAttempt=Long.MIN_VALUE
    private var attempts=0
    private var applying=false
    private val failures=linkedMapOf<String,String>()
    @Synchronized fun attachToAudioSession(audioSessionId: Int,force: Boolean=false) {
        if(audioSessionId<=0) { release();return }
        val changed=session!=audioSessionId
        if(changed) { release();session=audioSessionId;attempts=0 }
        val healthy=eq!=null && bass!=null && loudness!=null
        if(!changed && healthy) { if(force) applyAll();return }
        if(!changed && !force && (attempts>=3 || (lastAttempt!=Long.MIN_VALUE && clock()-lastAttempt<5000))) return
        attempts++;lastAttempt=clock()
        fun <T: NativeEffect> create(name: String,block: ()->T): T? = try {
            block().also { device ->
                try { device.onControlChanged { synchronized(this@AudioEffectsManager) { applyAll() } } }
                catch(t: Exception) { device.close();throw t }
                failures.remove(name)
            }
        } catch(t: Exception) { failure(name,t);null }
        if(eq==null) eq=create("Equalizer") {
            factory.equalizer(session).also { device ->
                try { require(device.centres.isNotEmpty() && device.centres.all { it.isFinite() && it>0 });device.range }
                catch(t: Exception) { device.close();throw t }
            }
        }
        if(bass==null) bass=create("Bass Boost") { factory.bass(session) }
        if(loudness==null) loudness=create("Loudness") { factory.loudness(session) }
        applyAll()
    }
    @Synchronized fun updateSettings(value: AudioEffectSettings) { if(settings==value && mutable.value.attached) return;settings=value;applyAll() }
    @Synchronized fun updateSettings(eqEnabled: Boolean,bandsMb: List<Int>,bassBoost: Int=0,loudnessGainMb: Int) =
        updateSettings(AudioEffectSettings(eqEnabled,bandsMb,bassBoost,bassBoost>0,loudnessGainMb))
    @Synchronized fun retry() {
        val id=session
        release()
        if(id>0) attachToAudioSession(id,true)
    }
    private fun failure(name: String,t: Exception) {
        val message="$name: ${t.message ?: t.javaClass.simpleName}"
        if(failures[name]!=message) Log.w("NeoAudioEffects",message,t)
        failures[name]=message
    }
    private fun applyAll() {
        if(applying) return
        applying=true
        try {
            fun configure(name: String,device: NativeEffect?,action: ()->Unit) {
                if(device==null) return
                try {
                    if(!device.hasControl) { failure(name,IllegalStateException("Control unavailable (another effect owner or route)"));return }
                    action();failures.remove(name)
                } catch(t: Exception) {
                    failure(name,t)
                    try { device.close() } catch(close: Exception) { failure("$name release",close) }
                    when(name) { "Equalizer" -> eq=null;"Bass Boost" -> bass=null;"Loudness" -> loudness=null }
                }
            }
            configure("Equalizer",eq) {
                val device=eq!!
                device.centres.forEachIndexed { i,hz -> device.setLevel(i,effectCurveAt(settings,hz).coerceIn(device.range)) }
                device.enable(settings.eqEnabled)
                check(device.enabled==settings.eqEnabled) { "Enable readback mismatch" }
            }
            configure("Bass Boost",bass) {
                val device=bass!!
                if(device.adjustable) device.strength(settings.bassStrength.coerceIn(0,1000))
                // Independent of EQ. Fixed-strength devices still have a truthful on/off effect.
                device.enable(settings.bassEnabled && settings.bassStrength>0)
                check(device.enabled==(settings.bassEnabled && settings.bassStrength>0)) { "Enable readback mismatch" }
            }
            configure("Loudness",loudness) {
                val device=loudness!!
                device.gain(settings.loudnessMb.coerceIn(0,1200));device.enable(settings.loudnessMb>0)
            }
            fun <T> read(name: String,fallback: T,block: ()->T): T = try { block() } catch(t: Exception) { failure(name,t);fallback }
            val frequencies=read("Equalizer",emptyList()) { eq?.centres.orEmpty() }
            val levels=read("Equalizer",emptyList()) { frequencies.indices.map { eq!!.level(it) } }
            val range=read("Equalizer",0..0) { eq?.range ?: 0..0 }
            mutable.value=AudioEffectsState(session,session>0,frequencies,levels,range.first,range.last,
                eq!=null,read("Equalizer",false) { eq?.enabled==true && eq?.hasControl==true },
                bass!=null,read("Bass Boost",false) { bass?.adjustable==true },
                read("Bass Boost",false) { bass?.enabled==true && bass?.hasControl==true },
                read("Bass Boost",0) { bass?.strength ?: 0 },loudness!=null,
                read("Loudness",false) { loudness?.enabled==true && loudness?.hasControl==true },failures.values.toList())
        } finally { applying=false }
    }
    @Synchronized fun release() {
        listOf("Equalizer" to eq,"Bass Boost" to bass,"Loudness" to loudness).forEach { (name,device) ->
            if(device!=null) {
                try { if(device.hasControl) device.enable(false) } catch(t: Exception) { failure(name,t) }
                try { device.close() } catch(t: Exception) { failure(name,t) }
            }
        }
        eq=null;bass=null;loudness=null;session=0;attempts=0;lastAttempt=Long.MIN_VALUE
        mutable.value=AudioEffectsState(errors=failures.values.toList())
        failures.clear()
    }
}
