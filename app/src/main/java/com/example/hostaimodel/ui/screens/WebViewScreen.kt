package com.example.hostaimodel.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tablet
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.hostaimodel.data.DEFAULT_CLOUD_STORAGE_LIMIT_BYTES
import com.example.hostaimodel.data.WebAppBundle
import com.example.hostaimodel.preview.LocalPreviewServer
import com.example.hostaimodel.ui.components.BrainLoader
import com.example.hostaimodel.ui.components.BrainLogo
import com.example.hostaimodel.ui.components.BrainLogoVariant
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.example.hostaimodel.viewmodel.HostAiViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewScreen(
    repoName: String,
    initialUrl: String,
    isAppViewer: Boolean,
    appId: String? = null,
    postId: String? = null,
    projectId: String? = null,
    viewModel: HostAiViewModel,
    onBack: () -> Unit,
    onNavigateHost: (String) -> Unit
) {
    val context = LocalContext.current
    val userProfile by viewModel.userProfile.collectAsState()
    val hostedApps by viewModel.hostedApps.collectAsState()
    val projects by viewModel.projects.collectAsState()
    val feedPosts by viewModel.feedPosts.collectAsState()

    var currentUrl by remember { mutableStateOf(initialUrl) }
    var pageTitle by remember { mutableStateOf(repoName) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadedModelId by remember { mutableStateOf<String?>(null) }
    var downloadPopTrigger by remember { mutableIntStateOf(0) }
    var downloadError by remember { mutableStateOf<String?>(null) }

    // Sandbox viewer states (when isAppViewer == true)
    var viewport by remember { mutableStateOf(PreviewViewport.DESKTOP) }
    var showConsole by remember { mutableStateOf(false) }
    val consoleLogs = remember { mutableStateListOf<ConsoleLogEntry>() }
    var sandboxError by remember { mutableStateOf<String?>(null) }
    var pendingPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }
    var reloadNonce by remember { mutableIntStateOf(1) }

    val resolvedSpec = remember(isAppViewer, repoName, initialUrl, appId, postId, projectId, hostedApps, projects, feedPosts) {
        if (isAppViewer) {
            viewModel.resolveWebAppSpec(
                title = repoName,
                url = initialUrl,
                appId = appId,
                postId = postId,
                projectId = projectId
            )
        } else {
            null
        }
    }

    val latestSpec by rememberUpdatedState(resolvedSpec)
    val apiKeys by viewModel.apiKeys.collectAsState()
    val latestApiKeys by rememberUpdatedState(apiKeys)

    val localServer = remember(isAppViewer, projectId, appId, postId) {
        if (!isAppViewer) null
        else {
            val sandboxId = listOfNotNull(projectId, appId, postId)
                .firstOrNull { it.isNotBlank() } ?: "viewer_sandbox"
            LocalPreviewServer(
                context = context,
                projectId = sandboxId,
                requireApiKey = true,
                isApiKeyValid = { authHeader ->
                    val token = authHeader?.trim()?.removePrefix("Bearer ")?.removePrefix("bearer ")?.trim().orEmpty()
                    if (projectId.isNullOrBlank()) true
                    else latestApiKeys.none { it.projectId == projectId && !it.isActive && it.fullKey == token }
                },
                onHttpLog = { http ->
                    consoleLogs.add(
                        ConsoleLogEntry(
                            level = if (http.statusCode >= 400) "ERROR" else "API",
                            message = "${http.method} ${http.path} -> ${http.statusCode} (${http.latencyMs}ms)",
                            line = http.statusCode
                        )
                    )
                    if (consoleLogs.size > 150) consoleLogs.removeAt(0)
                },
                onInferenceSuccess = {
                    if (!appId.isNullOrBlank()) {
                        viewModel.recordHostedAppRequest(appId)
                    }
                }
            ) { reqPrompt, ep, _, mediaBytes, mediaMimeType ->
                val spec = latestSpec
                if (spec != null) {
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
                    Result.failure(IllegalStateException("App specification unavailable"))
                }
            }
        }
    }

    var sandboxBaseUrl by remember { mutableStateOf("") }
    if (localServer != null) {
        DisposableEffect(localServer) {
            localServer.start()
            sandboxBaseUrl = localServer.baseUrl
            onDispose { localServer.stop() }
        }
        LaunchedEffect(resolvedSpec, localServer) {
            if (resolvedSpec != null) {
                localServer.serviceStatus = resolvedSpec.status
                localServer.updateFiles(resolvedSpec.files, resolvedSpec.entryPoint)
                reloadNonce++
            }
        }
    }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val spec = resolvedSpec
        if (uri != null && spec != null) {
            try {
                val compiled = WebAppBundle.compileSelfContainedHtml(spec.files, spec.entryPoint)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(compiled.toByteArray(Charsets.UTF_8))
                }
                scope.launch { snackbarHostState.showSnackbar("Exported standalone HTML bundle.") }
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar("Export failed: ${e.localizedMessage}") }
            }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val spec = resolvedSpec
        if (uri != null && spec != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    WebAppBundle.writeHostingZipBundle(
                        outputStream = out,
                        appName = spec.title,
                        files = spec.files,
                        entryPoint = spec.entryPoint,
                        endpointFormat = spec.endpointFormat,
                        modelName = spec.modelName
                    )
                }
                scope.launch { snackbarHostState.showSnackbar("Exported deployable web bundle (.zip).") }
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar("ZIP export failed: ${e.localizedMessage}") }
            }
        }
    }

    val usedBytes = userProfile?.cloudStorageUsedBytes ?: 0L
    val limitBytes = userProfile?.cloudStorageLimitBytes ?: DEFAULT_CLOUD_STORAGE_LIMIT_BYTES
    val remainingBytes = (limitBytes - usedBytes).coerceAtLeast(0L)
    val remainingGb = remainingBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)

    val isModelPage = remember(currentUrl, isAppViewer) {
        if (isAppViewer) false else detectModelPage(currentUrl)
    }

    val estimatedModelSizeGb = remember(currentUrl) {
        val hash = abs(currentUrl.hashCode() % 65)
        2.1 + (hash / 10.0)
    }
    val estimatedSizeBytes = remember(estimatedModelSizeGb) {
        (estimatedModelSizeGb * 1024.0 * 1024.0 * 1024.0).toLong()
    }
    val estimatedSizeLabel = remember(estimatedModelSizeGb) {
        String.format("%.1f GB", estimatedModelSizeGb)
    }

    var editableModelName by remember { mutableStateOf("") }
    var selectedModelType by remember { mutableStateOf("LLM") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = pageTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitleText = if (isAppViewer && sandboxBaseUrl.isNotBlank()) {
                            val statusTag = resolvedSpec?.status?.uppercase() ?: "LIVE"
                            val fileCount = resolvedSpec?.files?.size ?: 0
                            "$sandboxBaseUrl ($statusTag • $fileCount files)"
                        } else {
                            currentUrl
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("webview_close_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isAppViewer && resolvedSpec != null) {
                        IconButton(
                            onClick = { showConsole = !showConsole },
                            modifier = Modifier.testTag("webview_console_button")
                        ) {
                            Icon(
                                Icons.Default.Terminal,
                                contentDescription = "Toggle Dev Console",
                                tint = if (showConsole) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                        IconButton(
                            onClick = {
                                val slug = repoName.lowercase().replace(Regex("[^a-z0-9-]"), "-").ifBlank { "ai-webapp" }
                                exportZipLauncher.launch("$slug-hosting.zip")
                            },
                            modifier = Modifier.testTag("webview_export_zip_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Export Hosting ZIP Bundle")
                        }
                    } else {
                        IconButton(onClick = { webViewInstance?.goBack() }, modifier = Modifier.testTag("webview_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Browser Back")
                        }
                        IconButton(onClick = { webViewInstance?.goForward() }, modifier = Modifier.testTag("webview_forward_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Browser Forward")
                        }
                    }
                    IconButton(
                        onClick = {
                            if (isAppViewer && sandboxBaseUrl.isNotBlank() && resolvedSpec != null) {
                                reloadNonce++
                            } else {
                                webViewInstance?.reload()
                            }
                        },
                        modifier = Modifier.testTag("webview_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    if (!isAppViewer) {
                        IconButton(onClick = { webViewInstance?.loadUrl(initialUrl) }, modifier = Modifier.testTag("webview_home_button")) {
                            Icon(Icons.Default.Home, contentDescription = "Repo Home")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isAppViewer) {
                FloatingActionButton(
                    onClick = {
                        if (isModelPage) {
                            editableModelName = deriveModelName(pageTitle, currentUrl)
                            downloadedModelId = null
                            downloadError = null
                            isDownloading = false
                            downloadProgress = 0f
                            downloadPopTrigger = 0
                            showDownloadDialog = true
                        } else {
                            scope.launch {
                                snackbarHostState.showSnackbar("Navigate to a specific model page to enable Download (FAB turns red)")
                            }
                        }
                    },
                    modifier = Modifier.testTag("webview_download_fab"),
                    containerColor = if (isModelPage) Color(0xFFDC2626) else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isModelPage) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = CircleShape
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Download AI Model")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isAppViewer && resolvedSpec != null) {
                // Viewport bar for hosted app sandbox
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Model: ${resolvedSpec.modelName} • ${resolvedSpec.endpointFormat}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewport = PreviewViewport.MOBILE }) {
                                Icon(
                                    Icons.Default.Smartphone,
                                    contentDescription = "Mobile viewport",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (viewport == PreviewViewport.MOBILE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewport = PreviewViewport.TABLET }) {
                                Icon(
                                    Icons.Default.Tablet,
                                    contentDescription = "Tablet viewport",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (viewport == PreviewViewport.TABLET) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { viewport = PreviewViewport.DESKTOP }) {
                                Icon(
                                    Icons.Default.DesktopWindows,
                                    contentDescription = "Full width viewport",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (viewport == PreviewViewport.DESKTOP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                val frameModifier = when {
                    !isAppViewer || viewport == PreviewViewport.DESKTOP -> Modifier.fillMaxSize()
                    viewport == PreviewViewport.MOBILE -> Modifier
                        .widthIn(max = 390.dp)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    else -> Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                }

                Box(modifier = frameModifier) {
                    val targetSandboxUrl = if (isAppViewer && sandboxBaseUrl.isNotBlank() && resolvedSpec != null) {
                        "$sandboxBaseUrl/${resolvedSpec.entryPoint}?v=$reloadNonce"
                    } else {
                        ""
                    }

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    allowFileAccess = false
                                    allowContentAccess = true
                                    mediaPlaybackRequiresUserGesture = false
                                    loadsImagesAutomatically = true
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                    cacheMode = if (isAppViewer) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    userAgentString = if (isAppViewer) {
                                        "$userAgentString HostAIModelRuntime/1.0"
                                    } else {
                                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress
                                    }

                                    override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                                        if (msg != null && isAppViewer) {
                                            consoleLogs.add(
                                                ConsoleLogEntry(
                                                    level = msg.messageLevel().name,
                                                    message = msg.message().orEmpty(),
                                                    line = msg.lineNumber()
                                                )
                                            )
                                            if (consoleLogs.size > 150) consoleLogs.removeAt(0)
                                        }
                                        return isAppViewer
                                    }

                                    override fun onPermissionRequest(request: PermissionRequest?) {
                                        if (request != null) {
                                            pendingPermissionRequest = request
                                        }
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: android.webkit.RenderProcessGoneDetail?
                                    ): Boolean {
                                        return true
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        progress = 100
                                        if (url != null && !url.startsWith("data:") && !url.startsWith("about:")) {
                                            currentUrl = url
                                        }
                                        if (!isAppViewer && !view?.title.isNullOrBlank()) {
                                            pageTitle = view?.title ?: repoName
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (isAppViewer && request?.isForMainFrame == true) {
                                            sandboxError = error?.description?.toString() ?: "Sandbox load error"
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val url = request?.url?.toString() ?: return false
                                        currentUrl = url
                                        if (isAppViewer) {
                                            if (url.startsWith("http://127.0.0.1")) {
                                                return false
                                            }
                                            if (url.contains("hostaimodel.app", ignoreCase = true) && sandboxBaseUrl.isNotBlank() && resolvedSpec != null) {
                                                view?.loadUrl("$sandboxBaseUrl/${resolvedSpec.entryPoint}?v=$reloadNonce")
                                                return true
                                            }
                                            if (url.startsWith("http://") || url.startsWith("https://")) {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                }
                                                return true
                                            }
                                        }
                                        return false
                                    }
                                }

                                if (isAppViewer && targetSandboxUrl.isNotBlank()) {
                                    sandboxError = null
                                    loadUrl(targetSandboxUrl)
                                } else if (!isAppViewer) {
                                    loadUrl(initialUrl)
                                }
                                webViewInstance = this
                            }
                        },
                        update = { wv ->
                            if (isAppViewer && targetSandboxUrl.isNotBlank()) {
                                val loadedTag = wv.tag as? String
                                if (loadedTag != targetSandboxUrl) {
                                    wv.tag = targetSandboxUrl
                                    sandboxError = null
                                    wv.loadUrl(targetSandboxUrl)
                                }
                            }
                        }
                    )

                    if (sandboxError != null && isAppViewer) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "Runtime error: $sandboxError",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .align(Alignment.TopCenter),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (isAppViewer && showConsole) {
                Surface(
                    color = Color(0xFF0B1120),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Dev Console (${consoleLogs.size})",
                                color = Color(0xFF94A3B8),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                            TextButton(
                                onClick = { consoleLogs.clear() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Clear", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                            }
                        }
                        if (consoleLogs.isEmpty()) {
                            Text(
                                text = "No console messages logged yet.",
                                color = Color(0xFF64748B),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(consoleLogs) { entry ->
                                    val color = when (entry.level) {
                                        "ERROR" -> Color(0xFFF87171)
                                        "WARNING" -> Color(0xFFFBBF24)
                                        else -> Color(0xFFE2E8F0)
                                    }
                                    Text(
                                        text = "[${entry.level}:${entry.line}] ${entry.message}",
                                        color = color,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingPermissionRequest != null) {
        val req = pendingPermissionRequest!!
        AlertDialog(
            onDismissRequest = {
                req.deny()
                pendingPermissionRequest = null
            },
            title = { Text("Web App Permission Request") },
            text = { Text("This web app is requesting access to: ${req.resources.joinToString(", ")}. Allow access?") },
            confirmButton = {
                Button(onClick = {
                    req.grant(req.resources)
                    pendingPermissionRequest = null
                }) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    req.deny()
                    pendingPermissionRequest = null
                }) {
                    Text("Deny")
                }
            }
        )
    }

    if (showDownloadDialog) {
        val hasEnoughSpace = remainingBytes >= estimatedSizeBytes
        AlertDialog(
            onDismissRequest = { if (!isDownloading) showDownloadDialog = false },
            title = { Text("Download AI Model to Cloud") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editableModelName,
                        onValueChange = { editableModelName = it },
                        label = { Text("Model Name") },
                        singleLine = true,
                        enabled = !isDownloading && downloadedModelId == null,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("LLM", "Image", "Audio", "Vision").forEach { typeOption ->
                            FilterChip(
                                selected = selectedModelType == typeOption,
                                onClick = { if (!isDownloading && downloadedModelId == null) selectedModelType = typeOption },
                                label = { Text(typeOption, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Estimated Size: $estimatedSizeLabel", fontWeight = FontWeight.Bold)
                            Text(
                                text = String.format("Cloud Storage Free: %.1f GB / 2,000 GB", remainingGb),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasEnoughSpace) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (!hasEnoughSpace) {
                        Text(
                            text = "Not enough cloud storage remaining! Delete an unused model in My AI Model first.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if (isDownloading) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BrainLoader(
                                text = "Transferring weights (${(downloadProgress * 100).toInt()}%)...",
                                size = 56.dp,
                                pulseSpeed = BrainPulseSpeed.NORMAL
                            )
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (downloadError != null) {
                        Text(downloadError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    if (downloadedModelId != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BrainLogo(
                                size = 44.dp,
                                animated = false,
                                variant = BrainLogoVariant.ICON,
                                popTrigger = downloadPopTrigger,
                                contentDescription = "Download complete"
                            )
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF22C55E))
                            Text(
                                text = "Stored in your 2,000 GB cloud storage!",
                                color = Color(0xFF22C55E),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (downloadedModelId != null) {
                    Button(onClick = {
                        val modelId = downloadedModelId!!
                        showDownloadDialog = false
                        onNavigateHost(modelId)
                    }) {
                        Text("Host AI Model")
                    }
                } else {
                    Button(
                        enabled = hasEnoughSpace && !isDownloading && editableModelName.isNotBlank(),
                        onClick = {
                            isDownloading = true
                            downloadError = null
                            scope.launch {
                                for (step in 1..8) {
                                    delay(90)
                                    downloadProgress = step / 10f
                                }
                                viewModel.downloadModel(
                                    name = editableModelName.trim(),
                                    size = estimatedSizeLabel,
                                    sizeBytes = estimatedSizeBytes,
                                    source = repoName,
                                    sourceUrl = currentUrl,
                                    type = selectedModelType,
                                    description = "Downloaded from $repoName ($currentUrl)"
                                ) { result ->
                                    isDownloading = false
                                    downloadProgress = 1f
                                    result.onSuccess { saved ->
                                        downloadedModelId = saved.modelId
                                        downloadPopTrigger++
                                    }
                                    result.onFailure { err ->
                                        downloadError = err.localizedMessage ?: "Download failed"
                                    }
                                }
                            }
                        }
                    ) {
                        Text(if (isDownloading) "Downloading..." else "Download Model")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDownloading,
                    onClick = { showDownloadDialog = false }
                ) {
                    Text(if (downloadedModelId != null) "Done" else "Cancel")
                }
            }
        )
    }
}

private fun detectModelPage(url: String): Boolean {
    val uri = Uri.parse(url)
    val host = uri.host?.lowercase() ?: ""
    val path = uri.path?.lowercase() ?: ""
    val segments = uri.pathSegments.filter { it.isNotBlank() }

    return when {
        host.contains("huggingface.co") && segments.size >= 2 &&
            segments.first().lowercase() !in listOf("models", "datasets", "spaces", "docs", "pricing") -> true
        host.contains("huggingface.co") && path.startsWith("/spaces/") && segments.size >= 3 -> true
        host.contains("modelscope.cn") && path.contains("/models/") && segments.size >= 2 -> true
        host.contains("tfhub.dev") && segments.size >= 3 -> true
        host.contains("pytorch.org") && path.contains("/hub/") && segments.size >= 2 -> true
        host.contains("platform.openai.com") && path.contains("/models") -> true
        host.contains("github.com") && segments.size >= 2 &&
            segments.first().lowercase() !in listOf("topics", "explore", "marketplace", "pricing") -> true
        host.contains("kaggle.com") && path.contains("/models/") && segments.size >= 3 -> true
        host.contains("replicate.com") && segments.size >= 2 &&
            segments.first().lowercase() !in listOf("explore", "docs", "pricing") -> true
        host.contains("civitai.com") && path.contains("/models/") -> true
        host.contains("ollama.com") && path.startsWith("/library/") && segments.size >= 2 -> true
        host.contains("llamahub.ai") && segments.size >= 2 -> true
        else -> false
    }
}

private fun deriveModelName(pageTitle: String, url: String): String {
    val segments = Uri.parse(url).pathSegments.filter { it.isNotBlank() }
    val fromTitle = pageTitle.substringBefore("·").substringBefore("- Hugging Face").trim()
    return when {
        fromTitle.isNotBlank() && !fromTitle.equals("Model Repo", ignoreCase = true) -> fromTitle.take(80)
        segments.size >= 2 -> "${segments[segments.size - 2]}/${segments.last()}".take(80)
        segments.isNotEmpty() -> segments.last().take(80)
        else -> "Custom AI Model"
    }
}
