
package com.argai.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class ImageAnalysisResult(
    val success: Boolean,
    val description: String,
    val error: String? = null
)

object ImageAnalyzer {

    private const val MAX_IMAGE_SIZE = 1024
    private const val JPEG_QUALITY = 80

    /**
     * Reduce el tamaño de una imagen y la convierte a Base64.
     */
    suspend fun encodeImage(bitmap: Bitmap): String =
        withContext(Dispatchers.Default) {

            require(!bitmap.isRecycled) {
                "La imagen ya fue liberada."
            }

            val scaledBitmap = resizeBitmap(bitmap)

            try {
                val output = ByteArrayOutputStream()

                scaledBitmap.compress(
                    Bitmap.CompressFormat.JPEG,
                    JPEG_QUALITY,
                    output
                )

                Base64.encodeToString(
                    output.toByteArray(),
                    Base64.NO_WRAP
                )
            } finally {
                if (scaledBitmap !== bitmap) {
                    scaledBitmap.recycle()
                }
            }
        }

    /**
     * Redimensiona la imagen conservando sus proporciones.
     */
    private fun resizeBitmap(source: Bitmap): Bitmap {
        val largestSide = maxOf(
            source.width,
            source.height
        )

        if (largestSide <= MAX_IMAGE_SIZE) {
            return source
        }

        val scale = MAX_IMAGE_SIZE.toFloat() / largestSide

        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)

        return Bitmap.createScaledBitmap(
            source,
            width,
            height,
            true
        )
    }

    /**
     * Analiza una imagen mediante el proveedor de IA.
     *
     * El motor de IA actual solo acepta mensajes de texto.
     */
    suspend fun analyzeImage(
        bitmap: Bitmap,
        question: String = "Describe lo que aparece en esta imagen."
    ): ImageAnalysisResult {

        return try {
            if (question.isBlank()) {
                return ImageAnalysisResult(
                    false,
                    "",
                    "La pregunta está vacía."
                )
            }

            ImageAnalysisResult(
                success = false,
                description = "",
                error = "El motor de IA configurado no admite entradas de imagen."
            )

        } catch (e: Exception) {
            ImageAnalysisResult(
                success = false,
                description = "",
                error = e.message ?: "Error al analizar la imagen."
            )
        }
    }

    /**
     * Convierte bytes de imagen en Bitmap.
     */
    suspend fun decodeImage(bytes: ByteArray): Bitmap? =
        withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size
            )
        }
}
