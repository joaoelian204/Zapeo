package com.remote.lg.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.remote.lg.data.ThemeMode
import com.remote.lg.data.TvProfile
import com.remote.lg.power.IrBrand
import com.remote.lg.tv.AppCatalog
import com.remote.lg.tv.AppInfo
import com.remote.lg.tv.TvPlatform
import com.remote.lg.tv.discovery.TvDiscovery
import com.remote.lg.ui.apps.AppsScreen
import com.remote.lg.ui.components.AppBackground
import com.remote.lg.ui.components.ZapeoMark
import com.remote.lg.ui.connect.ConnectScreen
import com.remote.lg.ui.onboarding.WelcomeScreen
import com.remote.lg.ui.remote.RemoteNavigation
import com.remote.lg.ui.remote.RemoteScreen
import com.remote.lg.ui.remote.RemoteUiState
import com.remote.lg.ui.settings.SettingsActions
import com.remote.lg.ui.settings.SettingsScreen
import com.remote.lg.ui.settings.SettingsUiState
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.ui.tvs.MyTvsActions
import com.remote.lg.ui.tvs.MyTvsPanel
import com.remote.lg.ui.tvs.MyTvsScreen
import com.remote.lg.viewmodel.ConnState
import com.remote.lg.viewmodel.RemoteActions
import org.junit.Rule
import org.junit.Test

/**
 * Capturas de todas las pantallas con datos de ejemplo. No necesitan
 * teléfono ni emulador:
 *   ANDROID_HOME=~/android-sdk gradle recordPaparazziDebug
 * Las imágenes quedan en app/src/test/snapshots/images/.
 */
class ScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, showSystemUi = false, maxPercentDifference = 0.1)

    // ---------------- Datos de ejemplo ----------------
    private val living = TvProfile("1", "Living", "192.168.1.34", TvPlatform.LG, deviceName = "LG OLED55C3")
    private val bedroom = TvProfile("2", "Dormitorio", "192.168.1.52", TvPlatform.ANDROID_TV, deviceName = "Chromecast")
    private val saved = listOf(living, bedroom)
    private val many = saved + listOf(
        TvProfile("3", "Cocina", "192.168.1.70", TvPlatform.LG),
        TvProfile("4", "Oficina", "192.168.1.81", TvPlatform.ANDROID_TV),
        TvProfile("5", "Cuarto de juegos", "192.168.1.90", TvPlatform.ANDROID_TV),
        TvProfile("6", "Quincho", "192.168.1.95", TvPlatform.LG),
    )
    private val found = listOf(
        TvDiscovery.FoundTv("192.168.1.40", "LG OLED55C3", TvPlatform.LG),
        TvDiscovery.FoundTv("192.168.1.61", "Sony Bravia", TvPlatform.ANDROID_TV),
    )

    private val noRemote = object : RemoteActions {
        override fun up() {}
        override fun down() {}
        override fun left() {}
        override fun right() {}
        override fun enter() {}
        override fun back() {}
        override fun home() {}
        override fun menu() {}
        override fun volumeUp() {}
        override fun volumeDown() {}
        override fun toggleMute() {}
        override fun channelUp() {}
        override fun channelDown() {}
        override fun play() {}
        override fun pause() {}
        override fun fastForward() {}
        override fun rewind() {}
        override fun red() {}
        override fun green() {}
        override fun yellow() {}
        override fun blue() {}
        override fun num(n: Int) {}
        override fun powerOff() {}
        override fun launch(appId: String) {}
        override fun openTvSearch() {}
        override fun movePointer(dx: Int, dy: Int, drag: Boolean) {}
        override fun tapPointer() {}
        override fun scrollPointer(dx: Int, dy: Int) {}
    }

    private val nav = RemoteNavigation({}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {})
    private val tvsActions = MyTvsActions({}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})

    private fun remoteUi(connection: ConnState = ConnState.CONNECTED) = RemoteUiState(
        tvName = "Living",
        connection = connection,
        volume = 18,
        muted = false,
        savedTvs = saved,
        selectedTvId = "1",
        quickApps = AppCatalog.ALL.take(6),
        foregroundApp = "netflix",
        sleepEndsAt = 0L,
    )

    /** Marco común: tema, fondo y espacio de la barra de estado. */
    private fun shot(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
        paparazzi.snapshot {
            ZapeoTheme(mode = mode) {
                AppBackground {
                    Box(Modifier.fillMaxSize().padding(top = 28.dp)) { content() }
                }
            }
        }
    }

    // ---------------- Bienvenida ----------------
    @Test fun welcome_1_intro() = shot { WelcomeScreen(onComplete = {}, initialPage = 0) }
    @Test fun welcome_2_features() = shot { WelcomeScreen(onComplete = {}, initialPage = 1) }
    @Test fun welcome_3_checklist() = shot { WelcomeScreen(onComplete = {}, initialPage = 2) }

    // ---------------- Búsqueda ----------------
    @Composable
    private fun Connect(
        discovering: Boolean = false,
        scanFinished: Boolean = false,
        foundTvs: List<TvDiscovery.FoundTv> = emptyList(),
        savedTvs: List<TvProfile> = emptyList(),
        status: String = "",
    ) = ConnectScreen(
        state = ConnState.DISCONNECTED, statusMsg = status, discovering = discovering,
        scanFinished = scanFinished, foundTvs = foundTvs, savedTvs = savedTvs, selectedTvId = "1",
        connectingTvName = "", connectingPlatform = com.remote.lg.tv.TvPlatform.LG, pairingCodeRequired = false, onScan = {}, onPickTv = { _, _ -> },
        onConnectSaved = {}, onRenameTv = { _, _ -> }, onForgetTv = {},
        onCancelConnection = {}, onOpenMyTvs = {}, onOpenSettings = {}
    )

    @Test fun connect_1_first_time() = shot { Connect() }
    @Test fun connect_2_scanning() = shot { Connect(discovering = true, status = "Revisando la red 192.168.1.0/24…", savedTvs = saved) }
    @Test fun connect_3_results() = shot { Connect(scanFinished = true, foundTvs = found, savedTvs = saved) }
    @Test fun connect_4_nothing_found() = shot { Connect(scanFinished = true) }
    @Test fun connect_5_my_tvs() = shot { Connect(savedTvs = saved) }
    @Test fun connect_5_my_tvs_light() = shot(ThemeMode.LIGHT) { Connect(savedTvs = saved) }
    @Test fun connect_6_many_tvs() = shot { Connect(savedTvs = many) }
    @Test fun connect_6_many_tvs_light() = shot(ThemeMode.LIGHT) { Connect(savedTvs = many) }

    @Composable
    private fun AllTvs() = MyTvsScreen(
        savedTvs = many, selectedTvId = "1", connection = ConnState.CONNECTED, busy = false,
        onConnect = {}, onRename = { _, _ -> }, onForget = {}, onSync = {}, onBack = {}
    )

    @Test fun my_tvs_screen() = shot { AllTvs() }
    @Test fun my_tvs_screen_light() = shot(ThemeMode.LIGHT) { AllTvs() }

    // ---------------- Mando ----------------
    @Test fun remote_1_arrows() = shot { RemoteScreen(remoteUi(), noRemote, nav, false, {}, initialPage = 1) }
    @Test fun remote_2_touchpad() = shot { RemoteScreen(remoteUi(), noRemote, nav, false, {}, initialPage = 0) }
    @Test fun remote_3_numbers() = shot { RemoteScreen(remoteUi(), noRemote, nav, false, {}, initialPage = 2) }
    @Test fun remote_4_media() = shot { RemoteScreen(remoteUi(), noRemote, nav, false, {}, initialPage = 3) }
    @Test fun remote_5_reconnecting() = shot { RemoteScreen(remoteUi(ConnState.RECONNECTING), noRemote, nav, false, {}, initialPage = 1) }
    @Test fun remote_6_arrows_light() = shot(ThemeMode.LIGHT) { RemoteScreen(remoteUi(), noRemote, nav, false, {}, initialPage = 1) }
    @Test fun remote_7_android_standby() = shot {
        val ui = remoteUi().copy(
            tvName = "Dormitorio",
            selectedTvId = "2",
            quickApps = AppCatalog.ANDROID.take(6),
            foregroundApp = "com.netflix.ninja",
            screenOn = false
        )
        RemoteScreen(ui, noRemote, nav, false, {}, initialPage = 1)
    }

    // "Mis televisores": la hoja real es una ventana emergente, así que se dibuja
    // el mismo contenido sobre el mando oscurecido.
    @Composable
    private fun TvsSheetOverRemote() {
        Box(Modifier.fillMaxSize()) {
            RemoteScreen(remoteUi(), noRemote, nav, false, {}, initialPage = 1)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.outline))
                Spacer(Modifier.height(16.dp))
                MyTvsPanel(saved, "1", ConnState.CONNECTED, locked = false, sleepEndsAt = 0L, actions = tvsActions)
            }
        }
    }

    @Test fun my_tvs_sheet() = shot { TvsSheetOverRemote() }
    @Test fun my_tvs_sheet_light() = shot(ThemeMode.LIGHT) { TvsSheetOverRemote() }

    // ---------------- Apps y Ajustes ----------------
    @Test fun apps() = shot {
        AppsScreen(
            apps = AppCatalog.ALL.map { AppInfo(it.id, it.name, "") },
            loading = false, order = emptyList(), hidden = emptySet(),
            onRefresh = {}, onLaunch = {}, onMove = { _, _ -> }, onToggleHidden = {}, onSearch = { _, _ -> }, onBack = {}
        )
    }

    @Test fun settings() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6.copy(screenHeight = 3000))
        shot {
            SettingsScreen(
                SettingsUiState(
                    state = ConnState.CONNECTED, platform = TvPlatform.LG, tvName = "Living", ip = "192.168.1.34",
                    savedCount = saved.size, hasSelectedTv = true, irAvailable = true, irEnabled = true,
                    irBrand = IrBrand.LG, themeMode = ThemeMode.DARK, accentIndex = 0, appVersion = "4.0"
                ),
                SettingsActions(
                    {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}
                )
            )
        }
    }

    // ---------------- Marca ----------------
    @Test fun brand_icon() = shot {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(160.dp))
            ZapeoMark(200.dp)
            Spacer(Modifier.height(28.dp))
            Text("Zapeo", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface)
            Text("El control de tu tele", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(48.dp))
            androidx.compose.foundation.layout.Row {
                listOf(96, 64, 48, 32).forEach { ZapeoMark(it.dp, Modifier.padding(horizontal = 10.dp)); Spacer(Modifier.width(4.dp)) }
            }
        }
    }
}
