package com.example.hostaimodel.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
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
import com.example.hostaimodel.data.HostedApp
import com.example.hostaimodel.ui.components.BrainEmptyState
import com.example.hostaimodel.ui.components.BrainLoadingOverlay
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.example.hostaimodel.viewmodel.HostAiViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostedScreen(
    viewModel: HostAiViewModel,
    onOpenApp: (String, String, String, String) -> Unit,
    onOpenApiKeys: (String) -> Unit,
    onEditProject: (String) -> Unit,
    onViewFeed: () -> Unit
) {
    val hostedApps by viewModel.hostedApps.collectAsState()
    val feedPosts by viewModel.feedPosts.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val clipboard = LocalClipboardManager.current

    var postDialogApp by remember { mutableStateOf<HostedApp?>(null) }
    var postTitle by remember { mutableStateOf("") }
    var postDesc by remember { mutableStateOf("") }
    var postTags by remember { mutableStateOf("llm, chatbot") }
    var postCategory by remember { mutableStateOf("Chatbot") }
    var postLicense by remember { mutableStateOf("MIT") }
    var allowClone by remember { mutableStateOf(true) }
    var allowUse by remember { mutableStateOf(true) }
    var showApiKeySetup by remember { mutableStateOf(false) }

    var settingsApp by remember { mutableStateOf<HostedApp?>(null) }
    var monetizeEnabled by remember { mutableStateOf(false) }
    var pricePerReq by remember { mutableStateOf("0.001") }
    var subPrice by remember { mutableStateOf("9.99") }
    var customDomain by remember { mutableStateOf("") }
    var appStatus by remember { mutableStateOf("live") }
    var confirmDeleteApp by remember { mutableStateOf<HostedApp?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(title = { Text("Hosted Web Applications") })
            }
        ) { padding ->
            if (hostedApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    BrainEmptyState(
                        title = "No hosted web apps found",
                        subtitle = "Publish a project from the Host AI Model wizard to deploy your first live AI web app."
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
                    items(hostedApps, key = { it.appId }) { app ->
                        val linkedPost = feedPosts.find { it.postId == app.feedPostId || it.webAppId == app.appId }
                        val statusColor = when (app.status) {
                            "live" -> Color(0xFF22C55E)
                            "paused" -> Color(0xFFF59E0B)
                            else -> Color(0xFFEF4444)
                        }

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
                                        text = app.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(shape = RoundedCornerShape(8.dp), color = statusColor.copy(alpha = 0.2f)) {
                                        Text(
                                            text = app.status.uppercase(),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColor
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(app.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                if (app.customDomain.isNotBlank()) {
                                    Text("Custom Domain: ${app.customDomain}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                val bundleTag = if (app.webAppFiles.isNotEmpty()) {
                                    " | v${app.webAppVersion} (${app.webAppFiles.size} files)"
                                } else {
                                    ""
                                }
                                Text(
                                    text = "Model: ${app.modelName}$bundleTag | Today: ${app.requestsToday} | Total: ${app.totalRequests}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (linkedPost != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AssistChip(
                                            onClick = onViewFeed,
                                            leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            label = { Text("Posted to Feed") }
                                        )
                                        TextButton(onClick = { viewModel.unpublishFeedPost(linkedPost.postId, app.appId) }) {
                                            Text("Unpost", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onOpenApp(app.name, app.url, app.appId, app.projectId) },
                                        modifier = Modifier.testTag("hosted_open_${app.appId}")
                                    ) {
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Open")
                                    }
                                    Row {
                                        if (linkedPost == null) {
                                            IconButton(onClick = {
                                                postDialogApp = app
                                                postTitle = app.name.take(60)
                                                postDesc = "AI Web App powered by ${app.modelName}"
                                                postTags = "llm, ai"
                                                postCategory = "Chatbot"
                                                postLicense = "MIT"
                                                allowClone = true
                                                allowUse = true
                                                showApiKeySetup = false
                                            }) {
                                                Icon(Icons.Default.Public, contentDescription = "Post to Feed", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        IconButton(onClick = { onEditProject(app.projectId) }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit Web App")
                                        }
                                        IconButton(onClick = { onOpenApiKeys(app.projectId) }) {
                                            Icon(Icons.Default.Key, contentDescription = "API Keys")
                                        }
                                        IconButton(onClick = {
                                            settingsApp = app
                                            monetizeEnabled = app.monetizeEnabled
                                            pricePerReq = app.pricePerRequest.toString()
                                            subPrice = app.subscriptionPrice.toString()
                                            customDomain = app.customDomain
                                            appStatus = app.status
                                        }) {
                                            Icon(Icons.Default.Settings, contentDescription = "Hosting Settings")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        BrainLoadingOverlay(
            visible = isLoading,
            message = "Publishing to Community Feed...",
            subtitle = "Sharing your live AI web app",
            pulseSpeed = BrainPulseSpeed.NORMAL
        )
    }

    if (postDialogApp != null) {
        val app = postDialogApp!!
        AlertDialog(
            onDismissRequest = { postDialogApp = null },
            title = { Text("Post to Community Feed") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = postTitle,
                        onValueChange = { if (it.length <= 60) postTitle = it },
                        label = { Text("Title (${postTitle.length}/60)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = postDesc,
                        onValueChange = { if (it.length <= 300) postDesc = it },
                        label = { Text("Description (${postDesc.length}/300)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = postTags,
                        onValueChange = { postTags = it },
                        label = { Text("Tags (up to 5, comma separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Chatbot", "ImageGen", "Code", "Tool").forEach { cat ->
                            FilterChip(selected = postCategory == cat, onClick = { postCategory = cat }, label = { Text(cat) })
                        }
                    }
                    Text("License", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MIT", "Apache-2.0", "Proprietary").forEach { lic ->
                            FilterChip(selected = postLicense == lic, onClick = { postLicense = lic }, label = { Text(lic) })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow others to use app")
                        Switch(checked = allowUse, onCheckedChange = { allowUse = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow others to clone")
                        Switch(checked = allowClone, onCheckedChange = { allowClone = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show API key setup")
                        Switch(checked = showApiKeySetup, onCheckedChange = { showApiKeySetup = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = postTitle.isNotBlank() && postDesc.isNotBlank(),
                    onClick = {
                        val tagsList = postTags.split(",").map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.take(5)
                        viewModel.publishFeedPost(
                            app = app,
                            title = postTitle,
                            description = postDesc,
                            tags = tagsList,
                            category = postCategory,
                            license = postLicense,
                            allowClone = allowClone,
                            allowUse = allowUse,
                            showApiKeySetup = showApiKeySetup
                        ) { res ->
                            res.onSuccess { postDialogApp = null }
                        }
                    }
                ) {
                    Text("Publish to Feed")
                }
            },
            dismissButton = {
                TextButton(onClick = { postDialogApp = null }) { Text("Cancel") }
            }
        )
    }

    if (settingsApp != null) {
        val app = settingsApp!!
        ModalBottomSheet(onDismissRequest = { settingsApp = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Hosting Settings: ${app.name}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(app.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    IconButton(onClick = { clipboard.setText(AnnotatedString(app.url)) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy URL")
                    }
                }

                Text("Deployment Status", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("live" to "Live", "paused" to "Paused", "offline" to "Offline").forEach { (value, label) ->
                        FilterChip(selected = appStatus == value, onClick = { appStatus = value }, label = { Text(label) })
                    }
                }

                OutlinedTextField(
                    value = customDomain,
                    onValueChange = { customDomain = it },
                    label = { Text("Custom Domain (CNAME)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Enable Monetization")
                    Switch(checked = monetizeEnabled, onCheckedChange = { monetizeEnabled = it })
                }

                if (monetizeEnabled) {
                    OutlinedTextField(
                        value = pricePerReq,
                        onValueChange = { pricePerReq = it },
                        label = { Text("Price per API request ($)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subPrice,
                        onValueChange = { subPrice = it },
                        label = { Text("Monthly Subscription ($)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Usage Analytics", fontWeight = FontWeight.Bold)
                        Text("Requests Today: ${app.requestsToday}")
                        Text("Total Requests: ${app.totalRequests}")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            settingsApp = null
                            confirmDeleteApp = app
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete Hosting")
                    }
                    Button(
                        onClick = {
                            viewModel.updateHostedApp(
                                app.copy(
                                    status = appStatus,
                                    customDomain = customDomain.trim(),
                                    monetizeEnabled = monetizeEnabled,
                                    pricePerRequest = pricePerReq.toDoubleOrNull() ?: app.pricePerRequest,
                                    subscriptionPrice = subPrice.toDoubleOrNull() ?: app.subscriptionPrice
                                ),
                                message = "Saved hosting settings for ${app.name}"
                            )
                            settingsApp = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Settings")
                    }
                }
            }
        }
    }

    if (confirmDeleteApp != null) {
        val app = confirmDeleteApp!!
        AlertDialog(
            onDismissRequest = { confirmDeleteApp = null },
            title = { Text("Take Offline & Delete Hosting") },
            text = { Text("Remove live hosting for '${app.name}'? Its project draft will remain in My Projects.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.deleteHostedApp(app)
                        confirmDeleteApp = null
                    }
                ) {
                    Text("Delete Hosting")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteApp = null }) { Text("Cancel") }
            }
        )
    }
}
