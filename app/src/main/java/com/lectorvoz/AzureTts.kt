package com.lectorvoz

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * Voces online de Microsoft Azure (Speech). Descarga cada frase en mp3 y la reproduce en orden.
 * Necesita una clave y la región del recurso "Speech" de Azure.
 */
object AzureTts {

    data class VozAzure(val id: String, val locale: Locale, val nombre: String, val genero: String)
    private data class Peticion(val texto: String, val id: String)

    private val main = Handler(Looper.getMainLooper())
    private val descargas = Executors.newFixedThreadPool(2)
    private val espera = Executors.newSingleThreadExecutor()
    private val cola = ArrayDeque<Peticion>()
    private var actual: Peticion? = null
    private var player: MediaPlayer? = null
    private var ctx: Context? = null
    private var falloHasta = 0L

    private val cache = object : LinkedHashMap<String, Future<File>>(16, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Future<File>>?): Boolean {
            if (size > 40) {
                e?.value?.let { f -> if (f.isDone) try { f.get().delete() } catch (_: Exception) {} }
                return true
            }
            return false
        }
    }

    var alInicio: ((String) -> Unit)? = null
    var alFin: ((String) -> Unit)? = null
    /** Si falla (sin internet, clave mal…) se pasa el texto pendiente al motor del móvil. */
    var alError: ((List<Pair<String, String>>, String) -> Unit)? = null

    /** Tras un fallo se usa la voz del móvil durante 1 minuto antes de reintentar. */
    fun enFallo() = SystemClock.elapsedRealtime() < falloHasta

    fun hablando() = actual != null

    fun hablar(c: Context, texto: String, id: String, flush: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { hablar(c, texto, id, flush) }; return
        }
        ctx = c.applicationContext
        if (flush) parar()
        cola.addLast(Peticion(texto, id))
        if (actual == null) siguiente()
    }

    fun precargar(c: Context, texto: String) {
        ctx = c.applicationContext
        main.post { obtener(texto) }
    }

    fun parar() {
        cola.clear()
        actual = null
        player?.let { try { it.stop() } catch (_: Exception) {}; it.release() }
        player = null
    }

    private fun siguiente() {
        val p = cola.removeFirstOrNull() ?: run { actual = null; return }
        actual = p
        val futuro = obtener(p.texto)
        espera.execute {
            var error: String? = null
            val f = try { futuro.get() } catch (e: Exception) {
                error = (e.cause ?: e).message ?: "error de conexión"; null
            }
            main.post {
                if (actual !== p) return@post      // se paró mientras descargaba
                if (f == null) {
                    synchronized(cache) { cache.entries.removeIf { it.value === futuro } }
                    falloHasta = SystemClock.elapsedRealtime() + 60_000
                    val pendientes = listOf(p.texto to p.id) + cola.map { it.texto to it.id }
                    cola.clear()
                    actual = null
                    alError?.invoke(pendientes, error ?: "error")
                } else {
                    reproducir(p, f)
                }
            }
        }
    }

    private fun reproducir(p: Peticion, f: File) {
        val mp = MediaPlayer()
        player = mp
        val terminar = {
            if (player === mp) { mp.release(); player = null }
            if (actual === p) {
                actual = null
                siguiente()            // primero lo que ya estaba en cola (p. ej. un mensaje)
                alFin?.invoke(p.id)
            }
        }
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(f.path)
            mp.setOnCompletionListener { terminar() }
            mp.setOnErrorListener { _, _, _ -> terminar(); true }
            mp.prepare()
            mp.start()
            alInicio?.invoke(p.id)
        } catch (e: Exception) {
            terminar()
        }
    }

    // ------------------------------------------------------------ descarga de audio

    private fun obtener(texto: String): Future<File> {
        val c = ctx ?: throw IllegalStateException("sin contexto")
        val voz = Ajustes.voz(c, "azure") ?: "es-AR-ElenaNeural"
        val vel = Ajustes.velocidad(c)
        val tono = Ajustes.tono(c)
        val clave = Ajustes.azureClave(c)
        val region = Ajustes.azureRegion(c)
        val k = "$voz|$vel|$tono|$texto"
        synchronized(cache) {
            cache[k]?.let { return it }
            val fut = descargas.submit(Callable { descargar(c, texto, voz, vel, tono, clave, region, k) })
            cache[k] = fut
            return fut
        }
    }

    private fun porcentaje(v: Float): String {
        val pct = Math.round((v - 1f) * 100f)
        return if (pct >= 0) "+$pct%" else "$pct%"
    }

    private fun escapar(t: String) = t.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

    private fun descargar(
        c: Context, texto: String, voz: String, vel: Float, tono: Float,
        clave: String, region: String, k: String
    ): File {
        if (clave.isBlank()) throw IllegalStateException("Falta la clave de Azure")
        val idioma = voz.split("-").take(2).joinToString("-")
        val ssml = "<speak version='1.0' xml:lang='$idioma' xmlns='http://www.w3.org/2001/10/synthesis'>" +
            "<voice name='$voz'><prosody rate='${porcentaje(vel)}' pitch='${porcentaje(tono)}'>" +
            escapar(texto) + "</prosody></voice></speak>"
        val con = URL("https://$region.tts.speech.microsoft.com/cognitiveservices/v1")
            .openConnection() as HttpURLConnection
        try {
            con.requestMethod = "POST"
            con.connectTimeout = 10_000
            con.readTimeout = 20_000
            con.doOutput = true
            con.setRequestProperty("Ocp-Apim-Subscription-Key", clave)
            con.setRequestProperty("Content-Type", "application/ssml+xml")
            con.setRequestProperty("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3")
            con.setRequestProperty("User-Agent", "LectorVoz")
            con.outputStream.use { it.write(ssml.toByteArray(Charsets.UTF_8)) }
            val codigo = con.responseCode
            if (codigo != 200) throw IllegalStateException(mensajeError(codigo))
            val f = File(c.cacheDir, "azure_${k.hashCode()}_${System.nanoTime()}.mp3")
            con.inputStream.use { ins -> f.outputStream().use { ins.copyTo(it) } }
            return f
        } finally {
            con.disconnect()
        }
    }

    private fun mensajeError(codigo: Int) = when (codigo) {
        401 -> "Clave o región de Azure incorrectas"
        429 -> "Demasiadas peticiones o cupo gratuito agotado"
        else -> "Azure respondió con error $codigo"
    }

    // ------------------------------------------------------------ lista de voces

    fun vocesGuardadas(c: Context): List<VozAzure> {
        val json = Ajustes.azureVocesJson(c) ?: return emptyList()
        return try { parsear(json) } catch (_: Exception) { emptyList() }
    }

    private fun parsear(json: String): List<VozAzure> {
        val arr = JSONArray(json)
        val res = ArrayList<VozAzure>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val genero = when (o.optString("Gender")) {
                "Female" -> "mujer"
                "Male" -> "hombre"
                else -> ""
            }
            res.add(
                VozAzure(
                    id = o.getString("ShortName"),
                    locale = Locale.forLanguageTag(o.getString("Locale")),
                    nombre = o.optString("DisplayName", o.getString("ShortName")),
                    genero = genero
                )
            )
        }
        return res.sortedBy { it.nombre }
    }

    /** Descarga la lista de voces de Azure y la guarda. Devuelve (ok, mensaje) en el hilo principal. */
    fun descargarVoces(c: Context, alTerminar: (Boolean, String) -> Unit) {
        val app = c.applicationContext
        val clave = Ajustes.azureClave(app)
        val region = Ajustes.azureRegion(app)
        descargas.execute {
            val r: Pair<Boolean, String> = try {
                if (clave.isBlank()) throw IllegalStateException("Escribe la clave de Azure")
                val con = URL("https://$region.tts.speech.microsoft.com/cognitiveservices/voices/list")
                    .openConnection() as HttpURLConnection
                con.connectTimeout = 10_000
                con.readTimeout = 20_000
                con.setRequestProperty("Ocp-Apim-Subscription-Key", clave)
                val codigo = con.responseCode
                if (codigo != 200) throw IllegalStateException(mensajeError(codigo))
                val json = con.inputStream.bufferedReader().use { it.readText() }
                con.disconnect()
                val n = parsear(json).size
                Ajustes.setAzureVocesJson(app, json)
                falloHasta = 0
                true to "✅ Conectado: $n voces disponibles"
            } catch (e: Exception) {
                false to "❌ ${e.message ?: "No se pudo conectar"}"
            }
            main.post { alTerminar(r.first, r.second) }
        }
    }
}
