package com.example.hostaimodel.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hostaimodel.ui.components.BrainEmptyState
import com.example.hostaimodel.ui.components.BrainLoadingOverlay
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.example.hostaimodel.viewmodel.HostAiViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyManagementScreen(projectId: String, viewModel: HostAiViewModel, onBack: () -> Unit) {
    val apiKeys by viewModel.apiKeys.collectAsState()
    val projectKeys = remember(apiKeys, projectId) {
        if (projectId == "all" || projectId.isBlank()) apiKeys
        else apiKeys.filter { it.projectId == projectId || it.projectId.isEmpty() }
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var keyName by remember { mutableStateOf("Production Key") }
    var isCreatingKey by remember { mutableStateOf(false) }
    var revealedKeys by remember { mutableStateOf(setOf<String>()) }

    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("API Key Management") },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("apikey_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("create_api_key_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create API Key")
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            if (projectKeys.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    BrainEmptyState(
                        title = "No API keys yet",
                        subtitle = "Tap + to generate a live API key for this AI web app."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(projectKeys, key = { it.keyId }) { apiKey ->
                        val isRevealed = revealedKeys.contains(apiKey.keyId)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(apiKey.name, fontWeight = FontWeight.Bold)
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (apiKey.isActive) Color(0xFF22C55E).copy(alpha = 0.2f) else MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = if (apiKey.isActive) "ACTIVE" else "REVOKED",
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (apiKey.isActive) Color(0xFF22C55E) else MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isRevealed) apiKey.fullKey.ifBlank { apiKey.keyMasked } else apiKey.keyMasked.ifBlank { "sk-live-****" },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Usage: ${apiKey.usageCount} requests | Rate limit: ${apiKey.rateLimit}/min",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    IconButton(onClick = {
                                        revealedKeys = if (isRevealed) revealedKeys - apiKey.keyId else revealedKeys + apiKey.keyId
                                    }) {
                                        Icon(
                                            imageVector = if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (isRevealed) "Hide Key" else "View Key"
                                        )
                                    }
                                    IconButton(onClick = {
                                        val secret = apiKey.fullKey.ifBlank { apiKey.keyMasked }
                                        clipboard.setText(AnnotatedString(secret))
                                        scope.launch { snackbarHostState.showSnackbar("API key copied to clipboard") }
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy API Key")
                                    }
                                    IconButton(onClick = { viewModel.toggleApiKeyActive(apiKey.keyId, !apiKey.isActive) }) {
                                        Icon(
                                            imageVector = if (apiKey.isActive) Icons.Default.Block else Icons.Default.CheckCircle,
                                            contentDescription = if (apiKey.isActive) "Revoke Key" else "Activate Key"
                                        )
                                    }
                                    IconButton(onClick = { viewModel.deleteApiKey(apiKey.keyId) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Key", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        BrainLoadingOverlay(
            visible = isCreatingKey,
            message = "Generating API key...",
            pulseSpeed = BrainPulseSpeed.NORMAL
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { if (!isCreatingKey) showCreateDialog = false },
            title = { Text("Create New API Key") },
            text = {
                OutlinedTextField(
                    value = keyName,
                    onValueChange = { keyName = it },
                    label = { Text("Key Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = keyName.isNotBlank() && !isCreatingKey,
                    onClick = {
                        isCreatingKey = true
                        showCreateDialog = false
                        viewModel.createApiKey(projectId.ifBlank { "general" }, keyName.trim()) {
                            isCreatingKey = false
                            keyName = "Production Key"
                        }
                    }
                ) {
                    Text("Generate")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}
