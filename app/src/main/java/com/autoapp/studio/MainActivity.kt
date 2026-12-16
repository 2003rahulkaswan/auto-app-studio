package com.autoapp.studio

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    companion object {
        private const val PREFS_STUDIO = "autoapp_studio_prefs_v1"
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_GITHUB_TOKEN = "github_pat_token"
        private const val KEY_GITHUB_USER = "github_username"
        private const val DEFAULT_GITHUB_USER = "2003rahulkaswan"
    }

    private lateinit var rootFrame: FrameLayout
    private lateinit var splashView: FrameLayout
    private lateinit var studioScroll: ScrollView
    private lateinit var apiSetupOverlay: FrameLayout

    // Studio UI Views
    private lateinit var apiBadgeText: TextView
    private lateinit var appNameInput: EditText
    private lateinit var repoSlugInput: EditText
    private lateinit var requirementInput: EditText
    private lateinit var aiBlueprintStatusText: TextView
    private lateinit var buildPipelineStatusText: TextView
    private lateinit var openActionsBtn: Button
    private lateinit var autoFixBuildBtn: Button

    // API Setup Overlay Views
    private lateinit var geminiKeyInput: EditText
    private lateinit var githubTokenInput: EditText
    private lateinit var githubUserInput: EditText
    private lateinit var setupModalStatusText: TextView

    // Generated Project State
    private var generatedAppLabel: String = ""
    private var generatedPermissions: List<String> = emptyList()
    private var generatedLogoXml: String = ""
    private var generatedMainActivityKt: String = ""
    private var lastBuiltRepoSlug: String = ""
    private var lastFailedRunId: Long = 0L

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildAllViews()

        mainHandler.postDelayed({
            if (!isFinishing && !isDestroyed) {
                finishSplashScreen()
            }
        }, 2800L)
    }

    override fun onResume() {
        super.onResume()
        if (::apiBadgeText.isInitialized) {
            refreshApiStatusBadge()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun cardBg(fillHex: String = "#111827", strokeHex: String = "#1E293B", radiusDp: Int = 16): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun inputBg(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor("#090D16"))
            setStroke(dp(1), Color.parseColor("#334155"))
        }
    }

    private fun btnBg(colorHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor(colorHex))
        }
    }

    private fun getSavedGeminiKey(): String =
        getSharedPreferences(PREFS_STUDIO, Context.MODE_PRIVATE).getString(KEY_GEMINI_API, "")?.trim() ?: ""

    private fun getSavedGithubToken(): String =
        getSharedPreferences(PREFS_STUDIO, Context.MODE_PRIVATE).getString(KEY_GITHUB_TOKEN, "")?.trim() ?: ""

    private fun getSavedGithubUser(): String =
        getSharedPreferences(PREFS_STUDIO, Context.MODE_PRIVATE)
            .getString(KEY_GITHUB_USER, DEFAULT_GITHUB_USER)?.trim()
            ?.ifEmpty { DEFAULT_GITHUB_USER } ?: DEFAULT_GITHUB_USER

    private fun buildAllViews() {
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#090D16"))
        }

        studioScroll = buildMainStudioScreen()
        apiSetupOverlay = buildApiSetupOverlay()
        splashView = buildCyberSplashScreen()

        studioScroll.visibility = View.GONE
        apiSetupOverlay.visibility = View.GONE

        rootFrame.addView(studioScroll, FrameLayout.LayoutParams(-1, -1))
        rootFrame.addView(apiSetupOverlay, FrameLayout.LayoutParams(-1, -1))
        rootFrame.addView(splashView, FrameLayout.LayoutParams(-1, -1))

        setContentView(rootFrame)
    }

    private fun finishSplashScreen() {
        studioScroll.visibility = View.VISIBLE
        studioScroll.alpha = 0f
        studioScroll.animate().alpha(1f).setDuration(300L).start()

        splashView.animate()
            .alpha(0f)
            .setDuration(320L)
            .withEndAction {
                splashView.visibility = View.GONE
                refreshApiStatusBadge()
            }
            .start()
    }

    /* ============================================================================
     * 1. FUTURISTIC CYBER-AI OPENING SPLASH SCREEN
     * ========================================================================== */
    private fun buildCyberSplashScreen(): FrameLayout {
        val container = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#060913"),
                    Color.parseColor("#0F172A"),
                    Color.parseColor("#1E1B4B")
                )
            )
        }

        val stack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(24), dp(26), dp(24))
        }

        val pill = TextView(this).apply {
            text = "GEMINI AI + GITHUB + CHROME ENGINE"
            textSize = 10.5f
            letterSpacing = 0.14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            background = cardBg("#0F172A", "#0284C7", 50)
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }

        val logoBox = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(164), dp(164)).apply {
                topMargin = dp(24)
                bottomMargin = dp(18)
            }
        }

        val glowRing = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1A38BDF8"))
                setStroke(dp(2), Color.parseColor("#6366F1"))
            }
        }

        ObjectAnimator.ofPropertyValuesHolder(
            glowRing,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1.08f, 0.92f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1.08f, 0.92f)
        ).apply {
            duration = 1400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        val logoGraphic = CyberStudioLogoView(this)
        logoBox.addView(glowRing, FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER))
        logoBox.addView(logoGraphic, FrameLayout.LayoutParams(dp(112), dp(112), Gravity.CENTER))

        val appTitle = TextView(this).apply {
            text = "AUTOAPP STUDIO AI"
            textSize = 25f
            letterSpacing = 0.08f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val appSub = TextView(this).apply {
            text = "Prompt to APK Builder & Autonomous Console Helper"
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(24))
        }

        val progressCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = cardBg("#0F172A", "#334155", 16)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }

        val stepTxt = TextView(this).apply {
            text = "Booting Gemini Code Architect..."
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#A5F3FC"))
            setPadding(0, 0, 0, dp(10))
        }

        val barW = dp(215)
        val barH = dp(6)
        val track = FrameLayout(this).apply {
            background = cardBg("#1E293B", "#1E293B", 6)
        }
        val fill = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#0284C7"), Color.parseColor("#6366F1"), Color.parseColor("#A855F7"))
            ).apply { cornerRadius = dp(6).toFloat() }
        }
        track.addView(fill, FrameLayout.LayoutParams(0, barH))

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2700L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val lp = fill.layoutParams
                lp.width = (barW * f).toInt()
                fill.layoutParams = lp
                stepTxt.text = when {
                    f < 0.35f -> "Booting Gemini Code Architect..."
                    f < 0.72f -> "Syncing GitHub Cloud APK Pipeline..."
                    else -> "Studio Ready!"
                }
            }
            start()
        }

        progressCard.addView(stepTxt)
        progressCard.addView(track, LinearLayout.LayoutParams(barW, barH))

        stack.addView(pill)
        stack.addView(logoBox)
        stack.addView(appTitle)
        stack.addView(appSub)
        stack.addView(progressCard)

        container.addView(stack, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        return container
    }

    private inner class CyberStudioLogoView(ctx: Context) : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val hexPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
            color = Color.parseColor("#38BDF8")
        }
        private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(cx, cy) * 0.94f

            bgPaint.shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.parseColor("#090D16"), Color.parseColor("#1E1B4B")),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r * 0.88f, strokePaint)

            val hr = r * 0.62f
            val hex = Path().apply {
                moveTo(cx, cy - hr)
                lineTo(cx + hr * 0.86f, cy - hr * 0.5f)
                lineTo(cx + hr * 0.86f, cy + hr * 0.5f)
                lineTo(cx, cy + hr)
                lineTo(cx - hr * 0.86f, cy + hr * 0.5f)
                lineTo(cx - hr * 0.86f, cy - hr * 0.5f)
                close()
            }
            hexPaint.shader = LinearGradient(
                cx - hr, cy - hr, cx + hr, cy + hr,
                intArrayOf(Color.parseColor("#0284C7"), Color.parseColor("#6366F1"), Color.parseColor("#9333EA")),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(hex, hexPaint)

            val sr = hr * 0.58f
            val ir = sr * 0.28f
            val spark = Path().apply {
                moveTo(cx, cy - sr)
                lineTo(cx + ir, cy - ir)
                lineTo(cx + sr, cy)
                lineTo(cx + ir, cy + ir)
                lineTo(cx, cy + sr)
                lineTo(cx - ir, cy + ir)
                lineTo(cx - sr, cy)
                lineTo(cx - ir, cy - ir)
                close()
            }
            canvas.drawPath(spark, starPaint)
        }
    }

    /* ============================================================================
     * 2. MAIN AUTOAPP STUDIO WORKSPACE
     * ========================================================================== */
    private fun buildMainStudioScreen(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#090D16"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(30))
        }

        // Top Header + 1-Time API Setup Button
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val mainTitle = TextView(this).apply {
            text = "AutoApp Studio AI"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        apiBadgeText = TextView(this).apply {
            text = "Setup Gemini Key & GitHub Token"
            textSize = 11.5f
            setTextColor(Color.parseColor("#FBBF24"))
        }
        titleCol.addView(mainTitle)
        titleCol.addView(apiBadgeText)

        val setupBtn = Button(this).apply {
            text = "API Keys"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = btnBg("#6366F1")
            setOnClickListener {
                geminiKeyInput.setText(getSavedGeminiKey())
                githubTokenInput.setText(getSavedGithubToken())
                githubUserInput.setText(getSavedGithubUser())
                setupModalStatusText.text = ""
                apiSetupOverlay.visibility = View.VISIBLE
            }
        }
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
        topBar.addView(setupBtn, LinearLayout.LayoutParams(dp(92), dp(38)))

        // Chrome & Google Console Autonomous Helper Bar
        val consoleCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg("#0F172A", "#0284C7", 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val consoleHdr = TextView(this).apply {
            text = "Chrome & Google Console Auto-Assistant"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
        }
        val consoleSub = TextView(this).apply {
            text = "Enable Accessibility Helper to auto-open Chrome and assist on Google AI Studio, GitHub, Firebase & Play Console:"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(3), 0, dp(8))
        }
        val consoleBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val enableAccBtn = Button(this).apply {
            text = "Enable Helper"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = btnBg("#0284C7")
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                Toast.makeText(this@MainActivity, "Turn ON 'AutoApp Studio AI Helper'", Toast.LENGTH_LONG).show()
            }
        }
        val openFirebaseBtn = Button(this).apply {
            text = "Firebase"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = btnBg("#D97706")
            setOnClickListener {
                val pName = appNameInput.text.toString().trim()
                StudioBridge.prepareConsoleTask("https://console.firebase.google.com/", "Firebase Console", pName)
                StudioBridge.launchChromeForce(this@MainActivity, "https://console.firebase.google.com/")
            }
        }
        val openPlayConsoleBtn = Button(this).apply {
            text = "Play Console"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = btnBg("#059669")
            setOnClickListener {
                StudioBridge.prepareConsoleTask("https://play.google.com/console/", "Play Console")
                StudioBridge.launchChromeForce(this@MainActivity, "https://play.google.com/console/")
            }
        }
        consoleBtnRow.addView(enableAccBtn, LinearLayout.LayoutParams(0, dp(36), 1.2f).apply { rightMargin = dp(6) })
        consoleBtnRow.addView(openFirebaseBtn, LinearLayout.LayoutParams(0, dp(36), 1f).apply { rightMargin = dp(6) })
        consoleBtnRow.addView(openPlayConsoleBtn, LinearLayout.LayoutParams(0, dp(36), 1f))

        consoleCard.addView(consoleHdr)
        consoleCard.addView(consoleSub)
        consoleCard.addView(consoleBtnRow)

        // STEP 1 CARD: GEMINI AI APP REQUIREMENT STUDIO
        val step1Card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg("#111827", "#334155", 16)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val s1Title = TextView(this).apply {
            text = "1. Describe Your New App (Inbuilt Gemini AI)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#A5F3FC"))
        }

        // Quick App Templates
        val templatesRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(10))
        }
        val templates = listOf(
            "Shopping + Cart" to Triple(
                "SmartKart Store",
                "smartkart-store-apk",
                "Create a complete Shopping & Cart Android app with product catalog (electronics, groceries, fashion), search bar, Add to Cart with quantity +/- controls, live total bill calculation, saved order history, and 1-tap WhatsApp order checkout."
            ),
            "Live GPS Tracker" to Triple(
                "FieldTrack Live",
                "fieldtrack-live-apk",
                "Create a Field Staff Attendance & Live GPS Location Android app with Duty Check-In and Check-Out buttons, real-time latitude/longitude & speed display using Android LocationManager, trip distance tracker, and 1-tap WhatsApp/Clipboard live Google Maps link sharing."
            ),
            "Hisab Ledger" to Triple(
                "Vyapar Hisab Pro",
                "vyapar-hisab-apk",
                "Create a Business Khata & Billing Android app with customer credit/debit entries, automatic balance calculation, invoice generator, search filter, and WhatsApp payment reminder sharing."
            )
        )
        for ((chipTitle, triple) in templates) {
            val chip = TextView(this).apply {
                text = chipTitle
                textSize = 10.5f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
                background = cardBg("#0F172A", "#0284C7", 8)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                setOnClickListener {
                    appNameInput.setText(triple.first)
                    repoSlugInput.setText(triple.second)
                    requirementInput.setText(triple.third)
                }
            }
            templatesRow.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(5) })
        }

        val nameRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        appNameInput = EditText(this).apply {
            hint = "App Name (e.g. SmartKart)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            background = inputBg()
            setPadding(dp(12), dp(11), dp(12), dp(11))
        }
        repoSlugInput = EditText(this).apply {
            hint = "Repo (e.g. smartkart-apk)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            background = inputBg()
            setPadding(dp(12), dp(11), dp(12), dp(11))
        }
        nameRow.addView(appNameInput, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
        nameRow.addView(repoSlugInput, LinearLayout.LayoutParams(0, -2, 1f))

        requirementInput = EditText(this).apply {
            hint = "Apne app ki poori requirement yahan Hindi ya English mein likhein..."
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            background = inputBg()
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        val generateCodeBtn = Button(this).apply {
            text = "GENERATE FULL APP CODE WITH GEMINI AI"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = btnBg("#6366F1")
            setOnClickListener { generateFullAppWithGemini() }
        }

        aiBlueprintStatusText = TextView(this).apply {
            text = "Ready: Enter app requirement or tap a preset above."
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dp(10), 0, 0)
        }

        step1Card.addView(s1Title)
        step1Card.addView(templatesRow)
        step1Card.addView(nameRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        step1Card.addView(requirementInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        step1Card.addView(generateCodeBtn, LinearLayout.LayoutParams(-1, dp(46)))
        step1Card.addView(aiBlueprintStatusText)

        // STEP 2 CARD: 1-CLICK GITHUB AUTO-REPO, APK BUILDER & ERROR AUTO-FIXER
        val step2Card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg("#111827", "#334155", 16)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val s2Title = TextView(this).apply {
            text = "2. 1-Click GitHub Auto-Builder & AI Error Fixer"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
        }

        val autoBuildBtn = Button(this).apply {
            text = "AUTO-CREATE GITHUB REPO & BUILD APK"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = btnBg("#059669")
            setOnClickListener { deployToGithubAndBuildApk() }
        }

        buildPipelineStatusText = TextView(this).apply {
            text = "Generate code in Step 1 first, then tap above to build APK automatically."
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, dp(10), 0, dp(10))
        }

        val postBuildRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        openActionsBtn = Button(this).apply {
            text = "Open APK Download"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = btnBg("#0284C7")
            setOnClickListener {
                val user = getSavedGithubUser()
                val repo = lastBuiltRepoSlug.ifEmpty { sanitizeRepoSlug(repoSlugInput.text.toString()) }
                val url = "https://github.com/$user/$repo/actions"
                StudioBridge.launchChromeForce(this@MainActivity, url)
            }
        }
        autoFixBuildBtn = Button(this).apply {
            text = "Auto-Fix Error (AI)"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = btnBg("#D97706")
            setOnClickListener { autoRepairFailedBuildWithGemini() }
        }
        postBuildRow.addView(openActionsBtn, LinearLayout.LayoutParams(0, dp(40), 1.1f).apply { rightMargin = dp(8) })
        postBuildRow.addView(autoFixBuildBtn, LinearLayout.LayoutParams(0, dp(40), 1f))

        step2Card.addView(s2Title)
        step2Card.addView(autoBuildBtn, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        step2Card.addView(buildPipelineStatusText)
        step2Card.addView(postBuildRow)

        root.addView(topBar)
        root.addView(consoleCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        root.addView(step1Card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        root.addView(step2Card, LinearLayout.LayoutParams(-1, -2))

        scroll.addView(root)
        return scroll
    }

    private fun refreshApiStatusBadge() {
        val hasGemini = getSavedGeminiKey().isNotEmpty()
        val hasGh = getSavedGithubToken().isNotEmpty()
        if (hasGemini && hasGh) {
            apiBadgeText.text = "Connected: Gemini AI + GitHub (${getSavedGithubUser()})"
            apiBadgeText.setTextColor(Color.parseColor("#34D399"))
        } else {
            apiBadgeText.text = "Tap 'API Keys' to set Gemini Key & GitHub Token"
            apiBadgeText.setTextColor(Color.parseColor("#FBBF24"))
        }
    }

    /* ============================================================================
     * 3. ONE-TIME API KEYS SETUP MODAL (GEMINI + GITHUB TOKEN)
     * ========================================================================== */
    private fun buildApiSetupOverlay(): FrameLayout {
        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#CC000000"))
            setPadding(dp(18), dp(26), dp(18), dp(26))
            isClickable = true
        }

        val scroll = ScrollView(this).apply {
            background = cardBg("#111827", "#6366F1", 18)
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        val hdrRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val title = TextView(this).apply {
            text = "1-Time Studio API Setup"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        val closeBtn = Button(this).apply {
            text = "Close"
            textSize = 12f
            setTextColor(Color.WHITE)
            background = btnBg("#475569")
            setOnClickListener { apiSetupOverlay.visibility = View.GONE }
        }
        hdrRow.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        hdrRow.addView(closeBtn, LinearLayout.LayoutParams(dp(74), dp(34)))

        val getKeysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(12))
        }
        val openAiStudioBtn = Button(this).apply {
            text = "Get Gemini Key"
            textSize = 11.5f
            setTextColor(Color.WHITE)
            background = btnBg("#0284C7")
            setOnClickListener {
                StudioBridge.prepareConsoleTask("https://aistudio.google.com/app/apikey", "Get Gemini Key")
                StudioBridge.launchChromeForce(this@MainActivity, "https://aistudio.google.com/app/apikey")
            }
        }
        val openGhTokenBtn = Button(this).apply {
            text = "Get GitHub Token"
            textSize = 11.5f
            setTextColor(Color.WHITE)
            background = btnBg("#059669")
            setOnClickListener {
                StudioBridge.prepareConsoleTask("https://github.com/settings/tokens/new", "GitHub Token")
                StudioBridge.launchChromeForce(this@MainActivity, "https://github.com/settings/tokens/new")
            }
        }
        getKeysRow.addView(openAiStudioBtn, LinearLayout.LayoutParams(0, dp(38), 1f).apply { rightMargin = dp(8) })
        getKeysRow.addView(openGhTokenBtn, LinearLayout.LayoutParams(0, dp(38), 1f))

        geminiKeyInput = EditText(this).apply {
            hint = "Paste Gemini API Key (AIzaSy...)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            background = inputBg()
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        githubTokenInput = EditText(this).apply {
            hint = "Paste GitHub Token (repo + workflow scope)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            background = inputBg()
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        githubUserInput = EditText(this).apply {
            hint = "GitHub Username (e.g. 2003rahulkaswan)"
            setText(getSavedGithubUser())
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            background = inputBg()
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }

        val saveKeysBtn = Button(this).apply {
            text = "SAVE CREDENTIALS"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = btnBg("#6366F1")
            setOnClickListener {
                val gKey = geminiKeyInput.text.toString().trim()
                val ghTok = githubTokenInput.text.toString().trim()
                val ghUsr = githubUserInput.text.toString().trim().ifEmpty { DEFAULT_GITHUB_USER }
                getSharedPreferences(PREFS_STUDIO, Context.MODE_PRIVATE).edit()
                    .putString(KEY_GEMINI_API, gKey)
                    .putString(KEY_GITHUB_TOKEN, ghTok)
                    .putString(KEY_GITHUB_USER, ghUsr)
                    .apply()
                refreshApiStatusBadge()
                setupModalStatusText.text = "Saved! Ready to generate & build APKs."
                Toast.makeText(this@MainActivity, "API Credentials Saved", Toast.LENGTH_SHORT).show()
            }
        }

        setupModalStatusText = TextView(this).apply {
            text = ""
            textSize = 12f
            setTextColor(Color.parseColor("#34D399"))
            setPadding(0, dp(8), 0, 0)
        }

        box.addView(hdrRow)
        box.addView(getKeysRow)
        box.addView(geminiKeyInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        box.addView(githubTokenInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        box.addView(githubUserInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        box.addView(saveKeysBtn, LinearLayout.LayoutParams(-1, dp(46)))
        box.addView(setupModalStatusText)

        scroll.addView(box)
        backdrop.addView(scroll, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        return backdrop
    }

    /* ============================================================================
     * 4. INBUILT GEMINI AI FULL ANDROID APP GENERATOR
     * ========================================================================== */
    private fun sanitizeRepoSlug(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9-]+"), "-")
            .trim('-')
        return if (cleaned.isEmpty()) "auto-generated-app" else cleaned
    }

    private fun generateFullAppWithGemini() {
        val geminiKey = getSavedGeminiKey()
        if (geminiKey.isEmpty()) {
            aiBlueprintStatusText.text = "Please set your Gemini API Key first (Tap 'API Keys' at top right)."
            apiSetupOverlay.visibility = View.VISIBLE
            return
        }

        val appName = appNameInput.text.toString().trim().ifEmpty { "Smart Generated App" }
        val reqText = requirementInput.text.toString().trim()
        if (reqText.isEmpty()) {
            aiBlueprintStatusText.text = "Please enter what kind of app you want to build."
            return
        }
        if (repoSlugInput.text.toString().trim().isEmpty()) {
            repoSlugInput.setText(sanitizeRepoSlug(appName))
        }

        aiBlueprintStatusText.text = "Gemini AI is architecting full Kotlin code, Logo XML & Manifest..."
        aiBlueprintStatusText.setTextColor(Color.parseColor("#38BDF8"))

        val systemInstruction = """
            You are a Senior Android Architect. Generate a complete, 100% compilable single-module Android app in Kotlin.
            STRICT RULES:
            1. Package name MUST be: com.autoapp.generated
            2. MainActivity MUST extend androidx.activity.ComponentActivity.
            3. Use ONLY standard Android SDK classes (android.widget.*, android.graphics.*, android.os.*, android.content.*, android.location.*, android.net.*, org.json.*, SharedPreferences) and androidx.activity.ComponentActivity. DO NOT import any third-party libraries (no Retrofit, no Compose, no Room, no Glide, no Gson, no Material3) so Gradle builds cleanly with zero missing dependencies.
            4. Build a rich, modern programmatic UI with cards, buttons, inputs, status feedback, and working interactive features matching the user's requirement.
            5. Return ONLY a raw JSON object (no markdown fences) with exact keys:
               {
                 "appLabel": "$appName",
                 "permissions": ["android.permission.INTERNET"],
                 "logoXml": "<vector ...>...</vector>",
                 "mainActivityKt": "package com.autoapp.generated\n..."
               }
        """.trimIndent()

        val userPrompt = "App Name: $appName\nUser Requirement:$reqText"

        thread {
            val result = callGeminiJsonApi(geminiKey, "$systemInstruction\n\n$userPrompt")
            runOnUiThread {
                if (result == null) {
                    aiBlueprintStatusText.text = "Gemini API error. Check your API Key or internet connection."
                    aiBlueprintStatusText.setTextColor(Color.parseColor("#F87171"))
                    return@runOnUiThread
                }
                try {
                    val cleanJson = extractCleanJsonObject(result)
                    val obj = JSONObject(cleanJson)
                    generatedAppLabel = obj.optString("appLabel", appName).ifEmpty { appName }
                    val permArr = obj.optJSONArray("permissions") ?: JSONArray()
                    val perms = mutableListOf<String>()
                    for (i in 0 until permArr.length()) {
                        val p = permArr.optString(i, "").trim()
                        if (p.startsWith("android.permission.")) perms.add(p)
                    }
                    if (!perms.contains("android.permission.INTERNET")) {
                        perms.add("android.permission.INTERNET")
                    }
                    generatedPermissions = perms
                    generatedLogoXml = obj.optString("logoXml", "").trim().ifEmpty { defaultFallbackLogoXml() }
                    generatedMainActivityKt = obj.optString("mainActivityKt", "").trim()

                    if (!generatedMainActivityKt.contains("class MainActivity")) {
                        aiBlueprintStatusText.text = "AI output incomplete. Tap 'GENERATE' once more."
                        aiBlueprintStatusText.setTextColor(Color.parseColor("#FBBF24"))
                        return@runOnUiThread
                    }

                    val linesCount = generatedMainActivityKt.lines().size
                    aiBlueprintStatusText.text =
                        "Ready! Generated '$generatedAppLabel' ($linesCount lines Kotlin + Custom Logo +${perms.size} permissions). Tap Step 2 to build APK!"
                    aiBlueprintStatusText.setTextColor(Color.parseColor("#34D399"))
                } catch (e: Exception) {
                    aiBlueprintStatusText.text = "Parse error: ${e.localizedMessage}. Tap Generate again."
                    aiBlueprintStatusText.setTextColor(Color.parseColor("#F87171"))
                }
            }
        }
    }

    private fun callGeminiJsonApi(apiKey: String, fullPrompt: String): String? {
        val models = listOf("gemini-2.5-flash", "gemini-2.0-flash")
        for (model in models) {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 25000
                    readTimeout = 45000
                    doOutput = true
                }
                val partObj = JSONObject().put("text", fullPrompt)
                val partsArr = JSONArray().put(partObj)
                val contentObj = JSONObject().put("parts", partsArr)
                val contentsArr = JSONArray().put(contentObj)
                val genConfig = JSONObject().put("responseMimeType", "application/json")
                val body = JSONObject()
                    .put("contents", contentsArr)
                    .put("generationConfig", genConfig)

                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) {
                    val respStr = conn.inputStream.bufferedReader().use { it.readText() }
                    val root = JSONObject(respStr)
                    val text = root.getJSONArray("candidates")
                        .getJSONObject(0)
                        .getJSONObject("content")
                        .getJSONArray("parts")
                        .getJSONObject(0)
                        .getString("text")
                    if (text.isNotEmpty()) return text
                }
            } catch (_: Exception) {}
        }
        return null
    }

    private fun extractCleanJsonObject(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```")) {
            s = s.removePrefix("```json").removePrefix("```").trim()
            if (s.endsWith("```")) {
                s = s.removeSuffix("```").trim()
            }
        }
        val firstBrace = s.indexOf('{')
        val lastBrace = s.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return s.substring(firstBrace, lastBrace + 1)
        }
        return s
    }

    private fun defaultFallbackLogoXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        append("<vector xmlns:android=\"[http://schemas.android.com/apk/res/android](http://schemas.android.com/apk/res/android)\"\n")
        append("    android:width=\"108dp\" android:height=\"108dp\"\n")
        append("    android:viewportWidth=\"108\" android:viewportHeight=\"108\">\n")
        append("    <path android:fillColor=\"#0284C7\" android:pathData=\"M0,0h108v108h-108z\" />\n")
        append("    <path android:fillColor=\"#FFFFFF\" android:pathData=\"M54,28 L76,54 L54,80 L32,54 Z\" />\n")
        append("</vector>\n")
    }

    /* ============================================================================
     * 5. 1-CLICK GITHUB AUTO-REPO, MULTI-FILE COMMITTER & APK BUILD POLLING
     * ========================================================================== */
    private fun deployToGithubAndBuildApk() {
        val ghToken = getSavedGithubToken()
        val ghUser = getSavedGithubUser()
        if (ghToken.isEmpty()) {
            buildPipelineStatusText.text = "Please save your GitHub Token first (Tap 'API Keys' at top right)."
            apiSetupOverlay.visibility = View.VISIBLE
            return
        }
        if (generatedMainActivityKt.isEmpty()) {
            buildPipelineStatusText.text = "Generate app code in Step 1 first!"
            return
        }

        val repoSlug = sanitizeRepoSlug(repoSlugInput.text.toString().ifEmpty { generatedAppLabel })
        repoSlugInput.setText(repoSlug)
        lastBuiltRepoSlug = repoSlug

        buildPipelineStatusText.text = "Step 1/3: Creating GitHub repository '$ghUser/$repoSlug'..."
        buildPipelineStatusText.setTextColor(Color.parseColor("#38BDF8"))

        thread {
            val repoCreatedOrExists = ensureGithubRepository(ghToken, ghUser, repoSlug, generatedAppLabel)
            if (!repoCreatedOrExists) {
                runOnUiThread {
                    buildPipelineStatusText.text = "Failed to create repo. Ensure GitHub Token has 'repo' & 'workflow' scopes."
                    buildPipelineStatusText.setTextColor(Color.parseColor("#F87171"))
                }
                return@thread
            }

            runOnUiThread {
                buildPipelineStatusText.text = "Step 2/3: Committing Gradle, Logo, Manifest & Kotlin files..."
            }

            val filesToCommit = buildGeneratedProjectFilesMap()
            for ((filePath, content) in filesToCommit) {
                val ok = commitFileToGithub(ghToken, ghUser, repoSlug, filePath, content, "AutoApp Studio AI: $filePath")
                if (!ok) {
                    runOnUiThread {
                        buildPipelineStatusText.text = "Failed committing '$filePath'. Check token 'workflow' permission."
                        buildPipelineStatusText.setTextColor(Color.parseColor("#F87171"))
                    }
                    return@thread
                }
            }

            runOnUiThread {
                buildPipelineStatusText.text = "Step 3/3: All files pushed! GitHub Actions is building your APK..."
                buildPipelineStatusText.setTextColor(Color.parseColor("#A5F3FC"))
            }

            pollGithubActionsBuild(ghToken, ghUser, repoSlug)
        }
    }

    private fun buildGeneratedProjectFilesMap(): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()

        map["settings.gradle"] = buildString {
            append("pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\n")
            append("dependencyResolutionManagement {\n")
            append("    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)\n")
            append("    repositories { google(); mavenCentral() }\n")
            append("}\n")
            append("rootProject.name = \"GeneratedApp\"\n")
            append("include ':app'\n")
        }

        map["gradle.properties"] = buildString {
            append("org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8\n")
            append("android.useAndroidX=true\n")
            append("kotlin.code.style=official\n")
            append("android.nonTransitiveRClass=true\n")
        }

        map["build.gradle"] = buildString {
            append("plugins {\n")
            append("    id 'com.android.application' version '8.5.0' apply false\n")
            append("    id 'org.jetbrains.kotlin.android' version '1.9.24' apply false\n")
            append("}\n")
        }

        map["app/build.gradle"] = buildString {
            append("plugins {\n")
            append("    id 'com.android.application'\n")
            append("    id 'org.jetbrains.kotlin.android'\n")
            append("}\n")
            append("android {\n")
            append("    namespace 'com.autoapp.generated'\n")
            append("    compileSdk 34\n")
            append("    defaultConfig {\n")
            append("        applicationId \"com.autoapp.generated\"\n")
            append("        minSdk 24\n")
            append("        targetSdk 34\n")
            append("        versionCode 1\n")
            append("        versionName \"1.0\"\n")
            append("    }\n")
            append("    compileOptions {\n")
            append("        sourceCompatibility JavaVersion.VERSION_17\n")
            append("        targetCompatibility JavaVersion.VERSION_17\n")
            append("    }\n")
            append("    kotlinOptions { jvmTarget = '17' }\n")
            append("}\n")
            append("dependencies {\n")
            append("    implementation 'androidx.core:core-ktx:1.13.1'\n")
            append("    implementation 'androidx.activity:activity-ktx:1.9.0'\n")
            append("}\n")
        }

        map["app/src/main/res/drawable/ic_app_logo.xml"] = generatedLogoXml

        val safeLabel = generatedAppLabel.replace("\"", "")
        map["app/src/main/AndroidManifest.xml"] = buildString {
            append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
            append("<manifest xmlns:android=\"[http://schemas.android.com/apk/res/android](http://schemas.android.com/apk/res/android)\">\n")
            for (perm in generatedPermissions) {
                append("    <uses-permission android:name=\"$perm\" />\n")
            }
            append("    <application\n")
            append("        android:allowBackup=\"true\"\n")
            append("        android:icon=\"@drawable/ic_app_logo\"\n")
            append("        android:label=\"$safeLabel\"\n")
            append("        android:roundIcon=\"@drawable/ic_app_logo\"\n")
            append("        android:supportsRtl=\"true\"\n")
            append("        android:theme=\"@android:style/Theme.Material.Light.NoActionBar\">\n")
            append("        <activity android:name=\".MainActivity\" android:exported=\"true\">\n")
            append("            <intent-filter>\n")
            append("                <action android:name=\"android.intent.action.MAIN\" />\n")
            append("                <category android:name=\"android.intent.category.LAUNCHER\" />\n")
            append("            </intent-filter>\n")
            append("        </activity>\n")
            append("    </application>\n")
            append("</manifest>\n")
        }

        map["app/src/main/java/com/autoapp/generated/MainActivity.kt"] = generatedMainActivityKt

        // Commit workflow LAST so Actions triggers after all files exist
        map[".github/workflows/build-apk.yml"] = buildString {
            append("name: Build Generated APK\n")
            append("on:\n")
            append("  workflow_dispatch:\n")
            append("  push:\n")
            append("    branches: [ main ]\n")
            append("jobs:\n")
            append("  build:\n")
            append("    runs-on: ubuntu-latest\n")
            append("    steps:\n")
            append("      - uses: actions/checkout@v4\n")
            append("      - uses: actions/setup-java@v4\n")
            append("        with:\n")
            append("          java-version: '17'\n")
            append("          distribution: 'temurin'\n")
            append("      - uses: gradle/actions/setup-gradle@v4\n")
            append("        with:\n")
            append("          gradle-version: '8.7'\n")
            append("      - run: gradle assembleDebug\n")
            append("      - uses: actions/upload-artifact@v4\n")
            append("        with:\n")
            append("          name: $repoSlug-APK\n")
            append("          path: app/build/outputs/apk/debug/app-debug.apk\n")
        }

        return map
    }

    private fun ensureGithubRepository(token: String, owner: String, repo: String, desc: String): Boolean {
        // Check if repo already exists
        try {
            val checkUrl = URL("[https://api.github.com/repos/$owner/$repo](https://api.github.com/repos/$owner/$repo)")
            val checkConn = (checkUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (checkConn.responseCode == 200) return true
        } catch (_: Exception) {}

        // Otherwise create new repo
        return try {
            val createUrl = URL("[https://api.github.com/user/repos](https://api.github.com/user/repos)")
            val conn = (createUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
            val payload = JSONObject()
                .put("name", repo)
                .put("description", "Built automatically by AutoApp Studio AI: $desc")
                .put("private", false)
                .put("auto_init", false)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        }
    }

    private fun commitFileToGithub(
        token: String,
        owner: String,
        repo: String,
        path: String,
        content: String,
        message: String
    ): Boolean {
        var existingSha = ""
        try {
            val getUrl = URL("[https://api.github.com/repos/$owner/$repo/contents/$path](https://api.github.com/repos/$owner/$repo/contents/$path)")
            val getConn = (getUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (getConn.responseCode == 200) {
                val txt = getConn.inputStream.bufferedReader().use { it.readText() }
                existingSha = JSONObject(txt).optString("sha", "")
            }
        } catch (_: Exception) {}

        return try {
            val putUrl = URL("[https://api.github.com/repos/$owner/$repo/contents/$path](https://api.github.com/repos/$owner/$repo/contents/$path)")
            val conn = (putUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
            val b64 = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val body = JSONObject()
                .put("message", message)
                .put("content", b64)
                .put("branch", "main")
            if (existingSha.isNotEmpty()) {
                body.put("sha", existingSha)
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        }
    }

    private fun pollGithubActionsBuild(token: String, owner: String, repo: String) {
        Thread.sleep(5000L)
        for (attempt in 1..20) {
            try {
                val url = URL("[https://api.github.com/repos/$owner/$repo/actions/runs?per_page=1](https://api.github.com/repos/$owner/$repo/actions/runs?per_page=1)")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                if (conn.responseCode == 200) {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val runs = json.optJSONArray("workflow_runs")
                    if (runs != null && runs.length() > 0) {
                        val latest = runs.getJSONObject(0)
                        val runId = latest.optLong("id", 0L)
                        val status = latest.optString("status", "")
                        val conclusion = latest.optString("conclusion", "")

                        if (status == "completed") {
                            if (conclusion == "success") {
                                lastFailedRunId = 0L
                                runOnUiThread {
                                    buildPipelineStatusText.text =
                                        "BUILD SUCCESSFUL! Tap 'Open APK Download' below to install your new APK."
                                    buildPipelineStatusText.setTextColor(Color.parseColor("#34D399"))
                                }
                                return
                            } else {
                                lastFailedRunId = runId
                                runOnUiThread {
                                    buildPipelineStatusText.text =
                                        "Build hit an error ($conclusion). Tap 'Auto-Fix Error (AI)' to repair automatically!"
                                    buildPipelineStatusText.setTextColor(Color.parseColor("#FBBF24"))
                                }
                                return
                            }
                        } else {
                            runOnUiThread {
                                buildPipelineStatusText.text =
                                    "Cloud Build Running ($status)... Check #$attempt/20"
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
            Thread.sleep(8000L)
        }
    }

    /* ============================================================================
     * 6. BUILT-IN AI ERROR AUTO-FIXER (READS BUILD LOGS & PUSHES FIXED CODE)
     * ========================================================================== */
    private fun autoRepairFailedBuildWithGemini() {
        val geminiKey = getSavedGeminiKey()
        val ghToken = getSavedGithubToken()
        val ghUser = getSavedGithubUser()
        val repo = lastBuiltRepoSlug.ifEmpty { sanitizeRepoSlug(repoSlugInput.text.toString()) }

        if (geminiKey.isEmpty() || ghToken.isEmpty() || generatedMainActivityKt.isEmpty()) {
            buildPipelineStatusText.text = "Missing API keys or generated code to repair."
            return
        }

        buildPipelineStatusText.text = "Reading GitHub build error logs & asking Gemini AI to fix..."
        buildPipelineStatusText.setTextColor(Color.parseColor("#38BDF8"))

        thread {
            var errorSnippet = "Kotlin compilation error in MainActivity.kt"
            if (lastFailedRunId > 0L) {
                try {
                    val jobsUrl = URL("[https://api.github.com/repos/$ghUser/$repo/actions/runs/$lastFailedRunId/jobs](https://api.github.com/repos/$ghUser/$repo/actions/runs/$lastFailedRunId/jobs)")
                    val conn = (jobsUrl.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("Authorization", "Bearer $ghToken")
                        setRequestProperty("Accept", "application/vnd.github+json")
                    }
                    if (conn.responseCode == 200) {
                        val jobsJson = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val jobs = jobsJson.optJSONArray("jobs")
                        if (jobs != null && jobs.length() > 0) {
                            val jobId = jobs.getJSONObject(0).optLong("id", 0L)
                            if (jobId > 0L) {
                                val logUrl = URL("[https://api.github.com/repos/$ghUser/$repo/actions/jobs/$jobId/logs](https://api.github.com/repos/$ghUser/$repo/actions/jobs/$jobId/logs)")
                                val logConn = (logUrl.openConnection() as HttpURLConnection).apply {
                                    requestMethod = "GET"
                                    setRequestProperty("Authorization", "Bearer $ghToken")
                                    instanceFollowRedirects = true
                                }
                                if (logConn.responseCode in 200..299) {
                                    val fullLog = logConn.inputStream.bufferedReader().use { it.readText() }
                                    val errLines = fullLog.lines()
                                        .filter { it.contains("e: ") || it.contains("error:") || it.contains("Unresolved") }
                                        .takeLast(25)
                                    if (errLines.isNotEmpty()) {
                                        errorSnippet = errLines.joinToString("\n")
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            val repairPrompt = """
                Fix the Kotlin compilation errors in this Android MainActivity.kt file.
                Keep package com.autoapp.generated and androidx.activity.ComponentActivity.
                Use ONLY standard Android SDK classes (no third-party libraries).
                Return ONLY a raw JSON object: {"mainActivityKt": "package com.autoapp.generated\n..."}

                Compiler Errors:
                $errorSnippet

                Current Code:
                $generatedMainActivityKt
            """.trimIndent()

            val fixedResp = callGeminiJsonApi(geminiKey, repairPrompt)
            if (fixedResp == null) {
                runOnUiThread {
                    buildPipelineStatusText.text = "AI repair request failed. Check network/API key."
                }
                return@thread
            }

            try {
                val fixedCode = JSONObject(extractCleanJsonObject(fixedResp))
                    .optString("mainActivityKt", "")
                    .trim()
                if (!fixedCode.contains("class MainActivity")) {
                    runOnUiThread {
                        buildPipelineStatusText.text = "AI returned incomplete fix. Try again."
                    }
                    return@thread
                }

                generatedMainActivityKt = fixedCode
                val pushed = commitFileToGithub(
                    ghToken,
                    ghUser,
                    repo,
                    "app/src/main/java/com/autoapp/generated/MainActivity.kt",
                    fixedCode,
                    "AutoApp Studio AI: Auto-fixed compilation error"
                )
                if (pushed) {
                    runOnUiThread {
                        buildPipelineStatusText.text = "Fixed code committed! Monitoring new APK build..."
                    }
                    pollGithubActionsBuild(ghToken, ghUser, repo)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    buildPipelineStatusText.text = "Repair parse error: ${e.localizedMessage}"
                }
            }
        }
    }
}
