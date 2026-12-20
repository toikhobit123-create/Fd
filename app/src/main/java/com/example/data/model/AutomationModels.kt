package com.example.data.model

import com.example.ui.theme.ThemeMode
import java.util.UUID

enum class AutomationMode(
    val displayName: String,
    val shortName: String,
    val description: String,
) {
    SINGLE(
        displayName = "1 Điểm chạm",
        shortName = "1 điểm",
        description = "Lặp lại cú chạm tại một vị trí tùy chỉnh tốc độ cao"
    ),
    MULTI(
        displayName = "Đa điểm chạm",
        shortName = "Đa điểm",
        description = "Đặt chuỗi nhiều điểm chạm & vuốt theo thứ tự"
    ),
    SWIPE(
        displayName = "Vuốt tự động",
        shortName = "Vuốt",
        description = "Tạo đường vuốt mượt mà từ điểm A đến điểm B"
    ),
    RECORD(
        displayName = "Ghi & Phát lại",
        shortName = "Đã ghi",
        description = "Ghi lại thao tác tay thật rồi phát lại chuẩn xác"
    )
}

enum class GestureType(val labelVi: String) {
    TAP("Chạm"),
    SWIPE("Vuốt")
}

/**
 * Coordinates are normalized (0f..1f) relative to the interactive canvas bounds
 * so scripts stay accurate across screen rotations, split-screen, and tablets.
 */
data class GestureStep(
    val id: String = UUID.randomUUID().toString(),
    val orderIndex: Int = 0,
    val type: GestureType = GestureType.TAP,
    val startX: Float = 0.5f,
    val startY: Float = 0.5f,
    val endX: Float = 0.5f,
    val endY: Float = 0.5f,
    val delayAfterMs: Long = 350L,
    val durationMs: Long = 60L,
    val pathPoints: List<NormalizedPoint> = emptyList(),
)

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

data class AutomationScript(
    val id: Long = 0L,
    val name: String,
    val mode: AutomationMode,
    val loopCount: Int = 0, // 0 = infinite loop
    val speedMultiplier: Float = 1.0f,
    val jitterMs: Long = 0L,
    val jitterPx: Float = 0f,
    val createdAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long? = null,
    val totalPlays: Int = 0,
    val steps: List<GestureStep> = emptyList(),
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultIntervalMs: Long = 250L,
    val defaultHoldMs: Long = 60L,
    val enableJitterDefault: Boolean = false,
    val hapticFeedback: Boolean = true,
    val showCoordinates: Boolean = true,
    val countdownEnabled: Boolean = false,
)

data class SessionStats(
    val totalTaps: Long = 0L,
    val totalSwipes: Long = 0L,
    val lastCps: Float = 0f,
    val totalActiveSeconds: Long = 0L,
)

enum class CanvasBackgroundMode(val labelVi: String) {
    GRID("Lưới tọa độ"),
    PRACTICE("Mục tiêu thử")
}

data class PracticeTarget(
    val id: Int,
    val x: Float,
    val y: Float,
    val hitCount: Int = 0,
    val lastHitTimestamp: Long = 0L,
)

data class ActiveRipple(
    val id: Long,
    val x: Float,
    val y: Float,
    val colorKey: AutomationMode,
    val createdAt: Long = System.currentTimeMillis(),
    val isSwipe: Boolean = false,
)

data class CursorState(
    val isVisible: Boolean = false,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val isPressed: Boolean = false,
    val activeStepIndex: Int = -1,
    val trail: List<NormalizedPoint> = emptyList(),
)

enum class StudioStatus {
    IDLE,
    COUNTDOWN,
    PLAYING,
    RECORDING,
}
