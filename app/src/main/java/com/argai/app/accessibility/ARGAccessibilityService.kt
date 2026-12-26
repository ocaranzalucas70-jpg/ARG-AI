
package com.argai.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ARGAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: ARGAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Los eventos se reciben según la configuración del servicio.
        // No se envía información de pantalla a ningún servidor.
    }

    override fun onInterrupt() {
        // Android interrumpió el servicio.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    /**
     * Obtiene el texto visible de la ventana activa.
     * Se consulta únicamente cuando ARG AI lo solicita.
     */
    fun getVisibleText(): String {
        val root = rootInActiveWindow ?: return ""

        val result = StringBuilder()
        collectText(root, result)

        return result.toString().trim()
    }

    private fun collectText(
        node: AccessibilityNodeInfo,
        result: StringBuilder
    ) {
        node.text?.toString()
            ?.takeIf { it.isNotBlank() }
            ?.let {
                result.append(it).append('\n')
            }

        node.contentDescription?.toString()
            ?.takeIf { it.isNotBlank() }
            ?.let {
                result.append(it).append('\n')
            }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectText(child, result)
        }
    }

    /**
     * Busca un elemento por su texto y trata de pulsarlo.
     */
    fun clickText(text: String): Boolean {
        if (text.isBlank()) return false

        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByText(text)

        for (node in nodes) {
            var current: AccessibilityNodeInfo? = node

            while (current != null) {
                if (current.isClickable && current.isEnabled) {
                    return current.performAction(
                        AccessibilityNodeInfo.ACTION_CLICK
                    )
                }

                current = current.parent
            }
        }

        return false
    }

    /**
     * Desplaza la pantalla hacia adelante.
     */
    fun scrollForward(): Boolean {
        val root = rootInActiveWindow ?: return false
        return scrollNode(root)
    }

    private fun scrollNode(
        node: AccessibilityNodeInfo
    ): Boolean {

        if (node.isScrollable && node.isEnabled) {
            val success = node.performAction(
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            )

            if (success) return true
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue

            if (scrollNode(child)) {
                return true
            }
        }

        return false
    }

    /**
     * Vuelve a la pantalla anterior.
     */
    fun goBack(): Boolean {
        return performGlobalAction(
            GLOBAL_ACTION_BACK
        )
    }

    /**
     * Abre la pantalla de inicio.
     */
    fun goHome(): Boolean {
        return performGlobalAction(
            GLOBAL_ACTION_HOME
        )
    }

    /**
     * Abre las aplicaciones recientes.
     */
    fun openRecentApps(): Boolean {
        return performGlobalAction(
            GLOBAL_ACTION_RECENTS
        )
    }
}
