package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "automation_scripts")
data class ScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val mode: String,
    val loopCount: Int,
    val speedMultiplier: Float,
    val jitterMs: Long,
    val jitterPx: Float,
    val createdAt: Long,
    val lastPlayedAt: Long?,
    val totalPlays: Int,
)

@Entity(
    tableName = "script_steps",
    foreignKeys = [
        ForeignKey(
            entity = ScriptEntity::class,
            parentColumns = ["id"],
            childColumns = ["scriptId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["scriptId"])]
)
data class ScriptStepEntity(
    @PrimaryKey(autoGenerate = true) val stepDbId: Long = 0L,
    val scriptId: Long,
    val stepUuid: String,
    val orderIndex: Int,
    val type: String,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val delayAfterMs: Long,
    val durationMs: Long,
    val encodedPath: String, // "x,y;x,y;..." compact lossless encoding for recorded freehand swipes
)

data class ScriptWithSteps(
    @Embedded val script: ScriptEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "scriptId"
    )
    val steps: List<ScriptStepEntity>,
)
