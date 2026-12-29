package com.dora.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dora.companion.agent.LiveTaskStatus
import com.dora.companion.core.AgentPhase
import com.dora.companion.core.DeviceRamSnapshot
import com.dora.companion.core.EmotionalState
import com.dora.companion.core.MessageSender
import com.dora.companion.data.ConversationMessageEntity
import com.dora.companion.ui.components.DoraAvatar
import com.dora.companion.ui.theme.DoraAlertCoral
import com.dora.companion.ui.theme.DoraSuccessTeal
import com.dora.companion.voice.VoiceState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    messages: List<ConversationMessageEntity>,
    emotionState: EmotionalState,
    agentStatus: LiveTaskStatus,
    voiceState: VoiceState,
    audioLevel: Float,
    ramSnapshot: DeviceRamSnapshot,
    isBusy: Boolean,
    isOnline: Boolean,
    liteMode: Boolean,
    engineLabel: String,
    partialTranscript: String,
    onSendCommand: (String) -> Unit,
    onMicClick: () -> Unit,
    onEmergencyStop: () -> Unit,
    onOpenVoiceTab: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickSuggestions = remember {
        listOf(
            "Open YouTube and play growth of AI",
            "Open settings and turn on dark mode",
            "Find my downloaded PDF",
            "Search latest AI news",
            "Device status",
            "Tell me a joke"
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Futuristic compact header with live avatar, emotion badge & Emergency Stop
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DoraAvatar(
                    emotion = emotionState.dominantEmotion(),
                    voiceState = voiceState,
                    agentPhase = agentStatus.phase,
                    audioLevel = audioLevel,
                    liteMode = liteMode,
                    size = 54.dp,
                    modifier = Modifier.clickable { onOpenVoiceTab() }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "DORA",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = emotionState.compactSummary(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$engineLabel • ${ramSnapshot.availableMb}MB free • ${if (isOnline) "Online" else "Offline"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isBusy || agentStatus.phase in listOf(AgentPhase.EXECUTING, AgentPhase.PLANNING, AgentPhase.AWAITING_CONFIRMATION)) {
                    TextButton(
                        onClick = onEmergencyStop,
                        colors = ButtonDefaults.textButtonColors(contentColor = DoraAlertCoral)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Stop", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("STOP", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Live task execution bar when agent is running
        if (isBusy || agentStatus.phase in listOf(AgentPhase.UNDERSTANDING, AgentPhase.PLANNING, AgentPhase.EXECUTING, AgentPhase.VERIFYING)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${agentStatus.phase.label}: ${agentStatus.currentStep.ifBlank { "Thinking…" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        // Messages stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isHost = msg.sender == MessageSender.HOST.name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isHost) Arrangement.End else Arrangement.Start
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isHost) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (isHost) 18.dp else 4.dp,
                            bottomEnd = if (isHost) 4.dp else 18.dp
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = if (isHost) 0.dp else 1.dp),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isHost) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = timeFmt.format(Date(msg.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isHost) {
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                if (!isHost && !msg.verifiedActionSummary.isNullOrBlank()) {
                                    val isOk = msg.verifiedActionSummary.contains("Verified")
                                    Surface(
                                        color = (if (isOk) DoraSuccessTeal else DoraAlertCoral).copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = msg.verifiedActionSummary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOk) DoraSuccessTeal else DoraAlertCoral,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick command suggestion chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickSuggestions.forEach { chip ->
                AssistChip(
                    onClick = { onSendCommand(chip) },
                    label = { Text(chip, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Partial voice transcript preview
        if (voiceState == VoiceState.LISTENING || partialTranscript.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (partialTranscript.isNotBlank()) "Listening: $partialTranscript" else "Listening… speak in English, Hindi or Hinglish",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Input bar
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (voiceState == VoiceState.LISTENING) DoraAlertCoral
                            else MaterialTheme.colorScheme.primaryContainer
                        )
                        .clickable { onMicClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (voiceState == VoiceState.LISTENING) "⏹" else "🎙",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask DORA anything… (EN / HI / Hinglish)") },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    shape = RoundedCornerShape(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        val toSend = inputText.trim()
                        if (toSend.isNotBlank()) {
                            inputText = ""
                            onSendCommand(toSend)
                        }
                    },
                    enabled = inputText.isNotBlank() && !isBusy,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}
