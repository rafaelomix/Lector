package com.lectorvoz

import android.content.Context
import android.content.SharedPreferences

/** Preferencias guardadas de la app. */
object Ajustes {
    private fun p(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    /** "local" = voces del móvil, "azure" = voces online de Microsoft Azure. */
    fun motor(c: Context): String = p(c).getString("motor", "local") ?: "local"
    fun setMotor(c: Context, v: String) = p(c).edit().putString("motor", v).apply()
    fun esAzure(c: Context) = motor(c) == "azure" && azureClave(c).isNotBlank()

    fun voz(c: Context, m: String = motor(c)): String? = p(c).getString("voz_$m", null)
    fun setVoz(c: Context, v: String?, m: String = motor(c)) = p(c).edit().putString("voz_$m", v).apply()

    fun origen(c: Context, m: String = motor(c)): String? = p(c).getString("origen_$m", null)
    fun setOrigen(c: Context, v: String?, m: String = motor(c)) = p(c).edit().putString("origen_$m", v).apply()

    fun azureClave(c: Context): String = p(c).getString("azureClave", "") ?: ""
    fun azureRegion(c: Context): String = (p(c).getString("azureRegion", "") ?: "").ifBlank { "westeurope" }
    fun setAzure(c: Context, clave: String, region: String) =
        p(c).edit().putString("azureClave", clave.trim()).putString("azureRegion", region.trim().lowercase()).apply()
    fun azureVocesJson(c: Context): String? = p(c).getString("azureVoces", null)
    fun setAzureVocesJson(c: Context, v: String?) = p(c).edit().putString("azureVoces", v).apply()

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
