
package com.argai.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

data class AppInfo(
    val name: String,
    val packageName: String,
    val installed: Boolean,
    val launchable: Boolean
)

object AppController {

    private val knownApps = mapOf(
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "google" to "com.google.android.googlequicksearchbox",
        "gmail" to "com.google.android.gm",
        "whatsapp" to "com.whatsapp",
        "instagram" to "com.instagram.android",
        "facebook" to "com.facebook.katana",
        "play store" to "com.android.vending",
        "spotify" to "com.spotify.music",
        "telegram" to "org.telegram.messenger",
        "maps" to "com.google.android.apps.maps"
    )

    fun getKnownApps(): List<String> {
        return knownApps.keys.toList()
    }

    fun findApp(
        context: Context,
        appName: String
    ): AppInfo? {
        val packageName = knownApps[appName.trim().lowercase()]
            ?: return null

        val installed = try {
            context.packageManager.getApplicationInfo(
                packageName,
                0
            )
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

        val launchable = installed &&
            context.packageManager.getLaunchIntentForPackage(
                packageName
            ) != null

        return AppInfo(
            name = appName,
            packageName = packageName,
            installed = installed,
            launchable = launchable
        )
    }

    fun openApp(
        context: Context,
        appName: String
    ): ARGCommandResult {
        val app = findApp(context, appName)
            ?: return ARGCommandResult(
                false,
                "No conozco esa aplicación."
            )

        if (!app.installed) {
            return ARGCommandResult(
                false,
                "${app.name} no está instalada."
            )
        }

        val intent = context.packageManager
            .getLaunchIntentForPackage(app.packageName)
            ?: return ARGCommandResult(
                false,
                "No se puede iniciar ${app.name}."
            )

        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)

            ARGCommandResult(
                true,
                "Abriendo ${app.name}."
            )
        } catch (e: Exception) {
            ARGCommandResult(
                false,
                e.message ?: "No se pudo abrir la aplicación."
            )
        }
    }

    fun openAppSettings(
        context: Context,
        packageName: String
    ): ARGCommandResult {
        return try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(intent)

            ARGCommandResult(
                true,
                "Abriendo los ajustes de la aplicación."
            )
        } catch (e: Exception) {
            ARGCommandResult(
                false,
                e.message ?: "No se pudieron abrir los ajustes."
            )
        }
    }

    fun isAppInstalled(
        context: Context,
        packageName: String
    ): Boolean {
        return try {
            context.packageManager.getApplicationInfo(
                packageName,
                0
            )
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun getInstalledKnownApps(
        context: Context
    ): List<AppInfo> {
        return knownApps.mapNotNull { (name, packageName) ->
            findApp(context, name)
        }.filter { it.installed }
    }
}
