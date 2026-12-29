package com.dora.companion.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationMessageEntity::class,
        MemoryEntryEntity::class,
        EmotionalSnapshotEntity::class,
        AgentTaskEntity::class,
        AgentStepEntity::class,
        ActivityLogEntity::class,
        AppPreferenceEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class DoraDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun memoryDao(): MemoryDao
    abstract fun emotionDao(): EmotionDao
    abstract fun agentTaskDao(): AgentTaskDao
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun appPreferenceDao(): AppPreferenceDao

    companion object {
        private const val DB_NAME = "dora_companion.db"

        @Volatile
        private var instance: DoraDatabase? = null

        fun getInstance(context: Context): DoraDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DoraDatabase::class.java,
                    DB_NAME
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
