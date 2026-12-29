package com.dora.companion.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY timestampMs ASC LIMIT :limit")
    fun observeRecent(limit: Int = 120): Flow<List<ConversationMessageEntity>>

    @Query("SELECT * FROM (SELECT * FROM conversations ORDER BY timestampMs DESC LIMIT :limit) ORDER BY timestampMs ASC")
    suspend fun getRecentMessages(limit: Int = 16): List<ConversationMessageEntity>

    @Insert
    suspend fun insert(message: ConversationMessageEntity): Long

    @Query("DELETE FROM conversations")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM conversations")
    suspend fun count(): Int

    @Query("DELETE FROM conversations WHERE id NOT IN (SELECT id FROM conversations ORDER BY timestampMs DESC LIMIT :keep)")
    suspend fun trimToLatest(keep: Int = 300)
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_entries ORDER BY importance DESC, updatedAtMs DESC")
    fun observeAll(): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM memory_entries ORDER BY importance DESC, updatedAtMs DESC")
    suspend fun getAll(): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries WHERE category = :category ORDER BY updatedAtMs DESC")
    suspend fun getByCategory(category: String): List<MemoryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: MemoryEntryEntity): Long

    @Update
    suspend fun update(entry: MemoryEntryEntity)

    @Query("DELETE FROM memory_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memory_entries WHERE category = :category")
    suspend fun deleteByCategory(category: String)

    @Query("DELETE FROM memory_entries")
    suspend fun clearAll()
}

@Dao
interface EmotionDao {
    @Query("SELECT * FROM emotional_history ORDER BY timestampMs DESC LIMIT :limit")
    fun observeHistory(limit: Int = 40): Flow<List<EmotionalSnapshotEntity>>

    @Query("SELECT * FROM emotional_history ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getLatest(): EmotionalSnapshotEntity?

    @Insert
    suspend fun insert(snapshot: EmotionalSnapshotEntity): Long

    @Query("DELETE FROM emotional_history WHERE id NOT IN (SELECT id FROM emotional_history ORDER BY timestampMs DESC LIMIT :keep)")
    suspend fun trimToLatest(keep: Int = 150)

    @Query("DELETE FROM emotional_history")
    suspend fun clearAll()
}

@Dao
interface AgentTaskDao {
    @Query("SELECT * FROM agent_tasks ORDER BY startedAtMs DESC LIMIT :limit")
    fun observeRecentTasks(limit: Int = 30): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_steps WHERE taskId = :taskId ORDER BY stepOrder ASC")
    fun observeStepsForTask(taskId: Long): Flow<List<AgentStepEntity>>

    @Query("SELECT * FROM agent_steps WHERE taskId = :taskId ORDER BY stepOrder ASC")
    suspend fun getStepsForTask(taskId: Long): List<AgentStepEntity>

    @Insert
    suspend fun insertTask(task: AgentTaskEntity): Long

    @Update
    suspend fun updateTask(task: AgentTaskEntity)

    @Insert
    suspend fun insertStep(step: AgentStepEntity): Long

    @Update
    suspend fun updateStep(step: AgentStepEntity)

    @Query("UPDATE agent_tasks SET status = 'FAILED', resultSummary = 'Interrupted when app restarted.', finishedAtMs = :now WHERE status IN ('UNDERSTANDING','PLANNING','EXECUTING','VERIFYING','RECOVERING','AWAITING_CONFIRMATION')")
    suspend fun recoverInterruptedTasks(now: Long = System.currentTimeMillis())

    @Query("DELETE FROM agent_tasks")
    suspend fun clearTasks()

    @Query("DELETE FROM agent_steps")
    suspend fun clearSteps()
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM activity_logs ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<ActivityLogEntity>>

    @Insert
    suspend fun insert(log: ActivityLogEntity): Long

    @Query("DELETE FROM activity_logs WHERE id NOT IN (SELECT id FROM activity_logs ORDER BY timestampMs DESC LIMIT :keep)")
    suspend fun trimToLatest(keep: Int = 300)

    @Query("DELETE FROM activity_logs")
    suspend fun clearAll()
}

@Dao
interface AppPreferenceDao {
    @Query("SELECT * FROM app_usage ORDER BY launchCount DESC, lastLaunchedMs DESC LIMIT :limit")
    fun observeTopApps(limit: Int = 12): Flow<List<AppPreferenceEntity>>

    @Query("SELECT * FROM app_usage WHERE packageName = :pkg LIMIT 1")
    suspend fun get(pkg: String): AppPreferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: AppPreferenceEntity)
}
