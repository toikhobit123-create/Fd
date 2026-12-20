package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class TapFlowAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately unused: TapFlow does not read or inspect content from other apps.
    }

    override fun onInterrupt() {
        // No continuous feedback loop to interrupt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _isConnected.value = false
        if (instance === this) {
            instance = null
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        _isConnected.value = false
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    /**
     * Dispatches a real OS-level tap at screen pixel coordinates (x, y).
     */
    suspend fun performTap(x: Float, y: Float, durationMs: Long = 65L): Boolean {
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        val path = Path().apply {
            moveTo(safeX, safeY)
        }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            durationMs.coerceIn(50L, 2_000L)
        )
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchAndAwait(gesture)
    }

    /**
     * Dispatches a real OS-level swipe along a list of screen pixel points.
     */
    suspend fun performSwipe(points: List<Pair<Float, Float>>, durationMs: Long = 400L): Boolean {
        if (points.size < 2) return false
        val path = Path().apply {
            val first = points.first()
            moveTo(first.first.coerceAtLeast(1f), first.second.coerceAtLeast(1f))
            for (i in 1 until points.size) {
                val pt = points[i]
                lineTo(pt.first.coerceAtLeast(1f), pt.second.coerceAtLeast(1f))
            }
        }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            durationMs.coerceIn(80L, 4_000L)
        )
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchAndAwait(gesture)
    }

    private suspend fun dispatchAndAwait(gesture: GestureDescription): Boolean {
        return suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        Log.w(TAG, "dispatchGesture cancelled by system")
                        if (cont.isActive) cont.resume(false)
                    }
                },
                mainHandler
            )
            if (!dispatched) {
                Log.w(TAG, "dispatchGesture returned false")
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    companion object {
        private const val TAG = "TapFlowA11y"

        @Volatile
        var instance: TapFlowAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
