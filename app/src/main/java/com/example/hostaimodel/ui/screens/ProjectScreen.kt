package com.example.hostaimodel.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.hostaimodel.data.ProjectItem
import com.example.hostaimodel.ui.components.BrainEmptyState
import com.example.hostaimodel.ui.components.BrainLoadingOverlay
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.example.hostaimodel.viewmodel.HostAiViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectScreen(viewModel: HostAiViewModel, onNavigateEdit: (String) -> Unit) {
    val projects by viewModel.projects.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val context = LocalContext.current

    var statusFilter by remember { mutableStateOf("All") }
    var projectToRename by remember { mutableStateOf<ProjectItem?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var projectToDelete by remember { mutableStateOf<ProjectItem?>(null) }

    val filteredProjects = remember(projects, statusFilter) {
        when (statusFilter) {
            "Hosted" -> projects.filter { it.status == "hosted" }
            "Draft" -> projects.filter { it.status == "draft" }
            "Needs Model" -> projects.filter { it.status == "needs_model" }
            else -> projects
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(title = { Text("My Projects (${projects.size})") })
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(listOf("All", "Hosted", "Draft", "Needs Model")) { filter ->
                        FilterChip(
                            selected = statusFilter == filter,
                            onClick = { statusFilter = filter },
                            label = { Text(filter) }
                        )
                    }
                }

                if (filteredProjects.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        BrainEmptyState(
                            title = if (projects.isEmpty()) "No projects yet" else "No projects match '$statusFilter'",
                            subtitle = if (projects.isEmpty()) {
                                "Host a downloaded AI model to create and manage your first project."
                            } else {
                                "Switch filters above to view your other AI projects."
                            }
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredProjects, key = { it.projectId }) { project ->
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
                                            text = project.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val badgeColor = when (project.status) {
                                            "hosted" -> Color(0xFF22C55E)
                                            "needs_model" -> Color(0xFFF59E0B)
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = badgeColor.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = project.status.replace("_", " ").uppercase(),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeColor
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (project.modelName.isNotBlank()) {
                                        Text(
                                            text = "Model: ${project.modelName} (${project.modelType}) • Skills: ${project.skills.size}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (project.webAppUrl.isNotBlank()) {
                                        Text(
                                            text = project.webAppUrl,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        IconButton(
                                            onClick = { onNavigateEdit(project.projectId) },
                                            modifier = Modifier.testTag("project_edit_${project.projectId}")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit Project")
                                        }
                                        IconButton(onClick = { viewModel.cloneProject(project) }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Clone Project")
                                        }
                                        IconButton(onClick = {
                                            projectToRename = project
                                            renameValue = project.name
                                        }) {
                                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename Project")
                                        }
                                        IconButton(onClick = {
                                            val fileInfo = if (project.webAppFiles.isNotEmpty()) "${project.webAppFiles.size} files (v${project.webAppVersion})" else "web bundle"
                                            val shareText = "Check out my AI Project '${project.name}' built with ${project.modelName} ($fileInfo)."
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, project.name)
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share AI Project"))
                                        }) {
                                            Icon(Icons.Default.Share, contentDescription = "Share Project")
                                        }
                                        IconButton(onClick = { projectToDelete = project }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Project", tint = MaterialTheme.colorScheme.error)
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
            message = "Updating project...",
            pulseSpeed = BrainPulseSpeed.NORMAL
        )
    }

    if (projectToRename != null) {
        val proj = projectToRename!!
        AlertDialog(
            onDismissRequest = { projectToRename = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = renameValue.isNotBlank(),
                    onClick = {
                        viewModel.renameProject(proj.projectId, renameValue.trim())
                        projectToRename = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { projectToRename = null }) { Text("Cancel") }
            }
        )
    }

    if (projectToDelete != null) {
        val proj = projectToDelete!!
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            title = { Text("Delete Project") },
            text = { Text("Delete '${proj.name}' and any linked hosted deployments? This cannot be undone.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.deleteProject(proj.projectId)
                        projectToDelete = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { projectToDelete = null }) { Text("Cancel") }
            }
        )
    }
}
