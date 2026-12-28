
package com.argai.app

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var rootLayout: FrameLayout
    private lateinit var mainLayout: LinearLayout
    private lateinit var chatLayout: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var messageInput: EditText
    private lateinit var sendButton: ImageView
    private lateinit var micButton: ImageView
    private lateinit var providerSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var statusCard: LinearLayout
    private lateinit var statusIndicator: View
    private lateinit var statusProgress: ProgressBar
    private lateinit var themeButton: ImageView
    private lateinit var drawerOverlay: View
    private lateinit var drawerPanel: LinearLayout

    private var voiceManager: VoiceManager? = null
    private var isListening = false
    private var isSending = false

    private val audioPermissionRequest = 1001

    private val providerTypes = AIProviderType.values().toList()

    private enum class StatusKind {
        INFO,
        WARNING,
        SUCCESS,
        ERROR,
        LOADING
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val providerSetup = AIProviderFactory.configure(this)
        ThemeManager.applySavedTheme(this)

        createInterface()
        initializeVoice()

        addMessage(
            "ARG AI",
            "¡Hola! Soy ARG AI. ¿En qué puedo ayudarte?"
        )

        selectInitialProvider()
        providerSetup.errors.firstOrNull()?.let {
            updateStatus(it, StatusKind.ERROR)
        }
    }

    private fun createInterface() {
        val dark = ThemeManager.isDark(this)
        val pageBackground = if (dark) Color.rgb(7, 17, 31) else Color.rgb(244, 248, 252)
        val foreground = if (dark) Color.WHITE else Color.rgb(25, 35, 50)
        val surface = if (dark) Color.rgb(16, 40, 61) else Color.WHITE
        val surfaceRaised = if (dark) Color.rgb(11, 29, 45) else Color.rgb(232, 240, 248)
        val muted = if (dark) Color.rgb(145, 164, 184) else Color.rgb(91, 109, 128)
        val accent = Color.rgb(67, 200, 255)

        window.statusBarColor = pageBackground
        window.navigationBarColor = pageBackground
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBackground)
            setPadding(dp(18), dp(12), dp(18), dp(10))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }

        val menuButton = iconButton(
            icon = R.drawable.ic_menu_24,
            description = "Abrir navegación",
            size = 44,
            fill = surfaceRaised,
            tint = foreground
        ).apply {
            setOnClickListener { openNavigationDrawer() }
        }
        header.addView(menuButton, LinearLayout.LayoutParams(dp(44), dp(44)))

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }

        val brandMark = FrameLayout(this).apply {
            background = roundedBackground(accent, dp(14).toFloat())
            addView(
                ImageView(this@MainActivity).apply {
                    setImageResource(R.drawable.ic_sparkle_24)
                    imageTintList = ColorStateList.valueOf(Color.rgb(7, 17, 31))
                    contentDescription = null
                    setPadding(dp(9), dp(9), dp(9), dp(9))
                },
                FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER)
            )
        }
        brand.addView(brandMark, LinearLayout.LayoutParams(dp(40), dp(40)))

        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        brandText.addView(TextView(this).apply {
            text = "ARG AI"
            textSize = 19f
            setTextColor(foreground)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        brandText.addView(TextView(this).apply {
            text = "Tu espacio inteligente"
            textSize = 12f
            setTextColor(muted)
        })
        brand.addView(brandText)

        header.addView(
            brand,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )

        themeButton = iconButton(
            icon = if (dark) R.drawable.ic_sun_24 else R.drawable.ic_moon_24,
            description = if (dark) "Cambiar a tema claro" else "Cambiar a tema oscuro",
            size = 44,
            fill = surfaceRaised,
            tint = accent
        ).apply {
            setOnClickListener {
                ThemeManager.toggleTheme(this@MainActivity)
                recreate()
            }
        }
        header.addView(themeButton, LinearLayout.LayoutParams(dp(44), dp(44)))
        mainLayout.addView(header)

        providerSpinner = Spinner(this)
        providerSpinner.adapter = object : ArrayAdapter<AIProviderType>(
            this,
            0,
            providerTypes
        ) {
            override fun getView(
                position: Int,
                convertView: View?,
                parent: ViewGroup
            ): View = createProviderItem(
                getItem(position) ?: AIProviderType.OPENAI,
                dropdown = false
            )

            override fun getDropDownView(
                position: Int,
                convertView: View?,
                parent: ViewGroup
            ): View = createProviderItem(
                getItem(position) ?: AIProviderType.OPENAI,
                dropdown = true
            )
        }
        providerSpinner.setPopupBackgroundDrawable(
            roundedBackground(surface, dp(16).toFloat(), Color.rgb(29, 58, 80))
        )
        providerSpinner.dropDownWidth = resources.displayMetrics.widthPixels - dp(48)
        providerSpinner.dropDownVerticalOffset = dp(4)

        providerSpinner.onItemSelectedListener =
            object : android.widget.AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: android.view.View?,
                    position: Int,
                    id: Long
                ) {
                    val selectedType = providerTypes.getOrNull(position)
                        ?: return

                    AISettings.selectProvider(
                        this@MainActivity,
                        selectedType
                    )

                    val available = AISettings.getProviderStatus(selectedType) ==
                        AISettings.ProviderStatus.AVAILABLE
                    updateStatus(
                        if (available) {
                            "${selectedType.displayName} seleccionado"
                        } else {
                            "Configurá la API Key de ${selectedType.displayName} para empezar."
                        },
                        if (available) StatusKind.INFO else StatusKind.WARNING
                    )
                }

                override fun onNothingSelected(
                    parent: android.widget.AdapterView<*>?
                ) = Unit
            }

        val modelCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(surface, dp(18).toFloat(), Color.rgb(29, 58, 80))
            setPadding(dp(16), dp(14), dp(16), dp(12))
        }

        modelCard.addView(TextView(this).apply {
            text = "MODELO ACTIVO"
            textSize = 11f
            letterSpacing = 0.12f
            setTextColor(muted)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        modelCard.addView(TextView(this).apply {
            text = "Elegí con qué IA querés conversar"
            textSize = 13f
            setTextColor(foreground)
            setPadding(0, dp(4), 0, dp(4))
        })

        val selectorSurface = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBackground(surfaceRaised, dp(14).toFloat())
            setPadding(dp(10), 0, dp(10), 0)
        }
        selectorSurface.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.ic_sparkle_24)
                imageTintList = ColorStateList.valueOf(accent)
                contentDescription = null
            },
            LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(8)
            }
        )
        selectorSurface.addView(
            providerSpinner,
            LinearLayout.LayoutParams(0, dp(52), 1f)
        )
        modelCard.addView(
            selectorSurface,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            ).apply {
                topMargin = dp(8)
            }
        )
        mainLayout.addView(
            modelCard,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        )

        statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBackground(surfaceRaised, dp(13).toFloat())
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        statusIndicator = View(this).apply {
            background = roundedBackground(accent, dp(5).toFloat())
        }
        statusProgress = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = ColorStateList.valueOf(accent)
            visibility = View.GONE
        }
        statusCard.addView(
            statusIndicator,
            LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(9)
            }
        )
        statusCard.addView(
            statusProgress,
            LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                marginEnd = dp(5)
            }
        )
        statusText = TextView(this).apply {
            text = "Preparando ARG AI…"
            textSize = 12f
            setTextColor(muted)
            maxLines = 2
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        statusCard.addView(
            statusText,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        mainLayout.addView(
            statusCard,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        )

        chatScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(0, dp(6), 0, dp(12))
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }

        chatLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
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
            ).apply {
                bottomMargin = dp(10)
            }
        )

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val inputContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBackground(surface, dp(20).toFloat(), Color.rgb(29, 58, 80))
            setPadding(dp(8), dp(6), dp(7), dp(6))
        }

        messageInput = EditText(this).apply {
            hint = "Escribí tu mensaje..."
            textSize = 16f
            setTextColor(foreground)
            setHintTextColor(muted)
            background = null
            setPadding(dp(10), dp(8), dp(6), dp(8))
            minLines = 1
            maxLines = 4
            setLineSpacing(dp(3).toFloat(), 1f)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            imeOptions = EditorInfo.IME_ACTION_SEND
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE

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

        micButton = iconButton(
            icon = R.drawable.ic_mic_24,
            description = "Usar dictado por voz",
            size = 44,
            fill = surfaceRaised,
            tint = accent
        ).apply {
            setOnClickListener {
                toggleVoice()
            }
        }
        inputContainer.addView(
            micButton,
            LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                marginEnd = dp(6)
            }
        )

        sendButton = iconButton(
            icon = R.drawable.ic_send_24,
            description = "Enviar mensaje",
            size = 46,
            fill = accent,
            tint = Color.rgb(7, 17, 31)
        ).apply {
            setOnClickListener {
                sendMessage()
            }
        }
        inputContainer.addView(sendButton, LinearLayout.LayoutParams(dp(46), dp(46)))
        composer.addView(inputContainer)
        composer.addView(TextView(this).apply {
            text = "ARG AI puede cometer errores. Revisá la información importante."
            textSize = 10.5f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, 0)
        })
        mainLayout.addView(composer)

        rootLayout = FrameLayout(this).apply {
            setBackgroundColor(pageBackground)
            addView(
                mainLayout,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }

        drawerOverlay = View(this).apply {
            setBackgroundColor(Color.BLACK)
            alpha = 0f
            visibility = View.GONE
            setOnClickListener { closeNavigationDrawer() }
        }
        rootLayout.addView(
            drawerOverlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        drawerPanel = createNavigationDrawer(dark)
        val drawerWidth = minOf(
            dp(320),
            resources.displayMetrics.widthPixels - dp(48)
        ).coerceAtLeast(dp(240))
        drawerPanel.translationX = -drawerWidth.toFloat()
        drawerPanel.visibility = View.GONE
        rootLayout.addView(
            drawerPanel,
            FrameLayout.LayoutParams(
                drawerWidth,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.START
            )
        )

        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(rootLayout)
        WindowInsetsControllerCompat(window, rootLayout).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(rootLayout)
    }

    private fun selectInitialProvider() {
        val selectedType = AISettings.getSelectedProvider(this)
        val selectedIndex = providerTypes.indexOf(selectedType)
            .coerceAtLeast(0)

        AISettings.selectProvider(this, selectedType)
        providerSpinner.setSelection(selectedIndex)
        val available = AISettings.getProviderStatus(selectedType) ==
            AISettings.ProviderStatus.AVAILABLE
        updateStatus(
            if (available) {
                "${selectedType.displayName} seleccionado"
            } else {
                "Configurá la API Key de ${selectedType.displayName} para empezar."
            },
            if (available) StatusKind.INFO else StatusKind.WARNING
        )
    }

    private fun createProviderItem(
        type: AIProviderType,
        dropdown: Boolean
    ): View {
        val available = AISettings.getProviderStatus(type) ==
            AISettings.ProviderStatus.AVAILABLE
        val accent = Color.rgb(67, 200, 255)
        val foreground = if (ThemeManager.isDark(this)) {
            Color.WHITE
        } else {
            Color.rgb(25, 35, 50)
        }
        val muted = if (ThemeManager.isDark(this)) {
            Color.rgb(145, 164, 184)
        } else {
            Color.rgb(91, 109, 128)
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(5), dp(7), dp(5))

            val badge = TextView(this@MainActivity).apply {
                text = type.displayName.first().toString()
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setTextColor(if (available) Color.rgb(7, 17, 31) else accent)
                background = roundedBackground(
                    if (available) accent else Color.rgb(29, 58, 80),
                    dp(11).toFloat()
                )
            }
            addView(badge, LinearLayout.LayoutParams(dp(36), dp(36)))

            val labels = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, dp(8), 0)
                addView(TextView(this@MainActivity).apply {
                    text = type.displayName
                    textSize = 14f
                    setTextColor(foreground)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                })
                if (dropdown) {
                    addView(TextView(this@MainActivity).apply {
                        text = if (available) "Configurado" else "Requiere API key"
                        textSize = 11f
                        setTextColor(if (available) accent else muted)
                        setPadding(0, dp(2), 0, 0)
                    })
                }
            }
            addView(
                labels,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )

            if (!dropdown) {
                addView(TextView(this@MainActivity).apply {
                    text = "⌄"
                    textSize = 20f
                    setTextColor(muted)
                    gravity = Gravity.CENTER
                }, LinearLayout.LayoutParams(dp(28), dp(36)))
            }
        }
    }

    private fun createNavigationDrawer(dark: Boolean): LinearLayout {
        val foreground = if (dark) Color.WHITE else Color.rgb(25, 35, 50)
        val muted = if (dark) Color.rgb(145, 164, 184) else Color.rgb(91, 109, 128)
        val surface = if (dark) Color.rgb(7, 17, 31) else Color.rgb(244, 248, 252)
        val accent = Color.rgb(67, 200, 255)

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(surface)
            elevation = dp(18).toFloat()

            val drawerHeader = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(22), dp(38), dp(22), dp(22))
            }
            val headerMark = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_sparkle_24)
                imageTintList = ColorStateList.valueOf(Color.rgb(7, 17, 31))
                background = roundedBackground(accent, dp(14).toFloat())
                setPadding(dp(11), dp(11), dp(11), dp(11))
                contentDescription = null
            }
            drawerHeader.addView(
                headerMark,
                LinearLayout.LayoutParams(dp(46), dp(46))
            )
            drawerHeader.addView(TextView(this@MainActivity).apply {
                text = "ARG AI"
                textSize = 24f
                setTextColor(foreground)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(0, dp(14), 0, dp(3))
            })
            drawerHeader.addView(TextView(this@MainActivity).apply {
                text = "Tu espacio inteligente"
                textSize = 13f
                setTextColor(muted)
            })
            addView(drawerHeader)

            val divider = View(this@MainActivity).apply {
                setBackgroundColor(if (dark) Color.rgb(29, 58, 80) else Color.rgb(220, 229, 238))
            }
            addView(
                divider,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(1)
                ).apply {
                    marginStart = dp(20)
                    marginEnd = dp(20)
                }
            )

            val menuItems = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(16), dp(12), dp(16))
            }
            addDrawerItem(
                menuItems,
                "Chat",
                "Conversación actual",
                R.drawable.ic_sparkle_24,
                foreground,
                muted
            ) {
                closeNavigationDrawer()
            }
            addDrawerItem(
                menuItems,
                "Mis proyectos",
                "Tus espacios de trabajo",
                R.drawable.ic_folder_24,
                foreground,
                muted
            ) {
                closeNavigationDrawer()
                openProjectManager()
            }
            addDrawerItem(
                menuItems,
                "Configurar proveedor",
                AISettings.getSelectedProvider().displayName,
                R.drawable.ic_key_24,
                foreground,
                muted
            ) {
                val type = AISettings.getSelectedProvider()
                closeNavigationDrawer()
                drawerPanel.post { showApiKeyDialog(type) }
            }
            val menuScroll = ScrollView(this@MainActivity).apply {
                isFillViewport = true
                addView(menuItems)
            }
            addView(
                menuScroll,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            )

            val footer = TextView(this@MainActivity).apply {
                text = "ARG AI  ·  Privado en tu dispositivo"
                textSize = 11f
                setTextColor(muted)
                setPadding(dp(22), dp(16), dp(22), dp(24))
            }
            addView(
                footer,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.BOTTOM
                }
            )
        }
    }

    private fun addDrawerItem(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        icon: Int,
        foreground: Int,
        muted: Int,
        onClick: () -> Unit
    ) {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rippleBackground(
                roundedBackground(Color.TRANSPARENT, dp(14).toFloat()),
                Color.rgb(67, 200, 255)
            )
            setPadding(dp(12), dp(10), dp(10), dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

        item.addView(
            ImageView(this).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(Color.rgb(67, 200, 255))
                contentDescription = null
            },
            LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                marginEnd = dp(14)
            }
        )
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 14f
                setTextColor(foreground)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            addView(TextView(this@MainActivity).apply {
                text = subtitle
                textSize = 11f
                setTextColor(muted)
                setPadding(0, dp(3), 0, 0)
            })
        }
        item.addView(labels)
        parent.addView(
            item,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(5)
            }
        )
    }

    private fun openNavigationDrawer() {
        drawerOverlay.visibility = View.VISIBLE
        drawerPanel.visibility = View.VISIBLE
        drawerOverlay.animate().alpha(0.58f).setDuration(180).start()
        drawerPanel.animate().translationX(0f).setDuration(220).start()
    }

    private fun closeNavigationDrawer() {
        drawerOverlay.animate()
            .alpha(0f)
            .setDuration(180)
            .withEndAction { drawerOverlay.visibility = View.GONE }
            .start()
        drawerPanel.animate()
            .translationX(-drawerPanel.width.toFloat())
            .setDuration(200)
            .withEndAction { drawerPanel.visibility = View.GONE }
            .start()
    }

    private fun iconButton(
        icon: Int,
        description: String,
        size: Int,
        fill: Int,
        tint: Int
    ): ImageView {
        return ImageView(this).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(tint)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(11), dp(11), dp(11), dp(11))
            background = rippleBackground(
                roundedBackground(fill, dp(size / 2).toFloat()),
                Color.WHITE
            )
            isClickable = true
            isFocusable = true
        }
    }

    private fun roundedBackground(
        color: Int,
        radius: Float,
        strokeColor: Int? = null
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            strokeColor?.let { setStroke(dp(1), it) }
        }
    }

    private fun rippleBackground(
        content: GradientDrawable,
        rippleColor: Int
    ): RippleDrawable {
        return RippleDrawable(
            ColorStateList.valueOf(
                Color.argb(
                    34,
                    Color.red(rippleColor),
                    Color.green(rippleColor),
                    Color.blue(rippleColor)
                )
            ),
            content,
            roundedBackground(Color.WHITE, dp(16).toFloat())
        )
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun updateStatus(message: String, kind: StatusKind) {
        if (!this::statusText.isInitialized) return

        statusText.text = message
        val dark = ThemeManager.isDark(this)
        val accent = Color.rgb(67, 200, 255)
        val muted = if (dark) {
            Color.rgb(145, 164, 184)
        } else {
            Color.rgb(91, 109, 128)
        }
        val (dotColor, cardColor, textColor) = when (kind) {
            StatusKind.INFO -> Triple(
                accent,
                if (dark) Color.rgb(11, 29, 45) else Color.rgb(232, 240, 248),
                muted
            )
            StatusKind.WARNING -> Triple(
                Color.rgb(255, 190, 96),
                if (dark) Color.rgb(48, 39, 27) else Color.rgb(255, 244, 220),
                if (dark) Color.rgb(255, 218, 164) else Color.rgb(117, 82, 25)
            )
            StatusKind.SUCCESS -> Triple(
                Color.rgb(101, 214, 164),
                if (dark) Color.rgb(18, 46, 43) else Color.rgb(230, 247, 239),
                if (dark) Color.rgb(177, 235, 208) else Color.rgb(35, 105, 75)
            )
            StatusKind.ERROR -> Triple(
                Color.rgb(255, 129, 137),
                if (dark) Color.rgb(54, 31, 39) else Color.rgb(253, 232, 234),
                if (dark) Color.rgb(255, 190, 194) else Color.rgb(143, 36, 48)
            )
            StatusKind.LOADING -> Triple(
                accent,
                if (dark) Color.rgb(11, 29, 45) else Color.rgb(232, 240, 248),
                muted
            )
        }
        statusText.setTextColor(textColor)
        statusCard.background = roundedBackground(cardColor, dp(13).toFloat())
        statusIndicator.background = roundedBackground(dotColor, dp(5).toFloat())
        statusProgress.indeterminateTintList = ColorStateList.valueOf(accent)
        statusProgress.visibility = if (kind == StatusKind.LOADING) View.VISIBLE else View.GONE
        statusIndicator.visibility = if (kind == StatusKind.LOADING) View.GONE else View.VISIBLE
    }

    private fun updateMicButton() {
        micButton.setImageResource(
            if (isListening) R.drawable.ic_stop_24 else R.drawable.ic_mic_24
        )
        micButton.imageTintList = ColorStateList.valueOf(
            if (isListening) Color.rgb(255, 129, 137) else Color.rgb(67, 200, 255)
        )
        micButton.contentDescription =
            if (isListening) "Detener dictado" else "Usar dictado por voz"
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
        val isAssistant = sender == "ARG AI"
        val foreground = if (dark) Color.WHITE else Color.rgb(25, 35, 50)
        val assistantSurface = if (dark) Color.rgb(16, 40, 61) else Color.WHITE
        val userSurface = if (dark) Color.rgb(21, 54, 79) else Color.rgb(220, 235, 248)
        val muted = if (dark) Color.rgb(145, 164, 184) else Color.rgb(91, 109, 128)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (isAssistant) Gravity.START else Gravity.END
            clipChildren = false
            clipToPadding = false
        }

        if (isAssistant) {
            val avatar = ImageView(this).apply {
                setImageResource(R.drawable.ic_sparkle_24)
                imageTintList = ColorStateList.valueOf(Color.rgb(67, 200, 255))
                background = roundedBackground(assistantSurface, dp(12).toFloat())
                setPadding(dp(8), dp(8), dp(8), dp(8))
                contentDescription = "ARG AI"
            }
            row.addView(
                avatar,
                LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    marginEnd = dp(9)
                }
            )
        }

        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(
                if (isAssistant) assistantSurface else userSurface,
                dp(18).toFloat()
            )
            setPadding(dp(15), dp(12), dp(15), dp(13))
        }
        bubble.addView(TextView(this).apply {
            text = if (isAssistant) "ARG AI" else "VOS"
            textSize = 10f
            letterSpacing = 0.1f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (isAssistant) Color.rgb(67, 200, 255) else muted)
            setPadding(0, 0, 0, dp(5))
        })
        bubble.addView(TextView(this).apply {
            text = message
            textSize = 15.5f
            setTextColor(foreground)
            setLineSpacing(dp(4).toFloat(), 1f)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            val textWidthRatio = if (isAssistant) 0.67f else 0.78f
            maxWidth = minOf(
                dp(440),
                (resources.displayMetrics.widthPixels * textWidthRatio).toInt()
            )
        })

        row.addView(
            bubble,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(15)
        }

        chatLayout.addView(row, params)
        row.alpha = 0f
        row.translationY = dp(10).toFloat()
        row.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(220)
            .start()

        chatScroll.post {
            chatScroll.smoothScrollTo(0, chatLayout.bottom)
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
        sendButton.alpha = 0.52f

        updateStatus("ARG AI está pensando…", StatusKind.LOADING)
        var providerNeedingKey: AIProviderType? = null

        lifecycleScope.launch {

            try {
                val response = withContext(Dispatchers.IO) {
                    AIEngine.sendMessage(message)
                }

                if (response.success) {
                    addMessage("ARG AI", response.text)

                    voiceManager?.speak(response.text)

                    updateStatus(
                        "Respuesta generada correctamente.",
                        StatusKind.SUCCESS
                    )
                } else {
                    val error = response.error
                        ?: "No se pudo obtener una respuesta de ${response.provider.displayName}."

                    addMessage(
                        "ARG AI",
                        error
                    )

                    val missingKey = AISettings.getProviderStatus(response.provider) ==
                        AISettings.ProviderStatus.NOT_CONFIGURED
                    updateStatus(
                        error,
                        if (missingKey) StatusKind.WARNING else StatusKind.ERROR
                    )

                    if (missingKey) {
                        providerNeedingKey = response.provider
                    }
                }

            } catch (e: Exception) {
                val error = e.message
                    ?: "Error de conexión con ${AISettings.getSelectedProvider().displayName}."

                addMessage(
                    "ARG AI",
                    error
                )

                updateStatus(error, StatusKind.ERROR)
            }

            isSending = false
            sendButton.isEnabled = true
            sendButton.alpha = 1f
            providerNeedingKey?.let(::showApiKeyDialog)
        }
    }

    private fun showApiKeyDialog(type: AIProviderType) {
        val input = EditText(this).apply {
            hint = "API Key de ${type.displayName}"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Configurar ${type.displayName}")
            .setMessage(
                "La clave se cifra y se guarda únicamente en este dispositivo."
            )
            .setView(input)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener {
                    val apiKey = input.text.toString().trim()

                    if (apiKey.isBlank()) {
                        input.error =
                            "Ingresá la API Key de ${type.displayName}."
                        return@setOnClickListener
                    }

                    try {
                        AISettings.saveApiKey(this, type, apiKey)
                        val setup = AIProviderFactory.configure(this)

                        if (type !in setup.connected) {
                            val error = setup.errors.firstOrNull()
                                ?: "No se pudo configurar ${type.displayName}."
                            input.error = error
                            updateStatus(error, StatusKind.ERROR)
                            return@setOnClickListener
                        }

                        input.text.clear()
                        updateStatus(
                            "${type.displayName} quedó configurado. Volvé a enviar tu mensaje.",
                            StatusKind.SUCCESS
                        )
                        dialog.dismiss()
                    } catch (e: Exception) {
                        val error = e.message
                            ?: "No se pudo guardar la API Key de ${type.displayName}."
                        input.error = error
                        updateStatus(error, StatusKind.ERROR)
                    }
                }
        }

        dialog.show()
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
                        updateMicButton()

                        sendMessage()
                    }
                }

                override fun onSpeechError(error: String) {
                    runOnUiThread {
                        isListening = false
                        updateMicButton()
                        updateStatus("Error de voz: $error", StatusKind.ERROR)
                    }
                }

                override fun onSpeechStarted() {
                    runOnUiThread {
                        isListening = true
                        updateMicButton()
                        updateStatus("Escuchando…", StatusKind.LOADING)
                    }
                }

                override fun onSpeechFinished() {
                    runOnUiThread {
                        isListening = false
                        updateMicButton()
                    }
                }
            }
        )
    }

    private fun toggleVoice() {

        if (isListening) {
            voiceManager?.stopListening()
            isListening = false
            updateMicButton()
            updateStatus("Dictado detenido.", StatusKind.INFO)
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

    @Deprecated("Use the navigation component back dispatcher when available.")
    override fun onBackPressed() {
        if (this::drawerPanel.isInitialized && drawerPanel.visibility == View.VISIBLE) {
            closeNavigationDrawer()
        } else {
            super.onBackPressed()
        }
    }
}
