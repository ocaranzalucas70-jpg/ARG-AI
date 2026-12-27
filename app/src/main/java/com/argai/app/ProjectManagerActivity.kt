
package com.argai.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class ProjectManagerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.rgb(7, 17, 31))
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(16, 12, 16, 12)
        }

        val backButton = TextView(this).apply {
            text = "‹ Volver"
            textSize = 17f
            setTextColor(android.graphics.Color.rgb(67, 200, 255))
            setPadding(8, 8, 20, 8)
            setOnClickListener { finish() }
        }

        val title = TextView(this).apply {
            text = "ARG AI · Proyectos"
            textSize = 19f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(android.graphics.Color.WHITE)
        }

        toolbar.addView(backButton)
        toolbar.addView(title)

        root.addView(toolbar)

        val workspace = ProjectManagerUI.createView(this) { projectId ->
            ProjectActivityManager.openProject(this, projectId)

            val resultIntent = Intent().apply {
                putExtra(EXTRA_PROJECT_ID, projectId)
            }

            setResult(RESULT_OK, resultIntent)
            finish()
        }

        root.addView(
            workspace,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)
    }

    companion object {
        const val EXTRA_PROJECT_ID = "arg_ai_project_id"
    }
}
