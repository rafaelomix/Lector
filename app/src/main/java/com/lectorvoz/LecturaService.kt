package com.lectorvoz

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Servicio en primer plano para que la lectura siga con la pantalla apagada. */
class LecturaService : Service() {

    companion object {
        private const val CANAL = "lectura"
        private const val ID = 1
        private var activo = false

        fun iniciar(c: Context) {
            try {
                ContextCompat.startForegroundService(c, Intent(c, LecturaService::class.java))
            } catch (e: Exception) { /* en segundo plano Android puede no dejar; la lectura sigue igual */ }
        }

        fun detener(c: Context) {
            c.stopService(Intent(c, LecturaService::class.java))
        }

        fun actualizar(c: Context) {
            if (!activo) return
            val nm = c.getSystemService(NotificationManager::class.java)
            try { nm.notify(ID, crear(c)) } catch (e: SecurityException) { }
        }

        private fun crear(c: Context): android.app.Notification {
            val abrir = PendingIntent.getActivity(
                c, 0, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val pausa = PendingIntent.getService(
                c, 1, Intent(c, LecturaService::class.java).setAction("PAUSA"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val total = LecturaPdf.paginas.size
            return NotificationCompat.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(LecturaPdf.titulo.ifBlank { "Leyendo" })
                .setContentText("Página ${LecturaPdf.pagina + 1} de $total")
                .setContentIntent(abrir)
                .addAction(0, "⏸ Pausa", pausa)
                .setOngoing(true)
                .setSilent(true)
                .build()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "PAUSA") {
            LecturaPdf.pausa(this)
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Lectura en voz alta", NotificationManager.IMPORTANCE_LOW)
        )
        val tipo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, ID, crear(this), tipo)
        activo = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        activo = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
