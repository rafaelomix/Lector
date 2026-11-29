package com.lectorvoz

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper

object PdfTexto {

    /** Devuelve el texto de cada página (índice 0 = página 1). */
    fun extraer(ctx: Context, uri: Uri, progreso: (Int, Int) -> Unit): List<String> {
        val entrada = ctx.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se puede abrir el archivo")
        entrada.use { ins ->
            PDDocument.load(ins).use { doc ->
                val n = doc.numberOfPages
                val st = PDFTextStripper().apply { sortByPosition = true }
                val paginas = ArrayList<String>(n)
                for (p in 1..n) {
                    st.startPage = p
                    st.endPage = p
                    paginas.add(limpiar(st.getText(doc)))
                    progreso(p, n)
                }
                return paginas
            }
        }
    }

    /** Une palabras cortadas con guion al final de línea y quita saltos de línea. */
    fun limpiar(t: String): String =
        t.replace(Regex("(\\p{L})-\\s*\\n\\s*(\\p{Ll})"), "$1$2")
            .replace(Regex("\\s*\\n\\s*"), " ")
            .replace(Regex("[ \\t\\u00A0]+"), " ")
            .trim()

    /** Divide un texto en frases y las agrupa en trozos de como mucho [max] caracteres. */
    fun trocear(texto: String, max: Int = 350): List<String> {
        if (texto.isBlank()) return emptyList()
        val frases = texto.split(Regex("(?<=[.!?…;:])\\s+")).filter { it.isNotBlank() }
        val res = mutableListOf<String>()
        val sb = StringBuilder()
        fun volcar() { if (sb.isNotBlank()) res.add(sb.toString().trim()); sb.setLength(0) }
        for (f in frases) {
            if (f.length > max) {
                volcar()
                // Frase muy larga: cortar por espacios
                var resto = f
                while (resto.length > max) {
                    var corte = resto.lastIndexOf(' ', max)
                    if (corte < max / 2) corte = max
                    res.add(resto.substring(0, corte).trim())
                    resto = resto.substring(corte)
                }
                if (resto.isNotBlank()) sb.append(resto.trim()).append(' ')
            } else {
                if (sb.length + f.length > max) volcar()
                sb.append(f).append(' ')
            }
        }
        volcar()
        return res
    }
}
