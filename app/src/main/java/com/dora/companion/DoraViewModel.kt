package com.dora.companion

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dora.companion.agent.LiveTaskStatus
import com.dora.companion.brain.EngineStatus
import com.dora.companion.core.AgentPhase
import com.dora.companion.core.BrainEngineMode
import com.dora.companion.core.CommunicationStyle
import com.dora.companion.core.ConfirmationRequest
import com.dora.companion.core.DeviceRamSnapshot
import com.dora.companion.core.EmotionalState
import com.dora.companion.core.MemoryCategory
import com.dora.companion.core.SupportedLanguage
import com.dora.companion.data.ActivityLogEntity
import com.dora.companion.data.AgentTaskEntity
import com.dora.companion.data.AppPreferenceEntity
import com.dora.companion.data.ConversationMessageEntity
import com.dora.companion.data.DoraSettings
import com.dora.companion.data.EmotionalSnapshotEntity
import com.dora.companion.data.MemoryEntryEntity
import com.dora.companion.device.DoraAccessibilityService
import com.dora.companion.security.LocalDeviceMetrics
import com.dora.companion.voice.VoiceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class DoraViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DoraApplication

    val settings: StateFlow<DoraSettings> = app.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, DoraSettings())

    val messages: StateFlow<List<ConversationMessageEntity>> = app.database.conversationDao()
        .observeRecent(120)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntryEntity>> = app.memoryManager.allMemories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val emotionalState: StateFlow<EmotionalState> = app.personalityEngine.state

    val emotionHistory: StateFlow<List<EmotionalSnapshotEntity>> = app.personalityEngine.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTasks: StateFlow<List<AgentTaskEntity>> = app.database.agentTaskDao()
        .observeRecentTasks(30)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activityLogs: StateFlow<List<ActivityLogEntity>> = app.database.activityLogDao()
        .observeRecent(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topApps: StateFlow<List<AppPreferenceEntity>> = app.database.appPreferenceDao()
        .observeTopApps(10)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val agentStatus: StateFlow<LiveTaskStatus> = app.agentEngine.status
    val pendingConfirmation: StateFlow<ConfirmationRequest?> = app.agentEngine.pendingConfirmation
    val engineStatus: StateFlow<EngineStatus> = app.brainRouter.activeEngineStatus
    val accessibilityConnected: StateFlow<Boolean> = DoraAccessibilityService.isConnected
    val activePackage: StateFlow<String> = DoraAccessibilityService.activePackage

    val voiceState: StateFlow<VoiceState> = app.voiceEngine.voiceState
    val partialTranscript: StateFlow<String> = app.voiceEngine.partialTranscript
    val rmsLevel: StateFlow<Float> = app.voiceEngine.rmsLevel
    val voiceError: StateFlow<String?> = app.voiceEngine.lastError
    val ttsAvailable: StateFlow<Boolean> = app.voiceEngine.ttsAvailable

    private val _ramSnapshot = MutableStateFlow(LocalDeviceMetrics.readRam(app))
    val ramSnapshot: StateFlow<DeviceRamSnapshot> = _ramSnapshot.asStateFlow()

    private val _isOnline = MutableStateFlow(app.internetEngine.isOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _screenPreview = MutableStateFlow("")
    val screenPreview: StateFlow<String> = _screenPreview.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    init {
        app.voiceEngine.initTts()
        viewModelScope.launch {
            emotionHistory.collect { hist ->
                app.personalityEngine.updateTraitsFromHistory(hist)
            }
        }
    }

    fun refreshDiagnostics() {
        _ramSnapshot.value = LocalDeviceMetrics.readRam(app)
        _isOnline.value = app.internetEngine.isOnline()
        viewModelScope.launch {
            app.brainRouter.refreshStatus(settings.value)
        }
    }

    fun sendCommand(text: String, speakReplyOverride: Boolean? = null) {
        val clean = text.trim()
        if (clean.isBlank() || _isBusy.value) return
        _isBusy.value = true
        viewModelScope.launch {
            try {
                val s = settings.value
                val reply = app.agentEngine.handleHostCommand(clean, s)
                val shouldSpeak = speakReplyOverride ?: s.autoSpeakReplies
                if (shouldSpeak && s.voiceEnabled && reply.isNotBlank()) {
                    app.voiceEngine.speak(
                        text = reply,
                        emotion = app.personalityEngine.dominantEmotion(),
                        preferredLanguage = s.language,
                        baseRate = s.ttsRate,
                        basePitch = s.ttsPitch,
                        onComplete = {
                            if (s.continuousVoiceMode && app.agentEngine.status.value.phase != AgentPhase.CANCELLED) {
                                startVoiceListening(autoSendWithSpeak = true)
                            }
                        }
                    )
                }
            } catch (e: Exception) {
                _uiNotice.value = "Error: ${e.message ?: "unexpected failure"}"
            } finally {
                _isBusy.value = false
                _ramSnapshot.value = LocalDeviceMetrics.readRam(app)
            }
        }
    }

    fun startVoiceListening(autoSendWithSpeak: Boolean = true) {
        val s = settings.value
        app.voiceEngine.startListening(s.language) { transcript ->
            if (transcript.isNotBlank()) {
                sendCommand(transcript, speakReplyOverride = autoSendWithSpeak)
            }
        }
    }

    fun stopVoiceListening() = app.voiceEngine.stopListening()
    fun interruptSpeech() = app.voiceEngine.stopSpeaking()
    fun clearVoiceError() = app.voiceEngine.clearError()

    fun emergencyStop() {
        app.voiceEngine.cancelListening()
        app.voiceEngine.stopSpeaking()
        app.agentEngine.triggerEmergencyStop()
        _isBusy.value = false
        _uiNotice.value = "Emergency Stop triggered — all active actions halted."
    }

    fun respondConfirmation(approved: Boolean) = app.agentEngine.respondToConfirmation(approved)

    fun readScreenNow() {
        val svc = DoraAccessibilityService.instance
        if (svc == null) {
            _screenPreview.value = "Accessibility Service is currently disabled. Enable \"DORA Device Control\" in Settings → Permissions."
            return
        }
        val snap = svc.captureSnapshot(120, 12)
        _screenPreview.value = snap?.visibleTextSummary(1200)?.ifBlank { "No readable text in active window." }
            ?: "Unable to read active window."
    }

    fun addMemory(category: MemoryCategory, title: String, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            app.memoryManager.saveMemory(category, title.ifBlank { content.take(36) }, content, source = "host")
            _uiNotice.value = "Saved memory: ${title.ifBlank { content.take(24) }}"
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { app.memoryManager.deleteMemoryById(id) }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            app.memoryManager.clearAll()
            _uiNotice.value = "All memories cleared."
        }
    }

    fun clearConversations() {
        viewModelScope.launch {
            app.database.conversationDao().clearAll()
            _uiNotice.value = "Conversation history cleared."
        }
    }

    fun resetEmotionHistory() {
        viewModelScope.launch {
            app.personalityEngine.clearHistory()
            _uiNotice.value = "Emotional state reset to baseline."
        }
    }

    fun exportMemoriesShareIntent(onReady: (Intent) -> Unit) {
        viewModelScope.launch {
            val json = app.memoryManager.exportToJson()
            val file = withContext(Dispatchers.IO) {
                val dir = File(app.cacheDir, "exports").apply { mkdirs() }
                File(dir, "dora_memories_export.json").apply { writeText(json) }
            }
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onReady(Intent.createChooser(intent, "Export DORA Memories"))
        }
    }

    fun importGgufModelFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var displayName = "imported_model.gguf"
                app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx) ?: displayName
                    }
                }
                val modelsDir = File(app.filesDir, "models").apply { mkdirs() }
                val dest = File(modelsDir, displayName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_"))
                app.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().buffered(64 * 1024).use { output -> input.copyTo(output) }
                } ?: error("Could not read selected file.")
                app.preferences.update {
                    it.copy(customModelPath = dest.absolutePath, brainMode = BrainEngineMode.LOCAL_GGUF)
                }
                app.brainRouter.refreshStatus(settings.value.copy(customModelPath = dest.absolutePath, brainMode = BrainEngineMode.LOCAL_GGUF))
                _uiNotice.value = "Imported model ${dest.name} (${dest.length() / (1024 * 1024)} MB)."
            } catch (e: Exception) {
                _uiNotice.value = "Model import failed: ${e.message}"
            }
        }
    }

    fun updateSettings(transform: (DoraSettings) -> DoraSettings) {
        viewModelScope.launch {
            app.preferences.update(transform)
            val updated = transform(settings.value)
            app.brainRouter.refreshStatus(updated)
        }
    }

    fun updateLanguage(lang: SupportedLanguage) = updateSettings { it.copy(language = lang) }
    fun updateStyle(style: CommunicationStyle) = updateSettings { it.copy(communicationStyle = style) }

    fun trimCachesForLowRam() {
        app.brainRouter.llamaEngine.unload()
        System.gc()
        _ramSnapshot.value = LocalDeviceMetrics.readRam(app)
        _uiNotice.value = "Unloaded model cache and refreshed RAM monitor."
    }

    fun hasAllFilesAccess(): Boolean = app.fileController.hasAllFilesAccess()

    fun isMicPermissionGranted(): Boolean =
        app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun isNotificationPermissionGranted(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true

    fun dismissNotice() {
        _uiNotice.value = null
    }
}
