package com.remote.lg

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.remote.lg.data.ThemeMode
import com.remote.lg.ui.navigation.AppRoot
import com.remote.lg.ui.theme.ZapeoTheme
import com.remote.lg.viewmodel.RemoteViewModel

class MainActivity : ComponentActivity() {

    private val vm: RemoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        askNotificationPermissionOnce()

        setContent {
            val themeMode by vm.themeMode.collectAsState()
            val accentIndex by vm.accentIndex.collectAsState()
            val fontScale by vm.fontScale.collectAsState()
            val dark = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
            }

            // Íconos de la barra de estado legibles sobre el tema elegido.
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            ZapeoTheme(mode = themeMode, accentIndex = accentIndex, fontScale = fontScale) {
                AppRoot(vm)
            }
        }
    }

    /** La notificación con controles rápidos necesita permiso en Android 13+. */
    private fun askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33 || vm.prefs.askedNotifications) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        vm.prefs.askedNotifications = true
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 91)
    }
}
