package com.lectorvoz

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), Lector.Oyente {

    private lateinit var spOrigen: Spinner
    private lateinit var spVoz: Spinner
    private lateinit var sbVelocidad: SeekBar
    private lateinit var sbTono: SeekBar
    private lateinit var tvVelocidad: TextView
    private lateinit var tvTono: TextView
    private lateinit var tvPdf: TextView
    private lateinit var tvFrase: TextView
    private lateinit var etPagina: EditText
    private lateinit var btPlay: Button
    private lateinit var tvEstadoNotif: TextView
    private lateinit var tvEstadoPantalla: TextView
    private lateinit var tvAzure: TextView

    private var todasVoces: List<VozInfo> = emptyList()
    private var origenes: List<Locale> = emptyList()
    private var vocesOrigen: List<VozInfo> = emptyList()
    private var cargandoPdf = false
    private val hilo = Executors.newSingleThreadExecutor()

    private val abrirPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val persistente = try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            } catch (e: Exception) { false }
            cargarPdf(uri, 0, persistente)
        }
    }

    private val pedirNotifPermiso =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        spOrigen = findViewById(R.id.spOrigen)
        spVoz = findViewById(R.id.spVoz)
        sbVelocidad = findViewById(R.id.sbVelocidad)
        sbTono = findViewById(R.id.sbTono)
        tvVelocidad = findViewById(R.id.tvVelocidad)
        tvTono = findViewById(R.id.tvTono)
        tvPdf = findViewById(R.id.tvPdf)
        tvFrase = findViewById(R.id.tvFrase)
        etPagina = findViewById(R.id.etPagina)
        btPlay = findViewById(R.id.btPlay)
        tvEstadoNotif = findViewById(R.id.tvEstadoNotif)
        tvEstadoPantalla = findViewById(R.id.tvEstadoPantalla)
        tvAzure = findViewById(R.id.tvAzure)

        configurarMotor()
        configurarVoz()
        configurarPdf()
        configurarMensajes()

        findViewById<Button>(R.id.btPermPantalla).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(this, "Busca «Lector Voz – Leer pantalla» y actívalo", Toast.LENGTH_LONG).show()
        }

        if (Build.VERSION.SDK_INT >= 33) pedirNotifPermiso.launch(Manifest.permission.POST_NOTIFICATIONS)

        Lector.addOyente(this)
        if (Lector.listo || Ajustes.motor(this) == "azure") cargarVoces()

        val vieneDeOtraApp = savedInstanceState == null && manejarIntent(intent)
        if (!vieneDeOtraApp && !LecturaPdf.hayDocumento) {
            // Reabrir el último PDF por donde se quedó
            Ajustes.ultimoPdf(this)?.let { u ->
                cargarPdf(Uri.parse(u), Ajustes.ultimaPagina(this), true, Ajustes.ultimoTitulo(this))
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        manejarIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        LecturaPdf.alCambiar = { runOnUiThread { actualizarPdfUi() } }
        actualizarPdfUi()
        actualizarEstados()
    }

    override fun onStop() {
        LecturaPdf.alCambiar = null
        super.onStop()
    }

    override fun onDestroy() {
        Lector.removeOyente(this)
        super.onDestroy()
    }

    override fun onListo() { cargarVoces() }

    // ---------------------------------------------------------------- VOZ

    private fun configurarVoz() {
        sbVelocidad.progress = aBarra(Ajustes.velocidad(this))
        sbTono.progress = aBarra(Ajustes.tono(this))
        textosBarras()

        val oyente = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { textosBarras() }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {
                Ajustes.setVelocidad(this@MainActivity, deBarra(sbVelocidad.progress))
                Ajustes.setTono(this@MainActivity, deBarra(sbTono.progress))
                Lector.aplicarAjustes(this@MainActivity)
            }
        }
        sbVelocidad.setOnSeekBarChangeListener(oyente)
        sbTono.setOnSeekBarChangeListener(oyente)

        spOrigen.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val loc = origenes.getOrNull(pos) ?: return
                if (Ajustes.origen(this@MainActivity) != loc.toLanguageTag()) {
                    Ajustes.setOrigen(this@MainActivity, loc.toLanguageTag())
                    Ajustes.setVoz(this@MainActivity, null)
                }
                rellenarVoces(loc)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        spVoz.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val voz = vocesOrigen.getOrNull(pos) ?: return
                Ajustes.setVoz(this@MainActivity, voz.id)
                Lector.aplicarAjustes(this@MainActivity)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.btProbar).setOnClickListener {
            LecturaPdf.pausa(this)
            Lector.aplicarAjustes(this)
            val loc = origenes.getOrNull(spOrigen.selectedItemPosition)
            val frase = when (loc?.language) {
                "es" -> "Hola, esta es la voz que has elegido. Así sonarán tus documentos y mensajes."
                "ca" -> "Hola, aquesta és la veu que has triat."
                "eu" -> "Kaixo, hau da aukeratu duzun ahotsa."
                "fr" -> "Bonjour, voici la voix que vous avez choisie."
                "pt" -> "Olá, esta é a voz que você escolheu."
                "it" -> "Ciao, questa è la voce che hai scelto."
                "de" -> "Hallo, das ist die Stimme, die du gewählt hast."
                else -> "Hello, this is the voice you have chosen."
            }
            Lector.hablar(frase, "prueba")
        }

        findViewById<Button>(R.id.btMasVoces).setOnClickListener {
            try {
                startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
            } catch (e: Exception) {
                try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) {
                    Toast.makeText(this, "Ve a Ajustes › Accesibilidad › Síntesis de voz", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun aBarra(v: Float) = ((v - 0.5f) / 0.05f).toInt().coerceIn(0, 30)
    private fun deBarra(p: Int) = 0.5f + p * 0.05f

    private fun textosBarras() {
        tvVelocidad.text = "Velocidad: %.2fx".format(deBarra(sbVelocidad.progress))
        tvTono.text = "Tono: %.2f (más grave ↔ más agudo)".format(deBarra(sbTono.progress))
    }

    private fun nombreLocale(l: Locale): String {
        val n = l.getDisplayName(Locale("es"))
        return n.replaceFirstChar { it.uppercase() }
    }

    /** Voz común a los dos motores (móvil y Azure). */
    private data class VozInfo(val id: String, val locale: Locale, val etiqueta: String)

    private fun cargarVoces() {
        val azure = Ajustes.motor(this) == "azure"
        todasVoces = if (azure) {
            AzureTts.vocesGuardadas(this).map { v ->
                val g = if (v.genero.isNotEmpty()) " · ${v.genero}" else ""
                VozInfo(v.id, v.locale, "${v.nombre}$g")
            }
        } else {
            Lector.voces().map { v ->
                val red = if (v.isNetworkConnectionRequired) " · internet" else ""
                VozInfo(v.name, v.locale, "${generoDe(v)}$red  (${v.name})")
            }.groupBy { it.locale.toLanguageTag() }.values.flatMap { grupo ->
                grupo.mapIndexed { i, v -> v.copy(etiqueta = "Voz ${i + 1}${v.etiqueta}") }
            }
        }
        if (todasVoces.isEmpty()) {
            origenes = emptyList(); vocesOrigen = emptyList()
            spOrigen.adapter = null; spVoz.adapter = null
            if (azure) tvAzure.text = "Escribe la clave y la región y pulsa «Conectar y cargar voces»."
            else tvFrase.text = "No hay voces instaladas. Pulsa «Más voces» e instala la voz de Google."
            return
        }
        origenes = todasVoces.map { it.locale }
            .distinctBy { it.toLanguageTag() }
            .sortedWith(compareBy<Locale>({ if (it.language == "es") 0 else 1 }, { nombreLocale(it) }))
        spOrigen.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            origenes.map { nombreLocale(it) })

        val guardado = Ajustes.origen(this) ?: if (azure) "es-AR" else null
        var idx = origenes.indexOfFirst { it.toLanguageTag() == guardado }
        if (idx < 0) idx = origenes.indexOfFirst { it.language == Locale.getDefault().language && it.country == Locale.getDefault().country }
        if (idx < 0) idx = origenes.indexOfFirst { it.language == "es" }
        if (idx < 0) idx = 0
        spOrigen.setSelection(idx)
        rellenarVoces(origenes[idx])
    }

    private fun rellenarVoces(loc: Locale) {
        vocesOrigen = todasVoces.filter { it.locale.toLanguageTag() == loc.toLanguageTag() }
        spVoz.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            vocesOrigen.map { it.etiqueta })
        val idx = vocesOrigen.indexOfFirst { it.id == Ajustes.voz(this) }
        if (idx >= 0) spVoz.setSelection(idx)
    }

    /** Android no indica el sexo de la voz; algunos motores lo ponen en el nombre. */
    private fun generoDe(v: Voice): String {
        val s = (v.name + " " + (v.features?.joinToString(" ") ?: "")).lowercase()
        return when {
            "female" in s || "mujer" in s -> " · mujer"
            "male" in s || "hombre" in s -> " · hombre"
            else -> ""
        }
    }

    private fun configurarMotor() {
        val rg = findViewById<RadioGroup>(R.id.rgMotor)
        val ll = findViewById<View>(R.id.llAzure)
        val etClave = findViewById<EditText>(R.id.etClave)
        val etRegion = findViewById<EditText>(R.id.etRegion)
        etClave.setText(Ajustes.azureClave(this))
        etRegion.setText(Ajustes.azureRegion(this))
        val azure = Ajustes.motor(this) == "azure"
        rg.check(if (azure) R.id.rbAzure else R.id.rbLocal)
        ll.visibility = if (azure) View.VISIBLE else View.GONE

        rg.setOnCheckedChangeListener { _, id ->
            val esAzure = id == R.id.rbAzure
            LecturaPdf.pausa(this)
            Lector.parar()
            Ajustes.setMotor(this, if (esAzure) "azure" else "local")
            ll.visibility = if (esAzure) View.VISIBLE else View.GONE
            cargarVoces()
        }
        findViewById<Button>(R.id.btConectarAzure).setOnClickListener {
            Ajustes.setAzure(this, etClave.text.toString(), etRegion.text.toString())
            tvAzure.text = "Conectando…"
            AzureTts.descargarVoces(this) { _, msg ->
                tvAzure.text = msg
                cargarVoces()
            }
        }
    }

    // ---------------------------------------------------------------- PDF

    private fun configurarPdf() {
        findViewById<Button>(R.id.btAbrir).setOnClickListener { abrirPdf.launch(arrayOf("application/pdf")) }
        btPlay.setOnClickListener {
            if (!LecturaPdf.hayDocumento) abrirPdf.launch(arrayOf("application/pdf"))
            else LecturaPdf.alternar(this)
        }
        findViewById<Button>(R.id.btParar).setOnClickListener {
            LecturaPdf.pausa(this)
            Lector.parar()
        }
        findViewById<Button>(R.id.btAtras).setOnClickListener { LecturaPdf.fraseAnterior() }
        findViewById<Button>(R.id.btAdelante).setOnClickListener { LecturaPdf.fraseSiguiente() }
        findViewById<Button>(R.id.btPagAnt).setOnClickListener { LecturaPdf.irAPagina(LecturaPdf.pagina - 1) }
        findViewById<Button>(R.id.btPagSig).setOnClickListener { LecturaPdf.irAPagina(LecturaPdf.pagina + 1) }
        etPagina.setOnEditorActionListener { _, accion, _ ->
            if (accion == EditorInfo.IME_ACTION_GO || accion == EditorInfo.IME_ACTION_DONE) {
                etPagina.text.toString().toIntOrNull()?.let { LecturaPdf.irAPagina(it - 1) }
                etPagina.clearFocus()
                true
            } else false
        }
    }

    private fun nombreArchivo(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: "PDF"
            }
        } catch (_: Exception) {}
        return uri.lastPathSegment ?: "PDF"
    }

    private fun cargarPdf(uri: Uri, pagina: Int, persistente: Boolean, tituloGuardado: String? = null) {
        if (cargandoPdf) return
        cargandoPdf = true
        LecturaPdf.pausa(this)
        val titulo = tituloGuardado?.takeIf { it.isNotBlank() } ?: nombreArchivo(uri)
        tvPdf.text = "Abriendo $titulo…"
        tvFrase.text = ""
        hilo.execute {
            try {
                val paginas = PdfTexto.extraer(this, uri) { p, n ->
                    if (p % 5 == 0 || p == n) runOnUiThread { tvPdf.text = "Extrayendo texto: página $p de $n…" }
                }
                runOnUiThread {
                    cargandoPdf = false
                    if (persistente) {
                        if (tituloGuardado == null) Ajustes.setUltimoPdf(this, uri.toString(), titulo)
                    }
                    LecturaPdf.cargar(this, titulo, paginas, pagina, persistente)
                    if (paginas.all { it.isBlank() }) {
                        tvFrase.text = "Este PDF no tiene texto (parece escaneado o son imágenes)."
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    cargandoPdf = false
                    tvPdf.text = "No se pudo abrir el PDF: ${e.message}"
                    if (tituloGuardado != null) Ajustes.setUltimoPdf(this, null, "")
                }
            }
        }
    }

    private fun actualizarPdfUi() {
        if (cargandoPdf) return
        if (!LecturaPdf.hayDocumento) {
            tvPdf.text = "Ningún PDF abierto"
            btPlay.text = "▶ Leer"
            return
        }
        tvPdf.text = "${LecturaPdf.titulo}\nPágina ${LecturaPdf.pagina + 1} de ${LecturaPdf.paginas.size}"
        if (!etPagina.hasFocus()) etPagina.setText((LecturaPdf.pagina + 1).toString())
        btPlay.text = if (LecturaPdf.leyendo) "⏸ Pausa" else "▶ Leer"
        tvFrase.text = LecturaPdf.fraseActual ?: "(página sin texto)"
    }

    /** PDF o texto recibido desde otra app (abrir con / compartir). */
    private fun manejarIntent(i: Intent?): Boolean {
        if (i == null) return false
        when (i.action) {
            Intent.ACTION_VIEW -> {
                val u = i.data ?: return false
                cargarPdf(u, 0, false)
                return true
            }
            Intent.ACTION_SEND -> {
                if (i.type == "text/plain") {
                    val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: return false
                    LecturaPdf.cargar(this, "Texto compartido", listOf(PdfTexto.limpiar(t)), 0, false)
                    LecturaPdf.play(this)
                    return true
                }
                val u = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java) ?: return false
                cargarPdf(u, 0, false)
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------- MENSAJES

    private fun configurarMensajes() {
        val sw = findViewById<MaterialSwitch>(R.id.swNotif)
        val cbSolo = findViewById<CheckBox>(R.id.cbSoloMensajeria)
        val cbAuris = findViewById<CheckBox>(R.id.cbSoloAuris)
        sw.isChecked = Ajustes.leerNotif(this)
        cbSolo.isChecked = Ajustes.soloMensajeria(this)
        cbAuris.isChecked = Ajustes.soloAuris(this)
        sw.setOnCheckedChangeListener { _, on ->
            Ajustes.setLeerNotif(this, on)
            if (on && !permisoNotificaciones()) abrirPermisoNotif()
            actualizarEstados()
        }
        cbSolo.setOnCheckedChangeListener { _, on -> Ajustes.setSoloMensajeria(this, on) }
        cbAuris.setOnCheckedChangeListener { _, on -> Ajustes.setSoloAuris(this, on) }
        findViewById<Button>(R.id.btPermNotif).setOnClickListener { abrirPermisoNotif() }
    }

    private fun abrirPermisoNotif() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        Toast.makeText(this, "Activa «Lector Voz» en la lista", Toast.LENGTH_LONG).show()
    }

    private fun permisoNotificaciones() =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    private fun pantallaActiva(): Boolean {
        val activos = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val yo = ComponentName(this, PantallaService::class.java)
        return activos.split(':').any {
            ComponentName.unflattenFromString(it) == yo
        }
    }

    private fun actualizarEstados() {
        val aviso = "\nSi Android no te deja activarlo: Ajustes › Aplicaciones › Lector Voz › ⋮ › «Permitir ajustes restringidos»."
        tvEstadoNotif.text = if (permisoNotificaciones()) "✅ Permiso de notificaciones concedido"
        else "⚠️ Falta el permiso de notificaciones.$aviso"
        tvEstadoPantalla.text = if (pantallaActiva()) "✅ Lectura de pantalla activada"
        else "⚠️ Lectura de pantalla desactivada.$aviso"
    }
}
