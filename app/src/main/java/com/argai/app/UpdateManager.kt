
package com.argai.app

import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val versionName: String,
    val versionCode: Long,
    val apkUrl: String,
    val sha256: String? = null,
    val releaseNotes: String = ""
)

sealed class UpdateResult {
    data class Available(val update: UpdateInfo) : UpdateResult()
    data class UpToDate(val currentVersion: String) : UpdateResult()
    data class Error(val message: String) : UpdateResult()
}

object UpdateManager {

    private const val METADATA_URL =
        "https://example.com/arg-ai/update.json"

    private const val APK_FILE_NAME = "arg-ai-update.apk"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getCurrentVersion(context: Context): Pair<String, Long> {
        val packageInfo: PackageInfo =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(
                    context.packageName,
                    0
                )
            }

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }

        return Pair(
            packageInfo.versionName ?: "1.0.0",
            versionCode
        )
    }

    suspend fun checkForUpdates(
        context: Context,
        metadataUrl: String = METADATA_URL
    ): UpdateResult = withContext(Dispatchers.IO) {

        try {
            if (!metadataUrl.startsWith("https://")) {
                return@withContext UpdateResult.Error(
                    "La dirección de actualizaciones debe usar HTTPS."
                )
            }

            val request = Request.Builder()
                .url(metadataUrl)
                .get()
                .build()

            client.newCall(request).execute().use { response ->

                if (!response.isSuccessful) {
                    return@withContext UpdateResult.Error(
                        "Error del servidor: ${response.code}"
                    )
                }

                val body = response.body?.string()
                    ?: return@withContext UpdateResult.Error(
                        "El servidor no devolvió información."
                    )

                val json = JSONObject(body)

                val update = UpdateInfo(
                    versionName = json.getString("versionName"),
                    versionCode = json.getLong("versionCode"),
                    apkUrl = json.getString("apkUrl"),
                    sha256 = json.optString("sha256")
                        .takeIf { it.isNotBlank() },
                    releaseNotes = json.optString("releaseNotes")
                )

                if (!update.apkUrl.startsWith("https://")) {
                    return@withContext UpdateResult.Error(
                        "La dirección del APK no es segura."
                    )
                }

                val current = getCurrentVersion(context)

                if (update.versionCode > current.second) {
                    UpdateResult.Available(update)
                } else {
                    UpdateResult.UpToDate(current.first)
                }
            }

        } catch (e: Exception) {
            UpdateResult.Error(
                e.message ?: "No se pudo consultar la actualización."
            )
        }
    }

    suspend fun downloadUpdate(
        context: Context,
        update: UpdateInfo
    ): Result<File> = withContext(Dispatchers.IO) {

        try {
            if (!update.apkUrl.startsWith("https://")) {
                return@withContext Result.failure(
                    IllegalArgumentException("La URL debe usar HTTPS.")
                )
            }

            val request = Request.Builder()
                .url(update.apkUrl)
                .get()
                .build()

            client.newCall(request).execute().use { response ->

                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("Error al descargar: ${response.code}")
                    )
                }

                val body = response.body
                    ?: return@withContext Result.failure(
                        Exception("El archivo está vacío.")
                    )

                val file = File(context.cacheDir, APK_FILE_NAME)
                val temporaryFile = File(
                    context.cacheDir,
                    "$APK_FILE_NAME.tmp"
                )

                try {
                    body.byteStream().use { input ->
                        FileOutputStream(temporaryFile).use { output ->
                            input.copyTo(output)
                            output.fd.sync()
                        }
                    }

                    if (!temporaryFile.exists() ||
                        temporaryFile.length() == 0L
                    ) {
                        throw Exception("La descarga está vacía.")
                    }

                    if (update.sha256 != null) {
                        val actualHash = calculateSha256(temporaryFile)

                        if (!actualHash.equals(
                                update.sha256,
                                ignoreCase = true
                            )
                        ) {
                            throw Exception(
                                "La verificación SHA-256 falló."
                            )
                        }
                    }

                    if (file.exists()) {
                        file.delete()
                    }

                    if (!temporaryFile.renameTo(file)) {
                        throw Exception(
                            "No se pudo guardar el APK descargado."
                        )
                    }

                    Result.success(file)

                } catch (e: Exception) {
                    temporaryFile.delete()
                    file.delete()
                    throw e
                }
            }

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")

        file.inputStream().use { input ->
            val buffer = ByteArray(8192)

            while (true) {
                val bytesRead = input.read(buffer)
                if (bytesRead == -1) break

                digest.update(buffer, 0, bytesRead)
            }
        }

        return digest.digest().joinToString("") {
            "%02x".format(it)
        }
    }

    fun deleteDownloadedUpdate(context: Context) {
        File(context.cacheDir, APK_FILE_NAME).delete()
    }
}
