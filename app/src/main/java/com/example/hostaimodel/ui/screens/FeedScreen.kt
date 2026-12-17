package com.example.hostaimodel.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.util.LruCache
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import com.example.hostaimodel.data.FeedPost
import com.example.hostaimodel.preview.LocalPreviewServer
import com.example.hostaimodel.ui.components.BrainEmptyState
import com.example.hostaimodel.ui.components.BrainLoader
import com.example.hostaimodel.ui.components.BrainLoadingOverlay
import com.example.hostaimodel.ui.components.BrainLogo
import com.example.hostaimodel.ui.components.BrainLogoVariant
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.example.hostaimodel.viewmodel.HostAiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class FeedTabFilter(val label: String) {
    FOR_YOU("For You"),
    FOLLOWING("Following"),
    FAVORITES("Favorites"),
    TRENDING("Trending")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    viewModel: HostAiViewModel,
    initialPostId: String? = null,
    bottomInset: Dp = 0.dp,
    onOpenApp: (String, String, String, String) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onNavigateHosted: () -> Unit
) {
    val allPosts by viewModel.feedPosts.collectAsState()
    val feedLoaded by viewModel.feedLoaded.collectAsState()
    val feedPageLimit by viewModel.feedPageLimit.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val followingIds by viewModel.followingIds.collectAsState()
    val blockedIds by viewModel.blockedIds.collectAsState()
    val isCloningLoading by viewModel.isLoading.collectAsState()
    val savedFeedPostId by viewModel.savedFeedPostId.collectAsState()
    val savedFeedPageIndex by viewModel.savedFeedPageIndex.collectAsState()
    val savedFeedFilterName by viewModel.savedFeedFilter.collectAsState()
    val feedSwipeHintDismissed by viewModel.feedSwipeHintDismissed.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()

    val currentUid = Firebase.auth.currentUser?.uid
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val systemDark = isSystemInDarkTheme()
    val appDarkTheme = when (userProfile?.darkThemeOverride) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    // Immersive edge-to-edge mode for Feed; restore normal bars when leaving Feed
    DisposableEffect(view, appDarkTheme) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            val restoreWindow = (view.context as? Activity)?.window
            if (restoreWindow != null) {
                val controller = WindowCompat.getInsetsController(restoreWindow, view)
                controller.show(WindowInsetsCompat.Type.statusBars())
                controller.isAppearanceLightStatusBars = !appDarkTheme
                controller.isAppearanceLightNavigationBars = !appDarkTheme
            }
        }
    }

    var activeTab by remember {
        mutableStateOf(
            FeedTabFilter.entries.find { it.name == savedFeedFilterName } ?: FeedTabFilter.FOR_YOU
        )
    }
    var showFilterOverlay by remember { mutableStateOf(false) }
    var filterInteractionTick by remember { mutableIntStateOf(0) }
    var cloneConfirmPost by remember { mutableStateOf<FeedPost?>(null) }
    var optionsPost by remember { mutableStateOf<FeedPost?>(null) }
    var reportTargetPost by remember { mutableStateOf<FeedPost?>(null) }
    var reportReason by remember { mutableStateOf("Spam or misleading app") }
    var trackedViews by remember { mutableStateOf(setOf<String>()) }

    // Auto-hide filter overlay after 4.5s of inactivity
    LaunchedEffect(showFilterOverlay, filterInteractionTick) {
        if (showFilterOverlay) {
            delay(4500)
            showFilterOverlay = false
        }
    }

    val filteredPool = remember(allPosts, blockedIds, followingIds, favoriteIds, activeTab) {
        val unblocked = allPosts.filterNot { blockedIds.contains(it.authorId) }
        when (activeTab) {
            FeedTabFilter.FOR_YOU -> unblocked
            FeedTabFilter.FOLLOWING -> unblocked.filter { followingIds.contains(it.authorId) }
            FeedTabFilter.FAVORITES -> unblocked.filter { favoriteIds.contains(it.postId) }
            FeedTabFilter.TRENDING -> unblocked.sortedByDescending {
                it.favoriteCount * 3L + it.cloneCount * 5L + it.viewCount
            }
        }
    }

    val visiblePosts = remember(filteredPool, feedPageLimit, initialPostId) {
        val deepLinkIndex = if (!initialPostId.isNullOrBlank()) {
            filteredPool.indexOfFirst { it.postId == initialPostId }
        } else -1
        val effectiveLimit = if (deepLinkIndex >= feedPageLimit) deepLinkIndex + 5 else feedPageLimit
        filteredPool.take(effectiveLimit)
    }

    // LRU cache of captured WebView screenshots keyed by postId + version for smooth 60fps swiping
    val screenshotCache = remember {
        object : LruCache<String, ImageBitmap>(12) {}
    }

    // Shared local HTTP sandbox server for rendering the current settled post's web app live
    var activePostForServer by remember { mutableStateOf<FeedPost?>(null) }
    val latestServerPost by rememberUpdatedState(activePostForServer)
    val feedServer = remember {
        LocalPreviewServer(
            context = context,
            projectId = "feed_sandbox"
        ) { reqPrompt, ep, _, mediaBytes, mediaMimeType ->
            val post = latestServerPost
            if (post != null) {
                val spec = viewModel.resolveWebAppSpec(
                    title = post.title,
                    url = post.webAppUrl,
                    appId = post.webAppId,
                    postId = post.postId,
                    projectId = post.projectId
                )
                viewModel.inferForLocalWebApp(
                    modelName = spec.modelName,
                    modelType = spec.modelType,
                    description = spec.description,
                    endpointFormat = ep.ifBlank { spec.endpointFormat },
                    temperature = 0.7,
                    maxTokens = 2048,
                    skills = spec.skills,
                    prompt = reqPrompt,
                    mediaBytes = mediaBytes,
                    mediaMimeType = mediaMimeType
                )
            } else {
                Result.failure(IllegalStateException("No active feed app"))
            }
        }
    }
    var feedServerBaseUrl by remember { mutableStateOf("") }
    DisposableEffect(feedServer) {
        feedServer.start()
        feedServerBaseUrl = feedServer.baseUrl
        onDispose { feedServer.stop() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            !feedLoaded && allPosts.isEmpty() -> {
                // Only show if initial fetch has not completed and cache is empty
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    BrainLoader(
                        text = "Loading Feed...",
                        size = 64.dp,
                        pulseSpeed = BrainPulseSpeed.NORMAL
                    )
                }
            }

            allPosts.isEmpty() -> {
                // Strictly empty state until real posts exist in Firestore
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0F172A), Color(0xFF020617), Color.Black)
                            )
                        )
                        .padding(bottom = bottomInset)
                        .testTag("feed_empty_state"),
                    contentAlignment = Alignment.Center
                ) {
                    BrainEmptyState(
                        title = "No web apps posted yet",
                        subtitle = "Be the first to share your hosted AI web app with the community",
                        actionLabel = "Post Your First Web App",
                        actionTestTag = "post_first_app_button",
                        onAction = onNavigateHosted
                    )
                }
            }

            visiblePosts.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0F172A), Color(0xFF020617), Color.Black)
                            )
                        )
                        .padding(bottom = bottomInset),
                    contentAlignment = Alignment.Center
                ) {
                    BrainEmptyState(
                        title = when (activeTab) {
                            FeedTabFilter.FOLLOWING -> "No posts from people you follow yet"
                            FeedTabFilter.FAVORITES -> "No favorites yet"
                            else -> "No posts found"
                        },
                        subtitle = when (activeTab) {
                            FeedTabFilter.FOLLOWING -> "Follow creators in For You to see their web apps here."
                            FeedTabFilter.FAVORITES -> "Tap the star icon on any web app to save it to favorites."
                            else -> "Check back soon."
                        },
                        actionLabel = "Back to For You",
                        onAction = {
                            activeTab = FeedTabFilter.FOR_YOU
                            viewModel.saveFeedFilter(FeedTabFilter.FOR_YOU.name)
                        }
                    )
                }
            }

            else -> {
                val resolvedInitialPage = remember(visiblePosts.size, initialPostId, savedFeedPostId, savedFeedPageIndex) {
                    when {
                        !initialPostId.isNullOrBlank() -> {
                            visiblePosts.indexOfFirst { it.postId == initialPostId }.coerceAtLeast(0)
                        }
                        !savedFeedPostId.isNullOrBlank() -> {
                            val idx = visiblePosts.indexOfFirst { it.postId == savedFeedPostId }
                            if (idx >= 0) idx else savedFeedPageIndex.coerceIn(0, (visiblePosts.size - 1).coerceAtLeast(0))
                        }
                        else -> 0
                    }
                }

                val pagerState = rememberPagerState(
                    initialPage = resolvedInitialPage,
                    pageCount = { visiblePosts.size }
                )

                // Handle deep link jump if initialPostId changes dynamically
                LaunchedEffect(initialPostId, visiblePosts) {
                    if (!initialPostId.isNullOrBlank()) {
                        val idx = visiblePosts.indexOfFirst { it.postId == initialPostId }
                        if (idx >= 0 && pagerState.currentPage != idx) {
                            pagerState.scrollToPage(idx)
                        }
                    }
                }

                // Track resume position, dismiss first-post swipe hint, silent pagination, and view count
                LaunchedEffect(pagerState.currentPage, visiblePosts) {
                    val post = visiblePosts.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
                    viewModel.saveFeedPosition(post.postId, pagerState.currentPage)

                    if (pagerState.currentPage > 0 && !feedSwipeHintDismissed) {
                        viewModel.dismissFeedSwipeHint()
                    }

                    // Silent pagination when within 2 posts of current end
                    if (pagerState.currentPage >= visiblePosts.size - 2 && visiblePosts.size < filteredPool.size) {
                        viewModel.loadMoreFeedPosts(filteredPool.size)
                    }

                    if (!trackedViews.contains(post.postId)) {
                        delay(2000)
                        trackedViews = trackedViews + post.postId
                        viewModel.incrementViewCount(post.postId)
                    }
                }

                // Update LocalPreviewServer whenever settled page changes
                LaunchedEffect(pagerState.settledPage, pagerState.isScrollInProgress, visiblePosts) {
                    if (!pagerState.isScrollInProgress) {
                        val settled = visiblePosts.getOrNull(pagerState.settledPage)
                        if (settled != null) {
                            activePostForServer = settled
                            val spec = viewModel.resolveWebAppSpec(
                                title = settled.title,
                                url = settled.webAppUrl,
                                appId = settled.webAppId,
                                postId = settled.postId,
                                projectId = settled.projectId
                            )
                            feedServer.serviceStatus = spec.status
                            feedServer.updateFiles(spec.files, spec.entryPoint)
                        }
                    }
                }

                VerticalPager(
                    state = pagerState,
                    userScrollEnabled = true,
                    beyondViewportPageCount = 1,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        pagerSnapDistance = PagerSnapDistance.atMost(1)
                    ),
                    key = { idx -> visiblePosts.getOrNull(idx)?.postId ?: "page_$idx" },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("feed_vertical_pager")
                ) { page ->
                    val post = visiblePosts.getOrNull(page) ?: return@VerticalPager
                    val isCurrentSettled = (page == pagerState.settledPage && !pagerState.isScrollInProgress)
                    val cacheKey = "${post.postId}_v${post.webAppVersion}"
                    var cachedSnapshot by remember(cacheKey) {
                        mutableStateOf(screenshotCache.get(cacheKey))
                    }

                    FullScreenFeedPage(
                        post = post,
                        pageIndex = page,
                        totalPages = visiblePosts.size,
                        isCurrentSettled = isCurrentSettled,
                        serverBaseUrl = feedServerBaseUrl,
                        cachedScreenshot = cachedSnapshot,
                        isFavorited = favoriteIds.contains(post.postId),
                        isFollowing = followingIds.contains(post.authorId),
                        isOwnPost = post.authorId == currentUid,
                        showSwipeUpHint = (page == 0 && visiblePosts.size > 1 && !feedSwipeHintDismissed),
                        bottomInset = bottomInset,
                        onSnapshotCaptured = { bmp ->
                            screenshotCache.put(cacheKey, bmp)
                            cachedSnapshot = bmp
                        },
                        onTapTopArea = {
                            showFilterOverlay = !showFilterOverlay
                            filterInteractionTick++
                        },
                        onToggleFavorite = { viewModel.toggleFavorite(post) },
                        onClone = { cloneConfirmPost = post },
                        onShare = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, post.title)
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Try '${post.title}' by @${post.authorName} powered by ${post.modelName} on Host AI Model."
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Web App"))
                        },
                        onOpenApp = {
                            onOpenApp(post.title, post.webAppUrl, post.postId, post.projectId)
                        },
                        onOpenAuthor = {
                            onOpenAuthor(post.authorId)
                        },
                        onToggleFollow = {
                            viewModel.toggleFollow(post.authorId)
                        },
                        onOpenOptions = {
                            optionsPost = post
                        }
                    )
                }

                // Minimal Top Overlay for optional filter switching & refresh (zero layout height impact)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(top = 12.dp, start = 14.dp, end = 14.dp)
                ) {
                    if (!showFilterOverlay) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.42f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    showFilterOverlay = true
                                    filterInteractionTick++
                                }
                                .testTag("feed_filter_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.FilterList,
                                    contentDescription = "Show Feed Filters",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = activeTab.label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LazyRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(FeedTabFilter.entries) { filter ->
                                        val selected = activeTab == filter
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable {
                                                    activeTab = filter
                                                    viewModel.saveFeedFilter(filter.name)
                                                    filterInteractionTick++
                                                    scope.launch { pagerState.scrollToPage(0) }
                                                }
                                        ) {
                                            Text(
                                                text = filter.label,
                                                color = if (selected) Color.Black else Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.refreshFeed()
                                        filterInteractionTick++
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "Refresh Feed",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        BrainLoadingOverlay(
            visible = isCloningLoading,
            message = "Cloning web app...",
            subtitle = "Creating independent project & API key",
            pulseSpeed = BrainPulseSpeed.NORMAL
        )
    }

    if (cloneConfirmPost != null) {
        val post = cloneConfirmPost!!
        val hasModel = viewModel.userHasModelNamed(post.modelName)
        AlertDialog(
            onDismissRequest = { cloneConfirmPost = null },
            title = { Text("Clone '${post.title}'?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This will create an independent copy of the web app in your Projects with your own API key.")
                    if (!hasModel && post.modelName.isNotBlank()) {
                        Text(
                            text = "Note: You don't have '${post.modelName}' downloaded yet. The project will be saved with status 'Needs Model' until you download it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (hasModel) {
                        Text(
                            text = "Model '${post.modelName}' is already in your cloud storage — the cloned app will go live immediately!",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF22C55E)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.clonePost(post) { cloneConfirmPost = null }
                }) {
                    Text("Clone Web App")
                }
            },
            dismissButton = {
                TextButton(onClick = { cloneConfirmPost = null }) { Text("Cancel") }
            }
        )
    }

    if (optionsPost != null) {
        val post = optionsPost!!
        val isOwnPost = post.authorId == currentUid
        ModalBottomSheet(onDismissRequest = { optionsPost = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(post.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Model: ${post.modelName} (${post.modelType}) • License: ${post.license}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = {
                        viewModel.refreshFeed()
                        optionsPost = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Refresh Feed")
                }

                if (isOwnPost) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            viewModel.unpublishFeedPost(post.postId, post.webAppId)
                            optionsPost = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Unpost from Feed")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                reportTargetPost = post
                                optionsPost = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Report")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.blockUser(post.authorId)
                                optionsPost = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Block Author")
                        }
                    }
                }
            }
        }
    }

    if (reportTargetPost != null) {
        val post = reportTargetPost!!
        AlertDialog(
            onDismissRequest = { reportTargetPost = null },
            title = { Text("Report Post") },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    label = { Text("Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = reportReason.isNotBlank(),
                    onClick = {
                        viewModel.reportPost(post.postId, reportReason)
                        reportTargetPost = null
                    }
                ) {
                    Text("Submit Report")
                }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetPost = null }) { Text("Cancel") }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun FullScreenFeedPage(
    post: FeedPost,
    pageIndex: Int,
    totalPages: Int,
    isCurrentSettled: Boolean,
    serverBaseUrl: String,
    cachedScreenshot: ImageBitmap?,
    isFavorited: Boolean,
    isFollowing: Boolean,
    isOwnPost: Boolean,
    showSwipeUpHint: Boolean,
    bottomInset: Dp,
    onSnapshotCaptured: (ImageBitmap) -> Unit,
    onTapTopArea: () -> Unit,
    onToggleFavorite: () -> Unit,
    onClone: () -> Unit,
    onShare: () -> Unit,
    onOpenApp: () -> Unit,
    onOpenAuthor: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenOptions: () -> Unit
) {
    var expandDesc by remember(post.postId) { mutableStateOf(false) }
    var isInteractivePreview by remember(post.postId, isCurrentSettled) { mutableStateOf(false) }
    var useAppPulseTrigger by remember { mutableIntStateOf(0) }
    var showTapHint by remember(post.postId) { mutableStateOf(false) }
    var showHeartBurst by remember { mutableStateOf(false) }
    var webViewReady by remember(post.postId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val useAppScale by animateFloatAsState(
        targetValue = if (useAppPulseTrigger % 2 == 1) 1.07f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "useAppPulse"
    )

    LaunchedEffect(useAppPulseTrigger) {
        if (useAppPulseTrigger > 0) {
            delay(280)
            useAppPulseTrigger = 0
        }
    }

    LaunchedEffect(showTapHint) {
        if (showTapHint) {
            delay(2000)
            showTapHint = false
        }
    }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(650)
            showHeartBurst = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // LAYER 1: Full-screen background (Cached screenshot/thumbnail for neighbors + Live WebView when settled)
        Box(modifier = Modifier.fillMaxSize()) {
            // Instant backdrop (no blank flash)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF020617))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (post.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = post.thumbnailUrl,
                        contentDescription = post.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Clean full-screen preview placeholder until live snapshot arrives
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        BrainLogo(
                            size = 56.dp,
                            animated = false,
                            variant = BrainLogoVariant.ICON,
                            contentDescription = null
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "${post.category} • ${post.modelName.ifBlank { post.modelType }}",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Text(
                            text = post.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (cachedScreenshot != null) {
                Image(
                    bitmap = cachedScreenshot,
                    contentDescription = "${post.title} preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Live WebView mounted ONLY on current settled page & recycled immediately on scroll out
            if (isCurrentSettled && serverBaseUrl.isNotBlank()) {
                var liveWebView by remember(post.postId) { mutableStateOf<WebView?>(null) }

                DisposableEffect(post.postId) {
                    onDispose {
                        liveWebView?.apply {
                            stopLoading()
                            destroy()
                        }
                        liveWebView = null
                    }
                }

                val targetUrl = "$serverBaseUrl/${post.webAppEntryPoint.ifBlank { "index.html" }}?feed=${post.postId}"
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                allowFileAccess = false
                                cacheMode = WebSettings.LOAD_NO_CACHE
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                mediaPlaybackRequiresUserGesture = false
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: android.webkit.RenderProcessGoneDetail?
                                ): Boolean {
                                    return true
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString() ?: return false
                                    return !url.startsWith("http://127.0.0.1")
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    webViewReady = true
                                    val wv = view ?: return
                                    scope.launch {
                                        delay(380)
                                        if (wv.width > 0 && wv.height > 0) {
                                            runCatching {
                                                val scale = 0.5f
                                                val bmpW = (wv.width * scale).toInt().coerceAtLeast(1)
                                                val bmpH = (wv.height * scale).toInt().coerceAtLeast(1)
                                                val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.RGB_565)
                                                val canvas = AndroidCanvas(bmp)
                                                canvas.scale(scale, scale)
                                                wv.draw(canvas)
                                                onSnapshotCaptured(bmp.asImageBitmap())
                                            }
                                        }
                                    }
                                }
                            }
                            loadUrl(targetUrl)
                            liveWebView = this
                        }
                    }
                )
            }

            // Touch shield (keeps 60fps VerticalPager swiping uninterrupted by WebView scroll unless user enters preview touch mode)
            if (!isInteractivePreview) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(post.postId) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (offset.y < size.height * 0.14f) {
                                        onTapTopArea()
                                    } else {
                                        showTapHint = !showTapHint
                                        useAppPulseTrigger++
                                    }
                                },
                                onDoubleTap = {
                                    if (!isFavorited) {
                                        onToggleFavorite()
                                    }
                                    showHeartBurst = true
                                },
                                onLongPress = {
                                    onOpenOptions()
                                }
                            )
                        }
                )
            }

            // Gradient scrims for legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.48f),
                            0.25f to Color.Transparent,
                            0.60f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.82f)
                        )
                    )
            )
        }

        // Double-tap favorite burst animation
        AnimatedVisibility(
            visible = showHeartBurst,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = Color(0xFFFACC15),
                modifier = Modifier.size(88.dp)
            )
        }

        // Subtle interactive preview / tap hint pill
        AnimatedVisibility(
            visible = showTapHint || isInteractivePreview,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.TouchApp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    if (isInteractivePreview) {
                        Text(
                            text = "Interactive Preview Active",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                        TextButton(
                            onClick = { isInteractivePreview = false },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Exit", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            text = if (webViewReady) "Live preview ready • Tap Use App" else "Tap Use App to launch",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                        if (webViewReady && isCurrentSettled) {
                            TextButton(
                                onClick = {
                                    isInteractivePreview = true
                                    showTapHint = false
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Interact", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // LAYER 2: Top Overlay — Author avatar + username + follow + Post title + Timestamp
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(top = 18.dp, start = 16.dp, end = 96.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .minimumInteractiveComponentSize()
                        .clickable { onOpenAuthor() }
                        .testTag("feed_author_${post.postId}")
                ) {
                    if (post.authorPhotoUrl.isNotBlank()) {
                        AsyncImage(
                            model = post.authorPhotoUrl,
                            contentDescription = "${post.authorName} avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = post.authorName.take(1).uppercase().ifBlank { "A" },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "@${post.authorName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatRelativeTime(post.createdAt?.seconds),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }

                if (!isOwnPost) {
                    OutlinedButton(
                        onClick = onToggleFollow,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isFollowing) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.3f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.heightIn(min = 36.dp)
                    ) {
                        Text(
                            text = if (isFollowing) "Following" else "Follow",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Text(
                text = "${post.title} • ${post.modelName.ifBlank { post.modelType }}",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // LAYER 3: Bottom-Left Overlay — App name, expandable description, tags, stats, "Use App" button
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 86.dp, bottom = bottomInset + 22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = post.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = post.description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = if (expandDesc) 6 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clickable { expandDesc = !expandDesc }
                    .testTag("feed_desc_${post.postId}")
            )

            if (post.tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    post.tags.take(4).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "#$tag",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Text(
                text = "${post.viewCount} views • ${post.cloneCount} clones • ${post.favoriteCount} favorites",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.84f)
            )

            if (post.allowUse) {
                Button(
                    onClick = onOpenApp,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .scale(useAppScale)
                        .testTag("feed_use_app_${post.postId}")
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Use App", fontWeight = FontWeight.Bold)
                }
            }
        }

        // LAYER 4: Right-Side Vertical Action Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = bottomInset + 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        .testTag("feed_favorite_${post.postId}")
                ) {
                    Icon(
                        imageVector = if (isFavorited) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (isFavorited) Color(0xFFFACC15) else Color.White
                    )
                }
                Text("${post.favoriteCount}", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }

            if (post.allowClone) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onClone,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            .testTag("feed_clone_${post.postId}")
                    ) {
                        Icon(Icons.Default.Cached, contentDescription = "Clone App", tint = Color.White)
                    }
                    Text("${post.cloneCount}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onShare,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        .testTag("feed_share_${post.postId}")
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share App", tint = Color.White)
                }
                Text("Share", color = Color.White, style = MaterialTheme.typography.labelSmall)
            }

            IconButton(
                onClick = onOpenOptions,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                    .testTag("feed_options_${post.postId}")
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = Color.White)
            }
        }

        // LAYER 5: Bottom "Swipe up for more" hint on first post only, fading out after first swipe
        AnimatedVisibility(
            visible = showSwipeUpHint,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomInset + 6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Swipe up for more",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

private fun formatRelativeTime(seconds: Long?): String {
    if (seconds == null || seconds <= 0L) return "Just now"
    val diff = (System.currentTimeMillis() / 1000L - seconds).coerceAtLeast(0L)
    return when {
        diff < 60 -> "Just now"
        diff < 3600 -> "${diff / 60}m ago"
        diff < 86400 -> "${diff / 3600}h ago"
        else -> "${diff / 86400}d ago"
    }
}
