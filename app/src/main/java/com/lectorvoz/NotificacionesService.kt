package com.lectorvoz

import android.app.Notification
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

/** Lee en voz alta los mensajes que llegan como notificación. */
class NotificacionesService : NotificationListenerService() {

    companion object {
        val APPS_MENSAJERIA = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "org.telegram.messenger" to "Telegram",
            "org.thunderdog.challegram" to "Telegram",
            "org.thoughtcrime.securesms" to "Signal",
            "com.google.android.apps.messaging" to "Mensajes",
            "com.samsung.android.messaging" to "Mensajes",
            "com.android.mms" to "Mensajes",
            "com.google.android.gm" to "Gmail",
            "com.microsoft.office.outlook" to "Outlook",
            "com.facebook.orca" to "Messenger",
            "com.instagram.android" to "Instagram",
            "com.microsoft.teams" to "Teams",
            "com.discord" to "Discord",
            "com.google.android.apps.dynamite" to "Google Chat",
            "com.Slack" to "Slack"
        )
    }

    /** Último texto leído por cada notificación, para no repetir al actualizarse. */
    private val leidos = HashMap<String, String>()
    private var ultimoTexto = ""
    private var ultimoMomento = 0L

    override fun onListenerConnected() {
        Lector.init(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!Ajustes.leerNotif(this)) return
        val pkg = sbn.packageName
        if (pkg == packageName) return
        val n = sbn.notification ?: return
        if (sbn.isOngoing) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (Ajustes.soloMensajeria(this) && pkg !in APPS_MENSAJERIA) return
        if (Ajustes.soloAuris(this) && !aurisConectados()) return

        val ex = n.extras
        var quien: String = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        var texto: String = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""

        // Chats (WhatsApp, Telegram, SMS…): coger solo el último mensaje y quién lo envía
        val estilo = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val ultimo = estilo?.messages?.lastOrNull()
        if (ultimo != null) {
            texto = ultimo.text?.toString() ?: texto
            val remitente = ultimo.person?.name?.toString()
            val grupo = estilo.conversationTitle?.toString()
            quien = when {
                remitente != null && grupo != null && estilo.isGroupConversation -> "$remitente en $grupo"
                remitente != null -> remitente
                else -> quien
            }
        }

        texto = texto.trim()
        if (texto.isEmpty()) return
        if (leidos[sbn.key] == texto) return
        leidos[sbn.key] = texto
        if (leidos.size > 200) leidos.clear()

        val app = APPS_MENSAJERIA[pkg] ?: nombreApp(pkg)
        val frase = buildString {
            if (app.isNotBlank()) append(app).append(". ")
            if (quien.isNotBlank()) append(quien).append(": ")
            append(texto)
        }
        // Evitar duplicados que algunas apps publican dos veces seguidas
        val ahora = SystemClock.elapsedRealtime()
        if (frase == ultimoTexto && ahora - ultimoMomento < 10_000) return
        ultimoTexto = frase
        ultimoMomento = ahora

        Lector.hablar(frase, "notif_${sbn.key.hashCode()}_$ahora", flush = false)
    }

    private fun nombreApp(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { "" }

    private fun aurisConectados(): Boolean {
        val am = getSystemService(AudioManager::class.java) ?: return false
        val tipos = mutableSetOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET
        )
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            tipos.add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in tipos }
    }
}
