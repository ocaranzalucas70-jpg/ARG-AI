
package com.argai.app

object CodeAssistant {

    /**
     * Genera código a partir de una descripción.
     */
    suspend fun generateCode(
        description: String,
        language: String,
        projectContext: String? = null
    ): AIResponse {

        val prompt = """
            Actúa como un desarrollador de software experto.

            TAREA:
            $description

            LENGUAJE:
            $language

            CONTEXTO DEL PROYECTO:
            ${projectContext ?: "No se proporcionó contexto adicional."}

            INSTRUCCIONES:
            - Genera código completo y funcional.
            - Utiliza buenas prácticas.
            - Incluye comentarios cuando sean útiles.
            - No inventes bibliotecas ni funciones.
            - Explica cómo instalar y ejecutar el código.
            - Si falta información, indica claramente qué falta.
        """.trimIndent()

        return AIEngine.sendMessage(prompt)
    }

    /**
     * Explica un fragmento de código.
     */
    suspend fun explainCode(
        code: String,
        language: String
    ): AIResponse {

        val prompt = """
            Explica el siguiente código de forma clara.

            LENGUAJE: $language

            CÓDIGO:
            $code

            Explica:
            1. Qué hace.
            2. Cómo funciona.
            3. Sus funciones principales.
            4. Posibles problemas.
        """.trimIndent()

        return AIEngine.sendMessage(prompt)
    }

    /**
     * Busca errores y propone correcciones.
     */
    suspend fun fixCode(
        code: String,
        error: String,
        language: String
    ): AIResponse {

        val prompt = """
            Actúa como un experto en depuración.

            LENGUAJE: $language

            CÓDIGO ORIGINAL:
            $code

            ERROR:
            $error

            Necesito:
            - Identificar la causa del error.
            - Corregirlo.
            - Entregar el código completo corregido.
            - Explicar los cambios realizados.
        """.trimIndent()

        return AIEngine.sendMessage(prompt)
    }

    /**
     * Revisa la calidad de un proyecto.
     */
    suspend fun reviewCode(
        code: String,
        language: String
    ): AIResponse {

        val prompt = """
            Realiza una revisión técnica del siguiente código.

            LENGUAJE: $language

            CÓDIGO:
            $code

            Analiza:
            - Errores.
            - Seguridad.
            - Rendimiento.
            - Organización.
            - Compatibilidad.
            - Mejoras recomendadas.

            No afirmes que ejecutaste pruebas si no las realizaste.
        """.trimIndent()

        return AIEngine.sendMessage(prompt)
    }
}
