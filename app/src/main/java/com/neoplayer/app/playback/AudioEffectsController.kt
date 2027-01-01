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
    private var persistenceError: String?=null
    fun bind(token: Any,apply: (AudioEffectSettings)->Unit,retry: ()->Unit) {
        owner=token;sink=apply;retrySink=retry;apply(pending ?: desired)
    }
    fun unbind(token: Any) { if(owner===token) { owner=null;sink=null;retrySink=null;mutable.value=AudioEffectsState() } }
    fun submit(settings: AudioEffectSettings) { pending=settings;desired=settings;sink?.invoke(settings) }
    fun acceptPersisted(settings: AudioEffectSettings) {
        val waiting=pending
        if(waiting!=null && waiting!=settings) return
        pending=null;desired=settings;persistenceError=null;sink?.invoke(settings)
    }
    fun persistenceFailed(message: String) { persistenceError=message;mutable.value=mutable.value.copy(errors=(mutable.value.errors+message).distinct()) }
    fun publish(token: Any,state: AudioEffectsState) { if(owner===token) mutable.value=state.copy(errors=(state.errors+listOfNotNull(persistenceError)).distinct()) }
    fun retry() { retrySink?.invoke() }
}

/** Conservative attenuation before native boosts, not a promise about vendor peak response. */
internal fun effectHeadroomMb(settings: AudioEffectSettings): Int {
    val eq=if(settings.eqEnabled) (settings.nativeLevelsMb.ifEmpty { settings.bandsMb }.maxOrNull() ?: 0).coerceAtLeast(0) else 0
    return eq+(if(settings.bassEnabled && settings.bassStrength>0) 600 else 0)
}

/** Named user curves retain their source frequencies when restored on a different device. */
data class SavedEqualizerPreset(val name: String,val frequenciesHz: List<Float>,val levelsMb: List<Int>)
internal object SavedEqualizerPresets {
    fun decode(json: String): List<SavedEqualizerPreset> = try {
        val array=org.json.JSONArray(json)
        (0 until minOf(array.length(),50)).mapNotNull { index ->
            val item=array.optJSONObject(index) ?: return@mapNotNull null
            val hz=item.optJSONArray("hz") ?: return@mapNotNull null
            val mb=item.optJSONArray("mb") ?: return@mapNotNull null
            val name=item.optString("name").trim().take(60)
            if(name.isEmpty() || hz.length()!=mb.length() || hz.length() !in 1..128) return@mapNotNull null
            val frequencies=(0 until hz.length()).map { hz.optDouble(it,Double.NaN).toFloat() }
            if(frequencies.any { !it.isFinite() || it<=0 }) return@mapNotNull null
            SavedEqualizerPreset(name,frequencies,(0 until mb.length()).map { mb.optInt(it).coerceIn(-32768,32767) })
        }
    } catch(_: org.json.JSONException) { emptyList() }
    fun encode(items: List<SavedEqualizerPreset>): String = org.json.JSONArray().apply {
        items.take(50).forEach { item -> put(org.json.JSONObject().put("name",item.name).put("hz",org.json.JSONArray(item.frequenciesHz)).put("mb",org.json.JSONArray(item.levelsMb))) }
    }.toString()
}
