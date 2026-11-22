package com.kadenzo.session

import com.kadenzo.s


import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.kadenzo.MainActivity
import com.kadenzo.R

/**
 * Garde l'app (et donc le Bluetooth) vivante pendant la séance, et affiche une notification permanente
 * mise à jour chaque seconde (cible, puissance, FC, temps). Un appui sur la notification rouvre l'app.
 */
class WalkingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, s(R.string.workout_in_progress), NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(
            this, ID, build(this, "Kadenzo", s(R.string.workout_in_progress)), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        running = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "session"
        private const val ID = 1

        /** Vrai tant que le service tourne (la notification n'est mise à jour que dans ce cas). */
        @Volatile var running = false
            private set

        fun start(c: Context) {
            // Android 14+ exige la permission Bluetooth accordée pour un service de type connectedDevice.
            val allowed = Build.VERSION.SDK_INT < 31 ||
                c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            if (!allowed) return
            try { c.startForegroundService(Intent(c, WalkingService::class.java)) } catch (_: Exception) {}
        }

        fun stop(c: Context) { c.stopService(Intent(c, WalkingService::class.java)) }

        /** Met à jour le texte de la notification (appelé chaque seconde pendant la séance). */
        fun update(c: Context, title: String, text: String) {
            if (!running) return
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(ID, build(c, title, text))
        }

        private fun build(c: Context, title: String, text: String): Notification {
            val open = PendingIntent.getActivity(
                c, 0,
                Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return NotificationCompat.Builder(c, CHANNEL)
                .setContentTitle(title)
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(open)
                .build()
        }
    }
}
