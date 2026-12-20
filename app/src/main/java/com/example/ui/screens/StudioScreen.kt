package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppSettings
import com.example.data.model.AutomationMode
import com.example.data.model.CanvasBackgroundMode
import com.example.data.model.GestureStep
import com.example.data.model.GestureType
import com.example.data.model.StudioStatus
import com.example.ui.components.ModeBadgePill
import com.example.ui.components.accentColor
import com.example.ui.state.StudioUiState
import com.example.ui.theme.CanvasDarkAccentGrid
import com.example.ui.theme.CanvasDarkBg
import com.example.ui.theme.CanvasDarkGrid
import com.example.ui.theme.ModeMultiColor
import com.example.ui.theme.ModeRecordColor
import com.example.ui.theme.ModeSingleColor
import com.example.ui.theme.ModeSwipeColor
import com.example.ui.theme.MonoCoordStyle
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun StudioScreen(
    state: StudioUiState,
    settings: AppSettings,
    onClose: () -> Unit,
    onTogglePlayback: (() -> Unit) -> Unit,
    onToggleRecording: () -> Unit,
    onAddTap: () -> Unit,
    onAddSwipe: () -> Unit,
    onUpdateStepPosition: (String, Float, Float, Boolean) -> Unit,
    onUpdateStepTiming: (String, Long, Long) -> Unit,
    onMoveStep: (String, Boolean) -> Unit,
    onDeleteStep: (String) -> Unit,
    onClearAllSteps: () -> Unit,
    onUpdateConfig: (Int, Float, Long, Float) -> Unit,
    onApplyGlobalInterval: (Long, Long) -> Unit,
    onSelectStep: (String?) -> Unit,
    onSaveScript: (String) -> Unit,
    onSetBgMode: (CanvasBackgroundMode) -> Unit,
    onResetPracticeScore: () -> Unit,
    onToggleToolbarExpanded: () -> Unit,
    onToggleToolbarPosition: () -> Unit,
    onRecordStart: (Float, Float) -> Unit,
    onRecordMove: (Float, Float) -> Unit,
    onRecordEnd: (Float, Float) -> Unit,
    onManualPracticeTap: (Float, Float) -> Unit,
) {
    BackHandler(onBack = onClose)

    val haptic = LocalHapticFeedback.current
    val performTickHaptic = {
        if (settings.hapticFeedback) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    var showConfigSheet by remember { mutableStateOf(false) }
    var showTimelineSheet by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }

    val selectedStepIndex = remember(state.selectedStepId, state.steps) {
        state.steps.indexOfFirst { it.id == state.selectedStepId }
    }
    val selectedStep = state.steps.getOrNull(selectedStepIndex)

    if (selectedStep != null) {
        StepEditorSheet(
            step = selectedStep,
            stepNumber = selectedStepIndex + 1,
            canMoveUp = selectedStepIndex > 0,
            canMoveDown = selectedStepIndex < state.steps.lastIndex,
            onSave = { delayMs, durationMs ->
                onUpdateStepTiming(selectedStep.id, delayMs, durationMs)
            },
            onMoveUp = { onMoveStep(selectedStep.id, true) },
            onMoveDown = { onMoveStep(selectedStep.id, false) },
            onDelete = { onDeleteStep(selectedStep.id) },
            onDismiss = { onSelectStep(null) }
        )
    }

    if (showConfigSheet) {
        StudioConfigSheet(
            state = state,
            onUpdateConfig = onUpdateConfig,
            onApplyGlobalInterval = onApplyGlobalInterval,
            onDismiss = { showConfigSheet = false }
        )
    }

    if (showTimelineSheet) {
        TimelineSheet(
            steps = state.steps,
            onEditStep = { onSelectStep(it) },
            onDeleteStep = onDeleteStep,
            onClearAll = onClearAllSteps,
            onDismiss = { showTimelineSheet = false }
        )
    }

    if (showSaveDialog) {
        SaveScriptDialog(
            initialName = state.scriptName.ifBlank {
                when (state.mode) {
                    AutomationMode.SINGLE -> "Nhấn nhanh 1 điểm"
                    AutomationMode.MULTI -> "Chuỗi ${state.steps.size} điểm"
                    AutomationMode.SWIPE -> "Cuộn vuốt tự động"
                    AutomationMode.RECORD -> "Thao tác đã ghi (${state.steps.size})"
                }
            },
            isUpdating = state.scriptId > 0L,
            onSave = onSaveScript,
            onDismiss = { showSaveDialog = false }
        )
    }

    val isRecording = state.status == StudioStatus.RECORDING
    val isPlaying = state.status == StudioStatus.PLAYING
    val isCountingDown = state.status == StudioStatus.COUNTDOWN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasDarkBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Compact Top Studio Bar
        Surface(
            color = Color(0xFF0E1725),
            border = BorderStroke(1.dp, Color(0xFF1E2D42)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.padding(end = 8.dp)) {
                        Text(
                            text = state.scriptName.ifBlank { state.mode.displayName },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ModeBadgePill(mode = state.mode)
                            Text(
                                text = "${state.steps.size} bước",
                                style = MonoCoordStyle,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }

                // Canvas Mode Switcher (Grid vs Practice Targets)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CanvasBgChip(
                        icon = Icons.Rounded.GridOn,
                        selected = state.canvasBackgroundMode == CanvasBackgroundMode.GRID,
                        contentDescription = "Lưới tọa độ",
                        onClick = { onSetBgMode(CanvasBackgroundMode.GRID) }
                    )
                    CanvasBgChip(
                        icon = Icons.Rounded.TrackChanges,
                        selected = state.canvasBackgroundMode == CanvasBackgroundMode.PRACTICE,
                        contentDescription = "Mục tiêu thử nghiệm",
                        onClick = { onSetBgMode(CanvasBackgroundMode.PRACTICE) }
                    )
                }
            }
        }

        // Interactive Playground Canvas Area
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current

            val currentRecordStart by rememberUpdatedState(onRecordStart)
            val currentRecordMove by rememberUpdatedState(onRecordMove)
            val currentRecordEnd by rememberUpdatedState(onRecordEnd)
            val currentManualTap by rememberUpdatedState(onManualPracticeTap)
            val currentIsRecording by rememberUpdatedState(isRecording)
            val currentIsPlaying by rememberUpdatedState(isPlaying)
            var rippleClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

            LaunchedEffect(state.ripples.isNotEmpty(), isPlaying) {
                while (state.ripples.isNotEmpty() || isPlaying) {
                    withFrameNanos {
                        rippleClockMs = System.currentTimeMillis()
                    }
                }
            }

            val pulseTransition = rememberInfiniteTransition(label = "record_pulse")
            val recordBorderAlpha by pulseTransition.animateFloat(
                initialValue = 0.25f,
                targetValue = 0.9f,
                animationSpec = infiniteRepeatable(
                    animation = tween(750, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "rec_alpha"
            )

            // Main Canvas Layer (Grid, Connections, Swipe Trails, Ripples, Live Recording Path, Cursor)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(widthPx, heightPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val sx = down.position.x / widthPx
                            val sy = down.position.y / heightPx
                            if (currentIsRecording) {
                                currentRecordStart(sx, sy)
                                var lastX = sx
                                var lastY = sy
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    lastX = change.position.x / widthPx
                                    lastY = change.position.y / heightPx
                                    if (!change.pressed) {
                                        currentRecordEnd(lastX, lastY)
                                        break
                                    } else {
                                        currentRecordMove(lastX, lastY)
                                        change.consume()
                                    }
                                }
                            } else if (!currentIsPlaying) {
                                currentManualTap(sx, sy)
                            }
                        }
                    }
            ) {
                val w = size.width
                val h = size.height

                // Background precision grid
                val gridStep = 36.dp.toPx()
                var x = gridStep
                var col = 1
                while (x < w) {
                    drawLine(
                        color = if (col % 3 == 0) CanvasDarkAccentGrid else CanvasDarkGrid,
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = if (col % 3 == 0) 1.4f else 1f
                    )
                    x += gridStep
                    col++
                }
                var y = gridStep
                var row = 1
                while (y < h) {
                    drawLine(
                        color = if (row % 3 == 0) CanvasDarkAccentGrid else CanvasDarkGrid,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (row % 3 == 0) 1.4f else 1f
                    )
                    y += gridStep
                    row++
                }

                // Recording active glowing border
                if (isRecording) {
                    drawRect(
                        color = ModeRecordColor.copy(alpha = recordBorderAlpha),
                        style = Stroke(width = 6.dp.toPx())
                    )
                }

                // Sequential dashed links between steps
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                for (i in 0 until state.steps.size - 1) {
                    val cur = state.steps[i]
                    val next = state.steps[i + 1]
                    val startPt = Offset(
                        (if (cur.type == GestureType.SWIPE) cur.endX else cur.startX) * w,
                        (if (cur.type == GestureType.SWIPE) cur.endY else cur.startY) * h,
                    )
                    val endPt = Offset(next.startX * w, next.startY * h)
                    drawLine(
                        color = Color(0x5538BDF8),
                        start = startPt,
                        end = endPt,
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                // Swipe paths (both authored straight lines and recorded freehand paths)
                state.steps.forEachIndexed { idx, step ->
                    if (step.type == GestureType.SWIPE) {
                        val isActive = state.activeStepIndex == idx && isPlaying
                        val pathColor = if (isActive) Color(0xFF69F0AE) else ModeSwipeColor
                        if (step.pathPoints.size >= 2) {
                            val strokePath = Path().apply {
                                step.pathPoints.forEachIndexed { pIdx, pt ->
                                    if (pIdx == 0) moveTo(pt.x * w, pt.y * h)
                                    else lineTo(pt.x * w, pt.y * h)
                                }
                            }
                            drawPath(
                                path = strokePath,
                                color = pathColor.copy(alpha = if (isActive) 0.95f else 0.7f),
                                style = Stroke(
                                    width = if (isActive) 7.dp.toPx() else 5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        } else {
                            val s = Offset(step.startX * w, step.startY * h)
                            val e = Offset(step.endX * w, step.endY * h)
                            drawLine(
                                color = pathColor.copy(alpha = 0.25f),
                                start = s,
                                end = e,
                                strokeWidth = 10.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = pathColor,
                                start = s,
                                end = e,
                                strokeWidth = 4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            // Directional arrowhead
                            val angle = atan2(e.y - s.y, e.x - s.x)
                            val arrowLen = 14.dp.toPx()
                            val p1 = Offset(
                                e.x - arrowLen * cos(angle - 0.5f),
                                e.y - arrowLen * sin(angle - 0.5f)
                            )
                            val p2 = Offset(
                                e.x - arrowLen * cos(angle + 0.5f),
                                e.y - arrowLen * sin(angle + 0.5f)
                            )
                            drawLine(pathColor, e, p1, 3.5.dp.toPx(), StrokeCap.Round)
                            drawLine(pathColor, e, p2, 3.5.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }

                // Active freehand path while recording
                if (state.activeDrawingPath.size >= 2) {
                    val recPath = Path().apply {
                        state.activeDrawingPath.forEachIndexed { idx, pt ->
                            if (idx == 0) moveTo(pt.x * w, pt.y * h)
                            else lineTo(pt.x * w, pt.y * h)
                        }
                    }
                    drawPath(
                        path = recPath,
                        color = ModeRecordColor,
                        style = Stroke(
                            width = 6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Active playback cursor trail
                if (state.cursor.trail.size >= 2) {
                    val trailPath = Path().apply {
                        state.cursor.trail.forEachIndexed { idx, pt ->
                            if (idx == 0) moveTo(pt.x * w, pt.y * h)
                            else lineTo(pt.x * w, pt.y * h)
                        }
                    }
                    drawPath(
                        path = trailPath,
                        color = Color(0xCC69F0AE),
                        style = Stroke(
                            width = 8.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Ripples
                val now = rippleClockMs
                state.ripples.forEach { ripple ->
                    val age = ((now - ripple.createdAt).coerceAtLeast(0L) / 560f).coerceIn(0f, 1f)
                    val color = if (ripple.isSwipe) ModeSwipeColor else ripple.colorKey.accentColor()
                    drawCircle(
                        color = color.copy(alpha = (1f - age) * 0.55f),
                        radius = (18f + age * 46f).dp.toPx(),
                        center = Offset(ripple.x * w, ripple.y * h),
                        style = Stroke(width = (3f - age * 2f).coerceAtLeast(0.8f).dp.toPx())
                    )
                }

                // Animated Playback Cursor
                if (state.cursor.isVisible) {
                    val cx = state.cursor.x * w
                    val cy = state.cursor.y * h
                    val outerRadius = if (state.cursor.isPressed) 22.dp.toPx() else 16.dp.toPx()
                    drawCircle(
                        color = Color(0x4469F0AE),
                        radius = outerRadius,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = if (state.cursor.isPressed) Color(0xFF00E676) else Color(0xFF22D3EE),
                        radius = if (state.cursor.isPressed) 10.dp.toPx() else 8.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.5.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }

            // Practice Targets Overlay
            if (state.canvasBackgroundMode == CanvasBackgroundMode.PRACTICE) {
                state.practiceTargets.forEach { target ->
                    val txPx = (target.x * widthPx).roundToInt()
                    val tyPx = (target.y * heightPx).roundToInt()
                    val halfPx = with(density) { 42.dp.roundToPx() }
                    val recentlyHit = rippleClockMs - target.lastHitTimestamp < 180L
                    Surface(
                        shape = CircleShape,
                        color = if (recentlyHit) Color(0x4400E676) else Color(0x1E38BDF8),
                        border = BorderStroke(
                            width = if (recentlyHit) 2.5.dp else 1.5.dp,
                            color = if (recentlyHit) Color(0xFF00E676) else Color(0x6638BDF8)
                        ),
                        modifier = Modifier
                            .offset { IntOffset(txPx - halfPx, tyPx - halfPx) }
                            .size(84.dp)
                            .scale(if (recentlyHit) 1.08f else 1.0f)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "${target.hitCount}",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (recentlyHit) Color(0xFF69F0AE) else Color(0xFFBAE6FD)
                            )
                            Text(
                                text = "Mục tiêu ${target.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }

            // Draggable Step Nodes & Swipe Handles (hidden only while actively recording raw gestures)
            if (!isRecording) {
                state.steps.forEachIndexed { idx, step ->
                    val isActive = state.activeStepIndex == idx && isPlaying
                    val nodeColor = when {
                        isActive -> Color(0xFF00E676)
                        step.type == GestureType.SWIPE -> ModeSwipeColor
                        state.mode == AutomationMode.SINGLE -> ModeSingleColor
                        else -> ModeMultiColor
                    }

                    // Start Handle (or single tap node)
                    DraggableNodeHandle(
                        label = if (step.type == GestureType.SWIPE) "${idx + 1}A" else "${idx + 1}",
                        coordLabel = if (settings.showCoordinates) {
                            "${(step.startX * 100).roundToInt()},${(step.startY * 100).roundToInt()}"
                        } else null,
                        color = nodeColor,
                        isActive = isActive,
                        centerX = step.startX * widthPx,
                        centerY = step.startY * heightPx,
                        canvasWidth = widthPx,
                        canvasHeight = heightPx,
                        onDragNormalized = { nx, ny ->
                            if (!isPlaying) onUpdateStepPosition(step.id, nx, ny, false)
                        },
                        onTap = {
                            if (!isPlaying) onSelectStep(step.id)
                        }
                    )

                    // End Handle for Swipes
                    if (step.type == GestureType.SWIPE) {
                        DraggableNodeHandle(
                            label = "${idx + 1}B",
                            coordLabel = null,
                            color = nodeColor.copy(alpha = 0.88f),
                            isActive = isActive,
                            centerX = step.endX * widthPx,
                            centerY = step.endY * heightPx,
                            canvasWidth = widthPx,
                            canvasHeight = heightPx,
                            onDragNormalized = { nx, ny ->
                                if (!isPlaying) onUpdateStepPosition(step.id, nx, ny, true)
                            },
                            onTap = {
                                if (!isPlaying) onSelectStep(step.id)
                            }
                        )
                    }
                }
            }

            // Empty canvas prompt for Record mode
            if (state.steps.isEmpty() && !isRecording) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FiberManualRecord,
                        contentDescription = null,
                        tint = ModeRecordColor.copy(alpha = 0.7f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Sẵn sàng ghi thao tác",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Nhấn nút Ghi màu cam trên thanh điều khiển, sau đó chạm hoặc vuốt tự nhiên lên màn hình.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }

            // Live Telemetry & Feedback Pills (top of canvas)
            Column(
                modifier = Modifier
                    .align(if (state.isToolbarDockedTop) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPlaying || isRecording) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xDD0F172A),
                        border = BorderStroke(
                            1.dp,
                            if (isRecording) ModeRecordColor else Color(0xFF00E676)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (isRecording) {
                                Text(
                                    text = "● ĐANG GHI",
                                    style = MonoCoordStyle.copy(fontWeight = FontWeight.Bold),
                                    color = ModeRecordColor
                                )
                                Text(
                                    text = "${state.steps.size} thao tác",
                                    style = MonoCoordStyle,
                                    color = Color.White
                                )
                            } else {
                                Text(
                                    text = if (state.loopCount == 0) "Lượt #${state.currentLoop}" else "${state.currentLoop}/${state.loopCount}",
                                    style = MonoCoordStyle.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF69F0AE)
                                )
                                Text(
                                    text = "${state.liveCps} CPS",
                                    style = MonoCoordStyle,
                                    color = Color(0xFF38BDF8)
                                )
                                Text(
                                    text = "${state.sessionTaps + state.sessionSwipes} lần",
                                    style = MonoCoordStyle,
                                    color = Color.White
                                )
                            }
                        }
                    }
                } else if (state.canvasBackgroundMode == CanvasBackgroundMode.PRACTICE) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xCC0F172A),
                        border = BorderStroke(1.dp, Color(0xFF243449))
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Điểm trúng mục tiêu: ${state.practiceScore}",
                                style = MonoCoordStyle,
                                color = Color(0xFFBAE6FD)
                            )
                            IconButton(
                                onClick = onResetPracticeScore,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Đặt lại điểm thử",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = state.feedbackBanner != null && !isCountingDown,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xD9111C2D),
                        border = BorderStroke(1.dp, Color(0xFF2A3E59))
                    ) {
                        Text(
                            text = state.feedbackBanner.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Countdown Overlay
            if (isCountingDown && state.countdownValue > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x88000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0E1725),
                        border = BorderStroke(3.dp, Color(0xFF22D3EE)),
                        modifier = Modifier.size(120.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${state.countdownValue}",
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 52.sp),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // In-App Floating Control Bar (dockable bottom/top, collapsible)
            Box(
                modifier = Modifier
                    .align(if (state.isToolbarDockedTop) Alignment.TopCenter else Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 14.dp)
                    .navigationBarsPadding()
            ) {
                StudioFloatingToolbar(
                    isExpanded = state.toolbarExpanded,
                    isPlaying = isPlaying || isCountingDown,
                    isRecording = isRecording,
                    stepCount = state.steps.size,
                    isDockedTop = state.isToolbarDockedTop,
                    onTogglePlay = { onTogglePlayback(performTickHaptic) },
                    onToggleRecord = onToggleRecording,
                    onAddTap = onAddTap,
                    onAddSwipe = onAddSwipe,
                    onOpenTimeline = { showTimelineSheet = true },
                    onOpenConfig = { showConfigSheet = true },
                    onSaveScript = { showSaveDialog = true },
                    onToggleExpand = onToggleToolbarExpanded,
                    onTogglePosition = onToggleToolbarPosition,
                )
            }
        }
    }
}

@Composable
private fun CanvasBgChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Color(0xFF164E63) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, Color(0xFF22D3EE)) else null,
        modifier = Modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) Color(0xFF67E8F9) else Color(0xFF94A3B8),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DraggableNodeHandle(
    label: String,
    coordLabel: String?,
    color: Color,
    isActive: Boolean,
    centerX: Float,
    centerY: Float,
    canvasWidth: Float,
    canvasHeight: Float,
    onDragNormalized: (Float, Float) -> Unit,
    onTap: () -> Unit,
) {
    val density = LocalDensity.current
    val touchHalfPx = with(density) { 26.dp.roundToPx() }
    val latestCenterX by rememberUpdatedState(centerX)
    val latestCenterY by rememberUpdatedState(centerY)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .offset { IntOffset(centerX.roundToInt() - touchHalfPx, centerY.roundToInt() - touchHalfPx) }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .pointerInput(label, canvasWidth, canvasHeight) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val nx = (latestCenterX + dragAmount.x) / canvasWidth
                        val ny = (latestCenterY + dragAmount.y) / canvasHeight
                        onDragNormalized(nx, ny)
                    }
                }
                .pointerInput(label) {
                    detectTapGestures(onTap = { onTap() })
                }
        ) {
            Surface(
                shape = CircleShape,
                color = color.copy(alpha = if (isActive) 0.38f else 0.20f),
                border = BorderStroke(if (isActive) 3.dp else 2.dp, color),
                modifier = Modifier
                    .size(if (isActive) 44.dp else 38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
        if (coordLabel != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xBB090F18)
            ) {
                Text(
                    text = coordLabel,
                    style = MonoCoordStyle.copy(fontSize = 9.sp),
                    color = Color(0xFFCBD5E1),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioFloatingToolbar(
    isExpanded: Boolean,
    isPlaying: Boolean,
    isRecording: Boolean,
    stepCount: Int,
    isDockedTop: Boolean,
    onTogglePlay: () -> Unit,
    onToggleRecord: () -> Unit,
    onAddTap: () -> Unit,
    onAddSwipe: () -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenConfig: () -> Unit,
    onSaveScript: () -> Unit,
    onToggleExpand: () -> Unit,
    onTogglePosition: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xF0111C2D),
        border = BorderStroke(1.dp, Color(0xFF283A54)),
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Primary Play / Stop Button
                Surface(
                    onClick = onTogglePlay,
                    enabled = !isRecording,
                    shape = RoundedCornerShape(16.dp),
                    color = if (isPlaying) Color(0xFFDC2626) else Color(0xFF00C853),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("studio_play_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Dừng" else "Phát",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (isPlaying) "Dừng" else "Phát",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }

                // Record / Stop Record Button
                Surface(
                    onClick = onToggleRecord,
                    enabled = !isPlaying,
                    shape = RoundedCornerShape(16.dp),
                    color = if (isRecording) Color(0xFFEA580C) else Color(0x33F97316),
                    border = BorderStroke(1.dp, ModeRecordColor),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("studio_record_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                            contentDescription = if (isRecording) "Dừng ghi" else "Ghi thao tác",
                            tint = if (isRecording) Color.White else ModeRecordColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isRecording) "Dừng ghi" else "Ghi",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (isRecording) Color.White else Color(0xFFFFB270)
                        )
                    }
                }

                // Save Quick Button
                IconButton(
                    onClick = onSaveScript,
                    enabled = stepCount > 0 && !isRecording && !isPlaying,
                    modifier = Modifier.testTag("studio_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Lưu kịch bản",
                        tint = if (stepCount > 0 && !isRecording && !isPlaying) Color(0xFF38BDF8) else Color(0xFF475569)
                    )
                }

                // Collapse/Expand Toggle
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.testTag("studio_toolbar_expand_button")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                        contentDescription = if (isExpanded) "Thu gọn thanh" else "Mở rộng thanh",
                        tint = Color(0xFFCBD5E1)
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ToolbarMiniAction(
                        icon = Icons.Rounded.AddCircleOutline,
                        label = "Điểm",
                        enabled = !isRecording && !isPlaying,
                        onClick = onAddTap,
                        modifier = Modifier.testTag("studio_add_tap")
                    )
                    ToolbarMiniAction(
                        icon = Icons.Rounded.Gesture,
                        label = "Vuốt",
                        enabled = !isRecording && !isPlaying,
                        onClick = onAddSwipe,
                        modifier = Modifier.testTag("studio_add_swipe")
                    )
                    ToolbarMiniAction(
                        icon = Icons.Rounded.FormatListNumbered,
                        label = "Bước",
                        enabled = !isRecording,
                        onClick = onOpenTimeline,
                        modifier = Modifier.testTag("studio_open_timeline")
                    )
                    ToolbarMiniAction(
                        icon = Icons.Rounded.Tune,
                        label = "Tốc độ",
                        enabled = !isRecording,
                        onClick = onOpenConfig,
                        modifier = Modifier.testTag("studio_open_config")
                    )
                    ToolbarMiniAction(
                        icon = Icons.Rounded.SwapVert,
                        label = if (isDockedTop) "Xuống" else "Lên",
                        enabled = true,
                        onClick = onTogglePosition,
                        modifier = Modifier.testTag("studio_move_toolbar")
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarMiniAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        modifier = modifier.height(50.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) Color(0xFFE2E8F0) else Color(0xFF475569),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) Color(0xFF94A3B8) else Color(0xFF475569),
                maxLines = 1
            )
        }
    }
}
