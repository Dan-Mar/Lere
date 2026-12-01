package com.lere.cartube

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/**
 * Servicio en primer plano mientras Lere está abierta en el coche. Mantiene la app con
 * prioridad alta y la CPU despierta para que el vídeo no vaya a tirones aunque la
 * pantalla del móvil esté apagada.
 */
class PlaybackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Lere en el coche", NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_play_pause)
            .setContentTitle("Lere está funcionando en Android Auto")
            .setOngoing(true)
            .build()
        runCatching {
            ServiceCompat.startForeground(
                this, 1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        }.onFailure { Log.w(TAG, "No se pudo pasar a primer plano", it) }

        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Lere:car")
                .apply { acquire(4 * 60 * 60 * 1000L) } // máx. 4 h por seguridad
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PlaybackService"
        private const val CHANNEL = "car"

        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, PlaybackService::class.java)) }
                .onFailure { Log.w(TAG, "No se pudo iniciar el servicio", it) }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, PlaybackService::class.java))
        }
    }
}
