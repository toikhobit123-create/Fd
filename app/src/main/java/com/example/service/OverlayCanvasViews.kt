package com.example.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class OverlayStep(
    val id: Long,
    val isSwipe: Boolean,
    var startX: Float, // screen raw pixels
    var startY: Float,
    var endX: Float,
    var endY: Float,
    var delayAfterMs: Long = 300L,
    var durationMs: Long = 60L,
    var rawPath: List<Pair<Float, Float>> = emptyList(),
)

/**
 * Non-touchable full-screen overlay drawing swipe arrows and dashed links between steps.
 */
class OverlayPathLineView(context: Context) : View(context) {

    var steps: List<OverlayStep> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var activeStepIndex: Int = -1
        set(value) {
            field = value
            invalidate()
        }

    private val screenLoc = IntArray(2)

    private val linkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 56, 189, 248)
        strokeWidth = 4f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(14f, 12f), 0f)
    }

    private val swipePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 16, 185, 129)
        strokeWidth = 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val activeSwipePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(245, 105, 240, 174)
        strokeWidth = 14f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        getLocationOnScreen(screenLoc)
        val ox = screenLoc[0].toFloat()
        val oy = screenLoc[1].toFloat()

        // Sequential dashed links
        for (i in 0 until steps.size - 1) {
            val a = steps[i]
            val b = steps[i + 1]
            val sx = (if (a.isSwipe) a.endX else a.startX) - ox
            val sy = (if (a.isSwipe) a.endY else a.startY) - oy
            canvas.drawLine(sx, sy, b.startX - ox, b.startY - oy, linkPaint)
        }

        // Swipe lines and freehand paths
        steps.forEachIndexed { idx, step ->
            if (!step.isSwipe) return@forEachIndexed
            val paint = if (idx == activeStepIndex) activeSwipePaint else swipePaint
            if (step.rawPath.size >= 2) {
                val p = Path()
                step.rawPath.forEachIndexed { pIdx, pt ->
                    if (pIdx == 0) p.moveTo(pt.first - ox, pt.second - oy)
                    else p.lineTo(pt.first - ox, pt.second - oy)
                }
                canvas.drawPath(p, paint)
            } else {
                val sx = step.startX - ox
                val sy = step.startY - oy
                val ex = step.endX - ox
                val ey = step.endY - oy
                canvas.drawLine(sx, sy, ex, ey, paint)
                val angle = atan2(ey - sy, ex - sx)
                val arrowLen = 28f
                canvas.drawLine(
                    ex, ey,
                    ex - arrowLen * cos(angle - 0.5f),
                    ey - arrowLen * sin(angle - 0.5f),
                    paint
                )
                canvas.drawLine(
                    ex, ey,
                    ex - arrowLen * cos(angle + 0.5f),
                    ey - arrowLen * sin(angle + 0.5f),
                    paint
                )
            }
        }
    }
}

/**
 * Full-screen translucent gesture capture overlay used during Floating Record mode.
 * Draws glowing amber trails under the user's finger and emits real screen coordinates.
 */
class OverlayRecordCaptureView(
    context: Context,
    private val onGestureCaptured: (
        isSwipe: Boolean,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        delayFromPrevMs: Long,
        pathPoints: List<Pair<Float, Float>>,
    ) -> Unit,
) : View(context) {

    private val currentPath = Path()
    private val currentPoints = mutableListOf<Pair<Float, Float>>()
    private var startRawX = 0f
    private var startRawY = 0f
    private var gestureStartTime = 0L
    private var lastGestureEndTime = System.currentTimeMillis()
    private var hasCapturedAny = false
    private val screenLoc = IntArray(2)

    var isForwarding: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 249, 115, 22)
        strokeWidth = 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 249, 115, 22)
        strokeWidth = 8f
        style = Paint.Style.STROKE
    }

    private val bgPaint = Paint().apply {
        color = Color.argb(14, 15, 23, 42)
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 255, 178, 112)
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!isForwarding) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            canvas.drawRect(4f, 4f, width - 4f, height - 4f, borderPaint)
        }
        canvas.drawPath(currentPath, strokePaint)
        currentPoints.firstOrNull()?.let { pt ->
            getLocationOnScreen(screenLoc)
            canvas.drawCircle(pt.first - screenLoc[0], pt.second - screenLoc[1], 14f, dotPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isForwarding) return false

        getLocationOnScreen(screenLoc)
        val ox = screenLoc[0].toFloat()
        val oy = screenLoc[1].toFloat()
        val rx = event.rawX
        val ry = event.rawY

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureStartTime = System.currentTimeMillis()
                startRawX = rx
                startRawY = ry
                currentPoints.clear()
                currentPoints.add(rx to ry)
                currentPath.reset()
                currentPath.moveTo(rx - ox, ry - oy)
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val last = currentPoints.lastOrNull()
                if (last == null || hypot(rx - last.first, ry - last.second) >= 12f) {
                    if (currentPoints.size < 80) {
                        currentPoints.add(rx to ry)
                    }
                    currentPath.lineTo(rx - ox, ry - oy)
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val now = System.currentTimeMillis()
                val duration = (now - gestureStartTime).coerceIn(45L, 3_500L)
                val delayFromPrev = if (hasCapturedAny) {
                    (gestureStartTime - lastGestureEndTime).coerceIn(40L, 4_000L)
                } else {
                    300L
                }
                val dist = hypot(rx - startRawX, ry - startRawY)
                val maxDev = currentPoints.maxOfOrNull { hypot(it.first - startRawX, it.second - startRawY) } ?: 0f
                val isSwipe = dist > 48f || maxDev > 60f
                val savedPath = if (isSwipe) currentPoints.toList() + (rx to ry) else emptyList()

                hasCapturedAny = true
                lastGestureEndTime = now
                currentPoints.clear()
                currentPath.reset()
                invalidate()

                onGestureCaptured(
                    isSwipe,
                    startRawX,
                    startRawY,
                    rx,
                    ry,
                    duration,
                    delayFromPrev,
                    savedPath
                )
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                currentPoints.clear()
                currentPath.reset()
                invalidate()
                return true
            }
        }
        return false
    }
}
