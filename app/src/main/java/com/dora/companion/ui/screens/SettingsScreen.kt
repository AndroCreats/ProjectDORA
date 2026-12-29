package com.dora.companion.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dora.companion.brain.EngineStatus
import com.dora.companion.brain.LlamaCppBridge
import com.dora.companion.brain.ModelCatalog
import com.dora.companion.brain.RamFitLevel
import com.dora.companion.core.BrainEngineMode
import com.dora.companion.core.CommunicationStyle
import com.dora.companion.core.DeviceRamSnapshot
import com.dora.companion.data.DoraSettings
import com.dora.companion.ui.theme.DoraAlertCoral
import com.dora.companion.ui.theme.DoraSuccessTeal

@Composable
fun SettingsScreen(
    settings: DoraSettings,
    engineStatus: EngineStatus,
    ramSnapshot: DeviceRamSnapshot,
    accessibilityConnected: Boolean,
    micGranted: Boolean,
    notifGranted: Boolean,
    allFilesGranted: Boolean,
    onUpdateSettings: ((DoraSettings) -> DoraSettings) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAllFilesSettings: () -> Unit,
    onImportGgufModel: () -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onTrimCaches: () -> Unit,
    onClearConversations: () -> Unit
) {
    var hostNameDraft by remember(settings.hostName) { mutableStateOf(settings.hostName) }
    var serverUrlDraft by remember(settings.localServerUrl) { mutableStateOf(settings.localServerUrl) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Permissions Center
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Permissions Center", style = MaterialTheme.typography.titleMedium)
                    PermissionRow("Accessibility Control", "Screen reading, tapping, scrolling & verified app control", accessibilityConnected, onOpenAccessibilitySettings)
                    PermissionRow("Microphone", "Hindi, English & Hinglish speech input", micGranted, onRequestMicPermission)
                    PermissionRow("Notifications", "Live task progress & Emergency Stop button", notifGranted, onRequestNotifPermission)
                    PermissionRow("All Files Access", "Find & move downloaded PDFs across folders", allFilesGranted, onOpenAllFilesSettings)
                }
            }
        }

        // 2. Host & Personality
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Host & Personality", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hostNameDraft,
                            onValueChange = { hostNameDraft = it },
                            label = { Text("Host Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onUpdateSettings { it.copy(hostName = hostNameDraft) } }) { Text("Save") }
                    }
                    Text("Communication Style", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CommunicationStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.communicationStyle == style,
                                onClick = { onUpdateSettings { it.copy(communicationStyle = style) } },
                                label = { Text(style.displayName.substringBefore(" "), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text("Appearance", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("SYSTEM", "LIGHT", "DARK").forEach { mode ->
                            FilterChip(
                                selected = settings.darkThemePreference == mode,
                                onClick = { onUpdateSettings { it.copy(darkThemePreference = mode) } },
                                label = { Text(mode, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }

        // 3. Modular Local AI Brain
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Independent AI Brain", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Status: ${engineStatus.mode.label} — ${if (engineStatus.ready) "READY ✓" else "Fallback Active"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (engineStatus.ready) DoraSuccessTeal else MaterialTheme.colorScheme.primary
                    )
                    Text(engineStatus.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BrainEngineMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.brainMode == mode,
                                onClick = { onUpdateSettings { it.copy(brainMode = mode) } },
                                label = {
                                    Text(
                                        when (mode) {
                                            BrainEngineMode.OFFLINE_CORE -> "Offline"
                                            BrainEngineMode.LOCAL_GGUF -> "GGUF"
                                            BrainEngineMode.LOCAL_SERVER -> "Server"
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }

                    if (settings.brainMode == BrainEngineMode.LOCAL_SERVER) {
                        OutlinedTextField(
                            value = serverUrlDraft,
                            onValueChange = { serverUrlDraft = it },
                            label = { Text("Local loopback URL (no cloud API needed)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onUpdateSettings { it.copy(localServerUrl = serverUrlDraft) } }) { Text("Connect") }
                            OutlinedButton(onClick = onRefreshDiagnostics) { Text("Test") }
                        }
                    }

                    if (settings.brainMode == BrainEngineMode.LOCAL_GGUF) {
                        Text(
                            "Native llama.cpp library: ${if (LlamaCppBridge.isCompiledWithLlama()) "Bundled ✓" else "Not compiled in this APK (use Local Server or rebuild with -PenableLlamaNative=true)"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (LlamaCppBridge.isCompiledWithLlama()) DoraSuccessTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(onClick = onImportGgufModel) { Text("Import Local .GGUF Model") }
                        if (settings.customModelPath.isNotBlank()) {
                            Text("Selected: ${settings.customModelPath.substringAfterLast('/')}", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Redmi A5 (3 GB RAM) Model Fit Guide", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    ModelCatalog.curatedModels.forEach { spec ->
                        val fit = ModelCatalog.evaluateRamFit(spec, ramSnapshot.availableMb, ramSnapshot.totalMb)
                        val fitColor = when (fit) {
                            RamFitLevel.COMFORTABLE -> DoraSuccessTeal
                            RamFitLevel.TIGHT -> MaterialTheme.colorScheme.secondary
                            RamFitLevel.TOO_LARGE -> DoraAlertCoral
                        }
                        Column(modifier = Modifier.padding(vertical = 3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${spec.name} (${spec.quant}, ${spec.fileSizeMb} MB)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text("~${spec.estimatedRamMb} MB RAM", style = MaterialTheme.typography.labelSmall, color = fitColor)
                            }
                            Text("${fit.label} • ${spec.languages}", style = MaterialTheme.typography.labelSmall, color = fitColor)
                        }
                    }
                }
            }
        }

        // 4. Voice Tuning
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Voice Synthesis", style = MaterialTheme.typography.titleMedium)
                    Text("Speech Rate: ${"%.2f".format(settings.ttsRate)}x", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = settings.ttsRate,
                        onValueChange = { r -> onUpdateSettings { it.copy(ttsRate = r) } },
                        valueRange = 0.7f..1.5f
                    )
                    Text("Voice Pitch: ${"%.2f".format(settings.ttsPitch)}x", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = settings.ttsPitch,
                        onValueChange = { p -> onUpdateSettings { it.copy(ttsPitch = p) } },
                        valueRange = 0.75f..1.4f
                    )
                }
            }
        }

        // 5. Safety, Autonomy & Optimization (Redmi A5)
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Safety & Redmi A5 Optimization", style = MaterialTheme.typography.titleMedium)
                    ToggleRow(
                        "Confirm sensitive actions",
                        "Asks before file moves, deletes, messages, or APK downloads",
                        settings.requireConfirmSensitiveActions
                    ) { v -> onUpdateSettings { it.copy(requireConfirmSensitiveActions = v) } }
                    ToggleRow(
                        "Ask before saving personal info",
                        "Privacy control over personal memories",
                        settings.askBeforeStoringPersonalInfo
                    ) { v -> onUpdateSettings { it.copy(askBeforeStoringPersonalInfo = v) } }
                    ToggleRow(
                        "Lite Mode (3 GB RAM tuned)",
                        "Lighter avatar frames, capped web reads & bounded DB retention",
                        settings.liteModeEnabled
                    ) { v -> onUpdateSettings { it.copy(liteModeEnabled = v) } }

                    Text(
                        "RAM: ${ramSnapshot.availableMb} MB free / ${ramSnapshot.totalMb} MB total • Heap ${ramSnapshot.appHeapUsedMb}/${ramSnapshot.appHeapMaxMb} MB",
                        style = MaterialTheme.typography.labelSmall
                    )
                    LinearProgressIndicator(
                        progress = { (1f - ramSnapshot.availableRatio).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onTrimCaches) { Text("Trim RAM Cache") }
                        OutlinedButton(onClick = onRefreshDiagnostics) { Text("Refresh") }
                        OutlinedButton(
                            onClick = onClearConversations,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DoraAlertCoral)
                        ) { Text("Clear Chat") }
                    }
                }
            }
        }

        // 6. Honest Engineering Notes
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Transparency & Honest Limits", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "• DORA works out-of-the-box with zero commercial AI API keys.\n" +
                            "• Simulated emotions influence tone & avatar — not human consciousness.\n" +
                            "• Android blocks silent force-stop of other apps & silent deletion/SMS without user approval.\n" +
                            "• For open-ended LLM chat, pair with a local loopback llama-server (Termux) or rebuild with llama.cpp + NDK (-PenableLlamaNative=true).\n" +
                            "• On 3 GB RAM devices (Redmi A5), stick to 360M–0.5B Q4 GGUF models to avoid OS OOM kills.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean, onAction: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (granted) {
            Text("Enabled ✓", style = MaterialTheme.typography.labelSmall, color = DoraSuccessTeal, fontWeight = FontWeight.Bold)
        } else {
            OutlinedButton(onClick = onAction) { Text("Enable") }
        }
    }
}

@Composable
private fun ToggleRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
