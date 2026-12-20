package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.TapFlowDatabase
import com.example.data.model.ActiveRipple
import com.example.data.model.AppSettings
import com.example.data.model.AutomationMode
import com.example.data.model.AutomationScript
import com.example.data.model.CanvasBackgroundMode
import com.example.data.model.CursorState
import com.example.data.model.GestureStep
import com.example.data.model.GestureType
import com.example.data.model.NormalizedPoint
import com.example.data.model.PracticeTarget
import com.example.data.model.SessionStats
import com.example.data.model.StudioStatus
import com.example.data.repository.ScriptRepository
import com.example.data.repository.SettingsRepository
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

enum class MainTab(val route: String) {
    HOME("home"),
    SCRIPTS("scripts"),
    SETTINGS("settings"),
}

data class StudioUiState(
    val isOpen: Boolean = false,
    val scriptId: Long = 0L,
    val scriptName: String = "",
    val mode: AutomationMode = AutomationMode.SINGLE,
    val steps: List<GestureStep> = emptyList(),
    val loopCount: Int = 0, // 0 = infinite
    val speedMultiplier: Float = 1.0f,
    val jitterMs: Long = 0L,
    val jitterPx: Float = 0f,
    val status: StudioStatus = StudioStatus.IDLE,
    val countdownValue: Int = 0,
    val currentLoop: Int = 0,
    val activeStepIndex: Int = -1,
    val sessionTaps: Int = 0,
    val sessionSwipes: Int = 0,
    val liveCps: Float = 0f,
    val elapsedMs: Long = 0L,
    val canvasBackgroundMode: CanvasBackgroundMode = CanvasBackgroundMode.GRID,
    val toolbarExpanded: Boolean = true,
    val isToolbarDockedTop: Boolean = false,
    val selectedStepId: String? = null,
    val cursor: CursorState = CursorState(),
    val ripples: List<ActiveRipple> = emptyList(),
    val practiceTargets: List<PracticeTarget> = defaultPracticeTargets(),
    val practiceScore: Int = 0,
    val hasUnsavedChanges: Boolean = false,
    val feedbackBanner: String? = null,
    val activeDrawingPath: List<NormalizedPoint> = emptyList(),
)

private fun defaultPracticeTargets(): List<PracticeTarget> = listOf(
    PracticeTarget(id = 1, x = 0.50f, y = 0.34f),
    PracticeTarget(id = 2, x = 0.25f, y = 0.56f),
    PracticeTarget(id = 3, x = 0.75f, y = 0.56f),
)

class TapFlowViewModel(application: Application) : AndroidViewModel(application) {

    private val database = TapFlowDatabase.getInstance(application)
    private val scriptRepository = ScriptRepository(database.scriptDao())
    private val settingsRepository = SettingsRepository(application)

    val scripts: StateFlow<List<AutomationScript>> = scriptRepository.allScripts
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettings()
        )

    val stats: StateFlow<SessionStats> = settingsRepository.statsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SessionStats()
        )

    private val _selectedTab = MutableStateFlow(MainTab.HOME)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _selectedScriptFilter = MutableStateFlow<AutomationMode?>(null)
    val selectedScriptFilter: StateFlow<AutomationMode?> = _selectedScriptFilter.asStateFlow()

    private val _studioState = MutableStateFlow(StudioUiState())
    val studioState: StateFlow<StudioUiState> = _studioState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var playbackJob: Job? = null
    private var rippleIdCounter = 0L
    private var recordingLastEventEndMs: Long = 0L
    private var recordingGestureStartMs: Long = 0L
    private var tapTimestamps = ArrayDeque<Long>()

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun selectScriptFilter(mode: AutomationMode?) {
        _selectedScriptFilter.value = mode
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun openModeInStudio(mode: AutomationMode, startRecordingImmediately: Boolean = false) {
        stopActiveJob(persistMetrics = false)
        val currentSettings = settings.value
        val defaultSteps = when (mode) {
            AutomationMode.SINGLE -> listOf(
                GestureStep(
                    orderIndex = 0,
                    type = GestureType.TAP,
                    startX = 0.50f,
                    startY = 0.44f,
                    endX = 0.50f,
                    endY = 0.44f,
                    delayAfterMs = currentSettings.defaultIntervalMs,
                    durationMs = currentSettings.defaultHoldMs,
                )
            )
            AutomationMode.MULTI -> listOf(
                GestureStep(
                    orderIndex = 0,
                    type = GestureType.TAP,
                    startX = 0.50f,
                    startY = 0.34f,
                    endX = 0.50f,
                    endY = 0.34f,
                    delayAfterMs = 350L,
                    durationMs = currentSettings.defaultHoldMs,
                ),
                GestureStep(
                    orderIndex = 1,
                    type = GestureType.TAP,
                    startX = 0.25f,
                    startY = 0.56f,
                    endX = 0.25f,
                    endY = 0.56f,
                    delayAfterMs = 350L,
                    durationMs = currentSettings.defaultHoldMs,
                ),
                GestureStep(
                    orderIndex = 2,
                    type = GestureType.TAP,
                    startX = 0.75f,
                    startY = 0.56f,
                    endX = 0.75f,
                    endY = 0.56f,
                    delayAfterMs = 450L,
                    durationMs = currentSettings.defaultHoldMs,
                ),
            )
            AutomationMode.SWIPE -> listOf(
                GestureStep(
                    orderIndex = 0,
                    type = GestureType.SWIPE,
                    startX = 0.50f,
                    startY = 0.66f,
                    endX = 0.50f,
                    endY = 0.28f,
                    delayAfterMs = 600L,
                    durationMs = 420L,
                )
            )
            AutomationMode.RECORD -> emptyList()
        }

        val defaultJitterMs = if (currentSettings.enableJitterDefault) 25L else 0L
        val defaultJitterPx = if (currentSettings.enableJitterDefault) 0.015f else 0f
        val bgMode = if (mode == AutomationMode.SINGLE || mode == AutomationMode.MULTI) {
            CanvasBackgroundMode.PRACTICE
        } else {
            CanvasBackgroundMode.GRID
        }

        _studioState.value = StudioUiState(
            isOpen = true,
            scriptId = 0L,
            scriptName = "",
            mode = mode,
            steps = defaultSteps,
            loopCount = if (mode == AutomationMode.RECORD) 1 else 0,
            speedMultiplier = 1.0f,
            jitterMs = defaultJitterMs,
            jitterPx = defaultJitterPx,
            canvasBackgroundMode = bgMode,
            toolbarExpanded = true,
            practiceTargets = defaultPracticeTargets(),
            practiceScore = 0,
            hasUnsavedChanges = false,
            feedbackBanner = if (mode == AutomationMode.RECORD) {
                "Nhấn nút Ghi rồi chạm hoặc vuốt trên vùng trống"
            } else {
                null
            }
        )

        if (startRecordingImmediately && mode == AutomationMode.RECORD) {
            startRecording()
        }
    }

    fun openScriptInStudio(script: AutomationScript, autoStart: Boolean = false) {
        stopActiveJob(persistMetrics = false)
        _studioState.value = StudioUiState(
            isOpen = true,
            scriptId = script.id,
            scriptName = script.name,
            mode = script.mode,
            steps = script.steps,
            loopCount = script.loopCount,
            speedMultiplier = script.speedMultiplier,
            jitterMs = script.jitterMs,
            jitterPx = script.jitterPx,
            canvasBackgroundMode = if (script.mode == AutomationMode.SWIPE || script.mode == AutomationMode.RECORD) {
                CanvasBackgroundMode.GRID
            } else {
                CanvasBackgroundMode.PRACTICE
            },
            toolbarExpanded = true,
            practiceTargets = defaultPracticeTargets(),
            practiceScore = 0,
            hasUnsavedChanges = false,
        )
        if (autoStart && script.steps.isNotEmpty()) {
            startPlayback()
        }
    }

    fun closeStudio() {
        stopActiveJob(persistMetrics = true)
        _studioState.update {
            it.copy(
                isOpen = false,
                status = StudioStatus.IDLE,
                cursor = CursorState(),
                ripples = emptyList(),
                activeDrawingPath = emptyList(),
            )
        }
    }

    fun toggleToolbarExpanded() {
        _studioState.update { it.copy(toolbarExpanded = !it.toolbarExpanded) }
    }

    fun toggleToolbarPosition() {
        _studioState.update { it.copy(isToolbarDockedTop = !it.isToolbarDockedTop) }
    }

    fun setCanvasBackgroundMode(bgMode: CanvasBackgroundMode) {
        _studioState.update { it.copy(canvasBackgroundMode = bgMode) }
    }

    fun resetPracticeScore() {
        _studioState.update {
            it.copy(
                practiceScore = 0,
                practiceTargets = defaultPracticeTargets(),
            )
        }
    }

    fun selectStep(stepId: String?) {
        _studioState.update { it.copy(selectedStepId = stepId) }
    }

    fun addTapStep() {
        _studioState.update { state ->
            val offset = (state.steps.size % 5) * 0.06f
            val x = (0.30f + offset).coerceIn(0.15f, 0.85f)
            val y = (0.35f + (state.steps.size % 4) * 0.08f).coerceIn(0.18f, 0.78f)
            val newStep = GestureStep(
                orderIndex = state.steps.size,
                type = GestureType.TAP,
                startX = x,
                startY = y,
                endX = x,
                endY = y,
                delayAfterMs = settings.value.defaultIntervalMs,
                durationMs = settings.value.defaultHoldMs,
            )
            state.copy(
                mode = if (state.mode == AutomationMode.SINGLE) AutomationMode.MULTI else state.mode,
                steps = state.steps + newStep,
                hasUnsavedChanges = true,
                feedbackBanner = "Đã thêm điểm chạm #${state.steps.size + 1}"
            )
        }
    }

    fun addSwipeStep() {
        _studioState.update { state ->
            val shift = (state.steps.size % 3) * 0.12f
            val x = (0.36f + shift).coerceIn(0.20f, 0.80f)
            val newStep = GestureStep(
                orderIndex = state.steps.size,
                type = GestureType.SWIPE,
                startX = x,
                startY = 0.68f,
                endX = x,
                endY = 0.28f,
                delayAfterMs = 550L,
                durationMs = 420L,
            )
            state.copy(
                mode = if (state.mode == AutomationMode.SINGLE) AutomationMode.MULTI else state.mode,
                steps = state.steps + newStep,
                hasUnsavedChanges = true,
                feedbackBanner = "Đã thêm thao tác vuốt #${state.steps.size + 1}"
            )
        }
    }

    fun updateStepPosition(stepId: String, newX: Float, newY: Float, isEndHandle: Boolean = false) {
        val clampedX = newX.coerceIn(0.06f, 0.94f)
        val clampedY = newY.coerceIn(0.10f, 0.88f)
        _studioState.update { state ->
            val updated = state.steps.map { step ->
                if (step.id != stepId) {
                    step
                } else if (step.type == GestureType.TAP) {
                    step.copy(startX = clampedX, startY = clampedY, endX = clampedX, endY = clampedY)
                } else if (isEndHandle) {
                    step.copy(endX = clampedX, endY = clampedY, pathPoints = emptyList())
                } else {
                    step.copy(startX = clampedX, startY = clampedY, pathPoints = emptyList())
                }
            }
            state.copy(steps = updated, hasUnsavedChanges = true)
        }
    }

    fun updateStepTiming(stepId: String, delayAfterMs: Long, durationMs: Long) {
        _studioState.update { state ->
            val updated = state.steps.map { step ->
                if (step.id == stepId) {
                    step.copy(
                        delayAfterMs = delayAfterMs.coerceIn(20L, 60_000L),
                        durationMs = durationMs.coerceIn(20L, 5_000L),
                    )
                } else {
                    step
                }
            }
            state.copy(steps = updated, hasUnsavedChanges = true)
        }
    }

    fun applyGlobalIntervalToAll(intervalMs: Long, holdMs: Long) {
        _studioState.update { state ->
            val updated = state.steps.map { step ->
                step.copy(
                    delayAfterMs = intervalMs.coerceIn(20L, 60_000L),
                    durationMs = if (step.type == GestureType.TAP) holdMs.coerceIn(20L, 2_000L) else step.durationMs
                )
            }
            state.copy(steps = updated, hasUnsavedChanges = true)
        }
    }

    fun moveStep(stepId: String, moveUp: Boolean) {
        _studioState.update { state ->
            val list = state.steps.toMutableList()
            val idx = list.indexOfFirst { it.id == stepId }
            if (idx == -1) return@update state
            val targetIdx = if (moveUp) idx - 1 else idx + 1
            if (targetIdx !in list.indices) return@update state
            val item = list.removeAt(idx)
            list.add(targetIdx, item)
            state.copy(
                steps = list.mapIndexed { index, step -> step.copy(orderIndex = index) },
                hasUnsavedChanges = true,
            )
        }
    }

    fun deleteStep(stepId: String) {
        _studioState.update { state ->
            val filtered = state.steps
                .filterNot { it.id == stepId }
                .mapIndexed { index, step -> step.copy(orderIndex = index) }
            state.copy(
                steps = filtered,
                selectedStepId = if (state.selectedStepId == stepId) null else state.selectedStepId,
                hasUnsavedChanges = true,
            )
        }
    }

    fun clearAllSteps() {
        stopActiveJob(persistMetrics = false)
        _studioState.update {
            it.copy(
                steps = emptyList(),
                selectedStepId = null,
                activeDrawingPath = emptyList(),
                feedbackBanner = "Đã xóa toàn bộ các bước",
                hasUnsavedChanges = true,
            )
        }
    }

    fun updateStudioConfig(
        loopCount: Int,
        speedMultiplier: Float,
        jitterMs: Long,
        jitterPx: Float,
    ) {
        _studioState.update {
            it.copy(
                loopCount = loopCount.coerceIn(0, 9999),
                speedMultiplier = speedMultiplier.coerceIn(0.25f, 4.0f),
                jitterMs = jitterMs.coerceIn(0L, 500L),
                jitterPx = jitterPx.coerceIn(0f, 0.06f),
                hasUnsavedChanges = true,
            )
        }
    }

    // --- RECORDING GESTURES ---

    fun toggleRecording() {
        if (_studioState.value.status == StudioStatus.RECORDING) {
            stopRecording()
        } else {
            startRecording()
        }
    }

    fun startRecording() {
        stopActiveJob(persistMetrics = false)
        recordingLastEventEndMs = System.currentTimeMillis()
        recordingGestureStartMs = 0L
        _studioState.update {
            it.copy(
                mode = AutomationMode.RECORD,
                status = StudioStatus.RECORDING,
                steps = emptyList(),
                activeDrawingPath = emptyList(),
                selectedStepId = null,
                loopCount = 1,
                feedbackBanner = "Đang ghi... Chạm hoặc vuốt tự nhiên trên màn hình"
            )
        }
    }

    fun stopRecording() {
        val stepCount = _studioState.value.steps.size
        _studioState.update {
            it.copy(
                status = StudioStatus.IDLE,
                activeDrawingPath = emptyList(),
                hasUnsavedChanges = stepCount > 0,
                feedbackBanner = if (stepCount > 0) {
                    "Đã ghi $stepCount thao tác! Nhấn Phát để chạy lại."
                } else {
                    "Chưa ghi nhận thao tác nào"
                }
            )
        }
    }

    fun onRecordGestureStart(nx: Float, ny: Float) {
        if (_studioState.value.status != StudioStatus.RECORDING) return
        val x = nx.coerceIn(0.03f, 0.97f)
        val y = ny.coerceIn(0.05f, 0.95f)
        recordingGestureStartMs = System.currentTimeMillis()
        _studioState.update {
            it.copy(activeDrawingPath = listOf(NormalizedPoint(x, y)))
        }
    }

    fun onRecordGestureMove(nx: Float, ny: Float) {
        if (_studioState.value.status != StudioStatus.RECORDING) return
        val x = nx.coerceIn(0.03f, 0.97f)
        val y = ny.coerceIn(0.05f, 0.95f)
        _studioState.update { state ->
            val last = state.activeDrawingPath.lastOrNull()
            if (last != null && hypot(x - last.x, y - last.y) < 0.012f) {
                state
            } else if (state.activeDrawingPath.size < 80) {
                state.copy(activeDrawingPath = state.activeDrawingPath + NormalizedPoint(x, y))
            } else {
                state
            }
        }
    }

    fun onRecordGestureEnd(nx: Float, ny: Float) {
        val state = _studioState.value
        if (state.status != StudioStatus.RECORDING) return
        val now = System.currentTimeMillis()
        val start = state.activeDrawingPath.firstOrNull() ?: NormalizedPoint(nx, ny)
        val end = NormalizedPoint(nx.coerceIn(0.03f, 0.97f), ny.coerceIn(0.05f, 0.95f))
        val path = (state.activeDrawingPath + end)
        val totalDistance = hypot(end.x - start.x, end.y - start.y)
        val maxDeviation = path.maxOfOrNull { hypot(it.x - start.x, it.y - start.y) } ?: 0f
        val isSwipe = totalDistance > 0.055f || maxDeviation > 0.07f
        val gestureDuration = max(40L, now - if (recordingGestureStartMs > 0L) recordingGestureStartMs else now)
        val delayFromPrev = if (state.steps.isEmpty()) {
            280L
        } else {
            (recordingGestureStartMs - recordingLastEventEndMs).coerceIn(40L, 4_000L)
        }

        // Assign the measured gap to the previous step's delayAfterMs for faithful timing replay
        val updatedExisting = if (state.steps.isNotEmpty()) {
            state.steps.dropLast(1) + state.steps.last().copy(delayAfterMs = delayFromPrev)
        } else {
            emptyList()
        }

        val newStep = GestureStep(
            orderIndex = updatedExisting.size,
            type = if (isSwipe) GestureType.SWIPE else GestureType.TAP,
            startX = start.x,
            startY = start.y,
            endX = if (isSwipe) end.x else start.x,
            endY = if (isSwipe) end.y else start.y,
            delayAfterMs = 350L,
            durationMs = if (isSwipe) gestureDuration.coerceIn(100L, 3_000L) else gestureDuration.coerceIn(45L, 600L),
            pathPoints = if (isSwipe) path else emptyList(),
        )

        recordingLastEventEndMs = now
        spawnRipple(start.x, start.y, isSwipe)
        if (!isSwipe) {
            registerHitOnPracticeTarget(start.x, start.y)
        }

        _studioState.update {
            it.copy(
                steps = updatedExisting + newStep,
                activeDrawingPath = emptyList(),
                hasUnsavedChanges = true,
                feedbackBanner = if (isSwipe) {
                    "Đã ghi vuốt #${updatedExisting.size + 1} (${newStep.durationMs}ms)"
                } else {
                    "Đã ghi chạm #${updatedExisting.size + 1} (trễ ${delayFromPrev}ms)"
                }
            )
        }
    }

    fun onManualPracticeTap(nx: Float, ny: Float) {
        if (_studioState.value.status == StudioStatus.RECORDING) return
        spawnRipple(nx, ny, isSwipe = false)
        registerHitOnPracticeTarget(nx, ny)
    }

    // --- PLAYBACK ENGINE ---

    fun togglePlayback() {
        val status = _studioState.value.status
        if (status == StudioStatus.PLAYING || status == StudioStatus.COUNTDOWN) {
            stopActiveJob(persistMetrics = true)
        } else {
            startPlayback()
        }
    }

    fun startPlayback(onTickHaptic: (() -> Unit)? = null) {
        val snapshot = _studioState.value
        if (snapshot.steps.isEmpty()) {
            _studioState.update {
                it.copy(feedbackBanner = "Hãy thêm ít nhất 1 điểm chạm hoặc ghi thao tác trước!")
            }
            return
        }

        stopActiveJob(persistMetrics = false)
        tapTimestamps.clear()

        if (snapshot.scriptId > 0L) {
            viewModelScope.launch { scriptRepository.markPlayed(snapshot.scriptId) }
        }

        playbackJob = viewModelScope.launch {
            if (settings.value.countdownEnabled) {
                for (c in 3 downTo 1) {
                    _studioState.update {
                        it.copy(
                            status = StudioStatus.COUNTDOWN,
                            countdownValue = c,
                            feedbackBanner = "Bắt đầu sau $c giây..."
                        )
                    }
                    delay(1000L)
                }
            }

            val startTime = System.currentTimeMillis()
            var tapsDone = 0
            var swipesDone = 0
            var loopIndex = 0

            _studioState.update {
                it.copy(
                    status = StudioStatus.PLAYING,
                    countdownValue = 0,
                    currentLoop = 1,
                    sessionTaps = 0,
                    sessionSwipes = 0,
                    liveCps = 0f,
                    elapsedMs = 0L,
                    feedbackBanner = null,
                    cursor = CursorState(isVisible = true),
                )
            }

            try {
                while (isActive) {
                    val liveConfig = _studioState.value
                    val maxLoops = liveConfig.loopCount
                    if (maxLoops > 0 && loopIndex >= maxLoops) break

                    val currentSteps = liveConfig.steps
                    if (currentSteps.isEmpty()) break

                    _studioState.update { it.copy(currentLoop = loopIndex + 1) }

                    for ((idx, step) in currentSteps.withIndex()) {
                        if (!isActive) break
                        val cfg = _studioState.value
                        val speed = cfg.speedMultiplier.coerceAtLeast(0.25f)
                        val jx = if (cfg.jitterPx > 0f) (Random.nextFloat() * 2f - 1f) * cfg.jitterPx else 0f
                        val jy = if (cfg.jitterPx > 0f) (Random.nextFloat() * 2f - 1f) * cfg.jitterPx else 0f
                        val jDelay = if (cfg.jitterMs > 0L) Random.nextLong(-cfg.jitterMs, cfg.jitterMs + 1L) else 0L

                        if (step.type == GestureType.TAP) {
                            val tx = (step.startX + jx).coerceIn(0.03f, 0.97f)
                            val ty = (step.startY + jy).coerceIn(0.05f, 0.95f)
                            val now = System.currentTimeMillis()
                            tapsDone++
                            updateTapTimestamps(now)
                            val cps = computeLiveCps(now)

                            spawnRipple(tx, ty, isSwipe = false)
                            registerHitOnPracticeTarget(tx, ty)
                            onTickHaptic?.invoke()

                            _studioState.update {
                                it.copy(
                                    activeStepIndex = idx,
                                    sessionTaps = tapsDone,
                                    liveCps = cps,
                                    elapsedMs = now - startTime,
                                    cursor = CursorState(
                                        isVisible = true,
                                        x = tx,
                                        y = ty,
                                        isPressed = true,
                                        activeStepIndex = idx,
                                        trail = emptyList()
                                    )
                                )
                            }

                            val hold = (step.durationMs / speed).toLong().coerceIn(18L, 3_000L)
                            delay(hold)

                            _studioState.update {
                                it.copy(cursor = it.cursor.copy(isPressed = false))
                            }
                        } else {
                            // SWIPE animation along freehand path or straight line
                            val path = if (step.pathPoints.size >= 2) {
                                step.pathPoints
                            } else {
                                listOf(
                                    NormalizedPoint(step.startX, step.startY),
                                    NormalizedPoint(step.endX, step.endY)
                                )
                            }
                            val scaledDuration = (step.durationMs / speed).toLong().coerceIn(80L, 4_000L)
                            val frames = max(8, (scaledDuration / 22L).toInt().coerceAtMost(32))
                            val frameDelay = max(12L, scaledDuration / frames)
                            val trailSoFar = mutableListOf<NormalizedPoint>()

                            spawnRipple(path.first().x, path.first().y, isSwipe = true)
                            for (f in 0..frames) {
                                if (!isActive) break
                                val progress = f.toFloat() / frames.toFloat()
                                val pt = interpolateAlongPath(path, progress)
                                trailSoFar.add(pt)
                                if (trailSoFar.size > 16) trailSoFar.removeAt(0)
                                _studioState.update {
                                    it.copy(
                                        activeStepIndex = idx,
                                        elapsedMs = System.currentTimeMillis() - startTime,
                                        cursor = CursorState(
                                            isVisible = true,
                                            x = pt.x,
                                            y = pt.y,
                                            isPressed = true,
                                            activeStepIndex = idx,
                                            trail = trailSoFar.toList(),
                                        )
                                    )
                                }
                                delay(frameDelay)
                            }
                            swipesDone++
                            val now = System.currentTimeMillis()
                            updateTapTimestamps(now)
                            _studioState.update {
                                it.copy(
                                    sessionSwipes = swipesDone,
                                    liveCps = computeLiveCps(now),
                                    cursor = it.cursor.copy(isPressed = false)
                                )
                            }
                        }

                        val rawWait = (step.delayAfterMs / speed).toLong() + jDelay
                        delay(rawWait.coerceAtLeast(16L))
                    }
                    loopIndex++
                }
            } finally {
                val activeSec = max(1L, (System.currentTimeMillis() - startTime) / 1000L)
                val finalCps = _studioState.value.liveCps
                if (tapsDone > 0 || swipesDone > 0) {
                    viewModelScope.launch {
                        settingsRepository.addSessionMetrics(
                            taps = tapsDone.toLong(),
                            swipes = swipesDone.toLong(),
                            lastCps = finalCps,
                            activeSeconds = activeSec,
                        )
                    }
                }
                _studioState.update {
                    it.copy(
                        status = StudioStatus.IDLE,
                        activeStepIndex = -1,
                        countdownValue = 0,
                        cursor = CursorState(isVisible = false),
                        feedbackBanner = if (it.loopCount > 0 && loopIndex >= it.loopCount) {
                            "Hoàn thành ${it.loopCount} lượt chạy!"
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    private fun stopActiveJob(persistMetrics: Boolean) {
        if (playbackJob?.isActive == true) {
            playbackJob?.cancel()
        }
        playbackJob = null
        if (!persistMetrics) {
            _studioState.update {
                it.copy(
                    status = StudioStatus.IDLE,
                    countdownValue = 0,
                    activeStepIndex = -1,
                    cursor = CursorState(isVisible = false),
                )
            }
        }
    }

    private fun spawnRipple(x: Float, y: Float, isSwipe: Boolean) {
        val id = ++rippleIdCounter
        val mode = _studioState.value.mode
        val ripple = ActiveRipple(
            id = id,
            x = x,
            y = y,
            colorKey = mode,
            isSwipe = isSwipe,
        )
        _studioState.update { state ->
            state.copy(ripples = (state.ripples + ripple).takeLast(14))
        }
        viewModelScope.launch {
            delay(560L)
            _studioState.update { state ->
                state.copy(ripples = state.ripples.filterNot { it.id == id })
            }
        }
    }

    private fun registerHitOnPracticeTarget(nx: Float, ny: Float) {
        _studioState.update { state ->
            if (state.canvasBackgroundMode != CanvasBackgroundMode.PRACTICE) return@update state
            var scored = false
            val updatedTargets = state.practiceTargets.map { target ->
                val dist = hypot(nx - target.x, ny - target.y)
                if (dist <= 0.11f) {
                    scored = true
                    target.copy(
                        hitCount = target.hitCount + 1,
                        lastHitTimestamp = System.currentTimeMillis()
                    )
                } else {
                    target
                }
            }
            if (scored) {
                state.copy(
                    practiceTargets = updatedTargets,
                    practiceScore = state.practiceScore + 1,
                )
            } else {
                state
            }
        }
    }

    private fun updateTapTimestamps(now: Long) {
        tapTimestamps.addLast(now)
        val cutoff = now - 2000L
        while (tapTimestamps.isNotEmpty() && tapTimestamps.first() < cutoff) {
            tapTimestamps.removeFirst()
        }
    }

    private fun computeLiveCps(now: Long): Float {
        if (tapTimestamps.isEmpty()) return 0f
        val spanMs = max(500L, now - tapTimestamps.first())
        val raw = tapTimestamps.size * 1000f / spanMs
        return (raw * 10f).roundToInt() / 10f
    }

    private fun interpolateAlongPath(points: List<NormalizedPoint>, t: Float): NormalizedPoint {
        if (points.isEmpty()) return NormalizedPoint(0.5f, 0.5f)
        if (points.size == 1 || t <= 0f) return points.first()
        if (t >= 1f) return points.last()

        val scaled = t * (points.size - 1)
        val idx = scaled.toInt().coerceIn(0, points.size - 2)
        val frac = scaled - idx
        val a = points[idx]
        val b = points[idx + 1]
        return NormalizedPoint(
            x = a.x + (b.x - a.x) * frac,
            y = a.y + (b.y - a.y) * frac,
        )
    }

    // --- SCRIPT CRUD ---

    fun saveCurrentStudioScript(name: String) {
        val state = _studioState.value
        val trimmed = name.trim()
        if (trimmed.isEmpty() || state.steps.isEmpty()) return

        viewModelScope.launch {
            val savedId = scriptRepository.saveScript(
                AutomationScript(
                    id = state.scriptId,
                    name = trimmed,
                    mode = state.mode,
                    loopCount = state.loopCount,
                    speedMultiplier = state.speedMultiplier,
                    jitterMs = state.jitterMs,
                    jitterPx = state.jitterPx,
                    steps = state.steps,
                )
            )
            _studioState.update {
                it.copy(
                    scriptId = savedId,
                    scriptName = trimmed,
                    hasUnsavedChanges = false,
                    feedbackBanner = "Đã lưu \"$trimmed\" vào Thư viện"
                )
            }
            showToast("Đã lưu kịch bản \"$trimmed\"")
        }
    }

    fun duplicateScript(script: AutomationScript) {
        viewModelScope.launch {
            scriptRepository.duplicateScript(script)
            showToast("Đã nhân bản \"${script.name}\"")
        }
    }

    fun deleteScript(script: AutomationScript) {
        viewModelScope.launch {
            scriptRepository.deleteScript(script.id)
            showToast("Đã xóa \"${script.name}\"")
        }
    }

    fun renameScript(script: AutomationScript, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            scriptRepository.saveScript(script.copy(name = trimmed))
            showToast("Đã đổi tên thành \"$trimmed\"")
        }
    }

    // --- SETTINGS ---

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setDefaultInterval(ms: Long) {
        viewModelScope.launch { settingsRepository.setDefaultInterval(ms) }
    }

    fun setDefaultHold(ms: Long) {
        viewModelScope.launch { settingsRepository.setDefaultHold(ms) }
    }

    fun setJitterDefault(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setJitterDefault(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHapticFeedback(enabled) }
    }

    fun setShowCoordinates(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowCoordinates(enabled) }
    }

    fun setCountdownEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setCountdownEnabled(enabled) }
    }

    fun resetStats() {
        viewModelScope.launch {
            settingsRepository.resetStats()
            showToast("Đã đặt lại thống kê")
        }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
    }
}
