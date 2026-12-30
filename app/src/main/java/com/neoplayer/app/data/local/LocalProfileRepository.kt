package com.neoplayer.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.text.Normalizer
import java.util.Locale

/** Device-only profile. No account, upload or remote identifier is created. */
data class LocalProfile(val name: String, val handle: String, val avatarUri: String? = null)

class LocalProfileRepository(private val context: Context) {
    private val name = stringPreferencesKey("profile_display_name")
    private val handle = stringPreferencesKey("profile_handle")
    private val avatar = stringPreferencesKey("profile_avatar_uri")
    val profile = context.neoDataStore.data.map { p ->
        p[name]?.takeIf { it.isNotBlank() }?.let { LocalProfile(it, p[handle] ?: suggestedHandle(it), p[avatar]) }
    }.distinctUntilChanged()

    suspend fun save(displayName: String, userHandle: String, avatarUri: String?) {
        require(displayName.isNotBlank())
        val cleanHandle = suggestedHandle(userHandle.ifBlank { displayName })
        context.neoDataStore.edit {
            it[name] = displayName.trim().take(80)
            it[handle] = cleanHandle
            if (avatarUri.isNullOrBlank()) it.remove(avatar) else it[avatar] = avatarUri
        }
    }

    companion object {
        fun suggestedHandle(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
            .trim().removePrefix("@").replace(Regex("[^a-z0-9_.]"), "")
            .take(30).ifBlank { "neo.listener" }
    }
}
