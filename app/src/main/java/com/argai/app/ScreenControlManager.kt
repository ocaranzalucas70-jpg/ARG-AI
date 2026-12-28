
package com.argai.app

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityManager
import com.argai.app.accessibility.ARGAccessibilityService

data class ScreenControlResult(
    val success: Boolean,
    val message: String,
    val visibleText: List<String> = emptyList()
)

object ScreenControlManager {

    fun isAccessibilityEnabled(context: Context): Boolean {
        val manager = context.getSystemService(
            Context.ACCESSIBILITY_SERVICE
        ) as AccessibilityManager

        val enabledServices =
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

        val expectedComponent =
            "${context.packageName}/${ARGAccessibilityService::class.java.name}"

        return enabledServices.split(":").any {
            it.equals(expectedComponent, ignoreCase = true)
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_ACCESSIBILITY_SETTINGS
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(intent)
    }

    fun getVisibleScreenText(): ScreenControlResult {
        val service = ARGAccessibilityService.instance
            ?: return ScreenControlResult(
                false,
                "El servicio de accesibilidad no está conectado."
            )

        return try {
            val texts = service.getVisibleText()
                .lines()
                .filter { it.isNotBlank() }

            ScreenControlResult(
                true,
                "Se obtuvo el texto visible.",
                texts
            )
        } catch (e: Exception) {
            ScreenControlResult(
                false,
                e.message ?: "No se pudo leer la pantalla."
            )
        }
    }

    fun clickByText(text: String): ScreenControlResult {
        if (text.isBlank()) {
            return ScreenControlResult(
                false,
                "Indicá el texto del elemento."
            )
        }

        val service = ARGAccessibilityService.instance
            ?: return ScreenControlResult(
                false,
                "El servicio de accesibilidad no está conectado."
            )

        return try {
            val clicked = service.clickText(text)

            ScreenControlResult(
                clicked,
                if (clicked) {
                    "Se realizó la acción solicitada."
                } else {
                    "No se encontró un elemento pulsable con ese texto."
                }
            )
        } catch (e: Exception) {
            ScreenControlResult(
                false,
                e.message ?: "No se pudo pulsar el elemento."
            )
        }
    }

    fun scrollForward(): ScreenControlResult {
        val service = ARGAccessibilityService.instance
            ?: return ScreenControlResult(
                false,
                "El servicio de accesibilidad no está conectado."
            )

        return try {
            val result = service.scrollForward()

            ScreenControlResult(
                result,
                if (result) "Desplazamiento realizado."
                else "No se pudo desplazar la pantalla."
            )
        } catch (e: Exception) {
            ScreenControlResult(
                false,
                e.message ?: "Error al desplazarse."
            )
        }
    }

    fun goBack(): ScreenControlResult {
        return performGlobalAction(
            AccessibilityAction.BACK
        )
    }

    fun goHome(): ScreenControlResult {
        return performGlobalAction(
            AccessibilityAction.HOME
        )
    }

    private fun performGlobalAction(
        action: AccessibilityAction
    ): ScreenControlResult {
        val service = ARGAccessibilityService.instance
            ?: return ScreenControlResult(
                false,
                "El servicio de accesibilidad no está conectado."
            )

        return try {
            val success = when (action) {
                AccessibilityAction.BACK ->
                    service.goBack()

                AccessibilityAction.HOME ->
                    service.goHome()
            }

            ScreenControlResult(
                success,
                if (success) "Acción realizada."
                else "Android no permitió realizar la acción."
            )
        } catch (e: Exception) {
            ScreenControlResult(
                false,
                e.message ?: "No se pudo realizar la acción."
            )
        }
    }

    enum class AccessibilityAction {
        BACK,
        HOME
    }
}
