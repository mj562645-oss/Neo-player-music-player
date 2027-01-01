package com.neoplayer.app.playback

import com.neoplayer.app.data.local.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal fun UserPreferences.effectSettings()=AudioEffectSettings(equalizerEnabled,bandLevels,bassBoostLevel,
    bassBoostEnabled,loudnessGainMb,eqFrequenciesHz,eqNativeLevelsMb)

/** Single-process service/UI bridge, never owns native handles or persists from an audio callback. */
class AudioEffectsController {
    private val mutable=MutableStateFlow(AudioEffectsState())
    val state=mutable.asStateFlow()
    private var owner: Any?=null
    private var sink: ((AudioEffectSettings)->Unit)?=null
    private var retrySink: (()->Unit)?=null
    private var pending: AudioEffectSettings?=null
    private var desired=AudioEffectSettings()
    fun bind(token: Any,apply: (AudioEffectSettings)->Unit,retry: ()->Unit) {
        owner=token;sink=apply;retrySink=retry;apply(pending ?: desired)
    }
    fun unbind(token: Any) { if(owner===token) { owner=null;sink=null;retrySink=null;mutable.value=AudioEffectsState() } }
    fun submit(settings: AudioEffectSettings) { pending=settings;desired=settings;sink?.invoke(settings) }
    fun acceptPersisted(settings: AudioEffectSettings) {
        val waiting=pending
        if(waiting!=null && waiting!=settings) return
        pending=null;desired=settings;sink?.invoke(settings)
    }
    fun persistenceFailed(message: String) { mutable.value=mutable.value.copy(errors=mutable.value.errors+message) }
    fun publish(token: Any,state: AudioEffectsState) { if(owner===token) mutable.value=state }
    fun retry() { retrySink?.invoke() }
}

/** Conservative attenuation before native boosts, not a promise about vendor peak response. */
internal fun effectHeadroomMb(settings: AudioEffectSettings): Int {
    val eq=if(settings.eqEnabled) (settings.nativeLevelsMb.ifEmpty { settings.bandsMb }.maxOrNull() ?: 0).coerceAtLeast(0) else 0
    return eq+(if(settings.bassEnabled && settings.bassStrength>0) 600 else 0)
}
