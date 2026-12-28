
package com.argai.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var mainLayout: LinearLayout
    private lateinit var chatLayout: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var messageInput: EditText
    private lateinit var sendButton: Button
    private lateinit var micButton: Button
    private lateinit var providerSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var themeButton: Button

    private var voiceManager: VoiceManager? = null
    private var isListening = false
    private var isSending = false

    private val audioPermissionRequest = 1001

    private val providers = listOf(
        "OpenAI",
        "Google Gemini",
        "DeepSeek",
        "Grok",
        "Mistral"
    )

    private val providerTypes = listOf(
        AIProviderType.OPENAI,
        AIProviderType.GEMINI,
        AIProviderType.DEEPSEEK,
        AIProviderType.GROK,
        AIProviderType.MISTRAL
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ThemeManager.applySavedTheme(this)

        createInterface()
        initializeVoice()

        addMessage(
            "ARG AI",
            "¡Hola! Soy ARG AI. ¿En qué puedo ayudarte?"
        )

        selectInitialProvider()
    }

    private fun createInterface() {

        val dark = ThemeManager.isDark(this)

        val background = if (dark) {
            Color.rgb(7, 17, 31)
        } else {
            Color.rgb(245, 248, 252)
        }

        val foreground = if (dark) {
            Color.WHITE
        } else {
            Color.rgb(25, 35, 50)
        }

        val card = if (dark) {
            Color.rgb(16, 32, 52)
        } else {
            Color.rgb(230, 238, 247)
        }

        val blue = Color.rgb(67, 200, 255)

        mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(background)
            setPadding(12, 8, 12, 8)
        }

        // ENCABEZADO

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val logo = TextView(this).apply {
            text = "ARG AI"
            textSize = 25f
            setTextColor(blue)
            setTypeface(null, android.graphics.Typeface.BOLD)
        }

        header.addView(
            logo,
            LinearLayout.LayoutParams(0, 55, 1f)
        )

        themeButton = Button(this).apply {
            text = if (dark) "☀️" else "🌙"
            setOnClickListener {
                ThemeManager.toggleTheme(this@MainActivity)
                recreate()
            }
        }

        header.addView(themeButton)

        mainLayout.addView(header)

        // BOTÓN DE PROYECTOS

        val projectButton = Button(this).apply {
            text = "📁 Mis proyectos"
            setTextColor(foreground)
            setBackgroundColor(card)

            setOnClickListener {
                openProjectManager()
            }
        }

        mainLayout.addView(
            projectButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                48
            ).apply {
                bottomMargin = 8
            }
        )

        // SELECTOR DE IA

        val providerTitle = TextView(this).apply {
            text = "Modelo de inteligencia artificial"
            textSize = 13f
            setTextColor(foreground)
        }

        mainLayout.addView(providerTitle)

        providerSpinner = Spinner(this)

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            providers
        )

        adapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        providerSpinner.adapter = adapter

        providerSpinner.onItemSelectedListener =
            object : android.widget.AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: android.view.View?,
                    position: Int,
                    id: Long
                ) {
                    AIEngine.selectProvider(
                        providerTypes[position]
                    )

                    statusText.text =
                        "Modelo seleccionado: ${providers[position]}"
                }

                override fun onNothingSelected(
                    parent: android.widget.AdapterView<*>?
                ) = Unit
            }

        mainLayout.addView(providerSpinner)

        // ESTADO

        statusText = TextView(this).apply {
            text = "ARG AI preparado"
            textSize = 12f
            setTextColor(blue)
            setPadding(4, 8, 4, 8)
        }

        mainLayout.addView(statusText)

        // CHAT

        chatScroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(background)
        }

        chatLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 8, 4, 8)
        }

        chatScroll.addView(
            chatLayout,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        mainLayout.addView(
            chatScroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        // ENTRADA DE MENSAJES

        val inputContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        messageInput = EditText(this).apply {
            hint = "Escribí tu mensaje..."
            textSize = 15f
            setTextColor(foreground)
            setHintTextColor(Color.GRAY)
            setBackgroundColor(card)
            setPadding(12, 8, 12, 8)
            minLines = 1
            maxLines = 4

            imeOptions = EditorInfo.IME_ACTION_SEND

            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendMessage()
                    true
                } else {
                    false
                }
            }
        }

        inputContainer.addView(
            messageInput,
            LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        )

        micButton = Button(this).apply {
            text = "🎙"
            setOnClickListener {
                toggleVoice()
            }
        }

        inputContainer.addView(micButton)

        sendButton = Button(this).apply {
            text = "➤"
            setOnClickListener {
                sendMessage()
            }
        }

        inputContainer.addView(sendButton)

        mainLayout.addView(inputContainer)

        setContentView(mainLayout)
    }

    private fun selectInitialProvider() {
        providerSpinner.setSelection(0)
    }

    // ABRIR ADMINISTRADOR DE PROYECTOS

    private fun openProjectManager() {
        val intent = Intent(
            this,
            ProjectManagerActivity::class.java
        )

        startActivityForResult(intent, 2001)
    }

    @Deprecated("Se conserva compatibilidad con el flujo actual.")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (
            requestCode == 2001 &&
            resultCode == RESULT_OK
        ) {
            val projectId = data?.getStringExtra(
                ProjectManagerActivity.EXTRA_PROJECT_ID
            )

            if (!projectId.isNullOrBlank()) {
                val result = ProjectActivityManager.openProject(
                    this,
                    projectId
                )

                Toast.makeText(
                    this,
                    result.message,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // AGREGAR MENSAJES AL CHAT

    private fun addMessage(
        sender: String,
        message: String
    ) {
        val dark = ThemeManager.isDark(this)

        val textColor = if (dark) {
            Color.WHITE
        } else {
            Color.rgb(25, 35, 50)
        }

        val messageView = TextView(this).apply {
            text = "$sender\n$message"
            textSize = 15f
            setTextColor(textColor)
            setPadding(14, 12, 14, 12)
            setBackgroundColor(
                if (sender == "ARG AI") {
                    Color.rgb(16, 45, 68)
                } else {
                    if (dark) {
                        Color.rgb(27, 48, 70)
                    } else {
                        Color.rgb(220, 235, 248)
                    }
                }
            )
        }

        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 10
        }

        chatLayout.addView(messageView, params)

        chatScroll.post {
            chatScroll.fullScroll(ScrollView.FOCUS_DOWN)
        }
    }

    // ENVIAR MENSAJES A LA IA

    private fun sendMessage() {

        if (isSending) return

        val message = messageInput.text
            .toString()
            .trim()

        if (message.isBlank()) return

        messageInput.text.clear()

        addMessage("Vos", message)

        isSending = true
        sendButton.isEnabled = false

        statusText.text = "ARG AI está pensando..."

        lifecycleScope.launch {

            try {
                val response = withContext(Dispatchers.IO) {
                    AIEngine.sendMessage(message)
                }

                if (response.success) {
                    addMessage("ARG AI", response.text)

                    voiceManager?.speak(response.text)

                    statusText.text =
                        "Respuesta generada correctamente."
                } else {
                    addMessage(
                        "ARG AI",
                        response.error ?: "No se pudo obtener una respuesta."
                    )

                    statusText.text = "Error de respuesta."
                }

            } catch (e: Exception) {

                addMessage(
                    "ARG AI",
                    "Ocurrió un error: ${e.message}"
                )

                statusText.text = "Error de conexión."
            }

            isSending = false
            sendButton.isEnabled = true
        }
    }

    // SISTEMA DE VOZ

    private fun initializeVoice() {

        voiceManager = VoiceManager(
            this,
            object : VoiceManager.Listener {

                override fun onSpeechResult(text: String) {
                    runOnUiThread {
                        messageInput.setText(text)
                        messageInput.setSelection(text.length)
                        isListening = false
                        micButton.text = "🎙"

                        sendMessage()
                    }
                }

                override fun onSpeechError(error: String) {
                    runOnUiThread {
                        isListening = false
                        micButton.text = "🎙"
                        statusText.text = "Error de voz: $error"
                    }
                }

                override fun onSpeechStarted() {
                    runOnUiThread {
                        isListening = true
                        micButton.text = "⏹"
                        statusText.text = "Escuchando..."
                    }
                }

                override fun onSpeechFinished() {
                    runOnUiThread {
                        isListening = false
                        micButton.text = "🎙"
                    }
                }
            }
        )
    }

    private fun toggleVoice() {

        if (isListening) {
            voiceManager?.stopListening()
            isListening = false
            micButton.text = "🎙"
            return
        }

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                audioPermissionRequest
            )
            return
        }

        voiceManager?.startListening()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == audioPermissionRequest) {
            if (
                grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                voiceManager?.startListening()
            } else {
                Toast.makeText(
                    this,
                    "Necesitás permitir el micrófono para usar la voz.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onDestroy() {
        voiceManager?.destroy()
        voiceManager = null
        super.onDestroy()
    }
}
