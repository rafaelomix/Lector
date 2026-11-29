package com.lectorvoz

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Lee el texto de la pantalla al pulsar el botón de accesibilidad. */
class PantallaService : AccessibilityService() {

    private var callback: AccessibilityButtonController.AccessibilityButtonCallback? = null

    override fun onServiceConnected() {
        Lector.init(this)
        val cb = object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                alternar()
            }
        }
        callback = cb
        accessibilityButtonController.registerAccessibilityButtonCallback(cb)
    }

    private fun alternar() {
        if (Lector.hablando()) {
            if (LecturaPdf.leyendo) LecturaPdf.pausa(this) else Lector.parar()
            return
        }
        val raiz = rootInActiveWindow
        if (raiz == null) {
            Lector.hablar("No puedo leer esta pantalla", "pantalla")
            return
        }
        val textos = LinkedHashSet<String>()
        recorrer(raiz, textos, 0)
        val texto = textos.joinToString(". ")
        if (texto.isBlank()) Lector.hablar("No hay texto en la pantalla", "pantalla")
        else Lector.hablar(texto, "pantalla")
    }

    private fun recorrer(n: AccessibilityNodeInfo?, out: MutableSet<String>, prof: Int) {
        if (n == null || prof > 80) return
        if (!n.isVisibleToUser) return
        val t = n.text?.toString()?.trim().orEmpty()
        val d = n.contentDescription?.toString()?.trim().orEmpty()
        when {
            t.isNotEmpty() -> out.add(t)
            d.isNotEmpty() && n.childCount == 0 -> out.add(d)
        }
        for (i in 0 until n.childCount) recorrer(n.getChild(i), out, prof + 1)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() { Lector.parar() }

    override fun onDestroy() {
        callback?.let { accessibilityButtonController.unregisterAccessibilityButtonCallback(it) }
        super.onDestroy()
    }
}
