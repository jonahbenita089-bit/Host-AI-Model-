package com.example.hostaimodel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.hostaimodel.ui.components.BrainEmptyState
import com.example.hostaimodel.viewmodel.HostAiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthorProfileScreen(
    authorId: String,
    viewModel: HostAiViewModel,
    onBack: () -> Unit,
    onOpenApp: (title: String, url: String, postId: String, projectId: String) -> Unit
) {
    LaunchedEffect(authorId) {
        viewModel.loadAuthorProfile(authorId)
    }

    val viewedAuthorProfile by viewModel.viewedAuthorProfile.collectAsState()
    val allPosts by viewModel.feedPosts.collectAsState()
    val followingIds by viewModel.followingIds.collectAsState()
    val currentUid = Firebase.auth.currentUser?.uid

    val authorPosts = remember(allPosts, authorId) {
        allPosts.filter { it.authorId == authorId }
    }
    val displayName = viewedAuthorProfile?.displayName?.ifBlank { null }
        ?: authorPosts.firstOrNull()?.authorName?.ifBlank { null }
        ?: "Creator"
    val photoUrl = viewedAuthorProfile?.photoUrl?.ifBlank { null }
        ?: authorPosts.firstOrNull()?.authorPhotoUrl.orEmpty()
    val bio = viewedAuthorProfile?.bio.orEmpty()
    val followersCount = viewedAuthorProfile?.followersCount ?: 0
    val isFollowing = followingIds.contains(authorId)
    val isSelf = authorId == currentUid
    var confirmBlock by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "@$displayName",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("author_profile_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Feed")
                    }
                },
                actions = {
                    if (!isSelf) {
                        IconButton(onClick = { confirmBlock = true }) {
                            Icon(
                                Icons.Default.Block,
                                contentDescription = "Block Creator",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (photoUrl.isNotBlank()) {
                                AsyncImage(
                                    model = photoUrl,
                                    contentDescription = "$displayName avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Surface(
                                    modifier = Modifier.size(64.dp),
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = displayName.take(1).uppercase(),
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${authorPosts.size} web apps • $followersCount followers",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (!isSelf) {
                                Button(
                                    onClick = { viewModel.toggleFollow(authorId) },
                                    modifier = Modifier.testTag("author_follow_button")
                                ) {
                                    Text(if (isFollowing) "Following" else "Follow")
                                }
                            }
                        }

                        if (bio.isNotBlank()) {
                            Text(
                                text = bio,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Published AI Web Apps (${authorPosts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (authorPosts.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BrainEmptyState(
                            title = "No active web apps",
                            subtitle = "This creator has not posted any active AI web apps yet."
                        )
                    }
                }
            } else {
                items(authorPosts, key = { it.postId }) { post ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = post.allowUse) {
                                onOpenApp(post.title, post.webAppUrl, post.postId, post.projectId)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = post.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = post.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${post.modelName} • ${post.favoriteCount} stars • ${post.cloneCount} clones",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (post.allowUse) {
                                FilledTonalButton(
                                    onClick = {
                                        onOpenApp(post.title, post.webAppUrl, post.postId, post.projectId)
                                    }
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Use")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text("Block @$displayName?") },
            text = { Text("You will no longer see web apps posted by this creator in your Feed.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.blockUser(authorId)
                        confirmBlock = false
                        onBack()
                    }
                ) {
                    Text("Block")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBlock = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
