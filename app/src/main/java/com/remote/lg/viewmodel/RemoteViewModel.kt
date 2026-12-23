package com.remote.lg.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonObject
import com.remote.lg.data.AppPreferences
import com.remote.lg.data.ThemeMode
import com.remote.lg.data.TvProfile
import com.remote.lg.data.TvProfileStore
import com.remote.lg.data.matches
import com.remote.lg.domain.AppLibrary
import com.remote.lg.domain.VoiceCommand
import com.remote.lg.domain.VoiceCommandParser
import com.remote.lg.domain.appKeywords
import com.remote.lg.domain.containsWord
import com.remote.lg.notify.ActiveRemote
import com.remote.lg.notify.RemoteNotifier
import com.remote.lg.power.IrBrand
import com.remote.lg.power.IrController
import com.remote.lg.power.Wol
import com.remote.lg.tv.AppCatalog
import com.remote.lg.tv.AppInfo
import com.remote.lg.tv.CatalogApp
import com.remote.lg.tv.TvClient
import com.remote.lg.tv.TvPlatform
import com.remote.lg.tv.androidtv.AndroidTvClient
import com.remote.lg.tv.discovery.TvDiscovery
import com.remote.lg.tv.lg.SsapClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

private const val TV_SEARCH_APP = "com.webos.app.voice"

private data class PointerDelta(val dx: Int, val dy: Int, val drag: Boolean = false)

/**
 * Sesión con el televisor: conexión, emparejamiento, reconexión y envío de
 * comandos. Las preferencias viven en [AppPreferences], las reglas de apps en
 * [AppLibrary] y la interpretación de voz en [VoiceCommandParser].
 */
class RemoteViewModel(app: Application) : AndroidViewModel(app), RemoteActions {

    val prefs = AppPreferences(app)
    private val profileStore = TvProfileStore(prefs)
    private val initialProfiles = profileStore.load()
    private val initialProfile = initialProfiles.firstOrNull { it.id == profileStore.selectedId() }
        ?: initialProfiles.firstOrNull()

    @Volatile
    private var client: TvClient? = null

    // ------------------------------------------------------------------
    //  Estado de la sesión
    // ------------------------------------------------------------------
    private val _state = MutableStateFlow(ConnState.DISCONNECTED)
    val state: StateFlow<ConnState> = _state.asStateFlow()

    private val _savedTvs = MutableStateFlow(initialProfiles)
    val savedTvs: StateFlow<List<TvProfile>> = _savedTvs.asStateFlow()

    private val _selectedTvId = MutableStateFlow(initialProfile?.id)
    val selectedTvId: StateFlow<String?> = _selectedTvId.asStateFlow()

    private val _ip = MutableStateFlow(initialProfile?.ip ?: prefs.lastIp)
    val ip: StateFlow<String> = _ip.asStateFlow()

    private val _platform = MutableStateFlow(initialProfile?.platform ?: prefs.lastPlatform)
    val platform: StateFlow<TvPlatform> = _platform.asStateFlow()

    private val _tvName = MutableStateFlow(initialProfile?.label.orEmpty())
    val tvName: StateFlow<String> = _tvName.asStateFlow()

    private val _statusMsg = MutableStateFlow("")
    val statusMsg: StateFlow<String> = _statusMsg.asStateFlow()

    private val _volume = MutableStateFlow(-1)
    val volume: StateFlow<Int> = _volume.asStateFlow()

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _foregroundApp = MutableStateFlow("")
    val foregroundApp: StateFlow<String> = _foregroundApp.asStateFlow()

    // ---- Android TV: código de emparejamiento ----
    private val _pairingCodeRequired = MutableStateFlow(false)
    val pairingCodeRequired: StateFlow<Boolean> = _pairingCodeRequired.asStateFlow()

    /** Mensaje de error dentro del diálogo del código (p. ej. código mal escrito). */
    private val _pairingError = MutableStateFlow("")
    val pairingError: StateFlow<String> = _pairingError.asStateFlow()

    /** Android TV avisa si la pantalla está encendida o en espera. null = no se sabe. */
    private val _screenOn = MutableStateFlow<Boolean?>(null)
    val screenOn: StateFlow<Boolean?> = _screenOn.asStateFlow()

    /** Para alternar reproducir/pausa en TVs sin tecla única (LG). */
    private var lastPlayWasPlay = false

    /** Encender una Android TV en espera apenas abra la sesión. */
    @Volatile private var wakeAfterConnect = false

    // ---- Conexión: un solo intento a la vez + reconexión automática ----
    private var connectJob: Job? = null
    private var watchdogJob: Job? = null
    @Volatile private var userDisconnected = false
    private var reconnectAttempts = 0

    // ---- Búsqueda de televisores ----
    private val _discovering = MutableStateFlow(false)
    val discovering: StateFlow<Boolean> = _discovering.asStateFlow()

    private val _foundTvs = MutableStateFlow<List<TvDiscovery.FoundTv>>(emptyList())
    val foundTvs: StateFlow<List<TvDiscovery.FoundTv>> = _foundTvs.asStateFlow()

    /** True después de terminar al menos una búsqueda en esta sesión. */
    private val _scanFinished = MutableStateFlow(false)
    val scanFinished: StateFlow<Boolean> = _scanFinished.asStateFlow()

    // ---- Apps ----
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _quickApps = MutableStateFlow<List<CatalogApp>>(emptyList())
    val quickApps: StateFlow<List<CatalogApp>> = _quickApps.asStateFlow()

    private val _appOrder = MutableStateFlow(prefs.appOrder)
    val appOrder: StateFlow<List<String>> = _appOrder.asStateFlow()

    private val _hiddenApps = MutableStateFlow(prefs.hiddenApps)
    val hiddenApps: StateFlow<Set<String>> = _hiddenApps.asStateFlow()

    private val _defaultSearchAppId = MutableStateFlow(prefs.searchAppId ?: TV_SEARCH_ID)
    val defaultSearchAppId: StateFlow<String> = _defaultSearchAppId.asStateFlow()

    // ---- Teclado remoto ----
    private val _imeFocused = MutableStateFlow(false)
    val imeFocused: StateFlow<Boolean> = _imeFocused.asStateFlow()

    /** Se incrementa cada vez que la TV enfoca un campo de texto nuevo. */
    private val _imeRequest = MutableStateFlow(0)
    val imeRequest: StateFlow<Int> = _imeRequest.asStateFlow()
    private var lastImeFocus = false
    private var suppressAutoKeyboardUntil = 0L

    private val _keyboardStatus = MutableStateFlow("")
    val keyboardStatus: StateFlow<String> = _keyboardStatus.asStateFlow()

    private val _textHistory = MutableStateFlow(prefs.textHistory)
    val textHistory: StateFlow<List<String>> = _textHistory.asStateFlow()

    private val _liveTyping = MutableStateFlow(prefs.liveTyping)
    val liveTyping: StateFlow<Boolean> = _liveTyping.asStateFlow()

    // ---- Touchpad: agrupa movimientos para no saturar la red ----
    private val pointerLock = Any()
    private var pendingMove = PointerDelta(0, 0)
    private var pendingScroll = PointerDelta(0, 0)
    private var pointerDispatchScheduled = false

    // ---- Encendido: infrarrojo y Wake-on-LAN ----
    private val ir = IrController(app)
    val irAvailable: Boolean = ir.isAvailable

    private val _irEnabled = MutableStateFlow(prefs.irEnabled)
    val irEnabled: StateFlow<Boolean> = _irEnabled.asStateFlow()

    private val _irBrand = MutableStateFlow(prefs.irBrand)
    val irBrand: StateFlow<IrBrand> = _irBrand.asStateFlow()

    private val _wolMac = MutableStateFlow(initialProfile?.wolMac ?: prefs.wolMac)
    val wolMac: StateFlow<String> = _wolMac.asStateFlow()

    // ---- Apariencia ----
    private val _themeMode = MutableStateFlow(prefs.themeMode)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accentIndex = MutableStateFlow(prefs.accentIndex)
    val accentIndex: StateFlow<Int> = _accentIndex.asStateFlow()

    private val _fontScale = MutableStateFlow(prefs.fontScale)
    val fontScale: StateFlow<Float> = _fontScale.asStateFlow()

    // ---- Temporizador de apagado ----
    private val _sleepEndsAt = MutableStateFlow(0L)
    val sleepEndsAt: StateFlow<Long> = _sleepEndsAt.asStateFlow()
    private var sleepJob: Job? = null

    private val voiceParser = VoiceCommandParser(
        resolveSearchApp = ::resolveSearchApp,
        findApp = { phrase -> AppLibrary.findNamedApp(phrase, _apps.value) }
    )

    val appVersion: String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull().orEmpty()

    init {
        ActiveRemote.send = { cmd -> handleNotificationCommand(cmd) }
    }

    /** True si hay una TV elegida y la persona no cortó la conexión a mano. */
    val wantsConnection: Boolean
        get() = !userDisconnected && selectedProfile() != null

    // ------------------------------------------------------------------
    //  Preferencias
    // ------------------------------------------------------------------
    fun completeOnboarding() {
        prefs.onboardingCompleted = true
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.themeMode = mode
    }

    fun setAccentIndex(index: Int) {
        _accentIndex.value = index
        prefs.accentIndex = index
    }

    fun setFontScale(scale: Float) {
        _fontScale.value = scale
        prefs.fontScale = scale
    }

    fun setLiveTyping(enabled: Boolean) {
        _liveTyping.value = enabled
        prefs.liveTyping = enabled
    }

    fun setDefaultSearchApp(id: String) {
        _defaultSearchAppId.value = id
        prefs.searchAppId = id
    }

    fun setIrEnabled(enabled: Boolean) {
        _irEnabled.value = enabled
        prefs.irEnabled = enabled
    }

    fun setIrBrand(brand: IrBrand) {
        _irBrand.value = brand
        prefs.irBrand = brand
    }

    // ------------------------------------------------------------------
    //  Orden y visibilidad de apps
    // ------------------------------------------------------------------
    fun moveApp(id: String, delta: Int) {
        val list = AppLibrary.move(orderedIds(), id, delta) ?: return
        saveAppOrder(list)
        reapplyAppOrder()
    }

    fun toggleAppHidden(id: String) {
        if (id !in _appOrder.value) saveAppOrder(orderedIds().let { if (id in it) it else it + id })
        val hidden = _hiddenApps.value.toMutableSet()
        if (!hidden.add(id)) hidden.remove(id)
        _hiddenApps.value = hidden
        prefs.hiddenApps = hidden
        reapplyAppOrder()
    }

    private fun saveAppOrder(list: List<String>) {
        _appOrder.value = list
        prefs.appOrder = list
    }

    private fun orderedIds(): List<String> =
        (_appOrder.value + _apps.value.map { it.id } + _quickApps.value.map { it.id }).distinct()

    private fun arranged(list: List<CatalogApp>) =
        AppLibrary.arrange(list, _appOrder.value, _hiddenApps.value)

    private fun reapplyAppOrder() {
        _quickApps.value = arranged(_quickApps.value)
    }

    private fun updateApps(list: List<AppInfo>) {
        _apps.value = list.sortedBy { it.title.lowercase() }
        _quickApps.value = arranged(AppLibrary.quickAppsFrom(list))

        // Si la app de búsqueda elegida ya no está, elegimos YouTube o la primera.
        val apps = _quickApps.value
        if (_defaultSearchAppId.value != TV_SEARCH_ID &&
            apps.isNotEmpty() && apps.none { it.id == _defaultSearchAppId.value }
        ) {
            setDefaultSearchApp((apps.firstOrNull(AppLibrary::isYoutube) ?: apps.first()).id)
        }
    }

    private fun showCatalogApps() {
        val catalog = AppCatalog.ANDROID
        _quickApps.value = arranged(catalog)
        _apps.value = catalog.map { AppInfo(it.id, it.name, "") }
    }

    private val _appsLoading = MutableStateFlow(false)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    fun refreshApps() = viewModelScope.launch(Dispatchers.IO) {
        _appsLoading.value = true
        try {
            if (_platform.value == TvPlatform.ANDROID_TV) {
                showCatalogApps()
            } else {
                val list = runCatching { client?.listApps() }.getOrNull().orEmpty()
                if (list.isNotEmpty()) updateApps(list) else _apps.value = emptyList()
            }
        } finally {
            _appsLoading.value = false
        }
    }

    // ------------------------------------------------------------------
    //  Televisores guardados
    // ------------------------------------------------------------------
    private fun selectedProfile(): TvProfile? =
        _savedTvs.value.firstOrNull { it.id == _selectedTvId.value }

    private fun persistProfiles(profiles: List<TvProfile>, selectedId: String?) {
        _savedTvs.value = profiles
        _selectedTvId.value = selectedId
        profileStore.save(profiles, selectedId)
    }

    private fun updateSelectedProfile(transform: (TvProfile) -> TvProfile) {
        val selectedId = _selectedTvId.value ?: return
        persistProfiles(
            _savedTvs.value.map { if (it.id == selectedId) transform(it) else it },
            selectedId
        )
    }

    /**
     * Conecta un televisor encontrado en la red. Si ya estaba guardado (aunque
     * haya cambiado de IP) se actualiza ese perfil y se conservan sus claves.
     */
    fun connectTo(tv: TvDiscovery.FoundTv, label: String) {
        val existing = savedMatchFor(tv)
        val profile = if (existing != null) {
            existing.copy(
                label = label.trim().ifBlank { existing.label },
                ip = tv.ip,
                deviceName = tv.name.ifBlank { existing.deviceName }
            )
        } else {
            TvProfile(
                id = UUID.randomUUID().toString(),
                label = label.trim().ifBlank { tv.name.ifBlank { "Televisor" } },
                ip = tv.ip,
                platform = tv.platform,
                deviceName = tv.name.ifBlank { null }
            )
        }
        val profiles = if (existing == null) _savedTvs.value + profile
        else _savedTvs.value.map { if (it.id == existing.id) profile else it }
        persistProfiles(profiles, profile.id)
        activateProfile(profile)
        connect()
    }

    /** Perfil guardado que corresponde al televisor encontrado, si hay alguno. */
    fun savedMatchFor(tv: TvDiscovery.FoundTv): TvProfile? = _savedTvs.value.firstOrNull { it.matches(tv) }

    fun renameTv(id: String, label: String) {
        val clean = label.trim().take(32).ifEmpty { return }
        persistProfiles(_savedTvs.value.map { if (it.id == id) it.copy(label = clean) else it }, _selectedTvId.value)
        if (id == _selectedTvId.value) _tvName.value = clean
    }

    fun selectTv(id: String) {
        val profile = _savedTvs.value.firstOrNull { it.id == id } ?: return
        persistProfiles(_savedTvs.value, id)
        activateProfile(profile)
        connect()
    }

    /** Borra un televisor guardado (y su clave de emparejamiento). */
    fun forgetTv(id: String) {
        val wasSelected = id == _selectedTvId.value
        if (wasSelected) disconnect()
        val remaining = _savedTvs.value.filterNot { it.id == id }
        val nextSelected = if (wasSelected) null else _selectedTvId.value
        persistProfiles(remaining, nextSelected)
        if (wasSelected) {
            _tvName.value = ""
            _ip.value = ""
            _wolMac.value = ""
        }
    }

    fun reconnectSelectedTv() {
        if (selectedProfile() != null) connect()
    }

    private fun activateProfile(profile: TvProfile) {
        _ip.value = profile.ip
        _platform.value = profile.platform
        _tvName.value = profile.label
        _wolMac.value = profile.wolMac
        prefs.lastIp = profile.ip
        prefs.lastPlatform = profile.platform
        prefs.wolMac = profile.wolMac
    }

    // ------------------------------------------------------------------
    //  Búsqueda de televisores
    // ------------------------------------------------------------------
    fun discover() {
        if (_discovering.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _discovering.value = true
            _foundTvs.value = emptyList()
            _statusMsg.value = "Buscando televisores en tu red…"
            try {
                _foundTvs.value = TvDiscovery.discover(
                    getApplication<Application>(),
                    keyFor = { ip ->
                        _savedTvs.value.firstOrNull { it.ip == ip && it.platform == TvPlatform.LG }?.clientKey
                    }
                ) { msg -> _statusMsg.value = msg }
            } catch (e: Exception) {
                _statusMsg.value = "Error al buscar: ${e.message}"
            } finally {
                _discovering.value = false
                _scanFinished.value = true
            }
        }
    }

    // ------------------------------------------------------------------
    //  Conexión
    // ------------------------------------------------------------------
    /** Reconecta desde cero: cancela cualquier intento anterior en curso. */
    fun connect() {
        userDisconnected = false
        reconnectAttempts = 0
        launchConnect()
    }

    private fun launchConnect() {
        connectJob?.cancel()
        connectJob = viewModelScope.launch(Dispatchers.IO) {
            if (_ip.value.isBlank()) {
                _statusMsg.value = "Primero busca tu televisor."
                return@launch
            }
            try {
                if (_platform.value == TvPlatform.UNKNOWN) {
                    _statusMsg.value = "Detectando el tipo de televisor…"
                    _platform.value = TvDiscovery.detectPlatform(_ip.value)
                    prefs.lastPlatform = _platform.value
                }
                when (_platform.value) {
                    TvPlatform.ANDROID_TV -> connectAndroid()
                    TvPlatform.LG -> connectLg()
                    TvPlatform.UNKNOWN -> {
                        // Sin puertos visibles: probamos LG y después Android TV.
                        connectLg()
                        if (_state.value != ConnState.CONNECTED) connectAndroid()
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = ConnState.DISCONNECTED
                _statusMsg.value = "Error al conectar: ${e.message ?: "desconocido"}"
            }
        }
    }

    private fun cleanupClient() {
        client?.let { runCatching { it.disconnect() } }
        client = null
        resetImeState()
        _pairingCodeRequired.value = false
        _pairingError.value = ""
        _screenOn.value = null
    }

    private fun dropClient(c: TvClient) {
        runCatching { c.disconnect() }
        if (client === c) client = null
    }

    private suspend fun connectLg() {
        cleanupClient()
        _state.value = ConnState.CONNECTING
        _statusMsg.value = "Conectando con ${_tvName.value.ifBlank { _ip.value }}…"

        val c = SsapClient(_ip.value)
        client = c
        c.onEvent = { uri, payload -> handleClientEvent(uri, payload) }
        c.onDisconnected = { handleClientLost(c) }

        val ok = runCatching {
            c.connect(selectedProfile()?.clientKey, 90_000) {
                _state.value = ConnState.PAIRING
                _statusMsg.value = "Acepta el permiso en tu TV…"
            }
        }.getOrDefault(false)

        if (!ok) {
            dropClient(c)
            _state.value = ConnState.DISCONNECTED
            _statusMsg.value = "No se pudo conectar. ¿La TV está encendida y en la misma red?"
            maybeRetryAfterFailure()
            return
        }

        c.clientKey?.let { key -> updateSelectedProfile { it.copy(clientKey = key) } }
        finishConnection(c)
    }

    private suspend fun connectAndroid() {
        cleanupClient()
        _state.value = ConnState.CONNECTING
        _statusMsg.value = "Conectando con ${_tvName.value.ifBlank { _ip.value }}…"

        val c = AndroidTvClient(_ip.value, getApplication())
        client = c
        c.onEvent = { uri, payload -> handleClientEvent(uri, payload) }
        c.onDisconnected = { handleClientLost(c) }

        if (runCatching { c.connect(null, 20_000) {} }.getOrDefault(false)) {
            finishConnection(c)
            return
        }

        if (c.needsPairing) {
            _state.value = ConnState.PAIRING
            _statusMsg.value = "Preparando el emparejamiento…"
            _pairingError.value = ""
            if (runCatching { c.beginPairing() }.getOrDefault(false)) {
                _pairingCodeRequired.value = true
                _statusMsg.value = "Escribe el código que aparece en la TV."
            } else {
                _pairingCodeRequired.value = false
                _state.value = ConnState.DISCONNECTED
                _statusMsg.value = "No pude iniciar el emparejamiento. Inténtalo de nuevo."
                dropClient(c)
            }
        } else {
            _state.value = ConnState.DISCONNECTED
            _statusMsg.value = "No pude conectar. Verifica que la TV esté encendida y en la misma red."
            dropClient(c)
            maybeRetryAfterFailure()
        }
    }

    fun submitPairingCode(code: String) = viewModelScope.launch(Dispatchers.IO) {
        val c = client as? AndroidTvClient ?: return@launch
        // Un error de tipeo se detecta sin hablar con la TV: dejamos el diálogo
        // abierto para que la persona corrija el código.
        if (c.isAwaitingCode && !c.isCodeValid(code)) {
            _pairingError.value = "Ese código no coincide. Revisa el que muestra la TV."
            return@launch
        }
        _pairingCodeRequired.value = false
        _pairingError.value = ""
        _state.value = ConnState.CONNECTING
        _statusMsg.value = "Verificando código…"
        if (runCatching { c.completePairing(code) }.getOrDefault(false)) {
            finishConnection(c)
        } else {
            _state.value = ConnState.DISCONNECTED
            _statusMsg.value = "El emparejamiento se canceló en la TV. Inténtalo otra vez."
            dropClient(c)
        }
    }

    /** Pide a la TV un código nuevo (la TV lo cambia en cada intento). */
    fun restartPairing() {
        _pairingError.value = ""
        connect()
    }

    /** Cancela una conexión o un emparejamiento a mitad de camino. */
    fun cancelConnection() {
        disconnect()
        _statusMsg.value = ""
    }

    private suspend fun finishConnection(c: TvClient) {
        resetImeState()
        _state.value = ConnState.CONNECTED
        reconnectAttempts = 0
        _volume.value = runCatching { c.getVolume() }.getOrDefault(-1)
        _muted.value = runCatching { c.getMute() }.getOrDefault(false)
        _foregroundApp.value = runCatching { c.getForegroundApp() }.getOrDefault("")
        val deviceName = runCatching { c.deviceName() }.getOrDefault("TV").ifBlank { "TV" }
        if (selectedProfile() == null) _tvName.value = deviceName
        autoSelectIrBrand(runCatching { c.deviceVendor() }.getOrDefault(""))
        _statusMsg.value = "Conectado a ${_tvName.value.ifBlank { deviceName }}"
        startWatchdog(c)
        refreshNotification()

        if (c.platform == TvPlatform.LG) {
            runCatching { c.connectPointer() }
            // Registrar el teclado remoto al conectar evita el primer envío fallido.
            viewModelScope.launch(Dispatchers.IO) { runCatching { c.prepareIme() } }
            viewModelScope.launch(Dispatchers.IO) { runCatching { c.subscribeVolumeEvents() } }
            viewModelScope.launch(Dispatchers.IO) { runCatching { c.subscribeImeEvents() } }
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { c.getMacAddress() }.getOrNull()?.takeIf { it.isNotBlank() }?.let { mac ->
                    _wolMac.value = mac
                    prefs.wolMac = mac
                    updateSelectedProfile { it.copy(wolMac = mac) }
                }
                val list = runCatching { c.listApps() }.getOrDefault(emptyList())
                if (list.isNotEmpty()) updateApps(list)
            }
        } else {
            if (wakeAfterConnect) {
                wakeAfterConnect = false
                if (_screenOn.value == false) runCatching { c.powerOff() } // la tecla alterna
            }
            // Android TV no expone la lista de apps por este protocolo:
            // mostramos el catálogo de apps populares con sus logos reales.
            showCatalogApps()
        }
    }

    /** La TV cerró la sesión (Wi-Fi dormida, TV apagada o app en segundo plano). */
    private fun handleClientLost(c: TvClient) {
        if (client !== c) return
        client = null
        _state.value = ConnState.DISCONNECTED
        resetImeState()
        stopWatchdog()
        runCatching { RemoteNotifier.hide(getApplication()) }
        if (userDisconnected) return
        _statusMsg.value = "Se cortó la conexión con la TV."
        scheduleReconnect()
    }

    /** Reconexión automática con espera creciente; 3 intentos y después queda manual. */
    private fun scheduleReconnect() {
        if (userDisconnected || selectedProfile() == null) return
        if (reconnectAttempts >= 3) {
            _statusMsg.value = "No pude reconectar. Toca \"Reconectar\"."
            return
        }
        reconnectAttempts++
        _state.value = ConnState.RECONNECTING
        _statusMsg.value = "Reconectando (intento $reconnectAttempts de 3)…"
        viewModelScope.launch(Dispatchers.IO) {
            delay(1_200L * reconnectAttempts)
            if (!userDisconnected && _state.value == ConnState.RECONNECTING) launchConnect()
        }
    }

    /** Si el fallo ocurre durante una reconexión automática, sigue intentando. */
    private fun maybeRetryAfterFailure() {
        if (!userDisconnected && selectedProfile() != null && reconnectAttempts in 1..2) {
            scheduleReconnect()
        }
    }

    private fun startWatchdog(c: TvClient) {
        stopWatchdog()
        watchdogJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(4_000)
                if (client !== c) return@launch
                if (!c.isConnected) {
                    handleClientLost(c)
                    return@launch
                }
            }
        }
    }

    private fun stopWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = null
    }

    fun disconnect() {
        userDisconnected = true
        wakeAfterConnect = false
        stopWatchdog()
        cancelSleepTimer()
        connectJob?.cancel()
        connectJob = null
        val old = client
        client = null
        viewModelScope.launch(Dispatchers.IO) { runCatching { old?.disconnect() } }
        runCatching { RemoteNotifier.hide(getApplication()) }
        resetImeState()
        _pairingCodeRequired.value = false
        _pairingError.value = ""
        _screenOn.value = null
        _keyboardStatus.value = ""
        _state.value = ConnState.DISCONNECTED
    }

    private fun autoSelectIrBrand(vendor: String) {
        val v = vendor.lowercase().ifBlank { return }
        val brand = when {
            v.contains("lg") -> IrBrand.LG
            v.contains("samsung") -> IrBrand.SAMSUNG
            v.contains("sony") -> IrBrand.SONY
            v.contains("xiaomi") || v.contains("mi tv") -> IrBrand.XIAOMI
            v.contains("tcl") -> IrBrand.TCL
            v.contains("philips") -> IrBrand.PHILIPS
            v.contains("hisense") -> IrBrand.HISENSE
            else -> return
        }
        setIrBrand(brand)
    }

    // ------------------------------------------------------------------
    //  Eventos que llegan desde la TV
    // ------------------------------------------------------------------
    private fun handleClientEvent(uri: String, payload: JsonObject) {
        when {
            uri.contains("audioVolume") || uri == "android://volume" -> {
                payload.get("volume")?.let { _volume.value = it.asInt }
                payload.get("mute")?.let { _muted.value = it.asBoolean }
                refreshNotification()
            }
            uri.contains("foregroundApp") || uri == "android://foreground" -> {
                payload.get("appId")?.let { _foregroundApp.value = it.asString }
            }
            uri == "android://ime" -> {
                if (payload.get("focused")?.asBoolean != false) handleImeFocused()
            }
            uri.contains("registerRemoteKeyboard") -> handleImePayload(payload)
            uri == "android://power" -> {
                payload.get("on")?.let { on -> _screenOn.value = on.asBoolean }
            }
        }
    }

    private fun handleNotificationCommand(cmd: String) {
        when (cmd.lowercase()) {
            "volup" -> volumeUp()
            "voldown" -> volumeDown()
            "mute" -> toggleMute()
            "playpause" -> playPause()
            "power" -> togglePower()
        }
    }

    private fun refreshNotification() {
        runCatching {
            RemoteNotifier.show(getApplication(), _tvName.value.ifBlank { "TV" }, _volume.value, _muted.value)
        }
    }

    // ------------------------------------------------------------------
    //  Teclado remoto
    // ------------------------------------------------------------------
    private fun resetImeState() {
        _imeFocused.value = false
        lastImeFocus = false
    }

    /** La persona cerró el teclado: no lo reabrimos hasta que enfoque otro campo. */
    fun notifyKeyboardDismissed() {
        resetImeState()
        suppressAutoKeyboardUntil = System.currentTimeMillis() + 2_500
    }

    private fun handleImeFocused() {
        val wasFocused = _imeFocused.value
        _imeFocused.value = true
        if (!wasFocused && System.currentTimeMillis() > suppressAutoKeyboardUntil) {
            _imeRequest.value += 1
        }
    }

    private fun handleImePayload(payload: JsonObject) {
        val widget = runCatching { payload.getAsJsonObject("currentWidget") }.getOrNull()
        if (widget == null) {
            resetImeState()
            return
        }
        val focused = widget.get("focus")?.asBoolean ?: false
        val focusChanged = payload.get("focusChanged")?.asBoolean ?: false
        _imeFocused.value = focused
        if (focused && (focusChanged || !lastImeFocus)) {
            lastImeFocus = true
            if (System.currentTimeMillis() > suppressAutoKeyboardUntil) _imeRequest.value += 1
        } else if (!focused) {
            lastImeFocus = false
        }
    }

    fun syncText(text: String) = viewModelScope.launch(Dispatchers.IO) {
        val activeClient = client?.takeIf { it.isConnected } ?: return@launch
        if (text.isBlank()) return@launch
        runCatching { activeClient.prepareIme() }
        runCatching { activeClient.insertText(text, replace = true) }
    }

    fun sendText(text: String) = viewModelScope.launch(Dispatchers.IO) {
        val activeClient = client?.takeIf { it.isConnected }
        if (activeClient == null) {
            _keyboardStatus.value = "No hay TV conectada. Reconecta primero."
            return@launch
        }
        if (text.isBlank()) {
            runCatching { activeClient.sendEnterKey() }
            _keyboardStatus.value = "OK enviado a la TV."
            return@launch
        }
        runCatching { activeClient.prepareIme() }
        val typed = runCatching { activeClient.insertText(text, replace = true) }.getOrDefault(false)
        if (!typed) {
            _keyboardStatus.value =
                "La TV no aceptó el texto. Abre un buscador o campo de texto en la TV y reintenta."
            return@launch
        }
        delay(250)
        runCatching { activeClient.sendEnterKey() }
        _keyboardStatus.value = "Enviado: \"$text\""
        addHistory(text)
    }

    fun clearKeyboardStatus() {
        _keyboardStatus.value = ""
    }

    private fun addHistory(text: String) {
        val clean = text.trim().ifEmpty { return }
        val updated = (listOf(clean) + _textHistory.value.filter { it != clean }).take(8)
        _textHistory.value = updated
        prefs.textHistory = updated
    }

    fun clearHistory() {
        _textHistory.value = emptyList()
        prefs.textHistory = emptyList()
    }

    private fun insertTextOnly(text: String) = act {
        it.prepareIme()
        it.insertText(text, replace = true)
    }

    // ------------------------------------------------------------------
    //  Control por voz y búsqueda de contenido
    // ------------------------------------------------------------------
    /** Ejecuta lo que se dijo por voz y devuelve un texto para mostrar. */
    fun handleVoiceCommand(raw: String): String = when (val cmd = voiceParser.parse(raw)) {
        VoiceCommand.Empty -> "No te escuché."
        VoiceCommand.PowerOff -> { powerOff(); "Apagando la TV" }
        VoiceCommand.MuteOn -> { if (!_muted.value) toggleMute(); "Silencio activado" }
        VoiceCommand.ToggleMute -> { toggleMute(); "Silencio" }
        VoiceCommand.VolumeUp -> { repeat(3) { volumeUp() }; "Subí el volumen" }
        VoiceCommand.VolumeDown -> { repeat(3) { volumeDown() }; "Bajé el volumen" }
        VoiceCommand.ChannelUp -> { channelUp(); "Canal siguiente" }
        VoiceCommand.ChannelDown -> { channelDown(); "Canal anterior" }
        VoiceCommand.Pause -> { pause(); "Pausado" }
        VoiceCommand.Play -> { play(); "Reproduciendo" }
        VoiceCommand.FastForward -> { fastForward(); "Avanzando" }
        VoiceCommand.Rewind -> { rewind(); "Retrocediendo" }
        VoiceCommand.Home -> { home(); "Inicio" }
        VoiceCommand.Back -> { back(); "Atrás" }
        VoiceCommand.Menu -> { menu(); "Menú" }
        VoiceCommand.Up -> { up(); "Arriba" }
        VoiceCommand.Down -> { down(); "Abajo" }
        VoiceCommand.Left -> { left(); "Izquierda" }
        VoiceCommand.Right -> { right(); "Derecha" }
        VoiceCommand.Ok -> { enter(); "OK" }
        is VoiceCommand.Search -> searchContent(cmd.query, cmd.target)
        is VoiceCommand.Open -> cmd.app?.let { launch(it.id); "Abriendo ${it.name}" }
            ?: "No encontré esa app instalada en la TV"
        is VoiceCommand.TypeText -> { insertTextOnly(cmd.text); "Envié \"${cmd.text}\" a la TV" }
    }

    private fun resolveSearchApp(phrase: String): CatalogApp? {
        val apps = _quickApps.value
        if (phrase.isNotBlank()) {
            apps.firstOrNull { app -> appKeywords(app.name).any { containsWord(phrase, it) } }
                ?.let { return it }
        }
        if (_defaultSearchAppId.value == TV_SEARCH_ID || apps.isEmpty()) return null
        return apps.firstOrNull { it.id == _defaultSearchAppId.value }
            ?: apps.firstOrNull(AppLibrary::isYoutube)
            ?: apps.first()
    }

    /** Abre la app (o la búsqueda de la TV) y escribe la consulta. */
    fun searchContent(query: String, target: CatalogApp?): String {
        if (target == null || target.id == TV_SEARCH_APP) {
            viewModelScope.launch(Dispatchers.IO) {
                val c = client ?: return@launch
                runCatching { nativeSearch(c, query) }
            }
            return "Buscando \"$query\" en la TV…"
        }

        viewModelScope.launch(Dispatchers.IO) {
            val c = client ?: return@launch
            suppressAutoKeyboardUntil = System.currentTimeMillis() + 8_000
            runCatching {
                if (c.searchInApp(target.id, query)) return@runCatching
                if (!c.launchApp(target.id, searchParams(query))) {
                    nativeSearch(c, query)
                    return@runCatching
                }
                delay(3_000)
                if (!c.insertText(query, replace = true)) {
                    nativeSearch(c, query)
                    return@runCatching
                }
                delay(600)
                c.sendEnterKey()
            }
        }
        return "Buscando \"$query\" en ${target.name}…"
    }

    private fun searchParams(query: String) = JsonObject().apply {
        addProperty("contentTarget", "q=$query")
        addProperty("target", "q=$query")
    }

    private suspend fun nativeSearch(c: TvClient, query: String) {
        suppressAutoKeyboardUntil = System.currentTimeMillis() + 8_000
        if (c.openTvSearch()) {
            delay(2_200)
        } else {
            if (!c.launchApp("youtube.leanback.v4", searchParams(query))) return
            delay(3_000)
        }
        if (!c.insertText(query, replace = true)) {
            delay(1_200)
            c.insertText(query, replace = true)
        }
        delay(600)
        c.sendEnterKey()
    }

    // ------------------------------------------------------------------
    //  Encendido: IR, Wake-on-LAN y temporizador
    // ------------------------------------------------------------------
    private fun irUnavailableReason(): String? = when {
        !irAvailable -> "Tu teléfono no tiene emisor infrarrojo."
        !_irEnabled.value -> "Activa el control IR en Ajustes."
        else -> null
    }

    private fun sendIr(label: String, block: (IrBrand) -> Unit): String {
        irUnavailableReason()?.let { return it }
        val brand = _irBrand.value
        viewModelScope.launch(Dispatchers.IO) { runCatching { block(brand) } }
        return "Enviando $label por IR (${brand.label})…"
    }

    fun irPowerOn(): String = sendIr("encendido") { ir.powerOn(it) }
    fun irPowerOff(): String = sendIr("apagado") { ir.powerOff(it) }

    /** Prueba el siguiente código alternativo de la marca elegida. */
    fun irProbe(): String {
        irUnavailableReason()?.let { return it }
        val brand = _irBrand.value
        val index = ir.nextProbeIndex(brand)
        val total = ir.probeCount(brand)
        viewModelScope.launch(Dispatchers.IO) { runCatching { ir.probeNextPower(brand) } }
        return "Probando código IR $index de $total (${brand.label})…"
    }

    fun wakeOnLan(): String {
        val mac = _wolMac.value
        if (mac.isBlank()) return "Conéctate una vez a la TV para guardar su MAC."
        if (mac.replace(Regex("[^0-9A-Fa-f]"), "").length != 12) return "La dirección MAC guardada no es válida."
        val ip = _ip.value
        viewModelScope.launch(Dispatchers.IO) {
            if (!runCatching { Wol.send(mac, ip) }.getOrDefault(false)) {
                _statusMsg.value = "No pude enviar el paquete Wake-on-LAN."
            }
        }
        return "Enviando encendido por red (WoL)…"
    }

    /** True si hay al menos una forma de encender la TV apagada. */
    val canPowerOn: Boolean get() = _wolMac.value.isNotBlank() || (irAvailable && _irEnabled.value)

    /** Un solo botón: intenta red y después IR. */
    fun powerOnSmart(): String {
        if (_state.value == ConnState.CONNECTED) return "La TV ya está encendida."
        val methods = mutableListOf<String>()
        if (_wolMac.value.isNotBlank()) {
            wakeOnLan()
            methods += "Wake-on-LAN"
        }
        if (irAvailable && _irEnabled.value) {
            val brand = _irBrand.value
            viewModelScope.launch(Dispatchers.IO) { runCatching { ir.powerOn(brand) } }
            methods += "IR (${brand.label})"
        }
        return if (methods.isEmpty()) {
            "No sé cómo encenderla: conéctate una vez para guardar la MAC o activa el IR."
        } else {
            "Encendiendo la TV por ${methods.joinToString(" y ")}…"
        }
    }

    fun startSleepTimer(minutes: Int) {
        if (minutes <= 0) {
            cancelSleepTimer()
            return
        }
        sleepJob?.cancel()
        val end = System.currentTimeMillis() + minutes * 60_000L
        _sleepEndsAt.value = end
        sleepJob = viewModelScope.launch(Dispatchers.IO) {
            delay(minutes * 60_000L)
            if (_sleepEndsAt.value == end) {
                _sleepEndsAt.value = 0
                act { it.powerOff() }
                _statusMsg.value = "Temporizador: TV apagada."
            }
        }
    }

    private fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        _sleepEndsAt.value = 0
    }

    // ------------------------------------------------------------------
    //  Botones del mando
    // ------------------------------------------------------------------
    private fun act(block: suspend (TvClient) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        client?.let { if (it.isConnected) runCatching { block(it) } }
    }

    private fun button(name: String) {
        act { it.sendButton(name) }
    }

    override fun up() = button("UP")
    override fun down() = button("DOWN")
    override fun left() = button("LEFT")
    override fun right() = button("RIGHT")
    override fun enter() = button("ENTER")
    override fun back() = button("BACK")
    override fun home() = button("HOME")
    override fun menu() = button("MENU")
    override fun red() = button("RED")
    override fun green() = button("GREEN")
    override fun yellow() = button("YELLOW")
    override fun blue() = button("BLUE")
    override fun num(n: Int) = button(n.toString())

    override fun volumeUp() {
        // Si todavía no sabemos el volumen real, no inventamos un número.
        if (_volume.value >= 0) _volume.value = (_volume.value + 1).coerceAtMost(100)
        _muted.value = false
        act { it.volumeUp() }
        refreshNotification()
    }

    override fun volumeDown() {
        if (_volume.value > 0) _volume.value -= 1
        act { it.volumeDown() }
        refreshNotification()
    }

    override fun toggleMute() {
        val newMuted = !_muted.value
        _muted.value = newMuted
        act { it.setMute(newMuted) }
        refreshNotification()
    }

    override fun channelUp() { act { it.channelUp() } }
    override fun channelDown() { act { it.channelDown() } }
    override fun play() { lastPlayWasPlay = true; act { it.play() } }

    /** Una sola tecla para reproducir o pausar (la usa la notificación). */
    fun playPause() {
        act { c ->
            if (!c.playPause()) {
                if (lastPlayWasPlay) c.pause() else c.play()
                lastPlayWasPlay = !lastPlayWasPlay
            }
        }
    }

    /**
     * Botón de encendido. Conectado: apaga (en Android TV la tecla alterna, así
     * que también enciende una TV en espera). Sin conexión: intenta encenderla.
     */
    fun togglePower(): String = when {
        _state.value == ConnState.CONNECTED && _platform.value == TvPlatform.ANDROID_TV -> {
            act { it.powerOff() }
            if (_screenOn.value == false) "Encendiendo la TV…" else "Apagando la TV…"
        }
        _state.value == ConnState.CONNECTED -> {
            act { it.powerOff() }
            "Apagando la TV…"
        }
        // Android TV en espera sigue en la red: conectamos y la despertamos.
        _platform.value == TvPlatform.ANDROID_TV && selectedProfile() != null -> {
            wakeAfterConnect = true
            connect()
            "Despertando la TV…"
        }
        else -> powerOnSmart().also {
            // Tras despertarla, reconectamos solos cuando responda.
            if (canPower(it)) viewModelScope.launch(Dispatchers.IO) {
                delay(6_000)
                if (_state.value == ConnState.DISCONNECTED && selectedProfile() != null) connect()
            }
        }
    }

    private fun canPower(message: String) = message.startsWith("Encendiendo")
    override fun pause() { lastPlayWasPlay = false; act { it.pause() } }
    override fun rewind() { act { it.rewind() } }
    override fun fastForward() { act { it.fastForward() } }
    override fun powerOff() { act { it.powerOff() } }
    override fun launch(appId: String) { act { it.launchApp(appId) } }
    override fun openTvSearch() { act { it.openTvSearch() } }
    fun openTvSettings(target: String) { act { it.openTvSettings(target) } }

    override fun movePointer(dx: Int, dy: Int, drag: Boolean) = queuePointer(move = PointerDelta(dx, dy, drag))
    override fun tapPointer() { act { it.sendClick() } }
    override fun scrollPointer(dx: Int, dy: Int) = queuePointer(scroll = PointerDelta(dx, dy))

    private fun queuePointer(move: PointerDelta? = null, scroll: PointerDelta? = null) {
        val shouldSchedule = synchronized(pointerLock) {
            move?.let { pendingMove = PointerDelta(pendingMove.dx + it.dx, pendingMove.dy + it.dy, it.drag) }
            scroll?.let { pendingScroll = PointerDelta(pendingScroll.dx + it.dx, pendingScroll.dy + it.dy) }
            if (pointerDispatchScheduled) false else {
                pointerDispatchScheduled = true
                true
            }
        }
        if (!shouldSchedule) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                delay(16)
                val (moveDelta, scrollDelta) = synchronized(pointerLock) {
                    val result = pendingMove to pendingScroll
                    pendingMove = PointerDelta(0, 0)
                    pendingScroll = PointerDelta(0, 0)
                    result
                }
                client?.takeIf { it.isConnected }?.let { c ->
                    if (moveDelta.dx != 0 || moveDelta.dy != 0) c.sendMove(moveDelta.dx, moveDelta.dy, moveDelta.drag)
                    if (scrollDelta.dx != 0 || scrollDelta.dy != 0) c.sendScroll(scrollDelta.dx, scrollDelta.dy)
                }
            } finally {
                synchronized(pointerLock) { pointerDispatchScheduled = false }
            }
        }
    }

    override fun onCleared() {
        userDisconnected = true
        stopWatchdog()
        runCatching { RemoteNotifier.hide(getApplication()) }
        ActiveRemote.send = null
        runCatching { client?.disconnect() }
        client = null
        super.onCleared()
    }

    // ------------------------------------------------------------------
    //  Extensiones específicas de LG (suscripciones)
    // ------------------------------------------------------------------
    private fun TvClient.subscribeVolumeEvents() {
        (this as? SsapClient)?.subscribe("ssap://audio/getVolume", timeoutSec = 8)
    }

    private fun TvClient.subscribeImeEvents() {
        val lg = this as? SsapClient ?: return
        val ime = lg.subscribe(
            "ssap://com.webos.service.ime/registerRemoteKeyboard",
            JsonObject().apply { addProperty("subscribe", true) },
            timeoutSec = 5
        )
        ime?.getAsJsonObject("payload")?.let { handleImePayload(it) }
    }
}
