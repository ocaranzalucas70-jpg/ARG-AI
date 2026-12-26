
package com.argai.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var chatContainer: LinearLayout
    private lateinit var messageInput: EditText
    private lateinit var providerSpinner: Spinner
    private lateinit var themeButton: TextView
    private lateinit var sendButton: TextView
    private lateinit var micButton: TextView
    private lateinit var statusText: TextView

    private var voiceManager: VoiceManager? = null
    private var isDark = true
    private var isSending = false
    private var isListening = false

    private val providers = listOf(
        "OpenAI",
        "Google Gemini",
        "DeepSeek",
        "Grok",
        "Mistral"
    )

    private val backgroundColor: Int
        get() = if (isDark) Color.rgb(8, 13, 22)
        else Color.rgb(245, 247, 250)

    private val surfaceColor: Int
        get() = if (isDark) Color.rgb(16, 24, 39)
        else Color.WHITE

    private val textColor: Int
        get() = if (isDark) Color.WHITE
        else Color.rgb(25, 35, 50)

    private val secondaryColor: Int
        get() = if (isDark) Color.rgb(145, 158, 180)
        else Color.rgb(100, 110, 125)

    // PERMISO DEL MICRÓFONO

    private val microphonePermission =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {
                startVoiceRecognition()
            } else {
                statusText.text = "Permiso del micrófono denegado"

                Toast.makeText(
                    this,
                    "ARG AI necesita permiso para usar el micrófono.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {

        ThemeManager.applySavedTheme(this)

        super.onCreate(savedInstanceState)

        isDark = ThemeManager.getSavedTheme(this) != ThemeManager.LIGHT

        buildInterface()
        showWelcomeMessage()
        initializeVoiceManager()
    }

    // --------------------------------
    // INTERFAZ
    // --------------------------------

    private fun buildInterface() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColor)
        }

        // ENCABEZADO

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(18, 16, 18, 12)
            setBackgroundColor(surfaceColor)
        }

        val logo = TextView(this).apply {

            val spannable =
                android.text.SpannableString("ARG AI")

            val cyan = Color.rgb(67, 200, 255)
            val yellow = Color.rgb(255, 212, 59)

            val positions = listOf(
                0 to 1,
                1 to 2,
                2 to 3,
                4 to 5,
                5 to 6
            )

            val colors = listOf(
                cyan,
                Color.WHITE,
                yellow,
                Color.WHITE,
                cyan
            )

            positions.forEachIndexed { index, range ->

                spannable.setSpan(
                    android.text.style.ForegroundColorSpan(
                        colors[index]
                    ),
                    range.first,
                    range.second,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }

            text = spannable
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
        }

        header.addView(
            logo,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        themeButton = TextView(this).apply {
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(12, 8, 12, 8)

            setOnClickListener {
                toggleTheme()
            }
        }

        header.addView(themeButton)
        root.addView(header)

        // SELECTOR DE PROVEEDOR

        val providerArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 8)
        }

        val providerLabel = TextView(this).apply {
            text = "MODELO DE INTELIGENCIA ARTIFICIAL"
            textSize = 11f
            setTextColor(secondaryColor)
        }

        providerArea.addView(providerLabel)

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
                    view: View?,
                    position: Int,
                    id: Long
                ) {

                    val type = when (position) {
                        0 -> AIProviderType.OPENAI
                        1 -> AIProviderType.GEMINI
                        2 -> AIProviderType.DEEPSEEK
                        3 -> AIProviderType.GROK
                        else -> AIProviderType.MISTRAL
                    }

                    AIEngine.selectProvider(type)

                    statusText.text =
                        "Proveedor seleccionado: ${providers[position]}"
                }

                override fun onNothingSelected(
                    parent: android.widget.AdapterView<*>?
                ) {}
            }

        providerArea.addView(providerSpinner)
        root.addView(providerArea)

        // ESTADO

        statusText = TextView(this).apply {
            text = "ARG AI preparado"
            textSize = 12f
            setTextColor(secondaryColor)
            setPadding(18, 4, 18, 8)
        }

        root.addView(statusText)

        // CHAT

        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(12, 8, 12, 12)
        }

        chatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        scrollView.addView(chatContainer)

        root.addView(
            scrollView,
            LinearLayout.LayoutParams(0, 0, 1f).apply {
                width = -1
                height = 0
            }
        )

        // ÁREA DE ESCRITURA

        val inputArea = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12, 10, 12, 12)
            setBackgroundColor(surfaceColor)
        }

        messageInput = EditText(this).apply {
            hint = "Preguntale algo a ARG AI..."
            textSize = 15f
            setTextColor(textColor)
            setHintTextColor(secondaryColor)
            setPadding(14, 12, 14, 12)
            minLines = 1
            maxLines = 4

            imeOptions = EditorInfo.IME_ACTION_SEND

            background = roundedBackground(
                if (isDark) Color.rgb(30, 40, 56)
                else Color.rgb(235, 239, 245),
                22
            )

            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendMessage()
                    true
                } else {
                    false
                }
            }
        }

        inputArea.addView(
            messageInput,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        micButton = TextView(this).apply {
            text = "🎙"
            textSize = 23f
            gravity = Gravity.CENTER
            setPadding(12, 10, 12, 10)

            setOnClickListener {
                toggleVoiceRecognition()
            }
        }

        inputArea.addView(micButton)

        sendButton = TextView(this).apply {
            text = "➤"
            textSize = 23f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(15, 10, 15, 10)

            background = roundedBackground(
                Color.rgb(22, 119, 255),
                24
            )

            setOnClickListener {
                sendMessage()
            }
        }

        inputArea.addView(sendButton)
        root.addView(inputArea)

        setContentView(root)

        updateThemeButton()
    }

    // --------------------------------
    // MENSAJES
    // --------------------------------

    private fun showWelcomeMessage() {

        addMessage(
            "¡Hola! Soy ARG AI. ¿En qué puedo ayudarte hoy?",
            false
        )
    }

    private fun sendMessage() {

        if (isSending) return

        val message = messageInput.text.toString().trim()

        if (message.isEmpty()) return

        messageInput.text.clear()

        addMessage(message, true)

        isSending = true
        sendButton.isEnabled = false
        statusText.text = "ARG AI está pensando..."

        lifecycleScope.launch {

            try {

                val response = AIEngine.sendMessage(message)

                if (response.success) {

                    addMessage(response.text, false)

                    voiceManager?.speak(response.text)

                    statusText.text = "Respuesta recibida"

                } else {

                    addMessage(
                        response.error
                            ?: "No se pudo obtener una respuesta.",
                        false
                    )

                    statusText.text = "Error del proveedor"
                }

            } catch (e: Exception) {

                addMessage(
                    "No se pudo conectar con la IA: ${
                        e.message ?: "Error desconocido"
                    }",
                    false
                )

                statusText.text = "Conexión no disponible"

            } finally {

                isSending = false
                sendButton.isEnabled = true
            }
        }
    }

    private fun addMessage(
        message: String,
        isUser: Boolean
    ) {

        val bubble = TextView(this).apply {
            text = message
            textSize = 15f

            setTextColor(
                if (isUser) Color.WHITE else textColor
            )

            setPadding(16, 13, 16, 13)

            background = roundedBackground(
                if (isUser) Color.rgb(22, 119, 255)
                else surfaceColor,
                18
            )
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL

            gravity = if (isUser) {
                Gravity.END
            } else {
                Gravity.START
            }

            setPadding(4, 7, 4, 7)
        }

        row.addView(
            bubble,
            LinearLayout.LayoutParams(
                (resources.displayMetrics.widthPixels * 0.78f).toInt(),
                -2
            )
        )

        chatContainer.addView(row)

        chatContainer.post {
            val scroll = chatContainer.parent as? ScrollView
            scroll?.fullScroll(View.FOCUS_DOWN)
        }
    }

    // --------------------------------
    // VOZ
    // --------------------------------

    private fun initializeVoiceManager() {

        voiceManager = VoiceManager(
            this,
            object : VoiceManager.Listener {

                override fun onSpeechResult(text: String) {

                    isListening = false
                    micButton.text = "🎙"

                    messageInput.setText(text)

                    sendMessage()
                }

                override fun onSpeechError(error: String) {

                    isListening = false
                    micButton.text = "🎙"

                    statusText.text = error
                }

                override fun onSpeechStarted() {

                    isListening = true
                    micButton.text = "⏹"

                    statusText.text =
                        "ARG AI te está escuchando..."
                }

                override fun onSpeechFinished() {

                    isListening = false
                    micButton.text = "🎙"
                }
            }
        )
    }

    private fun toggleVoiceRecognition() {

        if (isListening) {

            voiceManager?.stopListening()

            isListening = false
            micButton.text = "🎙"

            statusText.text = "Escucha detenida"

        } else {

            requestMicrophonePermission()
        }
    }

    private fun requestMicrophonePermission() {

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        ) {

            startVoiceRecognition()

        } else {

            microphonePermission.launch(
                Manifest.permission.RECORD_AUDIO
            )
        }
    }

    private fun startVoiceRecognition() {

        voiceManager?.startListening()
    }

    // --------------------------------
    // TEMA
    // --------------------------------

    private fun toggleTheme() {

        isDark = !isDark

        ThemeManager.setTheme(
            this,
            if (isDark) ThemeManager.DARK
            else ThemeManager.LIGHT
        )

        recreate()
    }

    private fun updateThemeButton() {

        themeButton.text = if (isDark) "☀️" else "🌙"
    }

    // --------------------------------
    // DISEÑO
    // --------------------------------

    private fun roundedBackground(
        color: Int,
        radius: Int
    ): GradientDrawable {

        return GradientDrawable().apply {
            setColor(color)

            cornerRadius =
                radius * resources.displayMetrics.density
        }
    }

    // --------------------------------
    // CIERRE
    // --------------------------------

    override fun onDestroy() {

        voiceManager?.destroy()
        voiceManager = null

        super.onDestroy()
    }
}
