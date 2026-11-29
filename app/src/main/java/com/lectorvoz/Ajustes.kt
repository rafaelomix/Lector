package com.lectorvoz

import android.content.Context
import android.content.SharedPreferences

/** Preferencias guardadas de la app. */
object Ajustes {
    private fun p(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    fun voz(c: Context): String? = p(c).getString("voz", null)
    fun setVoz(c: Context, v: String?) = p(c).edit().putString("voz", v).apply()

    fun origen(c: Context): String? = p(c).getString("origen", null)
    fun setOrigen(c: Context, v: String?) = p(c).edit().putString("origen", v).apply()

    fun velocidad(c: Context): Float = p(c).getFloat("velocidad", 1.0f)
    fun setVelocidad(c: Context, v: Float) = p(c).edit().putFloat("velocidad", v).apply()

    fun tono(c: Context): Float = p(c).getFloat("tono", 1.0f)
    fun setTono(c: Context, v: Float) = p(c).edit().putFloat("tono", v).apply()

    fun leerNotif(c: Context): Boolean = p(c).getBoolean("leerNotif", false)
    fun setLeerNotif(c: Context, v: Boolean) = p(c).edit().putBoolean("leerNotif", v).apply()

    fun soloMensajeria(c: Context): Boolean = p(c).getBoolean("soloMensajeria", true)
    fun setSoloMensajeria(c: Context, v: Boolean) = p(c).edit().putBoolean("soloMensajeria", v).apply()

    fun soloAuris(c: Context): Boolean = p(c).getBoolean("soloAuris", false)
    fun setSoloAuris(c: Context, v: Boolean) = p(c).edit().putBoolean("soloAuris", v).apply()

    fun ultimoPdf(c: Context): String? = p(c).getString("ultimoPdf", null)
    fun ultimoTitulo(c: Context): String = p(c).getString("ultimoTitulo", "") ?: ""
    fun ultimaPagina(c: Context): Int = p(c).getInt("ultimaPagina", 0)
    fun setUltimoPdf(c: Context, uri: String?, titulo: String) =
        p(c).edit().putString("ultimoPdf", uri).putString("ultimoTitulo", titulo).putInt("ultimaPagina", 0).apply()
    fun setUltimaPagina(c: Context, pag: Int) = p(c).edit().putInt("ultimaPagina", pag).apply()
}
