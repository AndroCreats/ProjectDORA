package com.dora.companion.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dora.companion.core.EmotionType
import com.dora.companion.core.EmotionalState
import com.dora.companion.core.MemoryCategory
import com.dora.companion.data.DoraSettings
import com.dora.companion.data.EmotionalSnapshotEntity
import com.dora.companion.data.MemoryEntryEntity
import com.dora.companion.relationship.HostRelationshipSystem
import com.dora.companion.ui.theme.DoraAlertCoral

@Composable
fun MemoryScreen(
    memories: List<MemoryEntryEntity>,
    emotionState: EmotionalState,
    emotionHistory: List<EmotionalSnapshotEntity>,
    settings: DoraSettings,
    onAddMemory: (MemoryCategory, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onExportMemories: () -> Unit,
    onClearAllMemories: () -> Unit,
    onResetEmotions: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(memories, searchQuery) {
        if (searchQuery.isBlank()) memories
        else {
            val q = searchQuery.lowercase()
            memories.filter {
                it.title.lowercase().contains(q) ||
                    it.content.lowercase().contains(q) ||
                    it.category.lowercase().contains(q)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Emotional State + History Chart
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("DORA's Emotional State", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = onResetEmotions) { Text("Reset") }
                    }
                    Text(
                        HostRelationshipSystem.HONESTY_NOTE,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val metrics = listOf(
                        EmotionType.HAPPINESS to emotionState.happiness,
                        EmotionType.EXCITEMENT to emotionState.excitement,
                        EmotionType.CURIOSITY to emotionState.curiosity,
                        EmotionType.AFFECTION to emotionState.affection,
                        EmotionType.CONFIDENCE to emotionState.confidence,
                        EmotionType.SURPRISE to emotionState.surprise,
                        EmotionType.FRUSTRATION to emotionState.frustration,
                        EmotionType.SADNESS to emotionState.sadness
                    )
                    metrics.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { (type, value) ->
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(type.label, style = MaterialTheme.typography.labelSmall)
                                        Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                    LinearProgressIndicator(
                                        progress = { value },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (emotionHistory.size >= 2) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Mood Evolution (Happiness • Curiosity)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        val chronological = emotionHistory.reversed()
                        val happyColor = MaterialTheme.colorScheme.primary
                        val curiosityColor = Color(0xFF00ACC1)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val stepX = if (chronological.size > 1) w / (chronological.size - 1) else w
                            fun drawSeries(values: List<Float>, color: Color) {
                                val path = Path()
                                values.forEachIndexed { idx, v ->
                                    val x = idx * stepX
                                    val y = h - (v.coerceIn(0f, 1f) * (h - 8f) + 4f)
                                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(path, color = color, style = Stroke(width = 4f, cap = StrokeCap.Round))
                                val lastX = (values.size - 1) * stepX
                                val lastY = h - (values.last().coerceIn(0f, 1f) * (h - 8f) + 4f)
                                drawCircle(color, radius = 6f, center = Offset(lastX, lastY))
                            }
                            drawSeries(chronological.map { it.happiness }, happyColor)
                            drawSeries(chronological.map { it.curiosity }, curiosityColor)
                        }
                    }
                }
            }
        }

        // Host Relationship card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Host Relationship Profile", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        "Primary Host: ${settings.hostName} • Style: ${settings.communicationStyle.displayName} • Language: ${settings.language.displayName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Stored memories: ${memories.size} • Privacy gate: ${if (settings.askBeforeStoringPersonalInfo) "Asks before saving personal facts" else "Auto-save allowed"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Search + Actions bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search persistent memories") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
                OutlinedButton(onClick = onExportMemories) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export JSON")
                }
                if (memories.isNotEmpty()) {
                    TextButton(onClick = onClearAllMemories) {
                        Text("Clear All", color = DoraAlertCoral)
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Text(
                    "No memories saved yet. Say \"Remember that I prefer Hinglish\" in Chat or tap Add above!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        items(filtered, key = { it.id }) { mem ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mem.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(mem.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(mem.content, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDeleteMemory(mem.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete memory", tint = DoraAlertCoral)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(MemoryCategory.PREFERENCE) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Persistent Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(MemoryCategory.PREFERENCE, MemoryCategory.PERSONAL_INFO, MemoryCategory.ONGOING_PROJECT).forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label.substringBefore(" "), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Short title") }, singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("What should DORA remember?") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddMemory(category, title, content)
                        showAddDialog = false
                    },
                    enabled = content.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}
