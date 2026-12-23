package com.remote.lg.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.remote.lg.MainActivity
import com.remote.lg.R

/**
 * Puente entre la notificación y la sesión activa con la TV.
 * El ViewModel instala aquí su función de envío; el receptor la usa sin
 * abrir la app (mientras el proceso siga vivo, que es cuando existe la
 * notificación).
 */
object ActiveRemote {
    @Volatile
    var send: ((String) -> Unit)? = null
}

class RemoteActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.getStringExtra(EXTRA_COMMAND) ?: return
        val sender = ActiveRemote.send ?: return
        val pending = goAsync()
        Thread {
            runCatching { sender(command) }
            pending.finish()
        }.apply { isDaemon = true }.start()
    }

    companion object {
        const val ACTION = "com.remote.lg.REMOTE_ACTION"
        const val EXTRA_COMMAND = "command"
    }
}

/** Notificación persistente con los controles que más se usan. */
object RemoteNotifier {

    private const val CHANNEL_ID = "mi_mando_control"
    private const val NOTIFICATION_ID = 41

    fun show(context: Context, tvName: String, volume: Int, muted: Boolean) {
        if (!canPost(context)) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_remote)
            .setContentTitle(tvName.ifBlank { "Zapeo" })
            .setContentText(
                if (volume >= 0) {
                    "Volumen $volume" + if (muted) " · silenciado" else ""
                } else {
                    "Controles de la TV"
                }
            )
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(commandAction(context, "voldown", "Volumen -", 1))
            .addAction(commandAction(context, "mute", "Silencio", 2))
            .addAction(commandAction(context, "volup", "Volumen +", 3))
            .addAction(commandAction(context, "playpause", "Play/Pausa", 4))
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    fun hide(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    private fun commandAction(
        context: Context,
        command: String,
        label: String,
        requestCode: Int
    ): NotificationCompat.Action {
        val intent = Intent(context, RemoteActionReceiver::class.java).apply {
            action = RemoteActionReceiver.ACTION
            putExtra(RemoteActionReceiver.EXTRA_COMMAND, command)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Action(0, label, pending)
    }

    private fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Controles del mando",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Volumen, silencio y reproducción de la TV"
                setShowBadge(false)
            }
        )
    }
}
