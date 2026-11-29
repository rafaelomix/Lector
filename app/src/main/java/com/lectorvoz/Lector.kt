package com.lectorvoz

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

/** Motor de voz compartido por la app, el lector de mensajes y el de pantalla. */
object Lector {

    interface Oyente {
        fun onInicio(id: String) {}
        fun onFin(id: String) {}
        fun onListo() {}
    }

    private var tts: TextToSpeech? = null
    private var appCtx: Context? = null
    var listo = false
        private set
    private val main = Handler(Looper.getMainLooper())
    private val pendientes = mutableListOf<() -> Unit>()
    private val oyentes = mutableListOf<Oyente>()

    fun init(ctx: Context) {
        if (tts != null) return
        val app = ctx.applicationContext
        appCtx = app
        AzureTts.alInicio = { id -> oyentes.toList().forEach { it.onInicio(id) } }
        AzureTts.alFin = { id -> oyentes.toList().forEach { it.onFin(id) } }
        AzureTts.alError = { restantes, motivo ->
            // Sin internet o clave mal: seguir con la voz del móvil
            android.widget.Toast.makeText(app, "Voz online no disponible ($motivo). Uso la del móvil.", android.widget.Toast.LENGTH_LONG).show()
            restantes.forEachIndexed { i, (t, id) -> hablarLocal(t, id, flush = i == 0) }
        }
        tts = TextToSpeech(app) { estado ->
            main.post {
                if (estado == TextToSpeech.SUCCESS) {
                    listo = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            val id = utteranceId ?: return
                            main.post { oyentes.toList().forEach { it.onInicio(id) } }
                        }
                        override fun onDone(utteranceId: String?) {
                            val id = utteranceId ?: return
                            main.post { oyentes.toList().forEach { it.onFin(id) } }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { onDone(utteranceId) }
                        override fun onError(utteranceId: String?, errorCode: Int) { onDone(utteranceId) }
                    })
                    aplicarAjustes(app)
                    pendientes.toList().forEach { it() }
                    pendientes.clear()
                    oyentes.toList().forEach { it.onListo() }
                } else {
                    tts = null
                }
            }
        }
    }

    fun addOyente(o: Oyente) { if (o !in oyentes) oyentes.add(o) }
    fun removeOyente(o: Oyente) { oyentes.remove(o) }

    /** Voces instaladas (las que faltan por descargar se descartan). */
    fun voces(): List<Voice> {
        val vs = try { tts?.voices } catch (e: Exception) { null } ?: return emptyList()
        return vs.filter { v ->
            v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
        }.sortedBy { it.name }
    }

    fun aplicarAjustes(ctx: Context) {
        val t = tts ?: return
        val nombre = Ajustes.voz(ctx, "local")
        val voz = voces().firstOrNull { it.name == nombre }
        if (voz != null) {
            t.voice = voz
        } else {
            val tag = Ajustes.origen(ctx, "local") ?: Ajustes.origen(ctx, "azure")
            t.language = if (tag != null) Locale.forLanguageTag(tag) else Locale.getDefault()
        }
        t.setSpeechRate(Ajustes.velocidad(ctx))
        t.setPitch(Ajustes.tono(ctx))
    }

    /** Habla un texto. flush=true corta lo que esté sonando; false lo pone a la cola. */
    fun hablar(texto: String, id: String, flush: Boolean = true) {
        val c = appCtx
        if (c != null && Ajustes.esAzure(c) && !AzureTts.enFallo()) {
            if (flush) tts?.stop()
            val trozos = if (texto.length > 2000) PdfTexto.trocear(texto, 1500) else listOf(texto)
            trozos.forEachIndexed { i, tr ->
                AzureTts.hablar(c, tr, if (trozos.size == 1) id else "${id}_$i", flush && i == 0)
            }
            return
        }
        if (flush) AzureTts.parar()
        hablarLocal(texto, id, flush)
    }

    /** Descarga por adelantado la siguiente frase (solo voz online) para que no haya pausas. */
    fun precargar(texto: String) {
        val c = appCtx ?: return
        if (Ajustes.esAzure(c) && !AzureTts.enFallo()) AzureTts.precargar(c, texto)
    }

    private fun hablarLocal(texto: String, id: String, flush: Boolean) {
        if (!listo) {
            appCtx?.let { init(it) }
            pendientes.add { hablarLocal(texto, id, flush) }
            return
        }
        val t = tts ?: return
        val max = (TextToSpeech.getMaxSpeechInputLength() - 100).coerceAtMost(3500)
        val trozos = if (texto.length > max) PdfTexto.trocear(texto, 1500) else listOf(texto)
        trozos.forEachIndexed { i, tr ->
            val modo = if (flush && i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val uid = if (trozos.size == 1) id else "${id}_$i"
            t.speak(tr, modo, null, uid)
        }
    }

    fun hablando(): Boolean = tts?.isSpeaking == true || AzureTts.hablando()

    fun parar() {
        tts?.stop()
        AzureTts.parar()
    }
}
