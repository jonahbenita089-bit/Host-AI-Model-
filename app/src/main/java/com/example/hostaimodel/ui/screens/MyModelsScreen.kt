package com.example.hostaimodel.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hostaimodel.data.AiModelItem
import com.example.hostaimodel.data.DEFAULT_CLOUD_STORAGE_LIMIT_BYTES
import com.example.hostaimodel.ui.components.BrainEmptyState
import com.example.hostaimodel.ui.components.BrainLoader
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.example.hostaimodel.viewmodel.HostAiViewModel

enum class ModelSortOption(val label: String) {
    DATE("Newest First"),
    NAME("Name (A-Z)"),
    SIZE("Largest First")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyModelsScreen(viewModel: HostAiViewModel, onNavigateHostWithModel: (String) -> Unit) {
    val models by viewModel.models.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    var sortOption by remember { mutableStateOf(ModelSortOption.DATE) }
    var showSortMenu by remember { mutableStateOf(false) }
    var modelToDelete by remember { mutableStateOf<AiModelItem?>(null) }
    var deleteStep by remember { mutableIntStateOf(0) }
    var selectedModelInfo by remember { mutableStateOf<AiModelItem?>(null) }

    val usedBytes = userProfile?.cloudStorageUsedBytes ?: 0L
    val limitBytes = userProfile?.cloudStorageLimitBytes ?: DEFAULT_CLOUD_STORAGE_LIMIT_BYTES
    val remainingBytes = (limitBytes - usedBytes).coerceAtLeast(0L)
    val usedGb = usedBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    val limitGb = limitBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    val remainingGb = remainingBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    val freeRatio = if (limitBytes > 0) remainingBytes.toFloat() / limitBytes.toFloat() else 1f
    val usedRatio = (usedBytes.toFloat() / limitBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)

    val barColor = when {
        freeRatio > 0.50f -> Color(0xFF22C55E)
        freeRatio >= 0.20f -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }

    val sortedModels = remember(models, sortOption) {
        when (sortOption) {
            ModelSortOption.DATE -> models.sortedByDescending { it.createdAt?.seconds ?: 0L }
            ModelSortOption.NAME -> models.sortedBy { it.name.lowercase() }
            ModelSortOption.SIZE -> models.sortedByDescending { it.sizeBytes }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My AI Models") },
                actions = {
                    Box {
                        IconButton(onClick = { showSortMenu = true }, modifier = Modifier.testTag("models_sort_button")) {
                            Icon(Icons.Default.Sort, contentDescription = "Sort Models")
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            ModelSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        sortOption = option
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Cloud Storage Management", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = String.format("%.1f GB remaining of %.0f GB (%.1f GB used)", remainingGb, limitGb, usedGb),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { usedRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = barColor
                    )
                    if (freeRatio < 0.20f) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Cloud storage is running low. Delete unused models to free up space.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (isLoading) {
                BrainLoader(
                    text = "Syncing AI models in cloud storage...",
                    size = 38.dp,
                    pulseSpeed = BrainPulseSpeed.NORMAL,
                    horizontal = true
                )
            }

            Text(
                text = "Downloaded Models (${sortedModels.size}) • ${sortOption.label}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (sortedModels.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    BrainEmptyState(
                        title = "No models downloaded yet",
                        subtitle = "Browse 12 AI model repositories to download models into your 2,000 GB cloud storage."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(sortedModels, key = { it.modelId }) { model ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = model.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF22C55E).copy(alpha = 0.2f)) {
                                        Text(
                                            text = model.status.uppercase(),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF22C55E)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Source: ${model.source} | Size: ${model.size} | Type: ${model.type}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { selectedModelInfo = model }) {
                                        Icon(Icons.Default.Info, contentDescription = "Model Info")
                                    }
                                    IconButton(onClick = { modelToDelete = model; deleteStep = 1 }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Model", tint = MaterialTheme.colorScheme.error)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(onClick = { onNavigateHostWithModel(model.modelId) }) {
                                        Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Host")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (modelToDelete != null) {
        val model = modelToDelete!!
        AlertDialog(
            onDismissRequest = { modelToDelete = null; deleteStep = 0 },
            title = { Text("Delete Model (Step $deleteStep/3)") },
            text = {
                when (deleteStep) {
                    1 -> Text("Are you sure you want to delete ${model.name}?")
                    2 -> Text("Deleting ${model.name} will free up ${model.size} of cloud storage. Continue?")
                    else -> Text("Final confirmation: permanently delete ${model.name} from cloud storage?")
                }
            },
            confirmButton = {
                Button(
                    colors = if (deleteStep == 3) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors(),
                    onClick = {
                        if (deleteStep < 3) {
                            deleteStep++
                        } else {
                            viewModel.deleteModel(model)
                            modelToDelete = null
                            deleteStep = 0
                        }
                    }
                ) {
                    Text(if (deleteStep < 3) "Continue" else "Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { modelToDelete = null; deleteStep = 0 }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (selectedModelInfo != null) {
        val model = selectedModelInfo!!
        AlertDialog(
            onDismissRequest = { selectedModelInfo = null },
            title = { Text(model.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Source: ${model.source}")
                    Text("Source URL: ${model.sourceUrl}")
                    Text("Size: ${model.size}")
                    Text("Type: ${model.type}")
                    Text("Version: ${model.version}")
                    Text("Checksum: ${model.checksum}")
                    Text("Description: ${model.description}")
                }
            },
            confirmButton = {
                Button(onClick = { selectedModelInfo = null }) {
                    Text("Close")
                }
            }
        )
    }
}
