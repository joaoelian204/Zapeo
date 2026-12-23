package com.remote.lg.data

import android.content.Context
import android.content.SharedPreferences
import com.remote.lg.power.IrBrand
import com.remote.lg.tv.TvPlatform

/** Modo de color elegido en Ajustes. */
enum class ThemeMode(val key: String, val label: String) {
    DARK("dark", "Oscuro"),
    LIGHT("light", "Claro"),
    SYSTEM("system", "Sistema");

    companion object {
        fun fromKey(key: String?): ThemeMode = values().firstOrNull { it.key == key } ?: DARK
    }
}

/**
 * Acceso tipado a todo lo que la app guarda en el teléfono.
 *
 * Las claves son las mismas que usaban las versiones anteriores, así que la
 * configuración y los televisores guardados se conservan al actualizar.
 */
class AppPreferences(context: Context) {

    /** Configuración de la TV y del mando (nombre histórico: "tv_config"). */
    val tvPrefs: SharedPreferences =
        context.getSharedPreferences("tv_config", Context.MODE_PRIVATE)

    /** Estado de la interfaz: bienvenida y permisos ya pedidos. */
    private val uiPrefs: SharedPreferences =
        context.getSharedPreferences("mi_mando_ui", Context.MODE_PRIVATE)

    // ---- Bienvenida y permisos ----
    var onboardingCompleted: Boolean
        get() = uiPrefs.getBoolean("onboarding_completed", false)
        set(value) = uiPrefs.edit().putBoolean("onboarding_completed", value).apply()

    var askedNotifications: Boolean
        get() = uiPrefs.getBoolean("asked_notifications", false)
        set(value) = uiPrefs.edit().putBoolean("asked_notifications", value).apply()

    // ---- Última TV activa (respaldo de los perfiles) ----
    var lastIp: String
        get() = tvPrefs.getString("ip", "").orEmpty()
        set(value) = tvPrefs.edit().putString("ip", value).apply()

    var lastPlatform: TvPlatform
        get() = runCatching { TvPlatform.valueOf(tvPrefs.getString("platform", "LG") ?: "LG") }
            .getOrDefault(TvPlatform.LG)
        set(value) = tvPrefs.edit().putString("platform", value.name).apply()

    var wolMac: String
        get() = tvPrefs.getString("wol_mac", "").orEmpty()
        set(value) = tvPrefs.edit().putString("wol_mac", value).apply()

    // ---- Búsqueda ----
    var searchAppId: String?
        get() = tvPrefs.getString("search_app", null)
        set(value) = tvPrefs.edit().putString("search_app", value).apply()

    // ---- Infrarrojo ----
    var irEnabled: Boolean
        get() = tvPrefs.getBoolean("ir_enabled", true)
        set(value) = tvPrefs.edit().putBoolean("ir_enabled", value).apply()

    var irBrand: IrBrand
        get() = runCatching { IrBrand.valueOf(tvPrefs.getString("ir_brand", "LG") ?: "LG") }
            .getOrDefault(IrBrand.LG)
        set(value) = tvPrefs.edit().putString("ir_brand", value.name).apply()

    // ---- Apariencia ----
    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(tvPrefs.getString("theme_mode", ThemeMode.DARK.key))
        set(value) = tvPrefs.edit().putString("theme_mode", value.key).apply()

    var accentIndex: Int
        get() = tvPrefs.getInt("accent_index", 0)
        set(value) = tvPrefs.edit().putInt("accent_index", value).apply()

    var fontScale: Float
        get() = tvPrefs.getFloat("font_scale", 1f)
        set(value) = tvPrefs.edit().putFloat("font_scale", value).apply()

    // ---- Teclado ----
    var liveTyping: Boolean
        get() = tvPrefs.getBoolean("live_typing", false)
        set(value) = tvPrefs.edit().putBoolean("live_typing", value).apply()

    var textHistory: List<String>
        get() = tvPrefs.getString("text_history", "").orEmpty().split("\n").filter { it.isNotBlank() }
        set(value) {
            if (value.isEmpty()) tvPrefs.edit().remove("text_history").apply()
            else tvPrefs.edit().putString("text_history", value.joinToString("\n")).apply()
        }

    // ---- Orden y visibilidad de apps ----
    var appOrder: List<String>
        get() = tvPrefs.getString("app_order", "").orEmpty().split(",").filter { it.isNotBlank() }
        set(value) = tvPrefs.edit().putString("app_order", value.joinToString(",")).apply()

    var hiddenApps: Set<String>
        get() = tvPrefs.getStringSet("hidden_apps", emptySet())?.toSet() ?: emptySet()
        set(value) = tvPrefs.edit().putStringSet("hidden_apps", value).apply()
}
