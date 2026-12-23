package com.remote.lg.tv.androidtv

import com.remote.lg.tv.AppCatalog
import com.remote.lg.tv.AppInfo
import com.remote.lg.tv.LogoType
import com.remote.lg.tv.TvClient
import com.remote.lg.tv.TvPlatform
import android.content.Context
import android.util.Log
import com.google.gson.JsonObject
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.math.abs
import kotlin.math.max

/**
 * Cliente del protocolo Android TV Remote v2 (el que usa la app oficial
 * Google TV). Habla por TLS con la TV:
 *   - 6467: emparejamiento (código de 6 dígitos que muestra la TV).
 *   - 6466: sesión remota (teclas, volumen, texto, apps).
 *
 * Los mensajes son protobuf delimitados por un varint con su longitud.
 * No se usa la librería de protobuf: se codifican/decodifican los pocos
 * campos que necesita un mando.
 */
class AndroidTvClient(
    private val host: String,
    context: Context
) : TvClient {

    companion object {
        private const val TAG = "AndroidTvClient"
        private const val REMOTE_PORT = 6466
        private const val PAIRING_PORT = 6467
        private val STORE_PASS = "mimando".toCharArray()
        private const val ALIAS = "mimando-client"
        private const val KEY_SUFFIX = "atv_paired_"

        private const val SHORT = 3
        private const val IDLE_TIMEOUT_MS = 20_000
        private const val FEATURE_PING = 1
        private const val FEATURE_KEY = 2
        private const val FEATURE_IME = 4
        private const val FEATURE_POWER = 32
        private const val FEATURE_VOLUME = 64
        private const val FEATURE_APP_LINK = 512
        private const val ACTIVE_FEATURES =
            FEATURE_PING or FEATURE_KEY or FEATURE_IME or FEATURE_POWER or
                FEATURE_VOLUME or FEATURE_APP_LINK
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("tv_config", Context.MODE_PRIVATE)
    private val identity: Pair<KeyStore, X509Certificate> by lazy { loadOrCreateIdentity() }

    override val platform: TvPlatform = TvPlatform.ANDROID_TV
    override var onEvent: ((String, JsonObject) -> Unit)? = null
    override var onDisconnected: (() -> Unit)? = null

    @Volatile override var isConnected = false
        private set

    private val needsPairingFlag = AtomicBoolean(false)
    override val needsPairing: Boolean get() = needsPairingFlag.get()

    private var remoteSocket: SSLSocket? = null
    private var remoteIn: InputStream? = null
    private var remoteOut: OutputStream? = null
    private var readThread: Thread? = null

    private var pairingSocket: SSLSocket? = null
    private var pairingIn: InputStream? = null
    private var pairingOut: OutputStream? = null
    private var serverCert: X509Certificate? = null
    private var pairingReady = false

    @Volatile private var closing = false
    private var model = "Android TV"
    private var vendor = ""
    private var foreground = ""
    private var volumeLevel = -1
    private var volumeMuted = false
    private var activeFeatures = ACTIVE_FEATURES
    @Volatile var screenOn: Boolean? = null
        private set
    private var imeCounter = 0
    private var fieldCounter = 0
    private var fieldText = ""

    @Volatile private var lastMoveKeyAt = 0L
    private var accX = 0
    private var accY = 0

    // ------------------------------------------------------------------
    //  Conexión
    // ------------------------------------------------------------------

    override fun connect(knownKey: String?, registerTimeoutMs: Long, onPrompted: () -> Unit): Boolean {
        needsPairingFlag.set(false)
        // El certificado del cliente es el mismo para todas las TVs: si esta TV
        // ya nos aceptó (aunque haya cambiado de IP) la sesión abre directo.
        if (isPortOpen(REMOTE_PORT)) {
            if (connectRemote()) return true
            // Un segundo intento cubre TVs que tardan en responder al despertar.
            if (prefs.getBoolean(KEY_SUFFIX + host, false) && connectRemote()) return true
        }
        // La TV no confía en este teléfono (o borró la confianza): hay que emparejar.
        if (isPortOpen(PAIRING_PORT)) needsPairingFlag.set(true)
        return false
    }

    override fun disconnect() {
        closing = true
        runCatching { pairingSocket?.close() }
        runCatching { remoteSocket?.close() }
        pairingSocket = null
        remoteSocket = null
        remoteIn = null
        remoteOut = null
        pairingIn = null
        pairingOut = null
        readThread = null
        isConnected = false
    }

    override fun connectPointer(): Boolean = isConnected

    private fun isPortOpen(port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(host, port), 1200) }
        true
    } catch (_: Exception) {
        false
    }

    private fun sslContext(): SSLContext {
        val (ks, _) = identity
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, STORE_PASS)
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ctx = SSLContext.getInstance("TLSv1.2")
        ctx.init(kmf.keyManagers, arrayOf<TrustManager>(trustAll), SecureRandom())
        return ctx
    }

    private fun openTls(port: Int, timeoutMs: Int): SSLSocket {
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), timeoutMs)
        raw.soTimeout = timeoutMs
        val ssl = sslContext().socketFactory.createSocket(raw, host, port, true) as SSLSocket
        ssl.useClientMode = true
        ssl.soTimeout = timeoutMs
        runCatching { ssl.enabledProtocols = arrayOf("TLSv1.2") }
        ssl.startHandshake()
        return ssl
    }

    // ------------------------------------------------------------------
    //  Emparejamiento
    // ------------------------------------------------------------------

    override fun beginPairing(): Boolean {
        needsPairingFlag.set(true)
        return try {
            closePairing()
            val ssl = openTls(PAIRING_PORT, 7000)
            pairingSocket = ssl
            pairingIn = ssl.inputStream
            pairingOut = ssl.outputStream
            serverCert = ssl.session.peerCertificates.firstOrNull() as? X509Certificate

            sendPairing(PWriter().apply {
                int(1, 2)          // protocol_version
                int(2, 200)        // STATUS_OK
                message(10) {      // pairing_request
                    string(1, "atvremote")
                    string(2, "Zapeo")
                }
            })

            val deadline = System.currentTimeMillis() + 12_000
            while (System.currentTimeMillis() < deadline) {
                val frame = readFrame(pairingIn ?: return false) ?: return false
                val fields = PReader(frame).fields()
                if (!statusOk(fields)) {
                    closePairing()
                    return false
                }
                val numbers = fields.map { it.number }.toSet()
                when {
                    numbers.contains(11) -> sendPairingOptions()
                    numbers.contains(20) -> sendPairingConfiguration()
                    numbers.contains(31) -> {
                        pairingReady = true
                        return true
                    }
                    numbers.contains(41) -> return true
                }
            }
            false
        } catch (e: Exception) {
            Log.d(TAG, "beginPairing: ${e.message}")
            closePairing()
            false
        }
    }

    /** True mientras la TV muestra el código y espera que lo escribamos. */
    val isAwaitingCode: Boolean get() = pairingReady && pairingSocket != null

    /**
     * Comprueba el código sin enviarlo: el primer byte del hash debe coincidir
     * con los dos primeros caracteres. Así un error de tipeo no cancela el
     * emparejamiento y la persona puede corregirlo.
     */
    fun isCodeValid(code: String): Boolean {
        val pin = code.trim().lowercase(Locale.US)
        if (!pin.matches(Regex("[0-9a-f]{6}"))) return false
        val server = serverCert ?: return false
        return runCatching {
            val diff = computePairingSecret(identity.second, server, pin)
            (diff[0].toInt() and 0xFF) == pin.substring(0, 2).toInt(16)
        }.getOrDefault(false)
    }

    override fun completePairing(code: String): Boolean {
        val pin = code.trim().lowercase(Locale.US)
        if (!pairingReady || pairingSocket == null) return false
        if (pin.length != 6 || !pin.matches(Regex("[0-9a-f]{6}"))) return false
        return try {
            val (_, clientCert) = identity
            val server = serverCert ?: return false
            val diff = computePairingSecret(clientCert, server, pin)
            if ((diff[0].toInt() and 0xFF) != pin.substring(0, 2).toInt(16)) {
                Log.d(TAG, "El código no coincide con el hash")
                return false
            }
            sendPairing(PWriter().apply {
                int(1, 2)
                int(2, 200)
                message(40) { bytes(1, diff) } // secret
            })
            val frame = readFrame(pairingIn ?: return false) ?: return false
            val fields = PReader(frame).fields()
            if (statusOk(fields) && fields.any { it.number == 41 }) {
                prefs.edit().putBoolean(KEY_SUFFIX + host, true).apply()
                closePairing()
                pairingReady = false
                return connectRemote()
            }
            false
        } catch (e: Exception) {
            Log.d(TAG, "completePairing: ${e.message}")
            closePairing()
            false
        }
    }

    private fun sendPairingOptions() {
        sendPairing(PWriter().apply {
            int(1, 2)
            int(2, 200)
            message(20) { // options
                message(1) { // input_encodings
                    int(1, 3) // hexadecimal
                    int(2, 6) // 6 símbolos
                }
                int(3, 1) // ROLE_TYPE_INPUT
            }
        })
    }

    private fun sendPairingConfiguration() {
        sendPairing(PWriter().apply {
            int(1, 2)
            int(2, 200)
            message(30) { // configuration
                message(1) {
                    int(1, 3)
                    int(2, 6)
                }
                int(2, 1) // cliente = input
            }
        })
    }

    /** La TV responde 200 si todo va bien; 400/401/… si rechazó el paso. */
    private fun statusOk(fields: List<PReader.Field>): Boolean {
        val status = fields.firstOrNull { it.number == 2 }?.intValue ?: return true
        if (status != 200L) Log.d(TAG, "Emparejamiento rechazado: estado $status")
        return status == 200L
    }

    private fun sendPairing(msg: PWriter) {
        sendFrame(pairingOut ?: return, msg.bytes())
    }

    private fun closePairing() {
        runCatching { pairingSocket?.close() }
        pairingSocket = null
        pairingIn = null
        pairingOut = null
        serverCert = null
    }

    private fun computePairingSecret(
        clientCert: X509Certificate,
        server: X509Certificate,
        pin: String
    ): ByteArray {
        val clientKey = clientCert.publicKey as RSAPublicKey
        val serverKey = server.publicKey as RSAPublicKey
        val md = MessageDigest.getInstance("SHA-256")
        md.update(trimZeros(clientKey.modulus.toByteArray()))
        md.update(trimZeros(clientKey.publicExponent.toByteArray()))
        md.update(trimZeros(serverKey.modulus.toByteArray()))
        md.update(trimZeros(serverKey.publicExponent.toByteArray()))
        md.update(hexToBytes(pin.substring(2)))
        return md.digest()
    }

    private fun trimZeros(bytes: ByteArray): ByteArray {
        var i = 0
        while (i < bytes.size - 1 && bytes[i] == 0.toByte()) i++
        return bytes.copyOfRange(i, bytes.size)
    }

    private fun hexToBytes(hex: String): ByteArray =
        ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }

    // ------------------------------------------------------------------
    //  Sesión remota
    // ------------------------------------------------------------------

    private fun connectRemote(): Boolean {
        return try {
            closeRemote()
            closing = false
            val ssl = openTls(REMOTE_PORT, 6000)
            remoteSocket = ssl
            remoteIn = ssl.inputStream
            remoteOut = ssl.outputStream
            // La TV manda un ping cada ~5 s. Si pasa este tiempo sin nada, la
            // conexión murió en silencio (Wi-Fi caído, TV desenchufada).
            ssl.soTimeout = IDLE_TIMEOUT_MS
            val configured = CountDownLatch(1)
            val started = CountDownLatch(1)
            readThread = Thread {
                try {
                    while (!closing && remoteSocket === ssl) {
                        val frame = readFrame(ssl.inputStream) ?: break
                        handleRemote(frame, configured, started)
                    }
                } catch (e: Exception) {
                    if (!closing) Log.d(TAG, "read: ${e.message}")
                } finally {
                    // Solo avisamos si este hilo sigue siendo el de la sesión
                    // actual: al reconectar, el hilo viejo no debe cortar la nueva.
                    if (remoteSocket === ssl) {
                        val wasConnected = isConnected
                        isConnected = false
                        runCatching { ssl.close() }
                        if (!closing && wasConnected) onDisconnected?.invoke()
                    }
                }
            }.apply {
                name = "androidtv-read"
                isDaemon = true
                start()
            }
            // Una TV que ya confía en nosotros manda remote_configure enseguida;
            // si no confía, cierra la conexión y nunca llega.
            if (!configured.await(6, TimeUnit.SECONDS) || remoteSocket !== ssl) {
                closeRemote()
                return false
            }
            // remote_start confirma que la sesión está activa. Algunos equipos no
            // lo mandan: con el configure ya se puede enviar teclas igual.
            started.await(2, TimeUnit.SECONDS)
            isConnected = true
            needsPairingFlag.set(false)
            prefs.edit().putBoolean(KEY_SUFFIX + host, true).apply()
            true
        } catch (e: Exception) {
            Log.d(TAG, "connectRemote: ${e.message}")
            closeRemote()
            false
        }
    }

    private fun closeRemote() {
        runCatching { remoteSocket?.close() }
        remoteSocket = null
        remoteIn = null
        remoteOut = null
        isConnected = false
    }

    private fun handleRemote(frame: ByteArray, configured: CountDownLatch, started: CountDownLatch) {
        val fields = PReader(frame).fields()
        for (f in fields) {
            when (f.number) {
                1 -> { // remote_configure
                    val cfg = PReader(f.bytes ?: continue).fields()
                    var supported = ACTIVE_FEATURES.toLong()
                    var deviceModel = model
                    var deviceVendor = vendor
                    for (c in cfg) {
                        when (c.number) {
                            1 -> supported = c.intValue
                            2 -> {
                                val info = PReader(c.bytes ?: continue).fields()
                                info.forEach { i ->
                                    when (i.number) {
                                        1 -> deviceModel = i.text ?: deviceModel
                                        2 -> deviceVendor = i.text ?: deviceVendor
                                    }
                                }
                            }
                        }
                    }
                    model = deviceModel.ifBlank { "Android TV" }
                    vendor = deviceVendor
                    activeFeatures = (supported and ACTIVE_FEATURES.toLong()).toInt()
                    sendConfigure(activeFeatures)
                    configured.countDown()
                }
                2 -> { // remote_set_active
                    sendSetActive(activeFeatures)
                }
                8 -> { // ping request
                    val v = PReader(f.bytes ?: continue).fields()
                        .firstOrNull { it.number == 1 }?.intValue ?: 0L
                    sendRemote(PWriter().apply {
                        message(9) { int(1, v.toInt()) }
                    })
                }
                20 -> { // remote_ime_key_inject
                    val parts = PReader(f.bytes ?: continue).fields()
                    var app = ""
                    var hasField = false
                    for (p in parts) {
                        if (p.number == 1) {
                            val info = PReader(p.bytes ?: continue).fields()
                            app = info.firstOrNull { it.number == 12 }?.text ?: app
                        } else if (p.number == 2) {
                            hasField = true
                            parseTextField(p.bytes)
                        }
                    }
                    if (app.isNotBlank()) {
                        foreground = app
                        onEvent?.invoke("android://foreground", JsonObject().apply {
                            addProperty("appId", app)
                        })
                    }
                    if (hasField) notifyIme()
                }
                21 -> { // remote_ime_batch_edit
                    val parts = PReader(f.bytes ?: continue).fields()
                    parts.forEach { p ->
                        when (p.number) {
                            1 -> imeCounter = p.intValue.toInt()
                            2 -> fieldCounter = p.intValue.toInt()
                        }
                    }
                }
                22 -> { // remote_ime_show_request
                    val request = PReader(f.bytes ?: continue).fields()
                    request.firstOrNull { it.number == 2 }?.bytes?.let { parseTextField(it) }
                    notifyIme()
                }
                40 -> { // remote_start
                    // started = pantalla encendida; false = TV en espera (sigue en red).
                    val on = PReader(f.bytes ?: continue).fields()
                        .firstOrNull { it.number == 1 }?.intValue?.let { it != 0L } ?: false
                    screenOn = on
                    started.countDown()
                    onEvent?.invoke("android://power", JsonObject().apply { addProperty("on", on) })
                }
                50 -> { // remote_set_volume_level
                    val parts = PReader(f.bytes ?: continue).fields()
                    var maxVol = 100
                    parts.forEach { p ->
                        when (p.number) {
                            6 -> maxVol = p.intValue.toInt().coerceAtLeast(1)
                            7 -> volumeLevel = p.intValue.toInt()
                            8 -> volumeMuted = p.intValue != 0L
                        }
                    }
                    if (volumeLevel > maxVol) volumeLevel = maxVol
                    onEvent?.invoke("android://volume", JsonObject().apply {
                        addProperty("volume", volumeLevel)
                        addProperty("mute", volumeMuted)
                    })
                }
            }
        }
    }

    private fun parseTextField(bytes: ByteArray?) {
        if (bytes == null) return
        val parts = PReader(bytes).fields()
        parts.forEach { p ->
            if (p.number == 2) fieldText = p.text.orEmpty()
        }
    }

    private fun notifyIme() {
        onEvent?.invoke("android://ime", JsonObject().apply { addProperty("focused", true) })
    }

    private fun sendConfigure(active: Int) {
        sendRemote(PWriter().apply {
            message(1) { // remote_configure
                int(1, active)
                message(2) { // device_info
                    string(1, "Zapeo")
                    string(2, "Zapeo")
                    int(3, 1)
                    string(4, "1")
                    string(5, "com.remote.lg")
                    string(6, "3.2")
                }
            }
        })
    }

    private fun sendSetActive(active: Int) {
        sendRemote(PWriter().apply {
            message(2) { int(1, active) }
        })
    }

    private fun sendRemote(msg: PWriter) {
        val out = remoteOut ?: return
        sendFrame(out, msg.bytes())
    }

    private fun sendKey(code: Int) {
        sendRemote(PWriter().apply {
            message(10) { // remote_key_inject
                int(1, code)
                int(2, SHORT)
            }
        })
    }

    // ------------------------------------------------------------------
    //  Entrada
    // ------------------------------------------------------------------

    override fun sendButton(name: String) {
        val key = when (name.uppercase(Locale.US)) {
            "UP" -> 19
            "DOWN" -> 20
            "LEFT" -> 21
            "RIGHT" -> 22
            "ENTER", "OK" -> 23
            "BACK", "EXIT" -> 4
            "HOME" -> 3
            "MENU" -> 82
            "INFO" -> 165
            "RED" -> 183
            "GREEN" -> 184
            "YELLOW" -> 185
            "BLUE" -> 186
            "ASTERISK" -> 17
            "DASH" -> 69
            "CHANNELUP", "CHUP" -> 166
            "CHANNELDOWN", "CHDOWN" -> 167
            "VOLUMEUP" -> 24
            "VOLUMEDOWN" -> 25
            "MUTE" -> 164
            "PLAY" -> 126
            "PAUSE" -> 127
            "STOP" -> 86
            "REWIND" -> 89
            "FASTFORWARD" -> 90
            "POWER" -> 26
            "SEARCH" -> 84
            "SETTINGS" -> 176
            "ALLAPPS" -> 284
            else -> {
                val n = name.toIntOrNull()
                if (n != null && n in 0..9) 7 + n else return
            }
        }
        sendKey(key)
    }

    @Synchronized
    override fun sendMove(dx: Int, dy: Int, drag: Boolean) {
        accX += dx
        accY += dy
        val now = System.currentTimeMillis()
        if (now - lastMoveKeyAt < 90) return
        val threshold = 22
        if (abs(accX) > threshold || abs(accY) > threshold) {
            val key = if (abs(accX) > abs(accY)) {
                if (accX > 0) 22 else 21
            } else {
                if (accY > 0) 20 else 19
            }
            sendKey(key)
            accX = 0
            accY = 0
            lastMoveKeyAt = now
        }
    }

    override fun sendClick() = sendKey(23)
    override fun sendScroll(dx: Int, dy: Int) {
        if (abs(dy) > abs(dx)) sendKey(if (dy > 0) 20 else 19) else sendKey(if (dx > 0) 22 else 21)
    }

    // ------------------------------------------------------------------
    //  Comandos
    // ------------------------------------------------------------------

    override fun volumeUp(): Boolean { sendKey(24); return true }
    override fun volumeDown(): Boolean { sendKey(25); return true }
    override fun setMute(on: Boolean): Boolean { sendKey(164); return true }
    override fun getVolume(): Int = volumeLevel
    override fun getMute(): Boolean = volumeMuted
    override fun channelUp(): Boolean { sendKey(166); return true }
    override fun channelDown(): Boolean { sendKey(167); return true }

    override fun play(): Boolean { sendKey(126); return true }
    override fun playPause(): Boolean { sendKey(85); return true }
    override fun pause(): Boolean { sendKey(127); return true }
    override fun stop(): Boolean { sendKey(86); return true }
    override fun rewind(): Boolean { sendKey(89); return true }
    override fun fastForward(): Boolean { sendKey(90); return true }

    override fun powerOff(): Boolean { sendKey(26); return true }

    override fun launchApp(appId: String, params: JsonObject?): Boolean {
        val link = appLink(appId) ?: return false
        sendRemote(PWriter().apply {
            message(90) { string(1, link) } // remote_app_link_launch_request
        })
        return true
    }

    /**
     * Enlace que abre la app: un deep link conocido o, para cualquier paquete,
     * `market://launch?id=` (Android TV abre la app instalada con ese enlace).
     */
    private fun appLink(appId: String): String? {
        if (appId.contains("://")) return appId
        AppCatalog.find(appId)?.let { app ->
            return app.androidLink ?: "market://launch?id=${app.androidPackage}"
        }
        return if (appId.matches(Regex("[A-Za-z][\\w]*(\\.[A-Za-z_][\\w]*)+"))) {
            "market://launch?id=$appId"
        } else {
            null
        }
    }

    /** YouTube acepta la búsqueda en el propio enlace: no hace falta teclear. */
    override fun searchInApp(appId: String, query: String): Boolean {
        val app = AppCatalog.find(appId) ?: return false
        if (app.logo != LogoType.YOUTUBE || app.name != "YouTube") return false
        val q = URLEncoder.encode(query, "UTF-8")
        sendRemote(PWriter().apply {
            message(90) { string(1, "https://www.youtube.com/results?search_query=$q") }
        })
        return true
    }

    override fun openTvSearch(): Boolean { sendKey(84); return true }
    override fun openTvSettings(target: String): Boolean { sendKey(176); return true }
    override fun getForegroundApp(): String = foreground

    override fun insertText(text: String, replace: Boolean): Boolean {
        if (!isConnected) return false
        // El mensaje lleva el contenido completo del campo y la posición del
        // cursor: para agregar texto se manda lo que ya había más lo nuevo.
        val value = if (replace) text else fieldText + text
        val cursor = max(0, value.length - 1)
        sendRemote(PWriter().apply {
            message(21) { // remote_ime_batch_edit
                int(1, imeCounter)
                int(2, fieldCounter)
                message(3) { // edit_info
                    int(1, 1) // insert
                    message(2) { // text_field_status
                        int(1, cursor)
                        int(2, cursor)
                        string(3, value)
                    }
                }
            }
        })
        fieldText = value
        return true
    }

    /** El protocolo no necesita preparación explícita: el IME va en el canal remoto. */
    override fun prepareIme(): Boolean = isConnected

    override fun deleteCharacters(count: Int): Boolean {
        val n = count.coerceIn(1, 120)
        repeat(n) { sendKey(67) }
        fieldText = fieldText.dropLast(n)
        return true
    }

    override fun sendEnterKey(): Boolean { sendKey(66); return true }

    override fun getSystemInfo(): JsonObject? = JsonObject().apply {
        add("deviceInfo", JsonObject().apply {
            addProperty("modelName", model)
            addProperty("vendor", vendor)
        })
    }

    override fun getMacAddress(): String? = null

    override fun listApps(): List<AppInfo> = emptyList()

    override fun deviceName(): String =
        model.takeIf { it.isNotBlank() && it != "Android TV" } ?: "Android TV"

    override fun deviceVendor(): String = vendor

    // ------------------------------------------------------------------
    //  Framing + protobuf mínimo
    // ------------------------------------------------------------------

    private fun sendFrame(out: OutputStream, payload: ByteArray) {
        try {
            synchronized(out) {
                writeVarint(out, payload.size.toLong())
                out.write(payload)
                out.flush()
            }
        } catch (e: Exception) {
            Log.d(TAG, "sendFrame: ${e.message}")
        }
    }

    private fun writeVarint(out: OutputStream, value: Long) {
        var v = value
        while (true) {
            val b = (v and 0x7F).toInt()
            v = v ushr 7
            if (v == 0L) {
                out.write(b)
                return
            }
            out.write(b or 0x80)
        }
    }

    private fun readFrame(input: InputStream): ByteArray? {
        var length = 0
        var shift = 0
        while (true) {
            val b = input.read()
            if (b < 0) return null
            length = length or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
            if (shift > 28) return null
        }
        if (length <= 0 || length > 2_000_000) return null
        val buf = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = input.read(buf, off, length - off)
            if (n < 0) return null
            off += n
        }
        return buf
    }

    private class PWriter {
        private val out = ByteArrayOutputStream()

        fun int(field: Int, value: Int) {
            tag(field, 0)
            varint(value.toLong())
        }

        fun bytes(field: Int, value: ByteArray) {
            tag(field, 2)
            varint(value.size.toLong())
            out.write(value)
        }

        fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))

        fun message(field: Int, block: PWriter.() -> Unit) {
            val child = PWriter()
            child.block()
            bytes(field, child.bytes())
        }

        fun bytes(): ByteArray = out.toByteArray()

        private fun tag(field: Int, wire: Int) = varint(((field shl 3) or wire).toLong())

        private fun varint(value: Long) {
            var v = value
            while (true) {
                val b = (v and 0x7F).toInt()
                v = v ushr 7
                if (v == 0L) {
                    out.write(b)
                    return
                }
                out.write(b or 0x80)
            }
        }
    }

    private class PReader(private val data: ByteArray) {
        data class Field(
            val number: Int,
            val wire: Int,
            val intValue: Long,
            val bytes: ByteArray?,
            val text: String?
        )

        fun fields(): List<Field> {
            val result = ArrayList<Field>()
            var pos = 0
            while (pos < data.size) {
                val tag = readVarint(data, pos) ?: break
                pos = tag.second
                val number = (tag.first ushr 3).toInt()
                val wire = (tag.first and 7).toInt()
                when (wire) {
                    0 -> {
                        val v = readVarint(data, pos) ?: break
                        pos = v.second
                        result.add(Field(number, wire, v.first, null, null))
                    }
                    2 -> {
                        val len = readVarint(data, pos) ?: break
                        pos = len.second
                        val size = len.first.toInt()
                        if (size < 0 || pos + size > data.size) break
                        val raw = data.copyOfRange(pos, pos + size)
                        pos += size
                        val txt = runCatching { String(raw, Charsets.UTF_8) }.getOrNull()
                        result.add(Field(number, wire, 0, raw, txt))
                    }
                    1 -> pos += 8
                    5 -> pos += 4
                    else -> break
                }
            }
            return result
        }

        private fun readVarint(buf: ByteArray, start: Int): Pair<Long, Int>? {
            var result = 0L
            var shift = 0
            var pos = start
            while (pos < buf.size) {
                val b = buf[pos].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                pos++
                if (b and 0x80 == 0) return result to pos
                shift += 7
                if (shift > 63) return null
            }
            return null
        }
    }

    // ------------------------------------------------------------------
    //  Certificado de cliente (autofirmado)
    // ------------------------------------------------------------------

    private fun loadOrCreateIdentity(): Pair<KeyStore, X509Certificate> {
        val file = File(appContext.filesDir, "androidtv_client.p12")
        val ks = KeyStore.getInstance("PKCS12")
        if (file.exists()) {
            runCatching {
                file.inputStream().use { ks.load(it, STORE_PASS) }
                val cert = ks.getCertificate(ALIAS) as X509Certificate
                return ks to cert
            }
        }
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val now = System.currentTimeMillis()
        val subject = X500Name("CN=Zapeo, O=Zapeo, C=US")
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 3650L * 86_400_000L),
            subject,
            kp.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(kp.private)
        val cert = JcaX509CertificateConverter().getCertificate(builder.build(signer))
        ks.load(null, STORE_PASS)
        ks.setKeyEntry(ALIAS, kp.private, STORE_PASS, arrayOf(cert))
        runCatching { file.outputStream().use { ks.store(it, STORE_PASS) } }
        return ks to cert
    }
}
