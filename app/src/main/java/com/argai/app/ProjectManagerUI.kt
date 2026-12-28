
package com.argai.app

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

object ProjectManagerUI {

    private val BLUE = Color.rgb(67, 200, 255)
    private val DARK = Color.rgb(7, 17, 31)
    private val CARD = Color.rgb(16, 32, 52)
    private val WHITE = Color.WHITE
    private val GRAY = Color.rgb(160, 175, 190)

    private fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    private fun createText(
        context: Context,
        value: String,
        size: Float,
        color: Int = WHITE,
        bold: Boolean = false
    ): TextView {
        return TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) {
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            setPadding(
                dp(context, 8),
                dp(context, 8),
                dp(context, 8),
                dp(context, 8)
            )
        }
    }

    private fun createButton(
        context: Context,
        text: String,
        onClick: () -> Unit
    ): Button {
        return Button(context).apply {
            this.text = text
            setTextColor(WHITE)
            setBackgroundColor(CARD)
            setOnClickListener { onClick() }
        }
    }

    private fun showMessage(
        context: Context,
        message: String
    ) {
        Toast.makeText(
            context,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * Crea y devuelve la pantalla de administración.
     *
     * El callback onProjectSelected recibe el ID del proyecto abierto.
     */
    fun createView(
        context: Context,
        onProjectSelected: (String) -> Unit = {}
    ): View {

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(DARK)
            setPadding(
                dp(context, 16),
                dp(context, 12),
                dp(context, 16),
                dp(context, 12)
            )
        }

        val header = TextView(context).apply {
            text = "📁 Administrador de proyectos"
            textSize = 22f
            setTextColor(BLUE)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, dp(context, 8), 0, dp(context, 12))
        }

        root.addView(header)

        val description = createText(
            context,
            "Creá, organizá y administrá tus proyectos.",
            13f,
            GRAY
        )

        root.addView(description)

        val searchInput = EditText(context).apply {
            hint = "Buscar proyectos..."
            setSingleLine(true)
            setTextColor(WHITE)
            setHintTextColor(GRAY)
            setPadding(
                dp(context, 12),
                dp(context, 8),
                dp(context, 12),
                dp(context, 8)
            )
            setBackgroundColor(CARD)
        }

        root.addView(
            searchInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 48)
            ).apply {
                bottomMargin = dp(context, 12)
            }
        )

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val projectList = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val createButton = createButton(
            context,
            "+ Crear"
        ) {
            showCreateDialog(context) {
                refreshProjects(
                    context,
                    projectList,
                    searchInput.text.toString(),
                    onProjectSelected
                )
            }
        }

        actions.addView(
            createButton,
            LinearLayout.LayoutParams(
                0,
                dp(context, 48),
                1f
            ).apply {
                marginEnd = dp(context, 6)
            }
        )

        val refreshButton = createButton(
            context,
            "Actualizar"
        ) {
            refreshProjects(
                context,
                projectList,
                searchInput.text.toString(),
                onProjectSelected
            )
        }

        actions.addView(
            refreshButton,
            LinearLayout.LayoutParams(
                0,
                dp(context, 48),
                1f
            ).apply {
                marginStart = dp(context, 6)
            }
        )

        root.addView(actions)

        val recentTitle = createText(
            context,
            "Proyectos recientes",
            17f,
            BLUE,
            true
        )

        root.addView(recentTitle)

        val scrollView = ScrollView(context).apply {
            isFillViewport = true
            addView(projectList)
        }

        root.addView(
            scrollView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        searchInput.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) = Unit

                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int
                ) {
                    refreshProjects(
                        context,
                        projectList,
                        s?.toString().orEmpty(),
                        onProjectSelected
                    )
                }

                override fun afterTextChanged(
                    s: android.text.Editable?
                ) = Unit
            }
        )

        refreshProjects(
            context,
            projectList,
            "",
            onProjectSelected
        )

        return root
    }

    private fun refreshProjects(
        context: Context,
        container: LinearLayout,
        query: String,
        onProjectSelected: (String) -> Unit
    ) {
        container.removeAllViews()

        val projects = try {
            ProjectManager.listProjects(context)
        } catch (_: Exception) {
            emptyList()
        }

        val filtered = projects.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.description.contains(query, ignoreCase = true)
        }

        if (filtered.isEmpty()) {
            container.addView(
                createText(
                    context,
                    if (query.isBlank()) {
                        "Todavía no hay proyectos. Creá uno para comenzar."
                    } else {
                        "No se encontraron proyectos."
                    },
                    14f,
                    GRAY
                )
            )
            return
        }

        filtered.forEach { project ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(CARD)
                setPadding(
                    dp(context, 12),
                    dp(context, 10),
                    dp(context, 12),
                    dp(context, 10)
                )
            }

            val title = createText(
                context,
                "📂 ${project.name}",
                17f,
                BLUE,
                true
            )

            card.addView(title)

            card.addView(
                createText(
                    context,
                    project.description.ifBlank {
                        "Sin descripción"
                    },
                    13f,
                    GRAY
                )
            )

            val status = if (
                ProjectActivityManager.isProjectActive(
                    context,
                    project.id
                )
            ) {
                "● Proyecto activo"
            } else {
                "○ Proyecto disponible"
            }

            card.addView(
                createText(
                    context,
                    status,
                    12f,
                    if (status.startsWith("●")) BLUE else GRAY
                )
            )

            val buttons = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            buttons.addView(
                createButton(context, "Abrir") {
                    val result = ProjectActivityManager.openProject(
                        context,
                        project.id
                    )

                    showMessage(context, result.message)

                    if (result.success) {
                        onProjectSelected(project.id)
                        refreshProjects(
                            context,
                            container,
                            query,
                            onProjectSelected
                        )
                    }
                },
                LinearLayout.LayoutParams(
                    0,
                    dp(context, 46),
                    1f
                )
            )

            buttons.addView(
                createButton(context, "Eliminar") {
                    showDeleteDialog(
                        context,
                        project.id,
                        project.name
                    ) {
                        refreshProjects(
                            context,
                            container,
                            query,
                            onProjectSelected
                        )
                    }
                },
                LinearLayout.LayoutParams(
                    0,
                    dp(context, 46),
                    1f
                )
            )

            card.addView(buttons)

            val cardParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 10)
            }

            container.addView(card, cardParams)
        }
    }

    private fun showCreateDialog(
        context: Context,
        onCreated: () -> Unit
    ) {
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                dp(context, 20),
                dp(context, 8),
                dp(context, 20),
                dp(context, 8)
            )
        }

        val nameInput = EditText(context).apply {
            hint = "Nombre del proyecto"
            setSingleLine(true)
        }

        val descriptionInput = EditText(context).apply {
            hint = "Descripción del proyecto"
            minLines = 2
            maxLines = 4
        }

        layout.addView(nameInput)
        layout.addView(descriptionInput)

        AlertDialog.Builder(context)
            .setTitle("Nuevo proyecto")
            .setView(layout)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Crear", null)
            .create()
            .apply {
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener {
                            val name = nameInput.text
                                .toString()
                                .trim()

                            val description = descriptionInput.text
                                .toString()
                                .trim()

                            if (name.isBlank()) {
                                nameInput.error =
                                    "Ingresá un nombre."
                                return@setOnClickListener
                            }

                            val result = ProjectManager.createProject(
                                context,
                                name,
                                description
                            )

                            showMessage(context, result.message)

                            if (result.success) {
                                dismiss()
                                onCreated()
                            }
                        }
                }
                show()
            }
    }

    private fun showDeleteDialog(
        context: Context,
        projectId: String,
        projectName: String,
        onDeleted: () -> Unit
    ) {
        AlertDialog.Builder(context)
            .setTitle("Eliminar proyecto")
            .setMessage(
                "¿Querés eliminar \"$projectName\"? " +
                    "Esta acción no se puede deshacer."
            )
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar") { _, _ ->

                val deleted = ProjectManager.deleteProject(
                    context,
                    projectId
                )

                if (deleted) {
                    ProjectActivityManager.removeFromRecentProjects(
                        context,
                        projectId
                    )

                    ProjectWorkspaceManager.clearWorkspace(
                        context,
                        projectId
                    )

                    if (
                        ProjectActivityManager.isProjectActive(
                            context,
                            projectId
                        )
                    ) {
                        ProjectActivityManager.closeProject(context)
                    }
                }

                showMessage(
                    context,
                    if (deleted) {
                        "Proyecto eliminado correctamente."
                    } else {
                        "No se pudo eliminar el proyecto."
                    }
                )
                onDeleted()
            }
            .show()
    }
}
