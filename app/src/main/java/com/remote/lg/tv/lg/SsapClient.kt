package com.remote.lg.tv.lg

import com.remote.lg.tv.AppInfo
import com.remote.lg.tv.TvClient
import com.remote.lg.tv.TvPlatform
import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Cliente SSAP (webOS) — reimplementación en Kotlin del protocolo de pywebostv.
 * Se conecta directo a la TV LG por WebSocket (puerto 3000) sin intermediarios.
 */
class SsapClient(private val host: String) : TvClient {

    companion object {
        // Firma "test" que pywebostv y el mando oficial LG usan para registrarse.
        private const val SIGNATURE =
            "eyJhbGdvcml0aG0iOiJSU0EtU0hBMjU2Iiwia2V5SWQiOiJ0ZXN0LXNpZ25pbm" +
            "ctY2VydCIsInNpZ25hdHVyZVZlcnNpb24iOjF9.hrVRgjCwXVvE2OOSpDZ58hR" +
            "+59aFNwYDyjQgKk3auukd7pcegmE2CzPCa0bJ0ZsRAcKkCTJrWo5iDzNhMBWRy" +
            "aMOv5zWSrthlf7G128qvIlpMT0YNY+n/FaOHE73uLrS/g7swl3/qH/BGFG2Hu4" +
            "RlL48eb3lLKqTt2xKHdCs6Cd4RMfJPYnzgvI4BNrFUKsjkcu+WD4OO2A27Pq1n" +
            "50cMchmcaXadJhGrOqH5YmHdOCj5NSHzJYrsW0HPlpuAx/ECMeIZYDh6RMqaFM" +
            "2DXzdKX9NmmyqzJ3o/0lkk/N97gfVRLW5hA29yeAwaCViZNCP8iC9aO0q9fQoj" +
            "oa7NQnAtw=="
    }

    private val gson = Gson()
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var ws: WebSocket? = null
    private var pointerSocket: WebSocket? = null
    private val pending = ConcurrentHashMap<String, Pair<CountDownLatch, Array<Any?>>>()
    private val idGen = AtomicLong(0)

    @Volatile private var imeReady = false

    override val platform: TvPlatform = TvPlatform.LG
    @Volatile override var isConnected = false; private set
    @Volatile var clientKey: String? = null; private set
    @Volatile override var onEvent: ((String, JsonObject) -> Unit)? = null
    @Volatile override var onDisconnected: (() -> Unit)? = null

    override val needsPairing: Boolean = false
    override fun beginPairing(): Boolean = false
    override fun completePairing(code: String): Boolean = false

    private fun ok(response: JsonObject?): Boolean {
        if (response == null) return false
        if (response.get("type")?.asString == "error") return false
        val payload = response.getAsJsonObject("payload") ?: return true
        return payload.get("returnValue")?.asBoolean != false
    }

    // ------------------------------------------------------------------
    //  Conexión y registro (handshake SSAP)
    // ------------------------------------------------------------------

    /** Conecta y registra el cliente. Devuelve true si la TV quedó lista. */
    override fun connect(knownKey: String?, registerTimeoutMs: Long, onPrompted: () -> Unit): Boolean {
        val url = "ws://$host:3000/"
        val request = Request.Builder().url(url).build()

        val latchConn = CountDownLatch(1)
        ws = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                latchConn.countDown()
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                latchConn.countDown()
                pending.values.forEach { (l, _) -> l.countDown() }
                pending.clear()
                onDisconnected?.invoke()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                pending.values.forEach { (l, _) -> l.countDown() }
                pending.clear()
                onDisconnected?.invoke()
            }
        })

        if (!latchConn.await(15, TimeUnit.SECONDS) || !isConnected) {
            return false
        }

        // Registro con manifest de permisos completos (como pywebostv).
        val manifest = buildManifest()
        val payload = JsonObject().apply {
            addProperty("forcePairing", false)
            addProperty("pairingType", "PROMPT")
            add("manifest", manifest)
            if (!knownKey.isNullOrEmpty()) addProperty("client-key", knownKey)
        }

        val id = "reg_${idGen.incrementAndGet()}"
        val latch = CountDownLatch(1)
        val result = arrayOfNulls<Any?>(2)
        pending[id] = latch to result

        val msg = JsonObject().apply {
            addProperty("type", "register")
            addProperty("id", id)
            add("payload", payload)
        }
        ws?.send(gson.toJson(msg))

        // Espera: PROMPT (aceptar en TV) o registered.
        val deadline = System.currentTimeMillis() + registerTimeoutMs
        var prompted = false
        while (System.currentTimeMillis() < deadline) {
            if (latch.await(500, TimeUnit.MILLISECONDS)) break
            if (result[1] == "prompted" && !prompted) {
                prompted = true
                onPrompted()
            }
        }

        clientKey = result[0] as? String
        imeReady = false
        return clientKey != null
    }

    private fun handleMessage(text: String) {
        val obj = try { gson.fromJson(text, JsonObject::class.java) } catch (e: Exception) { return }
        val type = obj.get("type")?.asString ?: return
        val id = obj.get("id")?.asString

        // Registro: prompt o registered.
        if (type == "registered" && id != null) {
            val key = obj.getAsJsonObject("payload")?.get("client-key")?.asString
            pending.remove(id)?.let { (latch, res) ->
                res[0] = key; res[1] = "registered"; latch.countDown()
            }
            return
        }
        if (id != null && obj.has("payload")) {
            val payload = obj.getAsJsonObject("payload")
            if (payload.has("pairingType") && payload.get("pairingType").asString == "PROMPT") {
                pending[id]?.let { (_, res) -> res[1] = "prompted" }
                // No cuentaDown aún: esperamos registered.
                return
            }
        }

        // Respuestas a peticiones normales.
        if (id != null && (type == "response" || type == "error")) {
            pending.remove(id)?.let { (latch, res) ->
                res[0] = obj; latch.countDown()
            }
            return
        }

        // Eventos push (cambio de volumen, app foreground, etc).
        val uri = obj.get("uri")?.asString
        if (type == "event" && uri != null) {
            onEvent?.invoke(uri, obj.getAsJsonObject("payload") ?: JsonObject())
        }
    }

    // ------------------------------------------------------------------
    //  Peticiones generales
    // ------------------------------------------------------------------

    /** Envía una petición y bloquea hasta la respuesta. Devuelve el objeto respuesta o null. */
    fun request(uri: String, payload: JsonObject = JsonObject(), timeoutSec: Long = 10): JsonObject? =
        send("request", uri, payload, timeoutSec)

    /** Se suscribe a eventos de una URI (ej. volumen) y recibe cambios en onEvent. */
    fun subscribe(uri: String, payload: JsonObject = JsonObject(), timeoutSec: Long = 20): JsonObject? =
        send("subscribe", uri, payload, timeoutSec)

    private fun send(
        type: String,
        uri: String,
        payload: JsonObject,
        timeoutSec: Long
    ): JsonObject? {
        if (!isConnected) return null
        val id = "req_${idGen.incrementAndGet()}"
        val latch = CountDownLatch(1)
        val result = arrayOfNulls<Any?>(1)
        pending[id] = latch to result

        val msg = JsonObject().apply {
            addProperty("type", type)
            addProperty("id", id)
            addProperty("uri", uri)
            add("payload", payload)
        }
        ws?.send(gson.toJson(msg))

        if (!latch.await(timeoutSec, TimeUnit.SECONDS)) {
            pending.remove(id)
            return null
        }
        val resp = result[0] as? JsonObject
        if (resp != null && resp.get("type")?.asString == "error") return null
        return resp
    }

    // ------------------------------------------------------------------
    //  Pointer input socket (botones + ratón) — segunda conexión WS
    // ------------------------------------------------------------------

    /** Abre el socket de puntero para enviar botones y gestos. */
    override fun connectPointer(): Boolean {
        if (pointerSocket != null) return true
        val resp = request("ssap://com.webos.service.networkinput/getPointerInputSocket")
        val socketPath = resp?.getAsJsonObject("payload")?.get("socketPath")?.asString ?: return false

        val latch = CountDownLatch(1)
        var ok = false
        pointerSocket = http.newWebSocket(Request.Builder().url(socketPath).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) { ok = true; latch.countDown() }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { latch.countDown() }
            })
        latch.await(10, TimeUnit.SECONDS)
        return ok
    }

    // Formato wire del socket de puntero: pares clave:valor separados por \n y \n\n final.
    // Ej: "type:button\nname:ENTER\n\n" (idéntico a pywebostv: ":".join + "\n".join).

    /** Envía un comando de botón (ENTER, UP, DOWN, HOME, BACK...). */
    override fun sendButton(name: String) {
        val payload = "type:button\nname:$name\n\n"
        pointerSocket?.send(payload)
    }

    /** Mueve el puntero (ratón/air-mouse). dx,dy en píxeles; down=1 si botón presionado. */
    override fun sendMove(dx: Int, dy: Int, drag: Boolean) {
        val payload = "type:move\ndx:$dx\ndy:$dy\ndown:${if (drag) 1 else 0}\n\n"
        pointerSocket?.send(payload)
    }

    /** Clic del puntero. */
    override fun sendClick() { pointerSocket?.send("type:click\n\n") }

    /** Scroll. */
    override fun sendScroll(dx: Int, dy: Int) {
        pointerSocket?.send("type:scroll\ndx:$dx\ndy:$dy\n\n")
    }

    // ------------------------------------------------------------------
    //  Comandos de alto nivel (los del mando)
    // ------------------------------------------------------------------

    override fun volumeUp(): Boolean = ok(request("ssap://audio/volumeUp"))
    override fun volumeDown(): Boolean = ok(request("ssap://audio/volumeDown"))
    fun setVolume(v: Int): Boolean =
        ok(request("ssap://audio/setVolume", JsonObject().apply { addProperty("volume", v) }))
    override fun getVolume(): Int {
        val r = request("ssap://audio/getVolume") ?: return -1
        return r.getAsJsonObject("payload")?.get("volume")?.asInt ?: -1
    }
    override fun setMute(on: Boolean): Boolean =
        ok(request("ssap://audio/setMute", JsonObject().apply { addProperty("mute", on) }))
    override fun getMute(): Boolean {
        val r = request("ssap://audio/getVolume") ?: return false
        return r.getAsJsonObject("payload")?.get("mute")?.asBoolean ?: false
    }

    override fun channelUp(): Boolean = ok(request("ssap://tv/channelUp"))
    override fun channelDown(): Boolean = ok(request("ssap://tv/channelDown"))

    override fun play(): Boolean = ok(request("ssap://media.controls/play"))
    override fun pause(): Boolean = ok(request("ssap://media.controls/pause"))
    override fun stop(): Boolean = ok(request("ssap://media.controls/stop"))
    override fun rewind(): Boolean = ok(request("ssap://media.controls/rewind"))
    override fun fastForward(): Boolean = ok(request("ssap://media.controls/fastForward"))

    override fun powerOff(): Boolean = ok(request("ssap://system/turnOff"))

    override fun listApps(): List<AppInfo> {
        val r = request("ssap://com.webos.applicationManager/listApps", timeoutSec = 12) ?: return emptyList()
        val arr = r.getAsJsonObject("payload")?.getAsJsonArray("apps") ?: return emptyList()
        return arr.mapNotNull {
            val o = it.asJsonObject
            val id = o.get("id")?.asString ?: return@mapNotNull null
            val title = o.get("title")?.asString ?: id
            val icon = o.get("icon")?.asString ?: ""
            AppInfo(id, title, icon)
        }
    }

    override fun launchApp(appId: String, params: JsonObject?): Boolean =
        ok(request("ssap://system.launcher/launch", JsonObject().apply {
            addProperty("id", appId)
            params?.let { add("params", it) }
        }))

    /** Abre los ajustes nativos de la TV en una sección (picture, sound, network, general…). */
    override fun openTvSettings(target: String): Boolean =
        launchApp("com.palm.app.settings", JsonObject().apply { addProperty("target", target) })

    /** Abre la búsqueda nativa de la TV con el teclado en pantalla listo. */
    override fun openTvSearch(): Boolean =
        launchApp("com.webos.app.voice", JsonObject().apply {
            addProperty("activateType", "home")
            addProperty("launchMode", "vkb")
        })

    override fun getForegroundApp(): String {
        val r = request("ssap://com.webos.applicationManager/getForegroundAppInfo") ?: return ""
        return r.getAsJsonObject("payload")?.get("appId")?.asString ?: ""
    }

    fun closeApp(appId: String): Boolean =
        ok(request("ssap://system.launcher/close", JsonObject().apply { addProperty("id", appId) }))

    override fun insertText(text: String, replace: Boolean): Boolean {
        // Sin el registro del teclado remoto, la TV ignora el texto. Lo pedimos
        // una vez y reintentamos si la primera vez falló.
        if (!imeReady) prepareIme()
        val body = JsonObject().apply {
            addProperty("text", text)
            addProperty("replace", replace)
        }
        var sent = ok(request("ssap://com.webos.service.ime/insertText", body, timeoutSec = 6))
        if (!sent && prepareIme()) {
            sent = ok(request("ssap://com.webos.service.ime/insertText", body, timeoutSec = 6))
        }
        return sent
    }

    override fun prepareIme(): Boolean {
        val r = request(
            "ssap://com.webos.service.ime/registerRemoteKeyboard",
            JsonObject(),
            timeoutSec = 6
        )
        imeReady = ok(r)
        return imeReady
    }

    override fun deleteCharacters(count: Int): Boolean =
        ok(request("ssap://com.webos.service.ime/deleteCharacters", JsonObject().apply {
            addProperty("count", count)
        }, timeoutSec = 6))

    override fun sendEnterKey(): Boolean =
        ok(request("ssap://com.webos.service.ime/sendEnterKey", JsonObject(), timeoutSec = 6))

    fun createToast(message: String): Boolean =
        ok(request("ssap://system.notifications/createToast", JsonObject().apply { addProperty("message", message) }))

    override fun getSystemInfo(): JsonObject? = request("ssap://system/getSystemInfo")

    override fun deviceName(): String {
        val info = getSystemInfo() ?: return "Televisor LG"
        val dev = info.getAsJsonObject("deviceInfo") ?: return "Televisor LG"
        return dev.get("modelName")?.asString?.takeIf { it.isNotBlank() } ?: "Televisor LG"
    }

    override fun deviceVendor(): String = "LG"

    /** MAC de la interfaz de red de la TV (para Wake-on-LAN). */
    override fun getMacAddress(): String? {
        val r = request("ssap://com.webos.service.connectionmanager/getinfo", timeoutSec = 6)
            ?: return null
        val p = r.getAsJsonObject("payload") ?: return null
        val wired = p.getAsJsonObject("wiredInfo")?.get("macAddress")?.asString
        val wifi = p.getAsJsonObject("wifiInfo")?.get("macAddress")?.asString
        return wired?.takeIf { it.isNotBlank() } ?: wifi?.takeIf { it.isNotBlank() }
    }

    override fun disconnect() {
        pointerSocket?.close(1000, null)
        ws?.close(1000, null)
        pointerSocket = null
        ws = null
        isConnected = false
        imeReady = false
    }

    // ------------------------------------------------------------------
    //  Manifest de permisos (idéntico a pywebostv)
    // ------------------------------------------------------------------

    private fun buildManifest(): JsonObject {
        val permissions = listOf(
            "LAUNCH","LAUNCH_WEBAPP","APP_TO_APP","CLOSE","TEST_OPEN","TEST_PROTECTED",
            "CONTROL_AUDIO","CONTROL_DISPLAY","CONTROL_INPUT_JOYSTICK",
            "CONTROL_INPUT_MEDIA_RECORDING","CONTROL_INPUT_MEDIA_PLAYBACK","CONTROL_INPUT_TV",
            "CONTROL_POWER","READ_APP_STATUS","READ_CURRENT_CHANNEL","READ_INPUT_DEVICE_LIST",
            "READ_NETWORK_STATE","READ_RUNNING_APPS","READ_TV_CHANNEL_LIST",
            "WRITE_NOTIFICATION_TOAST","READ_POWER_STATE","READ_COUNTRY_INFO","READ_SETTINGS",
            "CONTROL_TV_SCREEN","CONTROL_TV_STANBY","CONTROL_FAVORITE_GROUP","CONTROL_USER_INFO",
            "CHECK_BLUETOOTH_DEVICE","CONTROL_BLUETOOTH","CONTROL_TIMER_INFO",
            "STB_INTERNAL_CONNECTION","CONTROL_RECORDING","READ_RECORDING_STATE",
            "WRITE_RECORDING_LIST","READ_RECORDING_LIST","READ_RECORDING_SCHEDULE",
            "WRITE_RECORDING_SCHEDULE","READ_STORAGE_DEVICE_LIST","READ_TV_PROGRAM_INFO",
            "CONTROL_BOX_CHANNEL","READ_TV_ACR_AUTH_TOKEN","READ_TV_CONTENT_STATE",
            "READ_TV_CURRENT_TIME","ADD_LAUNCHER_CHANNEL","SET_CHANNEL_SKIP",
            "RELEASE_CHANNEL_SKIP","CONTROL_CHANNEL_BLOCK","DELETE_SELECT_CHANNEL",
            "CONTROL_CHANNEL_GROUP","SCAN_TV_CHANNELS","CONTROL_TV_POWER","CONTROL_WOL"
        )
        val signedPermissions = listOf(
            "TEST_SECURE","CONTROL_INPUT_TEXT","CONTROL_MOUSE_AND_KEYBOARD",
            "READ_INSTALLED_APPS","READ_LGE_SDX","READ_NOTIFICATIONS","SEARCH",
            "WRITE_SETTINGS","WRITE_NOTIFICATION_ALERT","CONTROL_POWER",
            "READ_CURRENT_CHANNEL","READ_RUNNING_APPS","READ_UPDATE_INFO",
            "UPDATE_FROM_REMOTE_APP","READ_LGE_TV_INPUT_EVENTS","READ_TV_CURRENT_TIME"
        )

        val signatures = JsonObject().apply {
            addProperty("signature", SIGNATURE)
            addProperty("signatureVersion", 1)
        }
        val signed = JsonObject().apply {
            addProperty("appId", "com.lge.test")
            addProperty("created", "20140509")
            val localizedNames = JsonObject().apply {
                addProperty("", "LG Remote App")
                addProperty("ko-KR", "리모컨 앱")
                addProperty("zxx-XX", "ЛГ Rэмotэ AПП")
            }
            add("localizedAppNames", localizedNames)
            val vendor = JsonObject().apply { addProperty("", "LG Electronics") }
            add("localizedVendorNames", vendor)
            val permArr = com.google.gson.JsonArray()
            signedPermissions.forEach { permArr.add(it) }
            add("permissions", permArr)
            addProperty("serial", "2f930e2d2cfe083771f68e4fe7bb07")
            addProperty("vendorId", "com.lge")
        }

        val permArr = com.google.gson.JsonArray()
        permissions.forEach { permArr.add(it) }
        val sigArr = com.google.gson.JsonArray().apply { add(signatures) }

        return JsonObject().apply {
            addProperty("appVersion", "1.1")
            addProperty("manifestVersion", 1)
            add("permissions", permArr)
            add("signatures", sigArr)
            add("signed", signed)
        }
    }
}

