package com.autoapp.studio

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

object StudioBridge {
    var targetUrl: String = "https://console.firebase.google.com/"
    var taskLabel: String = "Console Assistant"
    var projectNameHint: String = ""

    @Volatile var isRunning: Boolean = false
    @Volatile var isPaused: Boolean = false
    @Volatile var serviceConnected: Boolean = false
    @Volatile var overlayDismissed: Boolean = false
    @Volatile var statusText: String = "Ready for Chrome / Console"
    @Volatile var stepsCompleted: Int = 0

    var onRestoreOverlay: (() -> Unit)? = null

    fun prepareConsoleTask(url: String, label: String, projName: String = "") {
        targetUrl = url
        taskLabel = label
        projectNameHint = projName
        stepsCompleted = 0
        isRunning = true
        isPaused = false
        overlayDismissed = false
        statusText = "Opening $label..."
        onRestoreOverlay?.invoke()
    }

    fun launchChromeForce(context: Context, url: String? = null): Boolean {
        val destination = (url ?: targetUrl).ifEmpty { "https://www.google.com" }
        val uri = Uri.parse(destination)

        // 1. Try Google Chrome directly
        try {
            val chromeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.android.chrome")
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                )
            }
            context.startActivity(chromeIntent)
            return true
        } catch (_: Exception) {}

        // 2. Fallback to any available browser
        try {
            val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(browserIntent)
            return true
        } catch (_: Exception) {}

        return false
    }
}

class ChromeConsoleAgentService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var overlayRoot: FrameLayout? = null
    private var expandedCard: LinearLayout? = null
    private var minimizedBubble: FrameLayout? = null
    private var bubbleGraphicView: CyberAiBubbleView? = null
    private var windowParams: WindowManager.LayoutParams? = null

    private var titleLabel: TextView? = null
    private var taskLabelView: TextView? = null
    private var statusLabel: TextView? = null
    private var startBtn: Button? = null
    private var pauseBtn: Button? = null
    private var stopBtn: Button? = null

    private val handler = Handler(Looper.getMainLooper())
    private var isMinimized = false
    private var lastClickedSignature = ""
    private var lastClickTimeMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        StudioBridge.serviceConnected = true
        StudioBridge.overlayDismissed = false
        StudioBridge.onRestoreOverlay = {
            handler.post { restoreOverlayWindow() }
        }
        showFloatingOverlay()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: ""
        if (pkg == "com.autoapp.studio" && StudioBridge.overlayDismissed) {
            StudioBridge.overlayDismissed = false
            restoreOverlayWindow()
        }
        updateOverlayText()
    }

    override fun onInterrupt() {
        stopAutomation("Interrupted")
    }

    override fun onDestroy() {
        StudioBridge.serviceConnected = false
        StudioBridge.isRunning = false
        StudioBridge.isPaused = false
        StudioBridge.onRestoreOverlay = null
        handler.removeCallbacksAndMessages(null)
        try {
            overlayRoot?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {}
        overlayRoot = null
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun showFloatingOverlay() {
        if (overlayRoot != null) {
            restoreOverlayWindow()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = FrameLayout(this)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#F5090D16"))
                setStroke(dp(2), Color.parseColor("#38BDF8"))
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }

        // Top Header Row with Minimize (—) & Cut/Close (✕)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }

        titleLabel = TextView(this).apply {
            text = "AutoApp Studio AI"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
        }

        val minimizeBtn = TextView(this).apply {
            text = "—"
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#6366F1"))
                setStroke(dp(1), Color.parseColor("#C4B5FD"))
            }
            setOnClickListener { setMinimizedState(true) }
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#DC2626"))
                setStroke(dp(1), Color.parseColor("#FCA5A5"))
            }
            setOnClickListener { stopAndCloseOverlay() }
        }

        headerRow.addView(titleLabel, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(4) })
        headerRow.addView(minimizeBtn, LinearLayout.LayoutParams(dp(26), dp(26)).apply { rightMargin = dp(6) })
        headerRow.addView(closeBtn, LinearLayout.LayoutParams(dp(26), dp(26)))

        taskLabelView = TextView(this).apply {
            text = "Mode: Console Assistant | Steps: 0"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#A5F3FC"))
            setPadding(0, dp(1), 0, dp(2))
        }

        statusLabel = TextView(this).apply {
            text = "Tap START to open Chrome & assist"
            textSize = 11f
            setTextColor(Color.parseColor("#FBBF24"))
            setPadding(0, dp(2), 0, dp(8))
        }

        // Quick Console Shortcut Chips
        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(6))
        }
        val shortcuts = listOf(
            "AI Key" to "https://aistudio.google.com/app/apikey",
            "GitHub" to "https://github.com/settings/tokens/new",
            "Firebase" to "https://console.firebase.google.com/"
        )
        for ((label, url) in shortcuts) {
            val chip = TextView(this).apply {
                text = label
                textSize = 10.5f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(6).toFloat()
                    setColor(Color.parseColor("#1E293B"))
                    setStroke(dp(1), Color.parseColor("#38BDF8"))
                }
                setPadding(dp(4), dp(4), dp(4), dp(4))
                setOnClickListener {
                    StudioBridge.prepareConsoleTask(url, label)
                    StudioBridge.launchChromeForce(this@ChromeConsoleAgentService, url)
                    scheduleTick(1200L)
                }
            }
            quickRow.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(4) })
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        startBtn = Button(this).apply {
            text = "START"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#0284C7"))
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnClickListener { onStartClicked() }
        }

        pauseBtn = Button(this).apply {
            text = "PAUSE"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#D97706"))
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnClickListener {
                if (StudioBridge.isRunning) {
                    StudioBridge.isPaused = !StudioBridge.isPaused
                    StudioBridge.statusText = if (StudioBridge.isPaused) "Paused (Manual control)" else "Resumed"
                    updateOverlayText()
                }
            }
        }

        stopBtn = Button(this).apply {
            text = "STOP"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#DC2626"))
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnClickListener { stopAutomation("Stopped") }
        }

        btnRow.addView(startBtn, LinearLayout.LayoutParams(0, dp(34), 1f).apply { rightMargin = dp(4) })
        btnRow.addView(pauseBtn, LinearLayout.LayoutParams(0, dp(34), 1f).apply { rightMargin = dp(4) })
        btnRow.addView(stopBtn, LinearLayout.LayoutParams(0, dp(34), 1f))

        container.addView(headerRow)
        container.addView(taskLabelView)
        container.addView(statusLabel)
        container.addView(quickRow)
        container.addView(btnRow)

        // Minimized Circular Futuristic Icon
        val bubbleHolder = FrameLayout(this).apply {
            visibility = View.GONE
        }
        val graphic = CyberAiBubbleView(this)
        bubbleHolder.addView(graphic, FrameLayout.LayoutParams(dp(62), dp(62), Gravity.CENTER))

        root.addView(container, FrameLayout.LayoutParams(dp(282), -2))
        root.addView(bubbleHolder, FrameLayout.LayoutParams(dp(64), dp(64)))

        val params = WindowManager.LayoutParams(
            dp(282),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(72)
        }

        attachDragListener(container, params, onTap = null)
        attachDragListener(bubbleHolder, params, onTap = {
            setMinimizedState(false)
        })

        expandedCard = container
        minimizedBubble = bubbleHolder
        bubbleGraphicView = graphic
        overlayRoot = root
        windowParams = params

        windowManager?.addView(root, params)
        updateOverlayText()
    }

    private fun attachDragListener(target: View, params: WindowManager.LayoutParams, onTap: (() -> Unit)?) {
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        target.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = ev.rawX
                    touchY = ev.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - touchX).toInt()
                    val dy = (ev.rawY - touchY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                    }
                    if (moved) {
                        params.x = initX + dx
                        params.y = initY + dy
                        try {
                            overlayRoot?.let { windowManager?.updateViewLayout(it, params) }
                        } catch (_: Exception) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onTap?.invoke()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun setMinimizedState(minimize: Boolean) {
        isMinimized = minimize
        val params = windowParams ?: return
        if (minimize) {
            expandedCard?.visibility = View.GONE
            minimizedBubble?.visibility = View.VISIBLE
            params.width = dp(64)
            params.height = dp(64)
        } else {
            minimizedBubble?.visibility = View.GONE
            expandedCard?.visibility = View.VISIBLE
            params.width = dp(282)
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
        }
        try {
            overlayRoot?.let { windowManager?.updateViewLayout(it, params) }
        } catch (_: Exception) {}
        updateOverlayText()
    }

    private fun stopAutomation(reason: String) {
        StudioBridge.isRunning = false
        StudioBridge.isPaused = false
        StudioBridge.statusText = reason
        handler.removeCallbacksAndMessages(null)
        updateOverlayText()
    }

    private fun stopAndCloseOverlay() {
        stopAutomation("Stopped & Closed")
        StudioBridge.overlayDismissed = true
        isMinimized = false
        expandedCard?.visibility = View.VISIBLE
        minimizedBubble?.visibility = View.GONE
        windowParams?.let { p ->
            p.width = dp(282)
            p.height = WindowManager.LayoutParams.WRAP_CONTENT
            try {
                overlayRoot?.let { windowManager?.updateViewLayout(it, p) }
            } catch (_: Exception) {}
        }
        overlayRoot?.visibility = View.GONE
        Toast.makeText(this, "AutoApp Studio Helper closed", Toast.LENGTH_SHORT).show()
    }

    private fun restoreOverlayWindow() {
        if (overlayRoot == null) {
            showFloatingOverlay()
            return
        }
        if (overlayRoot?.visibility != View.VISIBLE) {
            overlayRoot?.visibility = View.VISIBLE
        }
        updateOverlayText()
        if (StudioBridge.isRunning && !StudioBridge.isPaused) {
            scheduleTick(1200L)
        }
    }

    private fun updateOverlayText() {
        taskLabelView?.text = "Mode: ${StudioBridge.taskLabel} | Steps: ${StudioBridge.stepsCompleted}"
        statusLabel?.text = StudioBridge.statusText
        pauseBtn?.text = if (StudioBridge.isPaused) "RESUME" else "PAUSE"
        bubbleGraphicView?.invalidate()
    }

    private fun onStartClicked() {
        if (StudioBridge.isRunning && StudioBridge.isPaused) {
            StudioBridge.isPaused = false
            StudioBridge.statusText = "Resuming Chrome assist..."
            updateOverlayText()
            scheduleTick(700L)
            return
        }
        StudioBridge.isRunning = true
        StudioBridge.isPaused = false
        StudioBridge.statusText = "Launching Chrome..."
        updateOverlayText()

        val activePkg = rootInActiveWindow?.packageName?.toString() ?: ""
        if (!activePkg.contains("chrome") && !activePkg.contains("browser")) {
            StudioBridge.launchChromeForce(this, StudioBridge.targetUrl)
            scheduleTick(1500L)
        } else {
            scheduleTick(700L)
        }
    }

    private fun scheduleTick(delayMs: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ runConsoleAssistTick() }, delayMs)
    }

    private fun runConsoleAssistTick() {
        if (!StudioBridge.isRunning) return
        if (StudioBridge.isPaused) {
            scheduleTick(700L)
            return
        }

        val root = rootInActiveWindow
        if (root == null) {
            StudioBridge.statusText = "Waiting for Chrome window..."
            updateOverlayText()
            scheduleTick(1000L)
            return
        }

        // Pause safely if login / password / OTP / CAPTCHA verification is on screen
        if (hasSecurityPrompt(root)) {
            StudioBridge.isPaused = true
            StudioBridge.statusText = "Login/OTP detected: Complete verification & tap RESUME"
            updateOverlayText()
            return
        }

        // Fill project name automatically if a visible empty text input expects a project name
        if (StudioBridge.projectNameHint.isNotEmpty()) {
            val edit = findEmptyVisibleEditText(root)
            if (edit != null) {
                setNodeText(edit, StudioBridge.projectNameHint)
                StudioBridge.projectNameHint = ""
                StudioBridge.stepsCompleted++
                StudioBridge.statusText = "Filled project name in console"
                updateOverlayText()
                scheduleTick(1100L)
                return
            }
        }

        // Safe routine console progression buttons
        val routineActions = listOf(
            "Create API key",
            "Get API key",
            "Create a project",
            "Create project",
            "Add project",
            "Continue",
            "Next",
            "Accept",
            "Confirm"
        )

        val targetBtn = findClickableByText(root, routineActions)
        if (targetBtn != null) {
            val label = (targetBtn.text?.toString() ?: targetBtn.contentDescription?.toString() ?: "Action").trim()
            val now = System.currentTimeMillis()
            if (label != lastClickedSignature || (now - lastClickTimeMs) > 4000L) {
                lastClickedSignature = label
                lastClickTimeMs = now
                clickNodeOrParent(targetBtn)
                StudioBridge.stepsCompleted++
                StudioBridge.statusText = "Clicked '$label' in Chrome"
                updateOverlayText()
                scheduleTick(1600L)
                return
            }
        }

        StudioBridge.statusText = "Monitoring Chrome (${StudioBridge.taskLabel})..."
        updateOverlayText()
        scheduleTick(1400L)
    }

    private fun hasSecurityPrompt(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        val txt = node.text?.toString()?.lowercase() ?: ""
        if (txt.contains("enter your password") ||
            txt.contains("2-step verification") ||
            txt.contains("verify it's you") ||
            txt.contains("captcha")
        ) {
            return true
        }
        for (i in 0 until node.childCount) {
            if (hasSecurityPrompt(node.getChild(i))) return true
        }
        return false
    }

    private fun findEmptyVisibleEditText(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.className?.toString()?.contains("EditText") == true && node.isVisibleToUser) {
            val curText = node.text?.toString()?.trim() ?: ""
            val hintText = node.hintText?.toString()?.lowercase() ?: ""
            if (curText.isEmpty() && (hintText.contains("project") || hintText.contains("name"))) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val found = findEmptyVisibleEditText(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findClickableByText(node: AccessibilityNodeInfo?, targets: List<String>): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isVisibleToUser) {
            val txt = node.text?.toString()?.trim() ?: ""
            val desc = node.contentDescription?.toString()?.trim() ?: ""
            for (t in targets) {
                if (txt.equals(t, ignoreCase = true) || desc.equals(t, ignoreCase = true)) {
                    return node
                }
            }
        }
        for (i in 0 until node.childCount) {
            val found = findClickableByText(node.getChild(i), targets)
            if (found != null) return found
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo?) {
        var cur = node
        while (cur != null) {
            if (cur.isClickable) {
                cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                return
            }
            cur = cur.parent
        }
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String) {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /* ============================================================================
     * MINIMIZED CIRCULAR CYBER-AI FLOATING ICON
     * ========================================================================== */
    private inner class CyberAiBubbleView(ctx: Context) : View(ctx) {
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringRect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val outerR = minOf(cx, cy) * 0.96f
            val coreR = outerR * 0.82f

            haloPaint.color = when {
                StudioBridge.isRunning && !StudioBridge.isPaused -> Color.parseColor("#6638BDF8")
                StudioBridge.isPaused -> Color.parseColor("#66F59E0B")
                else -> Color.parseColor("#59A855F7")
            }
            canvas.drawCircle(cx, cy, outerR, haloPaint)

            corePaint.shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.parseColor("#090D16"),
                    Color.parseColor("#1E1B4B"),
                    Color.parseColor("#0284C7")
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, coreR, corePaint)

            val arcR = outerR * 0.90f
            ringRect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
            arcPaint.strokeWidth = dp(2).toFloat()
            arcPaint.color = Color.parseColor("#38BDF8")
            canvas.drawArc(ringRect, -35f, 115f, false, arcPaint)
            arcPaint.color = Color.parseColor("#C084FC")
            canvas.drawArc(ringRect, 145f, 115f, false, arcPaint)

            // 4-point AI spark emblem in center
            val s = coreR * 0.52f
            val inner = s * 0.28f
            val spark = Path().apply {
                moveTo(cx, cy - s)
                lineTo(cx + inner, cy - inner)
                lineTo(cx + s, cy)
                lineTo(cx + inner, cy + inner)
                lineTo(cx, cy + s)
                lineTo(cx - inner, cy + inner)
                lineTo(cx - s, cy)
                lineTo(cx - inner, cy - inner)
                close()
            }
            canvas.drawPath(spark, starPaint)

            dotPaint.color = when {
                StudioBridge.isRunning && !StudioBridge.isPaused -> Color.parseColor("#22C55E")
                StudioBridge.isPaused -> Color.parseColor("#F59E0B")
                else -> Color.parseColor("#38BDF8")
            }
            canvas.drawCircle(cx + coreR * 0.68f, cy - coreR * 0.68f, dp(5).toFloat(), starPaint)
            canvas.drawCircle(cx + coreR * 0.68f, cy - coreR * 0.68f, dp(3).toFloat(), dotPaint)
        }
    }
}
