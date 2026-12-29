package com.dora.companion.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dora.companion.core.BrainEngineMode
import com.dora.companion.core.CommunicationStyle
import com.dora.companion.core.SupportedLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.doraDataStore: DataStore<Preferences> by preferencesDataStore(name = "dora_settings")

data class DoraSettings(
    val hostName: String = "Friend",
    val language: SupportedLanguage = SupportedLanguage.AUTO,
    val communicationStyle: CommunicationStyle = CommunicationStyle.WARM,
    val voiceEnabled: Boolean = true,
    val autoSpeakReplies: Boolean = false,
    val continuousVoiceMode: Boolean = false,
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.06f,
    val brainMode: BrainEngineMode = BrainEngineMode.OFFLINE_CORE,
    val selectedModelId: String = "none",
    val customModelPath: String = "",
    val localServerUrl: String = "http://127.0.0.1:8080",
    val localServerModelName: String = "local-model",
    val maxContextTokens: Int = 1024,
    val inferenceThreads: Int = 2,
    val askBeforeStoringPersonalInfo: Boolean = true,
    val requireConfirmSensitiveActions: Boolean = true,
    val taskTimeoutSeconds: Int = 60,
    val maxAgentSteps: Int = 10,
    val liteModeEnabled: Boolean = true, // Tuned ON by default for Redmi A5 3GB RAM
    val darkThemePreference: String = "SYSTEM", // SYSTEM, LIGHT, DARK
    val onboardingCompleted: Boolean = false,
    val safTreeUri: String = ""
)

class DoraPreferences(private val context: Context) {

    private object Keys {
        val HOST_NAME = stringPreferencesKey("host_name")
        val LANGUAGE = stringPreferencesKey("language")
        val COMM_STYLE = stringPreferencesKey("comm_style")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_replies")
        val CONTINUOUS_VOICE = booleanPreferencesKey("continuous_voice_mode")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val BRAIN_MODE = stringPreferencesKey("brain_mode")
        val SELECTED_MODEL = stringPreferencesKey("selected_model_id")
        val CUSTOM_MODEL_PATH = stringPreferencesKey("custom_model_path")
        val LOCAL_SERVER_URL = stringPreferencesKey("local_server_url")
        val LOCAL_SERVER_MODEL = stringPreferencesKey("local_server_model")
        val MAX_CTX = intPreferencesKey("max_context_tokens")
        val THREADS = intPreferencesKey("inference_threads")
        val ASK_PERSONAL = booleanPreferencesKey("ask_before_personal_info")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("require_confirm_sensitive")
        val TASK_TIMEOUT = intPreferencesKey("task_timeout_seconds")
        val MAX_STEPS = intPreferencesKey("max_agent_steps")
        val LITE_MODE = booleanPreferencesKey("lite_mode_enabled")
        val DARK_THEME = stringPreferencesKey("dark_theme_pref")
        val ONBOARDING = booleanPreferencesKey("onboarding_completed")
        val SAF_TREE = stringPreferencesKey("saf_tree_uri")
    }

    val settingsFlow: Flow<DoraSettings> = context.doraDataStore.data.map { prefs ->
        DoraSettings(
            hostName = prefs[Keys.HOST_NAME] ?: "Friend",
            language = prefs[Keys.LANGUAGE]?.let { runCatching { SupportedLanguage.valueOf(it) }.getOrNull() }
                ?: SupportedLanguage.AUTO,
            communicationStyle = prefs[Keys.COMM_STYLE]?.let { runCatching { CommunicationStyle.valueOf(it) }.getOrNull() }
                ?: CommunicationStyle.WARM,
            voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: false,
            continuousVoiceMode = prefs[Keys.CONTINUOUS_VOICE] ?: false,
            ttsRate = prefs[Keys.TTS_RATE] ?: 1.0f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.06f,
            brainMode = prefs[Keys.BRAIN_MODE]?.let { runCatching { BrainEngineMode.valueOf(it) }.getOrNull() }
                ?: BrainEngineMode.OFFLINE_CORE,
            selectedModelId = prefs[Keys.SELECTED_MODEL] ?: "none",
            customModelPath = prefs[Keys.CUSTOM_MODEL_PATH] ?: "",
            localServerUrl = prefs[Keys.LOCAL_SERVER_URL] ?: "http://127.0.0.1:8080",
            localServerModelName = prefs[Keys.LOCAL_SERVER_MODEL] ?: "local-model",
            maxContextTokens = prefs[Keys.MAX_CTX] ?: 1024,
            inferenceThreads = prefs[Keys.THREADS] ?: 2,
            askBeforeStoringPersonalInfo = prefs[Keys.ASK_PERSONAL] ?: true,
            requireConfirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: true,
            taskTimeoutSeconds = prefs[Keys.TASK_TIMEOUT] ?: 60,
            maxAgentSteps = prefs[Keys.MAX_STEPS] ?: 10,
            liteModeEnabled = prefs[Keys.LITE_MODE] ?: true,
            darkThemePreference = prefs[Keys.DARK_THEME] ?: "SYSTEM",
            onboardingCompleted = prefs[Keys.ONBOARDING] ?: false,
            safTreeUri = prefs[Keys.SAF_TREE] ?: ""
        )
    }

    suspend fun update(transform: (DoraSettings) -> DoraSettings) {
        context.doraDataStore.edit { prefs ->
            val current = DoraSettings(
                hostName = prefs[Keys.HOST_NAME] ?: "Friend",
                language = prefs[Keys.LANGUAGE]?.let { runCatching { SupportedLanguage.valueOf(it) }.getOrNull() }
                    ?: SupportedLanguage.AUTO,
                communicationStyle = prefs[Keys.COMM_STYLE]?.let { runCatching { CommunicationStyle.valueOf(it) }.getOrNull() }
                    ?: CommunicationStyle.WARM,
                voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
                autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: false,
                continuousVoiceMode = prefs[Keys.CONTINUOUS_VOICE] ?: false,
                ttsRate = prefs[Keys.TTS_RATE] ?: 1.0f,
                ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.06f,
                brainMode = prefs[Keys.BRAIN_MODE]?.let { runCatching { BrainEngineMode.valueOf(it) }.getOrNull() }
                    ?: BrainEngineMode.OFFLINE_CORE,
                selectedModelId = prefs[Keys.SELECTED_MODEL] ?: "none",
                customModelPath = prefs[Keys.CUSTOM_MODEL_PATH] ?: "",
                localServerUrl = prefs[Keys.LOCAL_SERVER_URL] ?: "http://127.0.0.1:8080",
                localServerModelName = prefs[Keys.LOCAL_SERVER_MODEL] ?: "local-model",
                maxContextTokens = prefs[Keys.MAX_CTX] ?: 1024,
                inferenceThreads = prefs[Keys.THREADS] ?: 2,
                askBeforeStoringPersonalInfo = prefs[Keys.ASK_PERSONAL] ?: true,
                requireConfirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: true,
                taskTimeoutSeconds = prefs[Keys.TASK_TIMEOUT] ?: 60,
                maxAgentSteps = prefs[Keys.MAX_STEPS] ?: 10,
                liteModeEnabled = prefs[Keys.LITE_MODE] ?: true,
                darkThemePreference = prefs[Keys.DARK_THEME] ?: "SYSTEM",
                onboardingCompleted = prefs[Keys.ONBOARDING] ?: false,
                safTreeUri = prefs[Keys.SAF_TREE] ?: ""
            )
            val next = transform(current)
            prefs[Keys.HOST_NAME] = next.hostName.trim().ifBlank { "Friend" }
            prefs[Keys.LANGUAGE] = next.language.name
            prefs[Keys.COMM_STYLE] = next.communicationStyle.name
            prefs[Keys.VOICE_ENABLED] = next.voiceEnabled
            prefs[Keys.AUTO_SPEAK] = next.autoSpeakReplies
            prefs[Keys.CONTINUOUS_VOICE] = next.continuousVoiceMode
            prefs[Keys.TTS_RATE] = next.ttsRate.coerceIn(0.6f, 1.8f)
            prefs[Keys.TTS_PITCH] = next.ttsPitch.coerceIn(0.6f, 1.6f)
            prefs[Keys.BRAIN_MODE] = next.brainMode.name
            prefs[Keys.SELECTED_MODEL] = next.selectedModelId
            prefs[Keys.CUSTOM_MODEL_PATH] = next.customModelPath
            prefs[Keys.LOCAL_SERVER_URL] = next.localServerUrl.trim()
            prefs[Keys.LOCAL_SERVER_MODEL] = next.localServerModelName.trim()
            prefs[Keys.MAX_CTX] = next.maxContextTokens.coerceIn(512, 4096)
            prefs[Keys.THREADS] = next.inferenceThreads.coerceIn(1, 6)
            prefs[Keys.ASK_PERSONAL] = next.askBeforeStoringPersonalInfo
            prefs[Keys.CONFIRM_SENSITIVE] = next.requireConfirmSensitiveActions
            prefs[Keys.TASK_TIMEOUT] = next.taskTimeoutSeconds.coerceIn(15, 180)
            prefs[Keys.MAX_STEPS] = next.maxAgentSteps.coerceIn(3, 20)
            prefs[Keys.LITE_MODE] = next.liteModeEnabled
            prefs[Keys.DARK_THEME] = next.darkThemePreference
            prefs[Keys.ONBOARDING] = next.onboardingCompleted
            prefs[Keys.SAF_TREE] = next.safTreeUri
        }
    }
}
