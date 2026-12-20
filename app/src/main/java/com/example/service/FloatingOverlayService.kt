package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.example.MainActivity
import com.example.R
import com.example.data.local.TapFlowDatabase
import com.example.data.model.AutomationMode
import com.example.data.model.AutomationScript
import com.example.data.model.GestureStep
import com.example.data.model.GestureType
import com.example.data.model.NormalizedPoint
import com.example.data.repository.ScriptRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var scriptRepository: ScriptRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controlBarView: View? = null
    private lateinit var controlBarParams: WindowManager.LayoutParams
    private var pathLineView: OverlayPathLineView? = null
    private var recordCaptureView: OverlayRecordCaptureView? = null
    private var recordCaptureParams: WindowManager.LayoutParams? = null
    private var isCaptureAttached = false
    private var configPopupView: View? = null
    private var statusBadgeView: TextView? = null

    private var playButtonView: TextView? = null
    private var recordButtonView: TextView? = null
    private var collapseButtonView: TextView? = null
    private var playLoopText: TextView? = null
    private val secondaryBarViews = mutableListOf<View>()
    private var isBarCollapsed = false

    private val overlaySteps = mutableListOf<OverlayStep>()
    private val handleViews = mutableMapOf<String, View>() // key = "${step.id}_start" or "${step.id}_end"

    private var stepIdCounter = 0L
    private var currentMode = AutomationMode.SINGLE
    private var currentScriptId = 0L
    private var currentScriptName = ""
    private var loopCount = 0 // 0 = infinite
    private var speedMultiplier = 1.0f

    private var isPlaying = false
    private var isRecording = false
    private var isForwardingGesture = false
    private var playbackJob: Job? = null
    private var forwardJob: Job? = null

    private var screenW = 1080
    private var screenH = 2400

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        scriptRepository = ScriptRepository(TapFlowDatabase.getInstance(this).scriptDao())
        refreshScreenSize()
        startForegroundWithNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val modeName = intent?.getStringExtra(EXTRA_MODE)
                val mode = modeName?.let { runCatching { AutomationMode.valueOf(it) }.getOrNull() }
                    ?: AutomationMode.SINGLE
                val autoRecord = intent?.getBooleanExtra(EXTRA_AUTO_RECORD, false) == true

                refreshScreenSize()
                clearAllHandles()
                overlaySteps.clear()
                currentMode = mode

                val pending = OverlayBridge.pendingScript
                OverlayBridge.pendingScript = null
                if (pending != null) {
                    loadScript(pending)
                } else {
                    currentScriptId = 0L
                    currentScriptName = ""
                    loopCount = if (mode == AutomationMode.RECORD) 1 else 0
                    speedMultiplier = 1.0f
                    seedDefaultStepsForMode(mode)
                }

                ensurePathLineOverlay()
                ensureControlBar()
                rebuildTargetHandles()
                OverlayBridge.setOverlayRunning(true, currentMode)

                if (autoRecord) {
                    startFloatingRecording()
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshScreenSize()
        if (::controlBarParams.isInitialized) {
            controlBarParams.x = controlBarParams.x.coerceIn(0, (screenW - dp(60)).coerceAtLeast(0))
            controlBarParams.y = controlBarParams.y.coerceIn(0, (screenH - dp(120)).coerceAtLeast(0))
            controlBarView?.let { bar ->
                if (bar.isAttachedToWindow) {
                    runCatching { windowManager.updateViewLayout(bar, controlBarParams) }
                }
            }
        }
        pathLineView?.invalidate()
    }

    private fun refreshScreenSize() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            screenW = bounds.width().coerceAtLeast(320)
            screenH = bounds.height().coerceAtLeast(480)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(dm)
            screenW = dm.widthPixels.coerceAtLeast(320)
            screenH = dm.heightPixels.coerceAtLeast(480)
        }
    }

    private fun loadScript(script: AutomationScript) {
        currentScriptId = script.id
        currentScriptName = script.name
        currentMode = script.mode
        loopCount = script.loopCount
        speedMultiplier = script.speedMultiplier
        script.steps.forEach { step ->
            val rawPts = step.pathPoints.map { it.x * screenW to it.y * screenH }
            overlaySteps.add(
                OverlayStep(
                    id = ++stepIdCounter,
                    isSwipe = step.type == GestureType.SWIPE,
                    startX = step.startX * screenW,
                    startY = step.startY * screenH,
                    endX = step.endX * screenW,
                    endY = step.endY * screenH,
                    delayAfterMs = step.delayAfterMs,
                    durationMs = step.durationMs,
                    rawPath = rawPts
                )
            )
        }
    }

    private fun seedDefaultStepsForMode(mode: AutomationMode) {
        when (mode) {
            AutomationMode.SINGLE -> {
                overlaySteps.add(
                    OverlayStep(
                        id = ++stepIdCounter,
                        isSwipe = false,
                        startX = screenW * 0.50f,
                        startY = screenH * 0.45f,
                        endX = screenW * 0.50f,
                        endY = screenH * 0.45f,
                        delayAfterMs = 250L,
                        durationMs = 55L
                    )
                )
            }
            AutomationMode.MULTI -> {
                overlaySteps.add(
                    OverlayStep(++stepIdCounter, false, screenW * 0.40f, screenH * 0.35f, screenW * 0.40f, screenH * 0.35f, 350L, 55L)
                )
                overlaySteps.add(
                    OverlayStep(++stepIdCounter, false, screenW * 0.62f, screenH * 0.52f, screenW * 0.62f, screenH * 0.52f, 350L, 55L)
                )
            }
            AutomationMode.SWIPE -> {
                overlaySteps.add(
                    OverlayStep(
                        id = ++stepIdCounter,
                        isSwipe = true,
                        startX = screenW * 0.50f,
                        startY = screenH * 0.68f,
                        endX = screenW * 0.50f,
                        endY = screenH * 0.28f,
                        delayAfterMs = 700L,
                        durationMs = 420L
                    )
                )
            }
            AutomationMode.RECORD -> Unit
        }
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun applyCutoutMode(params: WindowManager.LayoutParams) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).roundToInt()
    }

    private fun roundedBg(fillHex: String, strokeHex: String? = null, radiusDp: Int = 20, strokeDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null) {
                setStroke(dp(strokeDp), Color.parseColor(strokeHex))
            }
        }
    }

    private fun circleBg(fillHex: String, strokeHex: String, strokeDp: Int = 2): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(fillHex))
            setStroke(dp(strokeDp), Color.parseColor(strokeHex))
        }
    }

    // --- PATH LINE OVERLAY (non-touchable visual arrows) ---

    private fun ensurePathLineOverlay() {
        if (pathLineView != null) return
        val view = OverlayPathLineView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            applyCutoutMode(this)
        }
        windowManager.addView(view, params)
        pathLineView = view
    }

    // --- FLOATING CONTROL BAR ---

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureControlBar() {
        if (controlBarView != null) {
            updateControlBarUi()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = roundedBg("#EE0F172A", "#334155", radiusDp = 22, strokeDp = 1)
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }

        // Drag Grip Header
        val grip = TextView(this).apply {
            text = "≡"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 16f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(26))
        }
        container.addView(grip)

        // Play / Stop Button
        val playBtn = makeBarButton("▶", "#00C853", "#FFFFFF").apply {
            setOnClickListener {
                if (isRecording) return@setOnClickListener
                if (isPlaying) stopPlayback() else startPlayback()
            }
        }
        playButtonView = playBtn
        container.addView(playBtn)

        // Record / Stop Record Button
        val recBtn = makeBarButton("●", "#33F97316", "#F97316", strokeHex = "#F97316").apply {
            setOnClickListener {
                if (isPlaying) return@setOnClickListener
                if (isRecording) stopFloatingRecording() else startFloatingRecording()
            }
        }
        recordButtonView = recBtn
        container.addView(recBtn)

        secondaryBarViews.clear()

        // Add Tap Button
        val addTapBtn = makeBarButton("+●", "#1E293B", "#22D3EE").apply {
            setOnClickListener {
                if (isPlaying || isRecording) return@setOnClickListener
                addOverlayTap()
            }
        }
        secondaryBarViews.add(addTapBtn)
        container.addView(addTapBtn)

        // Add Swipe Button
        val addSwipeBtn = makeBarButton("↗", "#1E293B", "#10B981").apply {
            setOnClickListener {
                if (isPlaying || isRecording) return@setOnClickListener
                addOverlaySwipe()
            }
        }
        secondaryBarViews.add(addSwipeBtn)
        container.addView(addSwipeBtn)

        // Remove Last Button
        val removeBtn = makeBarButton("−", "#1E293B", "#CBD5E1").apply {
            setOnClickListener {
                if (isPlaying || isRecording) return@setOnClickListener
                if (overlaySteps.isNotEmpty()) {
                    overlaySteps.removeAt(overlaySteps.lastIndex)
                    rebuildTargetHandles()
                }
            }
        }
        secondaryBarViews.add(removeBtn)
        container.addView(removeBtn)

        // Quick Config Button
        val configBtn = makeBarButton("⚙", "#1E293B", "#E2E8F0").apply {
            setOnClickListener {
                if (isRecording) return@setOnClickListener
                showQuickConfigPopup()
            }
        }
        secondaryBarViews.add(configBtn)
        container.addView(configBtn)

        // Save Script Button
        val saveBtn = makeBarButton("💾", "#1E293B", "#38BDF8").apply {
            setOnClickListener {
                if (isRecording || isPlaying) return@setOnClickListener
                saveOverlayStepsToDb()
            }
        }
        secondaryBarViews.add(saveBtn)
        container.addView(saveBtn)

        // Close Overlay Button
        val closeBtn = makeBarButton("✕", "#33EF4444", "#F87171").apply {
            setOnClickListener {
                stopSelf()
            }
        }
        secondaryBarViews.add(closeBtn)
        container.addView(closeBtn)

        // Collapse / Expand Button (always visible)
        val collapseBtn = makeBarButton("▲", "#1E293B", "#94A3B8").apply {
            setOnClickListener {
                isBarCollapsed = !isBarCollapsed
                updateControlBarUi()
            }
        }
        collapseButtonView = collapseBtn
        container.addView(collapseBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(10)
            y = (screenH * 0.22f).roundToInt()
            applyCutoutMode(this)
        }

        // Make grip draggable to reposition the floating bar anywhere
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        grip.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (initX + (event.rawX - touchX)).roundToInt()
                    params.y = (initY + (event.rawY - touchY)).roundToInt()
                    runCatching { windowManager.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }

        controlBarParams = params
        controlBarView = container
        windowManager.addView(container, params)
        updateControlBarUi()
    }

    private fun makeBarButton(
        label: String,
        bgHex: String,
        textHex: String,
        strokeHex: String? = null,
    ): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = roundedBg(bgHex, strokeHex, radiusDp = 12)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                topMargin = dp(5)
            }
        }
    }

    private fun updateControlBarUi() {
        playButtonView?.apply {
            text = if (isPlaying) "■" else "▶"
            background = roundedBg(if (isPlaying) "#DC2626" else "#00C853", radiusDp = 12)
        }
        recordButtonView?.apply {
            text = if (isRecording) "■" else "●"
            setTextColor(if (isRecording) Color.WHITE else Color.parseColor("#F97316"))
            background = roundedBg(
                if (isRecording) "#EA580C" else "#33F97316",
                strokeHex = "#F97316",
                radiusDp = 12
            )
            // When collapsed, keep Stop Record visible only if currently recording
            visibility = if (isBarCollapsed && !isRecording) View.GONE else View.VISIBLE
        }
        val secondaryVis = if (isBarCollapsed) View.GONE else View.VISIBLE
        secondaryBarViews.forEach { it.visibility = secondaryVis }
        collapseButtonView?.apply {
            text = if (isBarCollapsed) "▼" else "▲"
            contentDescription = if (isBarCollapsed) "Mở rộng thanh công cụ" else "Thu gọn thanh công cụ"
        }
        controlBarView?.let { bar ->
            if (bar.isAttachedToWindow && ::controlBarParams.isInitialized) {
                runCatching { windowManager.updateViewLayout(bar, controlBarParams) }
            }
            bar.requestLayout()
        }
    }

    private fun bringsControlBarToFront() {
        val bar = controlBarView ?: return
        runCatching {
            windowManager.removeView(bar)
            windowManager.addView(bar, controlBarParams)
        }
    }

    // --- TARGET HANDLES ---

    private fun clearAllHandles() {
        handleViews.values.forEach { view ->
            runCatching { windowManager.removeView(view) }
        }
        handleViews.clear()
    }

    private fun rebuildTargetHandles() {
        clearAllHandles()
        if (!isRecording) {
            overlaySteps.forEachIndexed { idx, step ->
                if (step.isSwipe) {
                    addHandleView(step, idx, isEnd = false)
                    addHandleView(step, idx, isEnd = true)
                } else {
                    addHandleView(step, idx, isEnd = false)
                }
            }
        }
        pathLineView?.steps = if (isRecording) emptyList() else overlaySteps.toList()
        pathLineView?.activeStepIndex = -1
        pathLineView?.invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addHandleView(step: OverlayStep, index: Int, isEnd: Boolean) {
        val sizePx = dp(42)
        val label = when {
            step.isSwipe && isEnd -> "${index + 1}B"
            step.isSwipe -> "${index + 1}A"
            else -> "${index + 1}"
        }
        val fillHex = when {
            step.isSwipe -> "#5510B981"
            currentMode == AutomationMode.SINGLE -> "#5506B6D4"
            else -> "#556366F1"
        }
        val strokeHex = when {
            step.isSwipe -> "#10B981"
            currentMode == AutomationMode.SINGLE -> "#22D3EE"
            else -> "#818CF8"
        }

        val badge = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = circleBg(fillHex, strokeHex, strokeDp = 2)
        }

        val targetX = if (isEnd) step.endX else step.startX
        val targetY = if (isEnd) step.endY else step.startY
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            (if (isPlaying) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0)

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (targetX - sizePx / 2f).roundToInt()
            y = (targetY - sizePx / 2f).roundToInt()
            applyCutoutMode(this)
        }

        var downRawX = 0f
        var downRawY = 0f
        var initX = 0
        var initY = 0
        var moved = false

        badge.setOnTouchListener { v, event ->
            if (isPlaying || isRecording) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    initX = params.x
                    initY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    params.x = (initX + dx).roundToInt()
                    params.y = (initY + dy).roundToInt()
                    runCatching { windowManager.updateViewLayout(v, params) }

                    // Read exact screen position of badge center
                    val loc = IntArray(2)
                    v.getLocationOnScreen(loc)
                    val cx = loc[0] + sizePx / 2f
                    val cy = loc[1] + sizePx / 2f
                    if (isEnd) {
                        step.endX = cx
                        step.endY = cy
                    } else {
                        step.startX = cx
                        step.startY = cy
                    }
                    step.rawPath = emptyList()
                    pathLineView?.invalidate()
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        showStepEditorPopup(step, index + 1)
                    }
                    true
                }
                else -> false
            }
        }

        val key = "${step.id}_${if (isEnd) "end" else "start"}"
        handleViews[key] = badge
        windowManager.addView(badge, params)
    }

    private fun setHandlesTouchable(touchable: Boolean) {
        handleViews.values.forEach { view ->
            val lp = view.layoutParams as? WindowManager.LayoutParams ?: return@forEach
            lp.flags = if (touchable) {
                lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            runCatching { windowManager.updateViewLayout(view, lp) }
        }
    }

    private fun addOverlayTap() {
        val offset = (overlaySteps.size % 5) * dp(28).toFloat()
        val x = (screenW * 0.50f + offset).coerceIn(dp(60).toFloat(), screenW - dp(60).toFloat())
        val y = (screenH * 0.45f + offset).coerceIn(dp(90).toFloat(), screenH - dp(120).toFloat())
        overlaySteps.add(OverlayStep(++stepIdCounter, false, x, y, x, y, 300L, 55L))
        if (currentMode == AutomationMode.SINGLE && overlaySteps.size > 1) {
            currentMode = AutomationMode.MULTI
        }
        rebuildTargetHandles()
    }

    private fun addOverlaySwipe() {
        val shift = (overlaySteps.size % 3) * dp(44).toFloat()
        val x = (screenW * 0.50f + shift).coerceIn(dp(70).toFloat(), screenW - dp(70).toFloat())
        overlaySteps.add(
            OverlayStep(
                id = ++stepIdCounter,
                isSwipe = true,
                startX = x,
                startY = screenH * 0.68f,
                endX = x,
                endY = screenH * 0.30f,
                delayAfterMs = 650L,
                durationMs = 420L
            )
        )
        if (currentMode == AutomationMode.SINGLE) currentMode = AutomationMode.MULTI
        rebuildTargetHandles()
    }

    // --- RECORD OVER OTHER APPS (TRUE WINDOW DETACH PASS-THROUGH!) ---

    private suspend fun awaitNextFrame() {
        suspendCancellableCoroutine<Unit> { cont ->
            val callback = Choreographer.FrameCallback {
                if (cont.isActive) cont.resume(Unit)
            }
            Choreographer.getInstance().postFrameCallback(callback)
            cont.invokeOnCancellation {
                Choreographer.getInstance().removeFrameCallback(callback)
            }
        }
    }

    private fun attachRecordCapture() {
        val view = recordCaptureView ?: return
        val params = recordCaptureParams ?: return
        if (isCaptureAttached) return
        view.isForwarding = false
        runCatching {
            windowManager.addView(view, params)
            isCaptureAttached = true
        }
        // Always keep floating control bar on top so Stop Recording & Collapse stay clickable
        bringsControlBarToFront()
    }

    private fun detachRecordCapture() {
        val view = recordCaptureView ?: return
        if (!isCaptureAttached) return
        view.isForwarding = true
        runCatching {
            windowManager.removeViewImmediate(view)
        }.onFailure {
            runCatching { windowManager.removeView(view) }
        }
        isCaptureAttached = false
    }

    private fun startFloatingRecording() {
        if (isRecording) return
        val accService = TapFlowAccessibilityService.instance
        if (accService == null) {
            Toast.makeText(
                this,
                "Dịch vụ Trợ năng TapFlow chưa kết nối! Hãy tắt rồi bật lại trong Cài đặt để bấm xuyên qua game.",
                Toast.LENGTH_LONG
            ).show()
        }

        isRecording = true
        currentMode = AutomationMode.RECORD
        overlaySteps.clear()
        rebuildTargetHandles()
        pathLineView?.visibility = View.GONE
        updateControlBarUi()
        showStatusBadge(
            if (accService != null) "● ĐANG GHI (0) — Thao tác bình thường" else "⚠ BẬT TRỢ NĂNG ĐỂ BẤM XUYÊN",
            if (accService != null) "#EA580C" else "#DC2626"
        )

        val capture = OverlayRecordCaptureView(this) { isSwipe, sx, sy, ex, ey, durationMs, delayFromPrev, rawPath ->
            if (isForwardingGesture || !isRecording) return@OverlayRecordCaptureView

            if (overlaySteps.isNotEmpty()) {
                overlaySteps.last().delayAfterMs = delayFromPrev
            }
            overlaySteps.add(
                OverlayStep(
                    id = ++stepIdCounter,
                    isSwipe = isSwipe,
                    startX = sx,
                    startY = sy,
                    endX = ex,
                    endY = ey,
                    delayAfterMs = 320L,
                    durationMs = durationMs,
                    rawPath = rawPath
                )
            )
            val count = overlaySteps.size

            val liveService = TapFlowAccessibilityService.instance
            if (liveService == null) {
                statusBadgeView?.text = "⚠ Đã ghi ($count) — Trợ năng chưa kết nối!"
                Toast.makeText(
                    this,
                    "Hãy tắt rồi bật lại TapFlow trong Cài đặt Trợ năng để bấm xuyên qua game!",
                    Toast.LENGTH_SHORT
                ).show()
                return@OverlayRecordCaptureView
            }

            // Fully detach capture overlay so SurfaceFlinger/InputDispatcher has ZERO window above the game!
            forwardJob?.cancel()
            forwardJob = serviceScope.launch {
                isForwardingGesture = true
                statusBadgeView?.visibility = View.INVISIBLE
                detachRecordCapture()
                try {
                    // Wait 2 VSYNC frames + small buffer so InputDispatcher fully flushes window removal
                    awaitNextFrame()
                    awaitNextFrame()
                    delay(45L)

                    val succeeded = if (isSwipe) {
                        val pts = if (rawPath.size >= 2) rawPath else listOf(sx to sy, ex to ey)
                        liveService.performSwipe(pts, durationMs.coerceIn(100L, 1_800L))
                    } else {
                        liveService.performTap(sx, sy, durationMs.coerceIn(60L, 220L))
                    }

                    if (!succeeded && isActive) {
                        // One quick retry if system cancelled the first dispatch
                        delay(45L)
                        val retryOk = if (isSwipe) {
                            val pts = if (rawPath.size >= 2) rawPath else listOf(sx to sy, ex to ey)
                            liveService.performSwipe(pts, durationMs.coerceIn(100L, 1_800L))
                        } else {
                            liveService.performTap(sx, sy, durationMs.coerceIn(65L, 220L))
                        }
                        if (!retryOk) {
                            Toast.makeText(
                                this@FloatingOverlayService,
                                "Game/hệ thống đã chặn lệnh chạm tự động tại vị trí này",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    // Give underlying app/game time to process ACTION_UP before restoring capture window
                    delay(40L)
                } finally {
                    isForwardingGesture = false
                    if (isRecording && recordCaptureView != null) {
                        statusBadgeView?.text = "● ĐANG GHI ($count) — Thao tác bình thường"
                        statusBadgeView?.visibility = View.VISIBLE
                        attachRecordCapture()
                    }
                }
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            applyCutoutMode(this)
        }
        recordCaptureView = capture
        recordCaptureParams = params
        isCaptureAttached = false
        attachRecordCapture()
    }

    private fun stopFloatingRecording() {
        forwardJob?.cancel()
        forwardJob = null
        isForwardingGesture = false
        isRecording = false
        detachRecordCapture()
        recordCaptureView = null
        recordCaptureParams = null
        pathLineView?.visibility = View.VISIBLE
        hideStatusBadge()
        updateControlBarUi()
        rebuildTargetHandles()
        if (overlaySteps.isNotEmpty()) {
            Toast.makeText(this, "Đã ghi ${overlaySteps.size} thao tác! Nhấn ▶ để chạy.", Toast.LENGTH_SHORT).show()
        }
    }

    // --- PLAYBACK VIA ACCESSIBILITY SERVICE ---

    private fun startPlayback() {
        val accService = TapFlowAccessibilityService.instance
        if (accService == null) {
            Toast.makeText(
                this,
                "Hãy bật dịch vụ Trợ năng TapFlow trước khi chạy!",
                Toast.LENGTH_LONG
            ).show()
            PermissionUtils.openAccessibilitySettings(this)
            return
        }
        if (overlaySteps.isEmpty()) {
            Toast.makeText(this, "Hãy thêm điểm chạm hoặc ghi thao tác trước!", Toast.LENGTH_SHORT).show()
            return
        }

        dismissPopup()
        isPlaying = true
        setHandlesTouchable(false)
        updateControlBarUi()
        showStatusBadge("▶ Đang chạy...", "#00874E")

        playbackJob = serviceScope.launch {
            var loopIdx = 0
            try {
                while (isActive) {
                    if (loopCount > 0 && loopIdx >= loopCount) break
                    val snapshot = overlaySteps.toList()
                    if (snapshot.isEmpty()) break

                    for ((idx, step) in snapshot.withIndex()) {
                        if (!isActive) break
                        pathLineView?.activeStepIndex = idx
                        val speed = speedMultiplier.coerceAtLeast(0.25f)
                        val handleView = handleViews["${step.id}_start"]

                        // Compute exact screen coordinate straight from the handle view (or raw coord if no handle)
                        val tapLoc = IntArray(2)
                        val actualX: Float
                        val actualY: Float
                        if (handleView != null && handleView.isAttachedToWindow) {
                            handleView.getLocationOnScreen(tapLoc)
                            actualX = tapLoc[0] + handleView.width / 2f
                            actualY = tapLoc[1] + handleView.height / 2f
                        } else {
                            actualX = step.startX
                            actualY = step.startY
                        }

                        // Flash handle bright green while firing
                        handleView?.background = circleBg("#9900E676", "#FFFFFF", strokeDp = 2)

                        val loopLabel = if (loopCount == 0) "#${loopIdx + 1}" else "${loopIdx + 1}/$loopCount"
                        statusBadgeView?.text = "▶ $loopLabel • Bước ${idx + 1}/${snapshot.size}"

                        if (step.isSwipe) {
                            val pts = if (step.rawPath.size >= 2) {
                                step.rawPath
                            } else {
                                listOf(actualX to actualY, step.endX to step.endY)
                            }
                            val dur = (step.durationMs / speed).toLong().coerceIn(80L, 4_000L)
                            accService.performSwipe(pts, dur)
                        } else {
                            val hold = (step.durationMs / speed).toLong().coerceIn(20L, 2_000L)
                            accService.performTap(actualX, actualY, hold)
                        }

                        // Restore handle color
                        val fillHex = if (step.isSwipe) "#5510B981" else if (currentMode == AutomationMode.SINGLE) "#5506B6D4" else "#556366F1"
                        val strokeHex = if (step.isSwipe) "#10B981" else if (currentMode == AutomationMode.SINGLE) "#22D3EE" else "#818CF8"
                        handleView?.background = circleBg(fillHex, strokeHex, strokeDp = 2)

                        val waitMs = (step.delayAfterMs / speed).toLong().coerceAtLeast(20L)
                        delay(waitMs)
                    }
                    loopIdx++
                }
            } finally {
                stopPlayback()
            }
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        isPlaying = false
        setHandlesTouchable(true)
        pathLineView?.activeStepIndex = -1
        hideStatusBadge()
        updateControlBarUi()
    }

    // --- STATUS BADGE ---

    private fun showStatusBadge(text: String, bgHex: String) {
        hideStatusBadge()
        val badge = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(bgHex, "#FFFFFF", radiusDp = 99, strokeDp = 1)
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(38)
            applyCutoutMode(this)
        }
        statusBadgeView = badge
        windowManager.addView(badge, params)
    }

    private fun hideStatusBadge() {
        statusBadgeView?.let { runCatching { windowManager.removeView(it) } }
        statusBadgeView = null
    }

    // --- FLOATING POPUP EDITORS ---

    private fun dismissPopup() {
        configPopupView?.let { runCatching { windowManager.removeView(it) } }
        configPopupView = null
    }

    private fun showStepEditorPopup(step: OverlayStep, number: Int) {
        dismissPopup()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#F50F172A", "#38BDF8", radiusDp = 18, strokeDp = 1)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        card.addView(TextView(this).apply {
            text = if (step.isSwipe) "Vuốt #$number" else "Điểm chạm #$number"
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        })

        val delayLabel = TextView(this).apply {
            text = "Độ trễ: ${step.delayAfterMs} ms"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            setPadding(0, dp(8), 0, dp(6))
        }
        card.addView(delayLabel)

        val delayRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(50L, 100L, 250L, 500L, 1000L).forEach { preset ->
            delayRow.addView(makeChip("${preset}ms") {
                step.delayAfterMs = preset
                delayLabel.text = "Độ trễ: ${step.delayAfterMs} ms"
            })
        }
        card.addView(delayRow)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(12), 0, 0)
        }
        btnRow.addView(makeChip("Xóa", "#44EF4444", "#F87171") {
            overlaySteps.removeAll { it.id == step.id }
            dismissPopup()
            rebuildTargetHandles()
        })
        btnRow.addView(makeChip("Đóng", "#0284C7", "#FFFFFF") {
            dismissPopup()
        })
        card.addView(btnRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        configPopupView = card
        windowManager.addView(card, params)
    }

    private fun showQuickConfigPopup() {
        dismissPopup()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#F50F172A", "#22D3EE", radiusDp = 18, strokeDp = 1)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        card.addView(TextView(this).apply {
            text = "Cài đặt nhanh"
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        })

        val loopLabel = TextView(this).apply {
            text = "Số lượt lặp: ${if (loopCount == 0) "Vô hạn" else "$loopCount lượt"}"
            setTextColor(Color.parseColor("#69F0AE"))
            textSize = 13f
            setPadding(0, dp(8), 0, dp(4))
        }
        playLoopText = loopLabel
        card.addView(loopLabel)

        val loopRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0 to "∞", 1 to "1", 5 to "5", 10 to "10", 50 to "50").forEach { (value, label) ->
            loopRow.addView(makeChip(label) {
                loopCount = value
                loopLabel.text = "Số lượt lặp: ${if (loopCount == 0) "Vô hạn" else "$loopCount lượt"}"
            })
        }
        card.addView(loopRow)

        val speedLabel = TextView(this).apply {
            text = "Tốc độ: ${speedMultiplier}x"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            setPadding(0, dp(10), 0, dp(4))
        }
        card.addView(speedLabel)

        val speedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f).forEach { mult ->
            speedRow.addView(makeChip("${mult}x") {
                speedMultiplier = mult
                speedLabel.text = "Tốc độ: ${speedMultiplier}x"
            })
        }
        card.addView(speedRow)

        val closeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(12), 0, 0)
        }
        closeRow.addView(makeChip("Mở app", "#1E293B", "#CBD5E1") {
            dismissPopup()
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        closeRow.addView(makeChip("Xong", "#0284C7", "#FFFFFF") {
            dismissPopup()
        })
        card.addView(closeRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        configPopupView = card
        windowManager.addView(card, params)
    }

    private fun makeChip(
        label: String,
        bgHex: String = "#1E293B",
        textHex: String = "#E2E8F0",
        onClick: () -> Unit,
    ): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(bgHex, "#334155", radiusDp = 10)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun saveOverlayStepsToDb() {
        if (overlaySteps.isEmpty()) {
            Toast.makeText(this, "Chưa có thao tác nào để lưu", Toast.LENGTH_SHORT).show()
            return
        }
        val name = currentScriptName.ifBlank {
            "Kịch bản nổi (${overlaySteps.size} bước)"
        }
        val steps = overlaySteps.mapIndexed { idx, s ->
            GestureStep(
                orderIndex = idx,
                type = if (s.isSwipe) GestureType.SWIPE else GestureType.TAP,
                startX = (s.startX / screenW).coerceIn(0f, 1f),
                startY = (s.startY / screenH).coerceIn(0f, 1f),
                endX = (s.endX / screenW).coerceIn(0f, 1f),
                endY = (s.endY / screenH).coerceIn(0f, 1f),
                delayAfterMs = s.delayAfterMs,
                durationMs = s.durationMs,
                pathPoints = s.rawPath.map { NormalizedPoint((it.first / screenW).coerceIn(0f, 1f), (it.second / screenH).coerceIn(0f, 1f)) }
            )
        }
        serviceScope.launch {
            val savedId = scriptRepository.saveScript(
                AutomationScript(
                    id = currentScriptId,
                    name = name,
                    mode = currentMode,
                    loopCount = loopCount,
                    speedMultiplier = speedMultiplier,
                    steps = steps,
                )
            )
            currentScriptId = savedId
            currentScriptName = name
            Toast.makeText(this@FloatingOverlayService, "Đã lưu \"$name\"", Toast.LENGTH_SHORT).show()
        }
    }

    // --- FOREGROUND NOTIFICATION ---

    private fun startForegroundWithNotification() {
        val channelId = "tapflow_overlay_channel"
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.overlay_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, FloatingOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setContentIntent(openAppIntent)
            .addAction(0, "Đóng", stopIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        forwardJob?.cancel()
        playbackJob?.cancel()
        dismissPopup()
        hideStatusBadge()
        detachRecordCapture()
        recordCaptureView = null
        recordCaptureParams = null
        clearAllHandles()
        pathLineView?.let { runCatching { windowManager.removeView(it) } }
        pathLineView = null
        controlBarView?.let { runCatching { windowManager.removeView(it) } }
        controlBarView = null
        OverlayBridge.setOverlayRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.START_OVERLAY"
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_AUTO_RECORD = "extra_auto_record"
        private const val NOTIFICATION_ID = 4201

        fun start(
            context: Context,
            mode: AutomationMode,
            script: AutomationScript? = null,
            autoRecord: Boolean = false,
        ) {
            OverlayBridge.pendingScript = script
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_AUTO_RECORD, autoRecord)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}
