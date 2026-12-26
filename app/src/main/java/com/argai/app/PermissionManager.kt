
package com.argai.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

object PermissionManager {

    const val REQUEST_MICROPHONE = 2001
    const val REQUEST_NOTIFICATIONS = 2002

    enum class PermissionType {
        MICROPHONE,
        NOTIFICATIONS
    }

    data class PermissionInfo(
        val type: PermissionType,
        val granted: Boolean,
        val required: Boolean
    )

    /**
     * Comprueba si un permiso está concedido.
     */
    fun isGranted(
        context: Context,
        permission: String
    ): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Comprueba el permiso del micrófono.
     */
    fun hasMicrophone(context: Context): Boolean {
        return isGranted(
            context,
            Manifest.permission.RECORD_AUDIO
        )
    }

    /**
     * Comprueba las notificaciones.
     */
    fun hasNotifications(context: Context): Boolean {
        return Build.VERSION.SDK_INT < 33 ||
            isGranted(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            )
    }

    /**
     * Solicita permiso de micrófono.
     */
    fun requestMicrophone(activity: Activity) {
        ActivityCompat.requestPermissions(
            activity,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            REQUEST_MICROPHONE
        )
    }

    /**
     * Solicita permiso de notificaciones.
     */
    fun requestNotifications(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 33) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS
            )
        }
    }

    /**
     * Devuelve el estado de los permisos principales.
     */
    fun getPermissions(context: Context): List<PermissionInfo> {
        return listOf(
            PermissionInfo(
                PermissionType.MICROPHONE,
                hasMicrophone(context),
                true
            ),
            PermissionInfo(
                PermissionType.NOTIFICATIONS,
                hasNotifications(context),
                false
            )
        )
    }

    /**
     * Abre la configuración de la aplicación.
     */
    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(intent)
    }

    /**
     * Abre los ajustes de accesibilidad.
     * El usuario debe activar ARG AI manualmente.
     */
    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_ACCESSIBILITY_SETTINGS
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(intent)
    }

    /**
     * Abre los ajustes generales de sonido.
     */
    fun openSoundSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_SOUND_SETTINGS
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(intent)
    }

    /**
     * Comprueba si el usuario puede volver a recibir
     * una solicitud de permiso.
     */
    fun shouldShowRationale(
        activity: Activity,
        permission: String
    ): Boolean {
        return ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            permission
        )
    }
}
