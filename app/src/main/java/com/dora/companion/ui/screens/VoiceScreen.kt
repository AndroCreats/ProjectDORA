package com.dora.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dora.companion.core.AgentPhase
import com.dora.companion.core.EmotionalState
import com.dora.companion.core.SupportedLanguage
import com.dora.companion.data.DoraSettings
import com.dora.companion.ui.components.DoraAvatar
import com.dora.companion.ui.theme.DoraAlertCoral
import com.dora.companion.voice.VoiceState

@Composable
fun VoiceScreen(
    emotionState: EmotionalState,
    voiceState: VoiceState,
    agentPhase: AgentPhase,
    audioLevel: Float,
    partialTranscript: String,
    voiceError: String?,
    lastReply: String,
    settings: DoraSettings,
    ttsAvailable: Boolean,
    onToggleListen: () -> Unit,
    onInterruptSpeech: () -> Unit,
    onClearError: () -> Unit,
    onSelectLanguage: (SupportedLanguage) -> Unit,
    onToggleContinuous: (Boolean) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Voice Companion Mode",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${emotionState.dominantEmotion().label} • ${emotionState.dominantEmotion().description}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(26.dp))

        // Large expressive animated DORA avatar
        DoraAvatar(
            emotion = emotionState.dominantEmotion(),
            voiceState = voiceState,
            agentPhase = agentPhase,
            audioLevel = audioLevel,
            liteMode = settings.liteModeEnabled,
            size = 186.dp
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Live voice state banner
        val statusLabel = when (voiceState) {
            VoiceState.LISTENING -> "Listening… Speak naturally"
            VoiceState.PROCESSING -> "Understanding your voice…"
            VoiceState.SPEAKING -> "DORA is speaking (tap Interrupt anytime)"
            VoiceState.ERROR -> "Voice attention needed"
            VoiceState.IDLE -> "Tap the mic to talk with DORA"
        }
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )

        if (partialTranscript.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "\"$partialTranscript\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                )
            }
        }

        if (!voiceError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = DoraAlertCoral.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = voiceError,
                        style = MaterialTheme.typography.labelMedium,
                        color = DoraAlertCoral,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = onClearError) { Text("OK") }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Big friendly mic button + interrupt
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
                    .background(
                        if (voiceState == VoiceState.LISTENING) DoraAlertCoral
                        else MaterialTheme.colorScheme.primary
                    )
                    .clickable { onToggleListen() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (voiceState == VoiceState.LISTENING) "STOP" else "MIC",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
            if (voiceState == VoiceState.SPEAKING) {
                Button(
                    onClick = onInterruptSpeech,
                    colors = ButtonDefaults.buttonColors(containerColor = DoraAlertCoral)
                ) {
                    Text("Interrupt Speech")
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Last DORA reply preview
        if (lastReply.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Latest reply", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(lastReply.take(280), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Language selector
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Language Preference", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SupportedLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = {
                                Text(
                                    when (lang) {
                                        SupportedLanguage.AUTO -> "Auto"
                                        SupportedLanguage.ENGLISH -> "EN"
                                        SupportedLanguage.HINDI -> "HI"
                                        SupportedLanguage.HINGLISH -> "Hinglish"
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Speak replies automatically", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (ttsAvailable) "Emotion-tuned TTS ready" else "Initializing Android TTS…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = settings.autoSpeakReplies, onCheckedChange = onToggleAutoSpeak)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Continuous conversation mode", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Re-opens mic after DORA finishes speaking (user-controlled)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = settings.continuousVoiceMode, onCheckedChange = onToggleContinuous)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Note: Always-on low-power background wake-word detection is intentionally not enabled to protect 3 GB RAM and battery on Redmi A5.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
