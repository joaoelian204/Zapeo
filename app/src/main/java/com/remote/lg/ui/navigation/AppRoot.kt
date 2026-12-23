package com.remote.lg.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.remote.lg.tv.AppCatalog
import com.remote.lg.tv.CatalogApp
import com.remote.lg.tv.TvPlatform
import com.remote.lg.ui.apps.AppsScreen
import com.remote.lg.ui.components.AppBackground
import com.remote.lg.ui.connect.ConnectScreen
import com.remote.lg.ui.connect.PairingCodeDialog
import com.remote.lg.ui.keyboard.FloatingKeyboard
import com.remote.lg.ui.onboarding.WelcomeScreen
import com.remote.lg.ui.remote.RemoteNavigation
import com.remote.lg.ui.remote.RemoteScreen
import com.remote.lg.ui.remote.RemoteUiState
import com.remote.lg.ui.settings.DiagnosticsScreen
import com.remote.lg.ui.tvs.MyTvsScreen
import com.remote.lg.ui.settings.SettingsActions
import com.remote.lg.ui.settings.SettingsScreen
import com.remote.lg.ui.settings.SettingsUiState
import com.remote.lg.ui.voice.rememberVoiceInput
import com.remote.lg.viewmodel.ConnState
import com.remote.lg.viewmodel.RemoteViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Screen { WELCOME, CONNECT, MY_TVS, REMOTE, APPS, SETTINGS, DIAGNOSTICS }

/** Pila mínima de pantallas: Atrás vuelve a la pantalla desde la que se llegó. */
private class BackStack(start: Screen) {
    var entries by mutableStateOf(listOf(start))
        private set
    val current: Screen get() = entries.last()
    val canGoBack: Boolean get() = entries.size > 1

    fun push(screen: Screen) {
        if (current != screen) entries = entries.filterNot { it == screen } + screen
    }

    fun pop() {
        if (canGoBack) entries = entries.dropLast(1)
    }

    fun reset(screen: Screen) {
        entries = listOf(screen)
    }
}

@Composable
fun AppRoot(vm: RemoteViewModel) {
    val state by vm.state.collectAsState()
    val status by vm.statusMsg.collectAsState()
    val selectedTvId by vm.selectedTvId.collectAsState()
    val tvName by vm.tvName.collectAsState()
    val imeRequest by vm.imeRequest.collectAsState()
    val imeFocused by vm.imeFocused.collectAsState()
    val keyboardStatus by vm.keyboardStatus.collectAsState()
    val textHistory by vm.textHistory.collectAsState()
    val liveTyping by vm.liveTyping.collectAsState()
    val pairingCodeRequired by vm.pairingCodeRequired.collectAsState()
    val pairingError by vm.pairingError.collectAsState()

    val onboardingCompleted = remember { vm.prefs.onboardingCompleted }
    val stack = remember {
        BackStack(
            when {
                !onboardingCompleted -> Screen.WELCOME
                selectedTvId != null -> Screen.REMOTE
                else -> Screen.CONNECT
            }
        )
    }
    val screen = stack.current
    var showKeyboard by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    // Conserva el estado de cada pantalla (p. ej. la página del mando) al ir y volver.
    val saveableState = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()

    fun toast(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    fun findTv() {
        stack.push(Screen.CONNECT)
        vm.discover()
    }

    fun openKeyboard() {
        vm.clearKeyboardStatus()
        showKeyboard = true
    }

    val voice = rememberVoiceInput(
        onResult = { said -> toast(vm.handleVoiceCommand(said)) },
        onError = ::toast
    )

    // ---- Efectos de la sesión ----

    // Sin TV elegida, el mando no tiene sentido: volvemos a la búsqueda.
    LaunchedEffect(state, selectedTvId, screen) {
        if (state == ConnState.DISCONNECTED && selectedTvId == null &&
            (screen == Screen.REMOTE || screen == Screen.APPS)
        ) {
            stack.reset(Screen.CONNECT)
            showKeyboard = false
        }
    }

    // Al abrir la app con una TV guardada, reconectamos solos.
    LaunchedEffect(Unit) {
        if (onboardingCompleted && selectedTvId != null && state == ConnState.DISCONNECTED) {
            vm.reconnectSelectedTv()
        }
    }

    // Al conectar desde la búsqueda, pasamos al mando.
    LaunchedEffect(state) {
        if (state == ConnState.CONNECTED && stack.current == Screen.CONNECT) {
            stack.reset(Screen.REMOTE)
            toast("Conectado a ${tvName.ifBlank { "la TV" }}")
        }
    }

    LaunchedEffect(status) {
        if (status.startsWith("Abre primero") || status.startsWith("La TV no aceptó") ||
            status.startsWith("El texto llegó") || status.startsWith("No hay una TV") ||
            status.startsWith("Temporizador") || status.startsWith("No pude enviar")
        ) {
            toast(status)
        }
    }

    // La TV avisa cuando se enfoca un campo de texto nuevo: abrimos el teclado.
    LaunchedEffect(imeRequest) {
        if (imeRequest > 0 && state == ConnState.CONNECTED && stack.current == Screen.REMOTE) {
            openKeyboard()
        }
    }

    // Al volver del segundo plano, si la TV quedó sin sesión, reconectamos.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && vm.wantsConnection &&
                vm.state.value == ConnState.DISCONNECTED && stack.current == Screen.REMOTE
            ) {
                vm.reconnectSelectedTv()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Si el texto salió bien, cerramos el teclado solo.
    LaunchedEffect(keyboardStatus) {
        if (keyboardStatus.startsWith("Enviado")) {
            delay(800)
            showKeyboard = false
            vm.clearKeyboardStatus()
        }
    }

    BackHandler(enabled = stack.canGoBack) { stack.pop() }

    AppBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbar) },
            containerColor = Color.Transparent
        ) { padding ->
            AnimatedContent(
                targetState = screen,
                modifier = Modifier.padding(padding),
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val dir = if (forward) 1 else -1
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 10 * dir }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { -it / 10 * dir })
                },
                label = "screen"
            ) { target ->
                saveableState.SaveableStateProvider(target.name) {
                    Box(Modifier.fillMaxSize()) {
                        when (target) {
                            Screen.WELCOME -> WelcomeScreen(
                                onComplete = {
                                    vm.completeOnboarding()
                                    if (vm.selectedTvId.value != null) {
                                        stack.reset(Screen.REMOTE)
                                    } else {
                                        stack.reset(Screen.CONNECT)
                                        vm.discover()
                                    }
                                }
                            )

                            Screen.CONNECT -> ConnectRoute(
                                vm = vm,
                                onOpenMyTvs = { stack.push(Screen.MY_TVS) },
                                onOpenSettings = { stack.push(Screen.SETTINGS) },
                                toast = ::toast
                            )

                            Screen.MY_TVS -> {
                                val savedTvs by vm.savedTvs.collectAsState()
                                val selected by vm.selectedTvId.collectAsState()
                                MyTvsScreen(
                                    savedTvs = savedTvs,
                                    selectedTvId = selected,
                                    connection = state,
                                    busy = state.isBusy,
                                    onConnect = { id -> vm.selectTv(id); stack.pop() },
                                    onRename = vm::renameTv,
                                    onForget = { id -> vm.forgetTv(id); toast("Televisor olvidado") },
                                    onSync = { stack.pop(); findTv() },
                                    onBack = { stack.pop() }
                                )
                            }

                            Screen.REMOTE -> RemoteRoute(
                                vm = vm,
                                isListening = voice.isListening,
                                onVoice = voice.startListening,
                                nav = RemoteNavigation(
                                    onOpenApps = { stack.push(Screen.APPS) },
                                    onOpenKeyboard = ::openKeyboard,
                                    onOpenSettings = { stack.push(Screen.SETTINGS) },
                                    onSelectTv = vm::selectTv,
                                    onRenameTv = vm::renameTv,
                                    onForgetTv = { id -> vm.forgetTv(id); toast("Televisor olvidado") },
                                    onFindAnotherTv = ::findTv,
                                    onDisconnect = {
                                        vm.disconnect()
                                        stack.reset(Screen.CONNECT)
                                    },
                                    onReconnect = vm::reconnectSelectedTv,
                                    onSleepTimer = { minutes ->
                                        vm.startSleepTimer(minutes)
                                        toast(if (minutes > 0) "La TV se apaga en $minutes min" else "Temporizador cancelado")
                                    },
                                    onPower = { toast(vm.togglePower()) }
                                )
                            )

                            Screen.APPS -> AppsRoute(
                                vm = vm,
                                onDone = { stack.pop() },
                                toast = ::toast
                            )

                            Screen.SETTINGS -> SettingsRoute(
                                vm = vm,
                                onBack = { stack.pop() },
                                onOpenApps = { stack.push(Screen.APPS) },
                                onOpenMyTvs = { stack.push(Screen.MY_TVS) },
                                onFindTv = ::findTv,
                                onDisconnect = {
                                    vm.disconnect()
                                    stack.reset(Screen.CONNECT)
                                },
                                onDiagnostics = { stack.push(Screen.DIAGNOSTICS) },
                                toast = ::toast
                            )

                            Screen.DIAGNOSTICS -> {
                                val ip by vm.ip.collectAsState()
                                val platform by vm.platform.collectAsState()
                                DiagnosticsScreen(ip = ip, platform = platform, tvName = tvName, onBack = { stack.pop() })
                            }
                        }
                    }
                }
            }
        }

        // Teclado flotante: se escribe en el teléfono y se envía a la TV.
        FloatingKeyboard(
            visible = showKeyboard && state == ConnState.CONNECTED,
            fieldFocused = imeFocused,
            status = keyboardStatus,
            history = textHistory,
            liveTyping = liveTyping,
            onDismiss = {
                showKeyboard = false
                vm.notifyKeyboardDismissed()
            },
            onLiveText = { vm.syncText(it) },
            onSend = { vm.sendText(it) }
        )

        // Android TV / Google TV pide un código la primera vez, en cualquier
        // pantalla desde la que se conecte (búsqueda, Mis televisores o el mando).
        if (pairingCodeRequired) {
            PairingCodeDialog(
                tvName = tvName,
                error = pairingError,
                onSubmit = { vm.submitPairingCode(it) },
                onNewCode = vm::restartPairing,
                onCancel = vm::cancelConnection
            )
        }
    }
}

// ---------------------------------------------------------------------------
//  Rutas: cada una toma del ViewModel solo lo que su pantalla necesita.
// ---------------------------------------------------------------------------

@Composable
private fun ConnectRoute(
    vm: RemoteViewModel,
    onOpenMyTvs: () -> Unit,
    onOpenSettings: () -> Unit,
    toast: (String) -> Unit,
) {
    val state by vm.state.collectAsState()
    val status by vm.statusMsg.collectAsState()
    val discovering by vm.discovering.collectAsState()
    val scanFinished by vm.scanFinished.collectAsState()
    val foundTvs by vm.foundTvs.collectAsState()
    val savedTvs by vm.savedTvs.collectAsState()
    val tvName by vm.tvName.collectAsState()
    val platform by vm.platform.collectAsState()
    val pairing by vm.pairingCodeRequired.collectAsState()
    val selectedTvId by vm.selectedTvId.collectAsState()

    ConnectScreen(
        state = state,
        statusMsg = status,
        discovering = discovering,
        scanFinished = scanFinished,
        foundTvs = foundTvs,
        savedTvs = savedTvs,
        selectedTvId = selectedTvId,
        connectingTvName = tvName,
        connectingPlatform = platform,
        pairingCodeRequired = pairing,
        onScan = vm::discover,
        onPickTv = vm::connectTo,
        onConnectSaved = vm::selectTv,
        onRenameTv = vm::renameTv,
        onForgetTv = { id -> vm.forgetTv(id); toast("Televisor olvidado") },
        onCancelConnection = vm::cancelConnection,
        onOpenMyTvs = onOpenMyTvs,
        onOpenSettings = onOpenSettings
    )
}

@Composable
private fun RemoteRoute(
    vm: RemoteViewModel,
    isListening: Boolean,
    onVoice: () -> Unit,
    nav: RemoteNavigation
) {
    val ui = RemoteUiState(
        tvName = vm.tvName.collectAsState().value,
        connection = vm.state.collectAsState().value,
        volume = vm.volume.collectAsState().value,
        muted = vm.muted.collectAsState().value,
        savedTvs = vm.savedTvs.collectAsState().value,
        selectedTvId = vm.selectedTvId.collectAsState().value,
        quickApps = vm.quickApps.collectAsState().value,
        foregroundApp = vm.foregroundApp.collectAsState().value,
        sleepEndsAt = vm.sleepEndsAt.collectAsState().value,
        screenOn = vm.screenOn.collectAsState().value,
    )
    RemoteScreen(ui = ui, actions = vm, nav = nav, isListening = isListening, onVoice = onVoice)
}

@Composable
private fun AppsRoute(vm: RemoteViewModel, onDone: () -> Unit, toast: (String) -> Unit) {
    val apps by vm.apps.collectAsState()
    val loading by vm.appsLoading.collectAsState()
    val order by vm.appOrder.collectAsState()
    val hidden by vm.hiddenApps.collectAsState()
    val platform by vm.platform.collectAsState()
    AppsScreen(
        catalogOnly = platform == TvPlatform.ANDROID_TV,
        apps = apps,
        loading = loading,
        order = order,
        hidden = hidden,
        onRefresh = { vm.refreshApps() },
        onLaunch = { vm.launch(it); onDone() },
        onMove = vm::moveApp,
        onToggleHidden = vm::toggleAppHidden,
        onSearch = { app, query ->
            toast(vm.searchContent(query, CatalogApp(app.id, app.title, AppCatalog.logoFor(app.id))))
            onDone()
        },
        onBack = onDone
    )
}

@Composable
private fun SettingsRoute(
    vm: RemoteViewModel,
    onBack: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenMyTvs: () -> Unit,
    onFindTv: () -> Unit,
    onDisconnect: () -> Unit,
    onDiagnostics: () -> Unit,
    toast: (String) -> Unit,
) {
    val ui = SettingsUiState(
        state = vm.state.collectAsState().value,
        platform = vm.platform.collectAsState().value,
        tvName = vm.tvName.collectAsState().value,
        ip = vm.ip.collectAsState().value,
        savedCount = vm.savedTvs.collectAsState().value.size,
        hasSelectedTv = vm.selectedTvId.collectAsState().value != null,
        irAvailable = vm.irAvailable,
        irEnabled = vm.irEnabled.collectAsState().value,
        irBrand = vm.irBrand.collectAsState().value,
        themeMode = vm.themeMode.collectAsState().value,
        accentIndex = vm.accentIndex.collectAsState().value,
        appVersion = vm.appVersion,
    )
    val actions = remember(vm) {
        SettingsActions(
            onBack = onBack,
            onReconnect = vm::connect,
            onDisconnect = onDisconnect,
            onFindTv = onFindTv,
            onOpenMyTvs = onOpenMyTvs,
            onOpenApps = onOpenApps,
            onIrEnabled = vm::setIrEnabled,
            onIrBrand = vm::setIrBrand,
            onIrProbe = { toast(vm.irProbe()) },
            onThemeMode = vm::setThemeMode,
            onAccentIndex = vm::setAccentIndex,
            onClearHistory = { vm.clearHistory(); toast("Textos recientes borrados") },
            onDiagnostics = onDiagnostics,
        )
    }
    SettingsScreen(ui = ui, actions = actions)
}
