package com.lectorvoz

import android.content.Context

/** Controla la lectura página a página y frase a frase. Vive mientras viva la app. */
object LecturaPdf : Lector.Oyente {

    var titulo = ""
        private set
    var paginas: List<String> = emptyList()
        private set
    var pagina = 0
        private set
    var trozos: List<String> = emptyList()
        private set
    var trozo = 0
        private set
    var leyendo = false
        private set

    private var guardarProgreso = false
    private var idActual: String? = null
    private var ctx: Context? = null

    /** Se llama cada vez que cambia algo (para refrescar la pantalla). */
    var alCambiar: (() -> Unit)? = null

    fun cargar(c: Context, titulo: String, paginas: List<String>, paginaInicial: Int, guardar: Boolean) {
        ctx = c.applicationContext
        pausa(c)
        this.titulo = titulo
        this.paginas = paginas
        this.guardarProgreso = guardar
        Lector.addOyente(this)
        prepararPagina(paginaInicial.coerceIn(0, (paginas.size - 1).coerceAtLeast(0)))
        avisar()
    }

    val hayDocumento get() = paginas.isNotEmpty()
    val fraseActual get() = trozos.getOrNull(trozo)

    private fun prepararPagina(p: Int) {
        pagina = p
        trozos = PdfTexto.trocear(paginas.getOrNull(p) ?: "")
        trozo = 0
        if (guardarProgreso) ctx?.let { Ajustes.setUltimaPagina(it, p) }
    }

    fun play(c: Context) {
        if (!hayDocumento) return
        leyendo = true
        LecturaService.iniciar(c)
        hablarActual(flush = true)
        avisar()
    }

    fun pausa(c: Context) {
        if (!leyendo) return
        leyendo = false
        idActual = null
        Lector.parar()
        LecturaService.detener(c)
        avisar()
    }

    fun alternar(c: Context) = if (leyendo) pausa(c) else play(c)

    fun irAPagina(p: Int) {
        if (!hayDocumento) return
        prepararPagina(p.coerceIn(0, paginas.size - 1))
        if (leyendo) hablarActual(flush = true)
        avisar()
    }

    fun fraseSiguiente() {
        if (!hayDocumento) return
        if (trozo + 1 < trozos.size) trozo++
        else if (pagina + 1 < paginas.size) prepararPagina(pagina + 1)
        if (leyendo) hablarActual(flush = true)
        avisar()
    }

    fun fraseAnterior() {
        if (!hayDocumento) return
        if (trozo > 0) trozo--
        else if (pagina > 0) {
            prepararPagina(pagina - 1)
            trozo = (trozos.size - 1).coerceAtLeast(0)
        }
        if (leyendo) hablarActual(flush = true)
        avisar()
    }

    private fun hablarActual(flush: Boolean) {
        // Saltar páginas sin texto (p. ej. escaneadas o en blanco)
        while (trozos.isEmpty() && pagina + 1 < paginas.size) prepararPagina(pagina + 1)
        val f = fraseActual
        if (f == null) { terminar(); return }
        val id = "pdf_${pagina}_$trozo"
        idActual = id
        Lector.hablar(f, id, flush)
        // Preparar la siguiente frase (voz online) para que no haya cortes
        val sig = trozos.getOrNull(trozo + 1)
            ?: paginas.getOrNull(pagina + 1)?.let { PdfTexto.trocear(it).firstOrNull() }
        if (sig != null) Lector.precargar(sig)
    }

    private fun terminar() {
        leyendo = false
        idActual = null
        ctx?.let { LecturaService.detener(it) }
        avisar()
    }

    override fun onFin(id: String) {
        if (!leyendo || id != idActual) return
        if (trozo + 1 < trozos.size) {
            trozo++
        } else if (pagina + 1 < paginas.size) {
            prepararPagina(pagina + 1)
        } else {
            terminar(); return
        }
        // A la cola, para no cortar un mensaje que se haya colado entre frases
        hablarActual(flush = false)
        avisar()
    }

    private fun avisar() {
        alCambiar?.invoke()
        if (leyendo) ctx?.let { LecturaService.actualizar(it) }
    }
}
