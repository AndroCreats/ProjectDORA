package com.dora.companion.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations", indices = [Index("timestampMs")])
data class ConversationMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String, // HOST, DORA, SYSTEM
    val content: String,
    val emotionSnapshot: String = "HAPPINESS",
    val languageHint: String = "auto",
    val taskId: Long? = null,
    val verifiedActionSummary: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_entries", indices = [Index("category"), Index("updatedAtMs")])
data class MemoryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // MemoryCategory.name
    val title: String,
    val content: String,
    val tags: String = "",
    val importance: Int = 3, // 1..5
    val source: String = "host", // host, observed, task
    val userVerified: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "emotional_history", indices = [Index("timestampMs")])
data class EmotionalSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val happiness: Float,
    val excitement: Float,
    val curiosity: Float,
    val affection: Float,
    val sadness: Float,
    val frustration: Float,
    val confidence: Float,
    val surprise: Float,
    val dominantEmotion: String,
    val triggerReason: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_tasks", indices = [Index("startedAtMs")])
data class AgentTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goal: String,
    val status: String, // AgentPhase.name
    val planSummary: String,
    val resultSummary: String,
    val verified: Boolean,
    val startedAtMs: Long = System.currentTimeMillis(),
    val finishedAtMs: Long? = null
)

@Entity(tableName = "agent_steps", indices = [Index("taskId")])
data class AgentStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val stepOrder: Int,
    val toolName: String,
    val description: String,
    val status: String, // PENDING, RUNNING, VERIFIED, RECOVERED, FAILED, SKIPPED, CANCELLED
    val observation: String = "",
    val verified: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_logs", indices = [Index("timestampMs")])
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // DEVICE, INTERNET, SECURITY, MEMORY, BRAIN, VOICE, SYSTEM
    val severity: String, // INFO, WARN, BLOCKED, ERROR
    val message: String,
    val details: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_usage")
data class AppPreferenceEntity(
    @PrimaryKey val packageName: String,
    val displayName: String,
    val launchCount: Int = 0,
    val lastLaunchedMs: Long = System.currentTimeMillis()
)
