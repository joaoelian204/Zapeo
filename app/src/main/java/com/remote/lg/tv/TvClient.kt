package com.remote.lg.tv

import com.google.gson.JsonObject

/**
 * Contrato común para los dos tipos de televisor soportados:
 *  - LG webOS (SSAP, puerto 3000)
 *  - Android TV / Google TV (Remote v2, TLS 6466/6467)
 *
 * La interfaz permite que el ViewModel y la UI funcionen igual con ambos.
 */
interface TvClient {

    val platform: TvPlatform
    val isConnected: Boolean

    var onEvent: ((String, JsonObject) -> Unit)?
    var onDisconnected: (() -> Unit)?

    /** Conecta y deja el cliente listo. `onPrompted` se llama cuando la TV pide aceptar. */
    fun connect(knownKey: String?, registerTimeoutMs: Long = 20_000, onPrompted: () -> Unit): Boolean

    fun disconnect()
    fun connectPointer(): Boolean

    // Entrada
    fun sendButton(name: String)
    fun sendMove(dx: Int, dy: Int, drag: Boolean = false)
    fun sendClick()
    fun sendScroll(dx: Int, dy: Int)

    // Comandos
    fun volumeUp(): Boolean
    fun volumeDown(): Boolean
    fun setMute(on: Boolean): Boolean
    fun getVolume(): Int
    fun getMute(): Boolean
    fun channelUp(): Boolean
    fun channelDown(): Boolean
    fun play(): Boolean
    fun pause(): Boolean
    fun stop(): Boolean
    fun rewind(): Boolean
    fun fastForward(): Boolean
    /** Alterna reproducir/pausa con una sola tecla. False si la TV no la tiene. */
    fun playPause(): Boolean = false
    fun powerOff(): Boolean

    fun launchApp(appId: String, params: JsonObject? = null): Boolean
    fun openTvSearch(): Boolean
    fun openTvSettings(target: String = "general"): Boolean
    fun getForegroundApp(): String
    /** Abre la app ya con la búsqueda hecha, si la app lo permite. */
    fun searchInApp(appId: String, query: String): Boolean = false

    // Teclado / texto
    /** Prepara el canal de texto (LG necesita registrar el teclado remoto). */
    fun prepareIme(): Boolean = true
    fun insertText(text: String, replace: Boolean = false): Boolean
    fun deleteCharacters(count: Int): Boolean
    fun sendEnterKey(): Boolean

    // Información
    fun getSystemInfo(): JsonObject?
    fun getMacAddress(): String?
    fun listApps(): List<AppInfo>
    fun deviceName(): String
    fun deviceVendor(): String

    // Emparejamiento (solo Android TV)
    val needsPairing: Boolean
    fun beginPairing(): Boolean
    fun completePairing(code: String): Boolean
}
