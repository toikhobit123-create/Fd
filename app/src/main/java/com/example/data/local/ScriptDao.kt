package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScriptDao {

    @Transaction
    @Query("SELECT * FROM automation_scripts ORDER BY COALESCE(lastPlayedAt, createdAt) DESC")
    fun observeAllScripts(): Flow<List<ScriptWithSteps>>

    @Transaction
    @Query("SELECT * FROM automation_scripts WHERE id = :id LIMIT 1")
    suspend fun getScriptById(id: Long): ScriptWithSteps?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScript(script: ScriptEntity): Long

    @Update
    suspend fun updateScript(script: ScriptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(steps: List<ScriptStepEntity>)

    @Query("DELETE FROM script_steps WHERE scriptId = :scriptId")
    suspend fun deleteStepsForScript(scriptId: Long)

    @Query("DELETE FROM automation_scripts WHERE id = :id")
    suspend fun deleteScriptById(id: Long)

    @Query("UPDATE automation_scripts SET lastPlayedAt = :timestamp, totalPlays = totalPlays + 1 WHERE id = :id")
    suspend fun recordScriptPlayed(id: Long, timestamp: Long)

    @Transaction
    suspend fun upsertScriptWithSteps(script: ScriptEntity, steps: List<ScriptStepEntity>): Long {
        val scriptId = if (script.id == 0L) {
            insertScript(script)
        } else {
            updateScript(script)
            deleteStepsForScript(script.id)
            script.id
        }
        val boundSteps = steps.mapIndexed { index, step ->
            step.copy(stepDbId = 0L, scriptId = scriptId, orderIndex = index)
        }
        insertSteps(boundSteps)
        return scriptId
    }
}
