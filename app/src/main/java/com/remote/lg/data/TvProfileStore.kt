package com.remote.lg.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

/**
 * Guarda los televisores que la persona nombró, con su clave de
 * emparejamiento y la MAC para encenderlos por red. Todo queda en el teléfono.
 */
class TvProfileStore(
    private val prefs: AppPreferences,
    private val gson: Gson = Gson()
) {
    private val profilesKey = "saved_tv_profiles"
    private val selectedKey = "selected_tv_profile"

    fun load(): List<TvProfile> {
        val type = object : TypeToken<List<TvProfile>>() {}.type
        val saved = runCatching {
            gson.fromJson<List<TvProfile>>(prefs.tvPrefs.getString(profilesKey, null), type).orEmpty()
        }.getOrDefault(emptyList())
        if (saved.isNotEmpty()) return saved

        // Migración desde versiones que guardaban una sola TV.
        val legacyIp = prefs.lastIp
        if (legacyIp.isBlank()) return emptyList()
        val profile = TvProfile(
            id = UUID.randomUUID().toString(),
            label = "Mi TV",
            ip = legacyIp,
            platform = prefs.lastPlatform,
            clientKey = prefs.tvPrefs.getString("client_key", null),
            wolMac = prefs.wolMac
        )
        save(listOf(profile), profile.id)
        return listOf(profile)
    }

    fun selectedId(): String? = prefs.tvPrefs.getString(selectedKey, null)

    fun save(profiles: List<TvProfile>, selectedId: String?) {
        prefs.tvPrefs.edit()
            .putString(profilesKey, gson.toJson(profiles))
            .putString(selectedKey, selectedId)
            .apply()
    }
}
