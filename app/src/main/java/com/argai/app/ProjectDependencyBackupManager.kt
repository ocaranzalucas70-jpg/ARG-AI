
package com.argai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ARGDependencyBackup(
    val id: String,
    val projectId: String,
    val originalFile: String,
    val backupFile: String,
    val fileSize: Long,
    val createdAt: Long,
    val description: String
)

data class ARGDependencyBackupResult(
    val success: Boolean,
    val message: String,
    val backup: ARGDependencyBackup? = null,
    val backups: List<ARGDependencyBackup> = emptyList()
)

object ProjectDependencyBackupManager {

    private const val BACKUP_FOLDER = ".arg_dependency_backups"
    private const val METADATA_FILE = "backups.json"
    private const val MAX_BACKUPS = 100
    private const val MAX_FILE_SIZE = 5L * 1024L * 1024L

    private fun getProjectRoot(
        context: Context,
        projectId: String
    ): File? {

        val result = ProjectManager.getProject(context, projectId)

        if (!result.success || result.project == null) {
            return null
        }

        val root = File(result.project.path).canonicalFile

        if (!root.exists() || !root.isDirectory) {
            return null
        }

        return root
    }

    private fun getBackupDirectory(root: File): File {
        return File(root, BACKUP_FOLDER)
    }

    private fun getMetadataFile(root: File): File {
        return File(getBackupDirectory(root), METADATA_FILE)
    }

    private fun readMetadata(root: File): MutableList<ARGDependencyBackup> {

        val metadata = getMetadataFile(root)

        if (!metadata.exists()) {
            return mutableListOf()
        }

        return try {
            val array = JSONArray(metadata.readText())
            val result = mutableListOf<ARGDependencyBackup>()

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue

                result.add(
                    ARGDependencyBackup(
                        id = item.optString("id"),
                        projectId = item.optString("projectId"),
                        originalFile = item.optString("originalFile"),
                        backupFile = item.optString("backupFile"),
                        fileSize = item.optLong("fileSize"),
                        createdAt = item.optLong("createdAt"),
                        description = item.optString("description")
                    )
                )
            }

            result

        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun saveMetadata(
        root: File,
        backups: List<ARGDependencyBackup>
    ): Boolean {

        return try {
            val directory = getBackupDirectory(root)

            if (!directory.exists() && !directory.mkdirs()) {
                return false
            }

            val array = JSONArray()

            backups.take(MAX_BACKUPS).forEach { backup ->
                array.put(
                    JSONObject().apply {
                        put("id", backup.id)
                        put("projectId", backup.projectId)
                        put("originalFile", backup.originalFile)
                        put("backupFile", backup.backupFile)
                        put("fileSize", backup.fileSize)
                        put("createdAt", backup.createdAt)
                        put("description", backup.description)
                    }
                )
            }

            val temporary = File(directory, "$METADATA_FILE.tmp")
            temporary.writeText(array.toString(2))

            val destination = getMetadataFile(root)

            if (destination.exists() && !destination.delete()) {
                temporary.delete()
                return false
            }

            if (!temporary.renameTo(destination)) {
                temporary.copyTo(destination, overwrite = true)
                temporary.delete()
            }

            true

        } catch (_: Exception) {
            false
        }
    }

    /**
     * Crea una copia de seguridad de un archivo.
     */
    fun createBackup(
        context: Context,
        projectId: String,
        relativePath: String,
        description: String = "Copia de seguridad manual"
    ): ARGDependencyBackupResult {

        val root = getProjectRoot(context, projectId)
            ?: return ARGDependencyBackupResult(
                false,
                "No se encontró el proyecto."
            )

        return try {

            val original = File(root, relativePath).canonicalFile

            if (!original.toPath().startsWith(root.toPath()) ||
                !original.isFile
            ) {
                return ARGDependencyBackupResult(
                    false,
                    "La ruta del archivo no es válida."
                )
            }

            if (original.length() > MAX_FILE_SIZE) {
                return ARGDependencyBackupResult(
                    false,
                    "El archivo supera el tamaño máximo permitido."
                )
            }

            val directory = getBackupDirectory(root)

            if (!directory.exists() && !directory.mkdirs()) {
                return ARGDependencyBackupResult(
                    false,
                    "No se pudo crear la carpeta de copias."
                )
            }

            val backups = readMetadata(root)

            if (backups.size >= MAX_BACKUPS) {
                return ARGDependencyBackupResult(
                    false,
                    "Se alcanzó el límite de $MAX_BACKUPS copias. Elimina algunas antes de continuar."
                )
            }

            val id = "backup_${System.currentTimeMillis()}"

            val extension = original.extension
                .takeIf { it.isNotBlank() }
                ?.let { ".$it" } ?: ""

            val backupName = "$id$extension"

            val destination = File(directory, backupName)

            original.copyTo(destination, overwrite = false)

            val backup = ARGDependencyBackup(
                id = id,
                projectId = projectId,
                originalFile = original.relativeTo(root).path,
                backupFile = "$BACKUP_FOLDER/$backupName",
                fileSize = destination.length(),
                createdAt = System.currentTimeMillis(),
                description = description
            )

            backups.add(0, backup)

            if (!saveMetadata(root, backups)) {
                destination.delete()

                return ARGDependencyBackupResult(
                    false,
                    "No se pudo guardar el registro de la copia."
                )
            }

            ARGDependencyBackupResult(
                true,
                "Copia de seguridad creada correctamente.",
                backup = backup
            )

        } catch (e: Exception) {
            ARGDependencyBackupResult(
                false,
                "Error creando la copia: ${e.message}"
            )
        }
    }

    /**
     * Lista las copias de seguridad.
     */
    fun getBackups(
        context: Context,
        projectId: String
    ): List<ARGDependencyBackup> {

        val root = getProjectRoot(context, projectId)
            ?: return emptyList()

        return readMetadata(root)
            .sortedByDescending { it.createdAt }
    }

    /**
     * Busca una copia por ID.
     */
    fun getBackup(
        context: Context,
        projectId: String,
        backupId: String
    ): ARGDependencyBackup? {

        return getBackups(context, projectId)
            .firstOrNull { it.id == backupId }
    }

    /**
     * Restaura una copia sobre su archivo original.
     */
    fun restoreBackup(
        context: Context,
        projectId: String,
        backupId: String
    ): ARGDependencyBackupResult {

        val root = getProjectRoot(context, projectId)
            ?: return ARGDependencyBackupResult(
                false,
                "No se encontró el proyecto."
            )

        val backups = readMetadata(root)

        val backup = backups.firstOrNull {
            it.id == backupId
        } ?: return ARGDependencyBackupResult(
            false,
            "No se encontró la copia de seguridad."
        )

        return try {

            val source = File(root, backup.backupFile).canonicalFile
            val target = File(root, backup.originalFile).canonicalFile

            val backupDirectory = getBackupDirectory(root).canonicalFile

            if (!source.toPath().startsWith(backupDirectory.toPath()) ||
                !source.isFile
            ) {
                return ARGDependencyBackupResult(
                    false,
                    "El archivo de copia no es válido."
                )
            }

            if (!target.toPath().startsWith(root.toPath()) ||
                target == root
            ) {
                return ARGDependencyBackupResult(
                    false,
                    "La ruta original no es válida."
                )
            }

            if (source.length() > MAX_FILE_SIZE) {
                return ARGDependencyBackupResult(
                    false,
                    "La copia supera el tamaño máximo permitido."
                )
            }

            if (target.exists()) {
                if (!target.isFile) {
                    return ARGDependencyBackupResult(
                        false,
                        "El destino no es un archivo."
                    )
                }

                if (target.length() > MAX_FILE_SIZE) {
                    return ARGDependencyBackupResult(
                        false,
                        "El archivo actual supera el tamaño máximo permitido."
                    )
                }

                // Preservar el archivo actual antes de restaurar.
                val safetyResult = createBackup(
                    context,
                    projectId,
                    backup.originalFile,
                    "Estado anterior a restaurar ${backup.id}"
                )

                if (!safetyResult.success) {
                    return ARGDependencyBackupResult(
                        false,
                        "No se pudo preservar el archivo actual: ${safetyResult.message}"
                    )
                }
            }

            val parent = target.parentFile

            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                return ARGDependencyBackupResult(
                    false,
                    "No se pudo crear la carpeta de destino."
                )
            }

            val temporary = File(
                target.parentFile,
                "${target.name}.restore-tmp"
            )

            source.copyTo(temporary, overwrite = true)

            if (!temporary.renameTo(target)) {
                temporary.copyTo(target, overwrite = true)
                temporary.delete()
            }

            ARGDependencyBackupResult(
                true,
                "Copia restaurada correctamente.",
                backup = backup
            )

        } catch (e: Exception) {
            ARGDependencyBackupResult(
                false,
                "Error restaurando la copia: ${e.message}"
            )
        }
    }

    /**
     * Elimina una copia de seguridad.
     */
    fun deleteBackup(
        context: Context,
        projectId: String,
        backupId: String
    ): ARGDependencyBackupResult {

        val root = getProjectRoot(context, projectId)
            ?: return ARGDependencyBackupResult(
                false,
                "No se encontró el proyecto."
            )

        val backups = readMetadata(root)

        val backup = backups.firstOrNull {
            it.id == backupId
        } ?: return ARGDependencyBackupResult(
            false,
            "No se encontró la copia."
        )

        return try {

            val file = File(root, backup.backupFile).canonicalFile
            val backupDirectory = getBackupDirectory(root).canonicalFile

            if (!file.toPath().startsWith(backupDirectory.toPath())) {
                return ARGDependencyBackupResult(
                    false,
                    "Ruta de copia no válida."
                )
            }

            if (file.exists() && !file.delete()) {
                return ARGDependencyBackupResult(
                    false,
                    "No se pudo eliminar el archivo de copia."
                )
            }

            val updated = backups.filterNot {
                it.id == backupId
            }

            val saved = saveMetadata(root, updated)

            ARGDependencyBackupResult(
                saved,
                if (saved) {
                    "Copia eliminada correctamente."
                } else {
                    "Se eliminó el archivo, pero no se pudo actualizar el registro."
                },
                backup = backup
            )

        } catch (e: Exception) {
            ARGDependencyBackupResult(
                false,
                "Error eliminando la copia: ${e.message}"
            )
        }
    }

    /**
     * Elimina todas las copias del proyecto.
     */
    fun clearBackups(
        context: Context,
        projectId: String
    ): ARGDependencyBackupResult {

        val root = getProjectRoot(context, projectId)
            ?: return ARGDependencyBackupResult(
                false,
                "No se encontró el proyecto."
            )

        return try {

            val directory = getBackupDirectory(root)

            if (!directory.exists()) {
                return ARGDependencyBackupResult(
                    true,
                    "No hay copias para eliminar."
                )
            }

            val deleted = directory.deleteRecursively()

            ARGDependencyBackupResult(
                deleted,
                if (deleted) {
                    "Todas las copias fueron eliminadas."
                } else {
                    "No se pudieron eliminar todas las copias."
                }
            )

        } catch (e: Exception) {
            ARGDependencyBackupResult(
                false,
                "Error limpiando copias: ${e.message}"
            )
        }
    }

    /**
     * Cuenta las copias de seguridad.
     */
    fun getBackupCount(
        context: Context,
        projectId: String
    ): Int {
        return getBackups(context, projectId).size
    }

    /**
     * Genera un informe de copias.
     */
    fun generateReport(
        context: Context,
        projectId: String
    ): String {

        val backups = getBackups(context, projectId)

        if (backups.isEmpty()) {
            return "No hay copias de seguridad registradas."
        }

        return buildString {

            appendLine("ARG AI - COPIAS DE SEGURIDAD")
            appendLine("--------------------------------")

            backups.forEachIndexed { index, backup ->

                appendLine("${index + 1}. ${backup.originalFile}")
                appendLine("ID: ${backup.id}")
                appendLine("Archivo: ${backup.backupFile}")
                appendLine("Tamaño: ${backup.fileSize} bytes")
                appendLine("Fecha: ${backup.createdAt}")
                appendLine("Descripción: ${backup.description}")
                appendLine("--------------------------------")
            }
        }
    }
}
