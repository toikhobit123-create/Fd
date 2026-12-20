package com.example.data.repository

import com.example.data.local.ScriptDao
import com.example.data.local.ScriptEntity
import com.example.data.local.ScriptStepEntity
import com.example.data.local.ScriptWithSteps
import com.example.data.model.AutomationMode
import com.example.data.model.AutomationScript
import com.example.data.model.GestureStep
import com.example.data.model.GestureType
import com.example.data.model.NormalizedPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ScriptRepository(private val scriptDao: ScriptDao) {

    val allScripts: Flow<List<AutomationScript>> =
        scriptDao.observeAllScripts().map { list ->
            list.map { it.toDomain() }
        }

    suspend fun getById(id: Long): AutomationScript? {
        return scriptDao.getScriptById(id)?.toDomain()
    }

    suspend fun saveScript(script: AutomationScript): Long {
        val entity = ScriptEntity(
            id = script.id,
            name = script.name.trim(),
            mode = script.mode.name,
            loopCount = script.loopCount.coerceAtLeast(0),
            speedMultiplier = script.speedMultiplier.coerceIn(0.25f, 4.0f),
            jitterMs = script.jitterMs.coerceAtLeast(0L),
            jitterPx = script.jitterPx.coerceAtLeast(0f),
            createdAt = script.createdAt,
            lastPlayedAt = script.lastPlayedAt,
            totalPlays = script.totalPlays,
        )
        val stepEntities = script.steps.mapIndexed { index, step ->
            ScriptStepEntity(
                stepDbId = 0L,
                scriptId = script.id,
                stepUuid = step.id,
                orderIndex = index,
                type = step.type.name,
                startX = step.startX.coerceIn(0f, 1f),
                startY = step.startY.coerceIn(0f, 1f),
                endX = step.endX.coerceIn(0f, 1f),
                endY = step.endY.coerceIn(0f, 1f),
                delayAfterMs = step.delayAfterMs.coerceAtLeast(20L),
                durationMs = step.durationMs.coerceAtLeast(20L),
                encodedPath = encodePathPoints(step.pathPoints),
            )
        }
        return scriptDao.upsertScriptWithSteps(entity, stepEntities)
    }

    suspend fun duplicateScript(script: AutomationScript): Long {
        val copy = script.copy(
            id = 0L,
            name = "${script.name} (Bản sao)",
            createdAt = System.currentTimeMillis(),
            lastPlayedAt = null,
            totalPlays = 0,
        )
        return saveScript(copy)
    }

    suspend fun markPlayed(scriptId: Long) {
        if (scriptId > 0L) {
            scriptDao.recordScriptPlayed(scriptId, System.currentTimeMillis())
        }
    }

    suspend fun deleteScript(scriptId: Long) {
        scriptDao.deleteScriptById(scriptId)
    }

    private fun ScriptWithSteps.toDomain(): AutomationScript {
        val parsedMode = runCatching { AutomationMode.valueOf(script.mode) }
            .getOrDefault(AutomationMode.MULTI)
        val orderedSteps = steps
            .sortedBy { it.orderIndex }
            .map { step ->
                val parsedType = runCatching { GestureType.valueOf(step.type) }
                    .getOrDefault(GestureType.TAP)
                GestureStep(
                    id = step.stepUuid,
                    orderIndex = step.orderIndex,
                    type = parsedType,
                    startX = step.startX,
                    startY = step.startY,
                    endX = step.endX,
                    endY = step.endY,
                    delayAfterMs = step.delayAfterMs,
                    durationMs = step.durationMs,
                    pathPoints = decodePathPoints(step.encodedPath),
                )
            }
        return AutomationScript(
            id = script.id,
            name = script.name,
            mode = parsedMode,
            loopCount = script.loopCount,
            speedMultiplier = script.speedMultiplier,
            jitterMs = script.jitterMs,
            jitterPx = script.jitterPx,
            createdAt = script.createdAt,
            lastPlayedAt = script.lastPlayedAt,
            totalPlays = script.totalPlays,
            steps = orderedSteps,
        )
    }

    private fun encodePathPoints(points: List<NormalizedPoint>): String {
        if (points.isEmpty()) return ""
        return points.joinToString(";") { "${it.x},${it.y}" }
    }

    private fun decodePathPoints(encoded: String): List<NormalizedPoint> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(";").mapNotNull { pair ->
            val parts = pair.split(",")
            if (parts.size == 2) {
                val x = parts[0].toFloatOrNull()
                val y = parts[1].toFloatOrNull()
                if (x != null && y != null) NormalizedPoint(x, y) else null
            } else {
                null
            }
        }
    }
}
