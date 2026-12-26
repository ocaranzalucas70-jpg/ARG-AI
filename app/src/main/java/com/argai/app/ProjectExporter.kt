
package com.argai.app

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ProjectExportResult(
    val success: Boolean,
    val message: String,
    val exportedFiles: Int = 0,
    val exportedBytes: Long = 0L
)

object ProjectExporter {

    private const val MAX_FILES = 2000
    private const val MAX_TOTAL_SIZE = 100L * 1024L * 1024L

    fun exportToZip(
        context: Context,
        projectId: String,
        destination: Uri
    ): ProjectExportResult {

        return try {
            val project = ProjectManager.getProject(context, projectId)
                ?: return ProjectExportResult(
                    false,
                    "No se encontró el proyecto."
                )

            val root = File(project.path).canonicalFile

            if (!root.exists() || !root.isDirectory) {
                return ProjectExportResult(
                    false,
                    "La carpeta del proyecto no existe."
                )
            }

            val files = root.walkTopDown()
                .filter { it.isFile }
                .toList()

            if (files.size > MAX_FILES) {
                return ProjectExportResult(
                    false,
                    "El proyecto supera el límite de $MAX_FILES archivos."
                )
            }

            val totalSize = files.sumOf { it.length() }

            if (totalSize > MAX_TOTAL_SIZE) {
                return ProjectExportResult(
                    false,
                    "El proyecto supera el límite de 100 MB."
                )
            }

            val output = context.contentResolver
                .openOutputStream(destination, "wt")
                ?: return ProjectExportResult(
                    false,
                    "No se pudo abrir el destino."
                )

            var exportedFiles = 0
            var exportedBytes = 0L

            ZipOutputStream(
                BufferedOutputStream(output)
            ).use { zip ->

                files.forEach { file ->

                    val canonical = file.canonicalFile

                    require(
                        canonical.path.startsWith(
                            root.path + File.separator
                        )
                    ) {
                        "Se detectó una ruta fuera del proyecto."
                    }

                    val relativePath = canonical
                        .relativeTo(root)
                        .invariantSeparatorsPath

                    zip.putNextEntry(
                        ZipEntry(relativePath)
                    )

                    BufferedInputStream(
                        file.inputStream()
                    ).use { input ->

                        val buffer = ByteArray(8192)

                        while (true) {
                            val count = input.read(buffer)

                            if (count == -1) break

                            zip.write(buffer, 0, count)
                            exportedBytes += count
                        }
                    }

                    zip.closeEntry()
                    exportedFiles++
                }
            }

            ProjectExportResult(
                success = true,
                message = "Proyecto exportado correctamente.",
                exportedFiles = exportedFiles,
                exportedBytes = exportedBytes
            )

        } catch (e: Exception) {
            ProjectExportResult(
                false,
                e.message ?: "Error al exportar el proyecto."
            )
        }
    }

    fun exportToAppStorage(
        context: Context,
        projectId: String,
        destinationName: String
    ): ProjectExportResult {

        return try {
            val safeName = destinationName
                .substringAfterLast("/")
                .substringAfterLast("\\")
                .take(100)
                .ifBlank { "proyecto.zip" }

            val destination = File(
                context.filesDir,
                safeName
            )

            if (destination.exists()) {
                return ProjectExportResult(
                    false,
                    "Ya existe un archivo con ese nombre."
                )
            }

            val result = exportToZip(
                context,
                projectId,
                Uri.fromFile(destination)
            )

            result

        } catch (e: Exception) {
            ProjectExportResult(
                false,
                e.message ?: "No se pudo guardar el ZIP."
            )
        }
    }

    fun getZipSize(file: File): Long {
        return if (file.exists() && file.isFile) {
            file.length()
        } else {
            0L
        }
    }

    fun deleteExportedZip(
        context: Context,
        fileName: String
    ): Boolean {

        return try {
            val safeName = fileName
                .substringAfterLast("/")
                .substringAfterLast("\\")

            val file = File(
                context.filesDir,
                safeName
            ).canonicalFile

            file.parentFile == context.filesDir.canonicalFile &&
                file.isFile &&
                file.extension.equals("zip", true) &&
                file.delete()

        } catch (_: Exception) {
            false
        }
    }
}
