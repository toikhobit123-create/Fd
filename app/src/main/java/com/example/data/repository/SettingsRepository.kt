package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.SessionStats
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tapFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "tapflow_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_INTERVAL_MS = longPreferencesKey("default_interval_ms")
        val DEFAULT_HOLD_MS = longPreferencesKey("default_hold_ms")
        val JITTER_DEFAULT = booleanPreferencesKey("jitter_default")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val SHOW_COORDINATES = booleanPreferencesKey("show_coordinates")
        val COUNTDOWN_ENABLED = booleanPreferencesKey("countdown_enabled")

        val TOTAL_TAPS = longPreferencesKey("total_taps")
        val TOTAL_SWIPES = longPreferencesKey("total_swipes")
        val LAST_CPS = floatPreferencesKey("last_cps")
        val TOTAL_ACTIVE_SECONDS = longPreferencesKey("total_active_seconds")
    }

    val settingsFlow: Flow<AppSettings> = context.tapFlowDataStore.data.map { prefs ->
        val theme = runCatching {
            ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        AppSettings(
            themeMode = theme,
            defaultIntervalMs = prefs[Keys.DEFAULT_INTERVAL_MS] ?: 250L,
            defaultHoldMs = prefs[Keys.DEFAULT_HOLD_MS] ?: 60L,
            enableJitterDefault = prefs[Keys.JITTER_DEFAULT] ?: false,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            showCoordinates = prefs[Keys.SHOW_COORDINATES] ?: true,
            countdownEnabled = prefs[Keys.COUNTDOWN_ENABLED] ?: false,
        )
    }

    val statsFlow: Flow<SessionStats> = context.tapFlowDataStore.data.map { prefs ->
        SessionStats(
            totalTaps = prefs[Keys.TOTAL_TAPS] ?: 0L,
            totalSwipes = prefs[Keys.TOTAL_SWIPES] ?: 0L,
            lastCps = prefs[Keys.LAST_CPS] ?: 0f,
            totalActiveSeconds = prefs[Keys.TOTAL_ACTIVE_SECONDS] ?: 0L,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.tapFlowDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultInterval(ms: Long) {
        context.tapFlowDataStore.edit { it[Keys.DEFAULT_INTERVAL_MS] = ms.coerceIn(30L, 10_000L) }
    }

    suspend fun setDefaultHold(ms: Long) {
        context.tapFlowDataStore.edit { it[Keys.DEFAULT_HOLD_MS] = ms.coerceIn(20L, 2_000L) }
    }

    suspend fun setJitterDefault(enabled: Boolean) {
        context.tapFlowDataStore.edit { it[Keys.JITTER_DEFAULT] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.tapFlowDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setShowCoordinates(enabled: Boolean) {
        context.tapFlowDataStore.edit { it[Keys.SHOW_COORDINATES] = enabled }
    }

    suspend fun setCountdownEnabled(enabled: Boolean) {
        context.tapFlowDataStore.edit { it[Keys.COUNTDOWN_ENABLED] = enabled }
    }

    suspend fun addSessionMetrics(taps: Long, swipes: Long, lastCps: Float, activeSeconds: Long) {
        context.tapFlowDataStore.edit { prefs ->
            prefs[Keys.TOTAL_TAPS] = (prefs[Keys.TOTAL_TAPS] ?: 0L) + taps
            prefs[Keys.TOTAL_SWIPES] = (prefs[Keys.TOTAL_SWIPES] ?: 0L) + swipes
            if (lastCps > 0f) {
                prefs[Keys.LAST_CPS] = lastCps
            }
            prefs[Keys.TOTAL_ACTIVE_SECONDS] = (prefs[Keys.TOTAL_ACTIVE_SECONDS] ?: 0L) + activeSeconds
        }
    }

    suspend fun resetStats() {
        context.tapFlowDataStore.edit { prefs ->
            prefs[Keys.TOTAL_TAPS] = 0L
            prefs[Keys.TOTAL_SWIPES] = 0L
            prefs[Keys.LAST_CPS] = 0f
            prefs[Keys.TOTAL_ACTIVE_SECONDS] = 0L
        }
    }
}
