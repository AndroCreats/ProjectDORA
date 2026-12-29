package com.dora.companion

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.dora.companion.core.MessageSender
import com.dora.companion.ui.screens.AgentScreen
import com.dora.companion.ui.screens.ChatScreen
import com.dora.companion.ui.screens.MemoryScreen
import com.dora.companion.ui.screens.SettingsScreen
import com.dora.companion.ui.screens.VoiceScreen
import com.dora.companion.ui.theme.DoraAlertCoral
import com.dora.companion.ui.theme.DoraTheme
import com.dora.companion.voice.VoiceState

private data class NavTab(val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {

    private val viewModel: DoraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val messages by viewModel.messages.collectAsState()
            val memories by viewModel.memories.collectAsState()
            val emotionState by viewModel.emotionalState.collectAsState()
            val emotionHistory by viewModel.emotionHistory.collectAsState()
            val recentTasks by viewModel.recentTasks.collectAsState()
            val activityLogs by viewModel.activityLogs.collectAsState()
            val agentStatus by viewModel.agentStatus.collectAsState()
            val pendingConfirm by viewModel.pendingConfirmation.collectAsState()
            val engineStatus by viewModel.engineStatus.collectAsState()
            val accessibilityConnected by viewModel.accessibilityConnected.collectAsState()
            val activePackage by viewModel.activePackage.collectAsState()
            val voiceState by viewModel.voiceState.collectAsState()
            val partialTranscript by viewModel.partialTranscript.collectAsState()
            val rmsLevel by viewModel.rmsLevel.collectAsState()
            val voiceError by viewModel.voiceError.collectAsState()
            val ttsAvailable by viewModel.ttsAvailable.collectAsState()
            val ramSnapshot by viewModel.ramSnapshot.collectAsState()
            val isOnline by viewModel.isOnline.collectAsState()
            val isBusy by viewModel.isBusy.collectAsState()
            val screenPreview by viewModel.screenPreview.collectAsState()
            val uiNotice by viewModel.uiNotice.collectAsState()

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(uiNotice) {
                uiNotice?.let {
                    snackbarHostState.showSnackbar(it)
                    viewModel.dismissNotice()
                }
            }

            val micPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) viewModel.startVoiceListening(autoSendWithSpeak = true)
            }

            val notifPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { /* state refreshed on recomposition */ }

            val ggufPickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) viewModel.importGgufModelFromUri(uri)
            }

            val tabs = remember {
                listOf(
                    NavTab("Chat", Icons.Default.Home),
                    NavTab("Voice", Icons.Default.Call),
                    NavTab("Agent", Icons.Default.Build),
                    NavTab("Memory", Icons.Default.Star),
                    NavTab("Settings", Icons.Default.Settings)
                )
            }
            var currentTab by remember { mutableIntStateOf(0) }

            val triggerMic: () -> Unit = {
                if (voiceState == VoiceState.LISTENING) {
                    viewModel.stopVoiceListening()
                } else if (viewModel.isMicPermissionGranted()) {
                    viewModel.startVoiceListening(autoSendWithSpeak = true)
                } else {
                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            val openAccessibility: () -> Unit = {
                runCatching {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }

            val openAllFiles: () -> Unit = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                        )
                    }.onFailure {
                        runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                    }
                }
            }

            DoraTheme(darkThemePreference = settings.darkThemePreference) {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            tabs.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = currentTab == idx,
                                    onClick = {
                                        currentTab = idx
                                        if (idx == 4) viewModel.refreshDiagnostics()
                                    },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        when (currentTab) {
                            0 -> ChatScreen(
                                messages = messages,
                                emotionState = emotionState,
                                agentStatus = agentStatus,
                                voiceState = voiceState,
                                audioLevel = rmsLevel,
                                ramSnapshot = ramSnapshot,
                                isBusy = isBusy,
                                isOnline = isOnline,
                                liteMode = settings.liteModeEnabled,
                                engineLabel = engineStatus.mode.label,
                                partialTranscript = partialTranscript,
                                onSendCommand = { viewModel.sendCommand(it) },
                                onMicClick = triggerMic,
                                onEmergencyStop = { viewModel.emergencyStop() },
                                onOpenVoiceTab = { currentTab = 1 }
                            )

                            1 -> VoiceScreen(
                                emotionState = emotionState,
                                voiceState = voiceState,
                                agentPhase = agentStatus.phase,
                                audioLevel = rmsLevel,
                                partialTranscript = partialTranscript,
                                voiceError = voiceError,
                                lastReply = messages.lastOrNull { it.sender == MessageSender.DORA.name }?.content.orEmpty(),
                                settings = settings,
                                ttsAvailable = ttsAvailable,
                                onToggleListen = triggerMic,
                                onInterruptSpeech = { viewModel.interruptSpeech() },
                                onClearError = { viewModel.clearVoiceError() },
                                onSelectLanguage = { viewModel.updateLanguage(it) },
                                onToggleContinuous = { en -> viewModel.updateSettings { it.copy(continuousVoiceMode = en) } },
                                onToggleAutoSpeak = { en -> viewModel.updateSettings { it.copy(autoSpeakReplies = en) } }
                            )

                            2 -> AgentScreen(
                                agentStatus = agentStatus,
                                recentTasks = recentTasks,
                                activityLogs = activityLogs,
                                accessibilityConnected = accessibilityConnected,
                                activePackage = activePackage,
                                screenPreview = screenPreview,
                                onReadScreen = { viewModel.readScreenNow() },
                                onEmergencyStop = { viewModel.emergencyStop() },
                                onOpenAccessibilitySettings = openAccessibility,
                                onSummarizeUrl = { url ->
                                    currentTab = 0
                                    viewModel.sendCommand("Summarize $url")
                                }
                            )

                            3 -> MemoryScreen(
                                memories = memories,
                                emotionState = emotionState,
                                emotionHistory = emotionHistory,
                                settings = settings,
                                onAddMemory = { cat, title, content -> viewModel.addMemory(cat, title, content) },
                                onDeleteMemory = { viewModel.deleteMemory(it) },
                                onExportMemories = {
                                    viewModel.exportMemoriesShareIntent { shareIntent ->
                                        startActivity(shareIntent)
                                    }
                                },
                                onClearAllMemories = { viewModel.clearAllMemories() },
                                onResetEmotions = { viewModel.resetEmotionHistory() }
                            )

                            4 -> SettingsScreen(
                                settings = settings,
                                engineStatus = engineStatus,
                                ramSnapshot = ramSnapshot,
                                accessibilityConnected = accessibilityConnected,
                                micGranted = viewModel.isMicPermissionGranted(),
                                notifGranted = viewModel.isNotificationPermissionGranted(),
                                allFilesGranted = viewModel.hasAllFilesAccess(),
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onRequestMicPermission = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onRequestNotifPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onOpenAccessibilitySettings = openAccessibility,
                                onOpenAllFilesSettings = openAllFiles,
                                onImportGgufModel = { ggufPickerLauncher.launch(arrayOf("*/*")) },
                                onRefreshDiagnostics = { viewModel.refreshDiagnostics() },
                                onTrimCaches = { viewModel.trimCachesForLowRam() },
                                onClearConversations = { viewModel.clearConversations() }
                            )
                        }
                    }

                    // Global Safety Confirmation Dialog for sensitive actions
                    pendingConfirm?.let { req ->
                        AlertDialog(
                            onDismissRequest = { viewModel.respondConfirmation(false) },
                            title = { Text(req.title) },
                            text = {
                                Text("${req.explanation}\n\nAction: ${req.actionSummary}\nRisk: ${req.riskReason}")
                            },
                            confirmButton = {
                                Button(
                                    onClick = { viewModel.respondConfirmation(true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = DoraAlertCoral)
                                ) {
                                    Text("Approve")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { viewModel.respondConfirmation(false) }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnostics()
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (shared.isNotBlank()) {
                val cmd = if (shared.startsWith("http://") || shared.startsWith("https://")) {
                    "Summarize $shared"
                } else {
                    shared
                }
                viewModel.sendCommand(cmd)
            }
        }
    }
}
