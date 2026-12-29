package com.dora.companion.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.dora.companion.agent.LiveTaskStatus
import com.dora.companion.data.ActivityLogEntity
import com.dora.companion.data.AgentTaskEntity
import com.dora.companion.device.BrowserAutomationState
import com.dora.companion.ui.theme.DoraAlertCoral
import com.dora.companion.ui.theme.DoraSuccessTeal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AgentScreen(
    agentStatus: LiveTaskStatus,
    recentTasks: List<AgentTaskEntity>,
    activityLogs: List<ActivityLogEntity>,
    accessibilityConnected: Boolean,
    activePackage: String,
    screenPreview: String,
    onReadScreen: () -> Unit,
    onEmergencyStop: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onSummarizeUrl: (String) -> Unit
) {
    var selectedSubTab by remember { mutableIntStateOf(0) }
    val browserUrl by BrowserAutomationState.currentUrl.collectAsState()
    var urlInput by remember(browserUrl) { mutableStateOf(browserUrl.ifBlank { "https://en.wikipedia.org/wiki/Artificial_intelligence" }) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedSubTab) {
            Tab(selected = selectedSubTab == 0, onClick = { selectedSubTab = 0 }, text = { Text("Tasks") })
            Tab(selected = selectedSubTab == 1, onClick = { selectedSubTab = 1 }, text = { Text("Screen") })
            Tab(selected = selectedSubTab == 2, onClick = { selectedSubTab = 2 }, text = { Text("Browser") })
            Tab(selected = selectedSubTab == 3, onClick = { selectedSubTab = 3 }, text = { Text("Logs") })
        }

        when (selectedSubTab) {
            0 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Live Agent Status: ${agentStatus.phase.label}",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = onEmergencyStop,
                                    colors = ButtonDefaults.buttonColors(containerColor = DoraAlertCoral)
                                ) { Text("Stop") }
                            }
                            if (agentStatus.goal.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Goal: ${agentStatus.goal}", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (agentStatus.currentStep.isNotBlank()) {
                                Text(
                                    agentStatus.currentStep,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (agentStatus.steps.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                agentStatus.steps.forEach { step ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (step.verified) "✓" else "•",
                                            color = if (step.verified) DoraSuccessTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column {
                                            Text("${step.stepOrder}. ${step.description}", style = MaterialTheme.typography.labelMedium)
                                            if (step.observation.isNotBlank()) {
                                                Text(step.observation, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text("Execution History", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                }
                if (recentTasks.isEmpty()) {
                    item {
                        Text(
                            "No autonomous tasks executed yet. Try asking DORA to search YouTube, open Settings, find a PDF, or summarize a URL!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(recentTasks, key = { it.id }) { task ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(task.goal, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Surface(
                                    color = (if (task.verified) DoraSuccessTeal else DoraAlertCoral).copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (task.verified) "Verified ✓" else task.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (task.verified) DoraSuccessTeal else DoraAlertCoral,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (task.planSummary.isNotBlank()) {
                                Text("Tools: ${task.planSummary}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (task.resultSummary.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(task.resultSummary, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            1 -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (accessibilityConnected) "Accessibility Service: CONNECTED ✓" else "Accessibility Service: NOT ENABLED",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (accessibilityConnected) DoraSuccessTeal else DoraAlertCoral
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (activePackage.isNotBlank()) "Last observed app: $activePackage" else "Enable DORA Device Control so DORA can observe visible UI elements, tap, scroll, type, and verify results.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onReadScreen) { Text("Read Screen Now") }
                            OutlinedButton(onClick = onOpenAccessibilitySettings) { Text("Open Settings") }
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    LazyColumn(modifier = Modifier.padding(14.dp)) {
                        item {
                            Text("Visible UI Snapshot (passwords & bank apps masked)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = screenPreview.ifBlank { "Tap \"Read Screen Now\" to test live Accessibility observation." },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            2 -> Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        label = { Text("HTTPS URL") }
                    )
                    Button(onClick = { BrowserAutomationState.loadUrl(urlInput) }) { Text("Go") }
                    OutlinedButton(onClick = { onSummarizeUrl(urlInput) }) { Text("Sum") }
                }
                Text(
                    "Sandboxed web preview (file access disabled; web text cannot issue agent commands).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                )
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.domStorageEnabled = false
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    view?.title?.let { BrowserAutomationState.updateTitle(it) }
                                }
                            }
                            if (browserUrl.isNotBlank()) loadUrl(browserUrl)
                        }
                    },
                    update = { webView ->
                        if (browserUrl.isNotBlank() && webView.url != browserUrl) {
                            webView.loadUrl(browserUrl)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }

            3 -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activityLogs.isEmpty()) {
                    item {
                        Text(
                            "Audit logs will appear here as DORA runs device actions, internet requests, memory changes, and security checks.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(activityLogs, key = { it.id }) { log ->
                    val badgeColor = when (log.severity) {
                        "BLOCKED", "ERROR" -> DoraAlertCoral
                        "WARN" -> MaterialTheme.colorScheme.secondary
                        else -> DoraSuccessTeal
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "[${log.category} • ${log.severity}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    timeFmt.format(Date(log.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(log.message, style = MaterialTheme.typography.bodyMedium)
                            if (log.details.isNotBlank()) {
                                Text(log.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
