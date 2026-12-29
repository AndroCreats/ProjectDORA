package com.dora.companion

import android.app.Application
import com.dora.companion.agent.AutonomousAgentEngine
import com.dora.companion.brain.DoraBrainRouter
import com.dora.companion.brain.DoraOfflineBrain
import com.dora.companion.brain.LlamaCppEngine
import com.dora.companion.brain.LocalServerLlmEngine
import com.dora.companion.core.MessageSender
import com.dora.companion.data.ConversationMessageEntity
import com.dora.companion.data.DoraDatabase
import com.dora.companion.data.DoraPreferences
import com.dora.companion.data.DoraSettings
import com.dora.companion.device.AppLauncher
import com.dora.companion.device.FileManagerController
import com.dora.companion.device.SettingsController
import com.dora.companion.internet.InternetEngine
import com.dora.companion.memory.MemoryManager
import com.dora.companion.personality.PersonalityEngine
import com.dora.companion.voice.VoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Lightweight manual dependency graph — zero annotation-processor reflection/DI RAM overhead
 * for Redmi A5 (3 GB RAM / Android 15).
 */
class DoraApplication : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: DoraDatabase
        private set
    lateinit var preferences: DoraPreferences
        private set
    lateinit var memoryManager: MemoryManager
        private set
    lateinit var personalityEngine: PersonalityEngine
        private set
    lateinit var voiceEngine: VoiceEngine
        private set
    lateinit var internetEngine: InternetEngine
        private set
    lateinit var appLauncher: AppLauncher
        private set
    lateinit var settingsController: SettingsController
        private set
    lateinit var fileController: FileManagerController
        private set
    lateinit var brainRouter: DoraBrainRouter
        private set
    lateinit var agentEngine: AutonomousAgentEngine
        private set

    @Volatile
    var latestSettings: DoraSettings = DoraSettings()
        private set

    override fun onCreate() {
        super.onCreate()
        database = DoraDatabase.getInstance(this)
        preferences = DoraPreferences(this)
        memoryManager = MemoryManager(database.memoryDao())
        personalityEngine = PersonalityEngine(database.emotionDao())
        voiceEngine = VoiceEngine(this)
        internetEngine = InternetEngine(this)
        appLauncher = AppLauncher(this, database.appPreferenceDao())
        settingsController = SettingsController(this)
        fileController = FileManagerController()

        val offlineBrain = DoraOfflineBrain()
        val llamaEngine = LlamaCppEngine(
            modelPathProvider = { latestSettings.customModelPath },
            contextTokensProvider = { latestSettings.maxContextTokens },
            threadsProvider = { latestSettings.inferenceThreads }
        )
        val localServerEngine = LocalServerLlmEngine(
            baseUrlProvider = { latestSettings.localServerUrl },
            modelNameProvider = { latestSettings.localServerModelName }
        )
        brainRouter = DoraBrainRouter(offlineBrain, llamaEngine, localServerEngine)

        agentEngine = AutonomousAgentEngine(
            context = this,
            conversationDao = database.conversationDao(),
            agentTaskDao = database.agentTaskDao(),
            activityLogDao = database.activityLogDao(),
            memoryManager = memoryManager,
            personalityEngine = personalityEngine,
            brainRouter = brainRouter,
            appLauncher = appLauncher,
            settingsController = settingsController,
            fileController = fileController,
            internetEngine = internetEngine,
            onHostNameLearned = { name ->
                preferences.update { it.copy(hostName = name) }
            }
        )

        // Observe settings continuously for engines & initialize core subsystems
        appScope.launch {
            preferences.settingsFlow.collect { s ->
                latestSettings = s
            }
        }
        appScope.launch {
            // Recover any task left mid-flight from a prior crash/OOM kill
            database.agentTaskDao().recoverInterruptedTasks()
            personalityEngine.initialize()
            val s = preferences.settingsFlow.first()
            latestSettings = s
            brainRouter.refreshStatus(s)

            // Seed a warm first-time greeting in Room DB if conversation is brand new
            if (database.conversationDao().count() == 0) {
                database.conversationDao().insert(
                    ConversationMessageEntity(
                        sender = MessageSender.DORA.name,
                        content = "Hey there! I'm DORA — your independent, private AI companion. " +
                            "I'm tuned to run smoothly on 3 GB RAM devices, speak English, Hindi & Hinglish, remember what matters to you, browse the web, and help control your Android apps once you grant permissions.\n\n" +
                            "Try asking: \"Open YouTube and play growth of AI\", \"Open settings and turn on dark mode\", \"Remember that I like Hinglish\", or \"Device status\"!",
                        emotionSnapshot = "EXCITEMENT"
                    )
                )
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            brainRouter.llamaEngine.unload()
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        voiceEngine.release()
    }
}
