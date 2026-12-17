package com.example.hostaimodel.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hostaimodel.data.AiModelItem
import com.example.hostaimodel.data.DEFAULT_CLOUD_STORAGE_LIMIT_BYTES
import com.example.hostaimodel.data.HostedApp
import com.example.hostaimodel.data.ProjectItem
import com.example.hostaimodel.data.PublishResult
import com.example.hostaimodel.data.UserProfile
import com.example.hostaimodel.data.WebAppTemplate
import com.example.hostaimodel.data.WebAppTemplates
import com.example.hostaimodel.ui.components.BrainLoadingOverlay
import com.example.hostaimodel.ui.components.BrainLogo
import com.example.hostaimodel.ui.components.BrainLogoVariant
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    userProfile: UserProfile?,
    models: List<AiModelItem>,
    projects: List<ProjectItem>,
    hostedApps: List<HostedApp>,
    onNavigateGetModel: () -> Unit,
    onNavigateHostModel: () -> Unit,
    onNavigateProjects: () -> Unit,
    onNavigateHosted: () -> Unit,
    onLaunchTemplate: (WebAppTemplate) -> Unit = {},
    onProvisionOmniVideoKey: () -> Unit = {},
    provisionedResult: PublishResult? = null,
    isProvisioning: Boolean = false,
    onDismissProvisioned: () -> Unit = {},
    onOpenProvisionedApp: (String, String, String, String) -> Unit = { _, _, _, _ -> }
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val templates = remember { WebAppTemplates.allTemplates }
    var showAllTemplatesSheet by remember { mutableStateOf(false) }

    val usedBytes = userProfile?.cloudStorageUsedBytes ?: 0L
    val limitBytes = userProfile?.cloudStorageLimitBytes ?: DEFAULT_CLOUD_STORAGE_LIMIT_BYTES
    val remainingBytes = (limitBytes - usedBytes).coerceAtLeast(0L)
    val remainingGb = remainingBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    val limitGb = limitBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    val usedFraction = (usedBytes.toFloat() / limitBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    val freeFraction = 1f - usedFraction
    val barColor = when {
        freeFraction > 0.50f -> Color(0xFF22C55E)
        freeFraction >= 0.20f -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { scope.launch { scrollState.animateScrollTo(0) } }
                                .testTag("home_top_brand_header")
                        ) {
                            BrainLogo(
                                size = 28.dp,
                                animated = true,
                                variant = BrainLogoVariant.ICON,
                                glowEnabled = false,
                                pulseSpeed = BrainPulseSpeed.SUBTLE,
                                contentDescription = "Host AI Model header logo"
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Host AI Model", fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF1E3A8A), Color(0xFF7C3AED))
                            )
                        )
                        .padding(24.dp)
                ) {
                    Column {
                        Text(
                            text = "Cloud AI Workspace",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Welcome back, ${userProfile?.displayName?.ifBlank { "AI Engineer" } ?: "AI Engineer"}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = String.format("Cloud Storage: %.1f GB remaining of %.0f GB", remainingGb, limitGb),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { usedFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = barColor,
                            trackColor = Color.White.copy(alpha = 0.3f)
                        )
                    }
                }

                // 1-Tap Multimodal Video Key & Link Provisioner
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_omnivideo_provision_card"),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Movie,
                                    contentDescription = "OmniVideo-4 Video Model",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "OmniVideo-4 Multimodal Studio",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Text-to-Video, Image-to-Video, Video-to-Video & Audio-to-Video",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = onProvisionOmniVideoKey,
                            enabled = !isProvisioning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_get_video_key_link_button")
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generate 1 API Key & Live Link")
                        }
                    }
                }

                // 10 Create Web App Templates Gallery
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Create Web App Templates (${templates.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { showAllTemplatesSheet = true },
                            modifier = Modifier.testTag("home_view_all_templates_button")
                        ) {
                            Text("View All 10")
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(templates, key = { it.id }) { template ->
                            Card(
                                modifier = Modifier
                                    .width(236.dp)
                                    .clickable { onLaunchTemplate(template) }
                                    .testTag("template_card_${template.id}"),
                                shape = RoundedCornerShape(16.dp),
                                elevation = CardDefaults.cardElevation(2.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (template.modelType == "Video") {
                                                Color(0xFF6366F1).copy(alpha = 0.16f)
                                            } else {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            }
                                        ) {
                                            Text(
                                                text = template.badge,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (template.modelType == "Video") {
                                                    Color(0xFF6366F1)
                                                } else {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = template.modelType,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = template.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = template.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Use Template ->",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateGetModel() }
                            .testTag("home_get_model_card"),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = "Get AI Model",
                                modifier = Modifier.size(36.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Get AI Model",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Browse & download models from Hugging Face, ModelScope & more",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateHostModel() }
                            .testTag("home_host_model_card"),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(4.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Icon(
                                imageVector = Icons.Default.RocketLaunch,
                                contentDescription = "Host AI Model",
                                modifier = Modifier.size(36.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Host AI Model",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Deploy models or start from any template with live APIs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "Platform Overview",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCard(
                        title = "Models",
                        count = models.size.toString(),
                        icon = Icons.Default.SmartToy,
                        modifier = Modifier.weight(1f).testTag("home_stat_models"),
                        onClick = onNavigateGetModel
                    )
                    StatCard(
                        title = "Projects",
                        count = projects.size.toString(),
                        icon = Icons.Default.Folder,
                        modifier = Modifier.weight(1f).testTag("home_stat_projects"),
                        onClick = onNavigateProjects
                    )
                    StatCard(
                        title = "Hosted Apps",
                        count = hostedApps.size.toString(),
                        icon = Icons.Default.RocketLaunch,
                        modifier = Modifier.weight(1f).testTag("home_stat_hosted"),
                        onClick = onNavigateHosted
                    )
                }
            }
        }

        BrainLoadingOverlay(
            visible = isProvisioning,
            message = "Provisioning OmniVideo-4 Studio...",
            subtitle = "Generating API key & live endpoint",
            pulseSpeed = BrainPulseSpeed.FAST
        )
    }

    if (showAllTemplatesSheet) {
        ModalBottomSheet(onDismissRequest = { showAllTemplatesSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Create Web App Templates (${templates.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pick any template to open the Lovable Studio powered by Gemini 4 Hydrogen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(templates, key = { it.id }) { tpl ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showAllTemplatesSheet = false
                                    onLaunchTemplate(tpl)
                                },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (tpl.modelType == "Video") Icons.Default.VideoCall else Icons.Default.RocketLaunch,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tpl.name, fontWeight = FontWeight.Bold)
                                    Text("${tpl.badge} | ${tpl.modelName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(tpl.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (provisionedResult != null) {
        val key = provisionedResult.apiKey
        val app = provisionedResult.hostedApp
        val proj = provisionedResult.project
        var copyNotice by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = onDismissProvisioned,
            title = { Text("OmniVideo-4 API Key & Link Ready") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Model: ${proj.modelName} (Text-to-Video, Image-to-Video, Video-to-Video & Audio-to-Video via Gemini 4 Hydrogen)",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Text("Hosted Link:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = proj.webAppUrl,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(proj.webAppUrl))
                                copyNotice = "Link copied to clipboard"
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Link", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (key != null) {
                        Text("API Key:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = key.fullKey,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    clipboard.setText(AnnotatedString(key.fullKey))
                                    copyNotice = "API key copied to clipboard"
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy API Key", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    if (copyNotice != null) {
                        Text(copyNotice!!, color = Color(0xFF22C55E), style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onOpenProvisionedApp(
                        proj.displayName.ifBlank { proj.name },
                        proj.webAppUrl,
                        app?.appId ?: "",
                        proj.projectId
                    )
                }) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Video Studio")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissProvisioned) {
                    Text("Done")
                }
            }
        )
    }
}

@Composable
fun StatCard(
    title: String,
    count: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = count, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
