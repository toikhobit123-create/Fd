package com.example.service

import com.example.data.model.AutomationMode
import com.example.data.model.AutomationScript
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared state bridge between the Compose UI/ViewModel and FloatingOverlayService.
 */
object OverlayBridge {

    private val _isOverlayRunning = MutableStateFlow(false)
    val isOverlayRunning: StateFlow<Boolean> = _isOverlayRunning.asStateFlow()

    private val _activeMode = MutableStateFlow(AutomationMode.SINGLE)
    val activeMode: StateFlow<AutomationMode> = _activeMode.asStateFlow()

    @Volatile
    var pendingScript: AutomationScript? = null

    fun setOverlayRunning(running: Boolean, mode: AutomationMode = _activeMode.value) {
        _isOverlayRunning.value = running
        _activeMode.value = mode
    }
}
