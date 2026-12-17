package com.example.hostaimodel.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tablet
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.hostaimodel.data.SkillItem
import com.example.hostaimodel.data.WebAppBundle
import com.example.hostaimodel.data.WebAppFile
import com.example.hostaimodel.data.WebAppVersion
import com.example.hostaimodel.preview.LocalPreviewServer
import com.example.hostaimodel.ui.components.BrainLoader
import com.example.hostaimodel.ui.components.BrainLogo
import com.example.hostaimodel.ui.components.BrainLogoVariant
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.example.hostaimodel.viewmodel.HostAiViewModel
import com.example.hostaimodel.viewmodel.WebAppBuildState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class BuilderChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val isAi: Boolean,
    val text: String,
    val changedFiles: List<String> = emptyList(),
    val isError: Boolean = false
)

data class ConsoleLogEntry(
    val level: String,
    val message: String,
    val line: Int
)

enum class PreviewViewport { MOBILE, TABLET, DESKTOP }

private enum class StudioWorkspaceTab { PREVIEW, CODE }

// Lovable Studio Obsidian Dark Theme Tokens
private val StudioBg = Color(0xFF0B0D12)
private val StudioSurface = Color(0xFF131722)
private val StudioSurfaceElevated = Color(0xFF1A1F2E)
private val StudioBorder = Color(0xFF262D40)
private val StudioAccent = Color(0xFF6366F1)
private val StudioAccentViolet = Color(0xFF8B5CF6)
private val StudioTextPrimary = Color(0xFFF8FAFC)
private val StudioTextMuted = Color(0xFF94A3B8)
private val StudioLiveGreen = Color(0xFF22C55E)

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LovableStep5WebApp(
    projectId: String,
    appName: String,
    modelName: String,
    modelType: String,
    description: String,
    endpointFormat: String,
    temperature: Double,
    maxTokens: Int,
    skills: List<SkillItem>,
    files: List<WebAppFile>,
    entryPoint: String,
    currentVersion: Int,
    versionHistory: List<WebAppVersion>,
    chatMessages: List<BuilderChatMessage>,
    prompt: String,
    buildState: WebAppBuildState,
    viewModel: HostAiViewModel,
    onPromptChange: (String) -> Unit,
    onSendBuildOrModify: (prompt: String, isInitialBuild: Boolean) -> Unit,
    onFilesEditedManually: (updatedFiles: List<WebAppFile>, newEntryPoint: String, summary: String) -> Unit,
    onRollbackVersion: (WebAppVersion) -> Unit,
    onNavigateBackStep: () -> Unit = {},
    onOpenPublishStep: () -> Unit = {},
    onQuickDeployLive: () -> Unit = {},
    onExportZip: () -> Unit = {},
    onExportHtml: () -> Unit = {},
    subdomainSlug: String = "my-ai-app",
    isDeploying: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var workspaceTab by remember { mutableStateOf(StudioWorkspaceTab.PREVIEW) }
    var viewport by remember { mutableStateOf(PreviewViewport.DESKTOP) }
    var showConsole by remember { mutableStateOf(false) }
    var showVersionMenu by remember { mutableStateOf(false) }
    var showPublishSheet by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(1) }
    var toastText by remember { mutableStateOf<String?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var attachedFileNotice by remember { mutableStateOf<String?>(null) }
    val consoleLogs = remember { mutableStateListOf<ConsoleLogEntry>() }

    // Page 0 (Left) = Web Preview / Code, Page 1 (Right) = Full-Screen Chat
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 2 })

    // File editor state
    var selectedFilePath by remember(files) {
        mutableStateOf(
            if (files.any { it.path == selectedFilePathSafe(files, entryPoint) }) {
                selectedFilePathSafe(files, entryPoint)
            } else {
                files.firstOrNull()?.path ?: entryPoint
            }
        )
    }
    var editorBuffer by remember(selectedFilePath, files) {
        mutableStateOf(files.find { it.path == selectedFilePath }?.content.orEmpty())
    }
    val hasUnsavedEditorChanges = remember(editorBuffer, selectedFilePath, files) {
        val original = files.find { it.path == selectedFilePath }?.content.orEmpty()
        editorBuffer != original
    }

    var showNewFileDialog by remember { mutableStateOf(false) }
    var newFileName by remember { mutableStateOf("") }
    var renameTargetPath by remember { mutableStateOf<String?>(null) }
    var renameValue by remember { mutableStateOf("") }

    // Latest model settings for LocalPreviewServer
    val latestModelName by rememberUpdatedState(modelName)
    val latestModelType by rememberUpdatedState(modelType)
    val latestDesc by rememberUpdatedState(description)
    val latestEndpoint by rememberUpdatedState(endpointFormat)
    val latestTemp by rememberUpdatedState(temperature)
    val latestMaxTokens by rememberUpdatedState(maxTokens)
    val latestSkills by rememberUpdatedState(skills)
    val apiKeys by viewModel.apiKeys.collectAsState()
    val latestApiKeys by rememberUpdatedState(apiKeys)

    val server = remember(projectId) {
        LocalPreviewServer(
            context = context,
            projectId = projectId.ifBlank { "wizard_sandbox" },
            requireApiKey = true,
            isApiKeyValid = { authHeader ->
                val token = authHeader?.trim()?.removePrefix("Bearer ")?.removePrefix("bearer ")?.trim().orEmpty()
                if (projectId.isBlank()) true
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
            }
        ) { reqPrompt, ep, _, mediaBytes, mediaMimeType ->
            viewModel.inferForLocalWebApp(
                modelName = latestModelName,
                modelType = latestModelType,
                description = latestDesc,
                endpointFormat = ep.ifBlank { latestEndpoint },
                temperature = latestTemp,
                maxTokens = latestMaxTokens,
                skills = latestSkills,
                prompt = reqPrompt,
                mediaBytes = mediaBytes,
                mediaMimeType = mediaMimeType
            )
        }
    }

    var serverBaseUrl by remember { mutableStateOf("") }
    DisposableEffect(server) {
        server.start()
        serverBaseUrl = server.baseUrl
        onDispose { server.stop() }
    }

    LaunchedEffect(files, entryPoint, currentVersion) {
        server.updateFiles(files, entryPoint)
        reloadNonce++
        if (currentVersion > 1) {
            toastText = "Preview updated (v$currentVersion)"
        }
    }

    LaunchedEffect(toastText) {
        if (toastText != null) {
            delay(2500)
            toastText = null
        }
    }

    // File Manager Picker for importing source files or attaching reference files to Chat
    var pickForCodeEditor by remember { mutableStateOf(false) }
    val studioFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            try {
                val fileName = resolveDisplayFileName(context, uri) ?: "uploaded_file.txt"
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (content.isBlank()) {
                    toastText = "Selected file is empty or binary ($fileName)."
                    return@rememberLauncherForActivityResult
                }
                val cleanPath = WebAppBundle.sanitizeRelativePath(fileName).ifBlank { "imported.txt" }
                if (pickForCodeEditor) {
                    val existing = files.any { it.path.equals(cleanPath, ignoreCase = true) }
                    val updated = if (existing) {
                        files.map { if (it.path.equals(cleanPath, ignoreCase = true)) it.copy(content = content.take(150000)) else it }
                    } else {
                        files + WebAppFile(cleanPath, content.take(150000))
                    }
                    selectedFilePath = cleanPath
                    onFilesEditedManually(updated, entryPoint, "Imported $cleanPath from file manager")
                    toastText = "Imported $cleanPath into workspace"
                } else {
                    val excerpt = content.take(3500)
                    val appended = buildString {
                        if (prompt.isNotBlank()) {
                            append(prompt.trim())
                            append("\n\n")
                        }
                        append("Reference uploaded file [$cleanPath]:\n$excerpt")
                    }
                    onPromptChange(appended)
                    attachedFileNotice = "Attached $cleanPath (${content.length} chars)"
                    toastText = "Loaded $cleanPath into chat prompt"
                }
            } catch (e: Exception) {
                toastText = "Could not read file: ${e.localizedMessage}"
            }
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val isGenerating = buildState is WebAppBuildState.Generating

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .imePadding()
    ) {
        // Lovable Studio Top Navigation Bar
        Surface(
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Back + [ Preview | Chat | Code ] Segmented Switcher
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onNavigateBackStep,
                        modifier = Modifier.testTag("step5_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Previous step",
                            tint = StudioTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    BoxWithConstraints(modifier = Modifier.weight(1f, fill = false)) {
                        val isWide = maxWidth >= 520.dp
                        val inPreview = if (isWide) workspaceTab == StudioWorkspaceTab.PREVIEW else pagerState.currentPage == 0 && workspaceTab == StudioWorkspaceTab.PREVIEW
                        val inChat = if (isWide) true else pagerState.currentPage == 1
                        val inCode = if (isWide) workspaceTab == StudioWorkspaceTab.CODE else pagerState.currentPage == 0 && workspaceTab == StudioWorkspaceTab.CODE

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = StudioBg,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                // PREVIEW TO THE LEFT
                                StudioTabPill(
                                    label = "Preview",
                                    selected = inPreview,
                                    onClick = {
                                        workspaceTab = StudioWorkspaceTab.PREVIEW
                                        scope.launch { pagerState.animateScrollToPage(0) }
                                    },
                                    modifier = Modifier.testTag("step5_preview_tab")
                                )
                                if (!isWide) {
                                    // CHAT FULL SCREEN (CENTER/RIGHT)
                                    StudioTabPill(
                                        label = "Chat",
                                        selected = inChat,
                                        onClick = {
                                            scope.launch { pagerState.animateScrollToPage(1) }
                                        },
                                        modifier = Modifier.testTag("step5_chat_tab")
                                    )
                                }
                                StudioTabPill(
                                    label = "Code",
                                    selected = inCode,
                                    onClick = {
                                        workspaceTab = StudioWorkspaceTab.CODE
                                        scope.launch { pagerState.animateScrollToPage(0) }
                                    },
                                    modifier = Modifier.testTag("step5_code_tab")
                                )
                            }
                        }
                    }
                }

                // Right: Version History + Publish Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioSurfaceElevated,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { showVersionMenu = true }
                                .testTag("step5_version_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.History, contentDescription = "Versions", tint = StudioTextMuted, modifier = Modifier.size(14.dp))
                                Text("v$currentVersion", color = StudioTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        DropdownMenu(
                            expanded = showVersionMenu,
                            onDismissRequest = { showVersionMenu = false }
                        ) {
                            if (versionHistory.isEmpty()) {
                                DropdownMenuItem(text = { Text("No prior versions") }, onClick = { showVersionMenu = false })
                            } else {
                                versionHistory.reversed().forEach { ver ->
                                    DropdownMenuItem(
                                        text = {
                                            Text("v${ver.version} (${ver.modifiedBy}) - ${ver.summary.take(36)}")
                                        },
                                        onClick = {
                                            showVersionMenu = false
                                            onRollbackVersion(ver)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { showPublishSheet = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioAccent,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("step5_publish_button")
                    ) {
                        Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Publish", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (toastText != null) {
            Surface(
                color = StudioLiveGreen.copy(alpha = 0.16f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StudioLiveGreen, modifier = Modifier.size(15.dp))
                    Text(
                        text = toastText!!,
                        color = StudioLiveGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Responsive Workspace:
        // Wide (>= 680dp): Web Preview / Code on the LEFT + Chat on the RIGHT
        // Mobile (< 680dp): HorizontalPager with Page 0 = Web Preview / Code (LEFT) and Page 1 = Full-Screen Chat (RIGHT)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWideScreen = maxWidth >= 680.dp
            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1.35f).fillMaxHeight()) {
                        WorkspacePane(
                            editorMode = workspaceTab == StudioWorkspaceTab.CODE,
                            serverBaseUrl = serverBaseUrl,
                            entryPoint = entryPoint,
                            reloadNonce = reloadNonce,
                            viewport = viewport,
                            showConsole = showConsole,
                            consoleLogs = consoleLogs,
                            previewError = previewError,
                            isGenerating = isGenerating,
                            buildState = buildState,
                            files = files,
                            selectedFilePath = selectedFilePath,
                            editorBuffer = editorBuffer,
                            hasUnsavedEditorChanges = hasUnsavedEditorChanges,
                            onViewportChange = { viewport = it },
                            onToggleConsole = { showConsole = !showConsole },
                            onClearConsole = { consoleLogs.clear() },
                            onReload = {
                                previewError = null
                                reloadNonce++
                                webViewRef?.reload()
                            },
                            onWebViewCreated = { webViewRef = it },
                            onConsoleLog = { consoleLogs.add(it) },
                            onPreviewError = { previewError = it },
                            onSelectFile = { path -> selectedFilePath = path },
                            onEditorChange = { editorBuffer = it },
                            onSaveManualEdit = {
                                val updated = files.map { f ->
                                    if (f.path == selectedFilePath) f.copy(content = editorBuffer) else f
                                }
                                onFilesEditedManually(updated, entryPoint, "Edited $selectedFilePath manually")
                                toastText = "Saved $selectedFilePath & reloaded preview"
                            },
                            onRequestNewFile = {
                                newFileName = "utils.js"
                                showNewFileDialog = true
                            },
                            onImportFile = {
                                pickForCodeEditor = true
                                studioFilePicker.launch(arrayOf("*/*"))
                            },
                            onRequestRenameFile = { path ->
                                renameTargetPath = path
                                renameValue = path
                            },
                            onDeleteFile = { path ->
                                if (files.size > 1) {
                                    val remaining = files.filterNot { it.path == path }
                                    val nextEntry = if (path == entryPoint) {
                                        remaining.firstOrNull { it.path.endsWith(".html") }?.path ?: remaining.first().path
                                    } else entryPoint
                                    selectedFilePath = remaining.first().path
                                    onFilesEditedManually(remaining, nextEntry, "Deleted $path")
                                }
                            },
                            onSwitchToChat = null
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(StudioBorder)
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        LovableFullScreenChatPanel(
                            appName = appName,
                            modelName = modelName,
                            modelType = modelType,
                            chatMessages = chatMessages,
                            prompt = prompt,
                            attachedFileNotice = attachedFileNotice,
                            buildState = buildState,
                            onPromptChange = onPromptChange,
                            onSend = { msg ->
                                attachedFileNotice = null
                                onSendBuildOrModify(msg, false)
                            },
                            onBuildFullApp = {
                                attachedFileNotice = null
                                onSendBuildOrModify(
                                    prompt.ifBlank { "Build a bespoke Lovable-grade web app for $appName using $modelName ($modelType)." },
                                    true
                                )
                            },
                            onAttachFile = {
                                pickForCodeEditor = false
                                studioFilePicker.launch(arrayOf("*/*"))
                            },
                            onClearAttachedNotice = { attachedFileNotice = null },
                            onRetry = {
                                val lastUser = chatMessages.lastOrNull { !it.isAi }?.text.orEmpty()
                                onSendBuildOrModify(lastUser.ifBlank { prompt }, lastUser.isBlank())
                            },
                            onOpenFileInCode = { path ->
                                if (files.any { it.path == path }) {
                                    selectedFilePath = path
                                    workspaceTab = StudioWorkspaceTab.CODE
                                }
                            },
                            onOpenPreview = null
                        )
                    }
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1
                ) { page ->
                    if (page == 0) {
                        // PAGE 0 (LEFT): Full-Screen Live Web Preview or Code Editor
                        WorkspacePane(
                            editorMode = workspaceTab == StudioWorkspaceTab.CODE,
                            serverBaseUrl = serverBaseUrl,
                            entryPoint = entryPoint,
                            reloadNonce = reloadNonce,
                            viewport = viewport,
                            showConsole = showConsole,
                            consoleLogs = consoleLogs,
                            previewError = previewError,
                            isGenerating = isGenerating,
                            buildState = buildState,
                            files = files,
                            selectedFilePath = selectedFilePath,
                            editorBuffer = editorBuffer,
                            hasUnsavedEditorChanges = hasUnsavedEditorChanges,
                            onViewportChange = { viewport = it },
                            onToggleConsole = { showConsole = !showConsole },
                            onClearConsole = { consoleLogs.clear() },
                            onReload = {
                                previewError = null
                                reloadNonce++
                                webViewRef?.reload()
                            },
                            onWebViewCreated = { webViewRef = it },
                            onConsoleLog = { consoleLogs.add(it) },
                            onPreviewError = { previewError = it },
                            onSelectFile = { path -> selectedFilePath = path },
                            onEditorChange = { editorBuffer = it },
                            onSaveManualEdit = {
                                val updated = files.map { f ->
                                    if (f.path == selectedFilePath) f.copy(content = editorBuffer) else f
                                }
                                onFilesEditedManually(updated, entryPoint, "Edited $selectedFilePath manually")
                                toastText = "Saved $selectedFilePath & reloaded preview"
                            },
                            onRequestNewFile = {
                                newFileName = "component.js"
                                showNewFileDialog = true
                            },
                            onImportFile = {
                                pickForCodeEditor = true
                                studioFilePicker.launch(arrayOf("*/*"))
                            },
                            onRequestRenameFile = { path ->
                                renameTargetPath = path
                                renameValue = path
                            },
                            onDeleteFile = { path ->
                                if (files.size > 1) {
                                    val remaining = files.filterNot { it.path == path }
                                    val nextEntry = if (path == entryPoint) {
                                        remaining.firstOrNull { it.path.endsWith(".html") }?.path ?: remaining.first().path
                                    } else entryPoint
                                    selectedFilePath = remaining.first().path
                                    onFilesEditedManually(remaining, nextEntry, "Deleted $path")
                                }
                            },
                            onSwitchToChat = {
                                scope.launch { pagerState.animateScrollToPage(1) }
                            }
                        )
                    } else {
                        // PAGE 1 (RIGHT / FULL SCREEN): Lovable Full-Screen AI Chat
                        LovableFullScreenChatPanel(
                            appName = appName,
                            modelName = modelName,
                            modelType = modelType,
                            chatMessages = chatMessages,
                            prompt = prompt,
                            attachedFileNotice = attachedFileNotice,
                            buildState = buildState,
                            onPromptChange = onPromptChange,
                            onSend = { msg ->
                                attachedFileNotice = null
                                onSendBuildOrModify(msg, false)
                            },
                            onBuildFullApp = {
                                attachedFileNotice = null
                                onSendBuildOrModify(
                                    prompt.ifBlank { "Build a bespoke Lovable-grade web app for $appName using $modelName ($modelType)." },
                                    true
                                )
                            },
                            onAttachFile = {
                                pickForCodeEditor = false
                                studioFilePicker.launch(arrayOf("*/*"))
                            },
                            onClearAttachedNotice = { attachedFileNotice = null },
                            onRetry = {
                                val lastUser = chatMessages.lastOrNull { !it.isAi }?.text.orEmpty()
                                onSendBuildOrModify(lastUser.ifBlank { prompt }, lastUser.isBlank())
                            },
                            onOpenFileInCode = { path ->
                                if (files.any { it.path == path }) {
                                    selectedFilePath = path
                                    workspaceTab = StudioWorkspaceTab.CODE
                                    scope.launch { pagerState.animateScrollToPage(0) }
                                }
                            },
                            onOpenPreview = {
                                workspaceTab = StudioWorkspaceTab.PREVIEW
                                scope.launch { pagerState.animateScrollToPage(0) }
                            }
                        )
                    }
                }
            }
        }
    }

    // Lovable-style Hosting & Publish Sheet
    if (showPublishSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPublishSheet = false },
            containerColor = StudioSurface,
            contentColor = StudioTextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Host & Publish Web App", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = StudioTextPrimary)
                        Text("v$currentVersion • ${files.size} files • $modelName", fontSize = 12.sp, color = StudioTextMuted)
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = StudioLiveGreen.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Sandbox Ready",
                            color = StudioLiveGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioBg,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Full-Stack Hosting Runtime", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = StudioTextPrimary)
                        Text("• Inference API: POST $endpointFormat (Gemini 4 Hydrogen + API Key auth)", fontSize = 12.sp, color = StudioTextMuted)
                        Text("• App Database: GET/POST /api/kv/<key> (persistent per-app store)", fontSize = 12.sp, color = StudioTextMuted)
                        Text("• Live Dev Sandbox: ${serverBaseUrl.ifBlank { "Starting..." }}/$entryPoint", fontSize = 12.sp, color = StudioAccent)
                        Text("• Cloud Slug: https://$subdomainSlug.hostaimodel.app", fontSize = 12.sp, color = StudioTextMuted)
                    }
                }

                Button(
                    enabled = !isDeploying,
                    onClick = {
                        showPublishSheet = false
                        onQuickDeployLive()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccent, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isDeploying) "Deploying..." else "Publish Live to Host AI & Feed", fontWeight = FontWeight.Bold)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (serverBaseUrl.isNotBlank()) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$serverBaseUrl/$entryPoint")))
                                }
                            }
                        },
                        border = BorderStroke(1.dp, StudioBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTextPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Browser", fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            showPublishSheet = false
                            onOpenPublishStep()
                        },
                        border = BorderStroke(1.dp, StudioBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTextPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Domain Setup", fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = StudioBorder)
                Text("Export for External Hosting (Firebase Hosting, Vercel, Netlify)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StudioTextMuted)

                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            showPublishSheet = false
                            onExportZip()
                        },
                        border = BorderStroke(1.dp, StudioBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTextPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export .zip", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            showPublishSheet = false
                            onExportHtml()
                        },
                        border = BorderStroke(1.dp, StudioBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioTextPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export .html", fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create New File") },
            text = {
                OutlinedTextField(
                    value = newFileName,
                    onValueChange = { newFileName = it },
                    label = { Text("Relative path (e.g. api.js)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = WebAppBundle.sanitizeRelativePath(newFileName).isNotBlank(),
                    onClick = {
                        val clean = WebAppBundle.sanitizeRelativePath(newFileName)
                        if (files.none { it.path.equals(clean, ignoreCase = true) }) {
                            val newList = files + WebAppFile(clean, "// $clean\n")
                            selectedFilePath = clean
                            onFilesEditedManually(newList, entryPoint, "Created $clean")
                        }
                        showNewFileDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") } }
        )
    }

    if (renameTargetPath != null) {
        val oldPath = renameTargetPath!!
        AlertDialog(
            onDismissRequest = { renameTargetPath = null },
            title = { Text("Rename $oldPath") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    label = { Text("New path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = WebAppBundle.sanitizeRelativePath(renameValue).isNotBlank(),
                    onClick = {
                        val clean = WebAppBundle.sanitizeRelativePath(renameValue)
                        val updated = files.map { if (it.path == oldPath) it.copy(path = clean) else it }
                        val nextEntry = if (entryPoint == oldPath) clean else entryPoint
                        selectedFilePath = clean
                        onFilesEditedManually(updated, nextEntry, "Renamed $oldPath to $clean")
                        renameTargetPath = null
                    }
                ) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTargetPath = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun StudioTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) StudioAccent else Color.Transparent,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else StudioTextMuted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

private fun selectedFilePathSafe(files: List<WebAppFile>, entryPoint: String): String {
    return files.find { it.path == entryPoint }?.path ?: files.firstOrNull()?.path ?: "index.html"
}

private fun resolveDisplayFileName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIndex >= 0 && cursor.moveToFirst()) {
            val name = cursor.getString(nameIndex)
            if (!name.isNullOrBlank()) return name
        }
    }
    return uri.lastPathSegment?.substringAfterLast("/")?.takeIf { it.isNotBlank() }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WorkspacePane(
    editorMode: Boolean,
    serverBaseUrl: String,
    entryPoint: String,
    reloadNonce: Int,
    viewport: PreviewViewport,
    showConsole: Boolean,
    consoleLogs: List<ConsoleLogEntry>,
    previewError: String?,
    isGenerating: Boolean,
    buildState: WebAppBuildState,
    files: List<WebAppFile>,
    selectedFilePath: String,
    editorBuffer: String,
    hasUnsavedEditorChanges: Boolean,
    onViewportChange: (PreviewViewport) -> Unit,
    onToggleConsole: () -> Unit,
    onClearConsole: () -> Unit,
    onReload: () -> Unit,
    onWebViewCreated: (WebView) -> Unit,
    onConsoleLog: (ConsoleLogEntry) -> Unit,
    onPreviewError: (String) -> Unit,
    onSelectFile: (String) -> Unit,
    onEditorChange: (String) -> Unit,
    onSaveManualEdit: () -> Unit,
    onRequestNewFile: () -> Unit,
    onImportFile: () -> Unit,
    onRequestRenameFile: (String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onSwitchToChat: (() -> Unit)?
) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    val errorCount = consoleLogs.count { it.level == "ERROR" }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
    ) {
        if (!editorMode) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Sleek Lovable Browser Address Bar
                Surface(
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(onClick = { webView?.goBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Preview Back", tint = StudioTextMuted, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onReload) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload Preview", tint = StudioTextMuted, modifier = Modifier.size(18.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = StudioBg,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(StudioLiveGreen)
                                )
                                Text(
                                    text = if (serverBaseUrl.isNotBlank()) "$serverBaseUrl/$entryPoint" else "preview://sandbox",
                                    color = StudioTextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = {
                            val next = when (viewport) {
                                PreviewViewport.DESKTOP -> PreviewViewport.MOBILE
                                PreviewViewport.MOBILE -> PreviewViewport.TABLET
                                PreviewViewport.TABLET -> PreviewViewport.DESKTOP
                            }
                            onViewportChange(next)
                        }) {
                            Icon(
                                imageVector = when (viewport) {
                                    PreviewViewport.MOBILE -> Icons.Default.Smartphone
                                    PreviewViewport.TABLET -> Icons.Default.Tablet
                                    PreviewViewport.DESKTOP -> Icons.Default.DesktopWindows
                                },
                                contentDescription = "Toggle Viewport Width",
                                tint = StudioTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onToggleConsole) {
                            BadgedBox(
                                badge = {
                                    if (errorCount > 0) {
                                        Badge { Text(errorCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Default.Terminal,
                                    contentDescription = "Toggle Dev Console",
                                    tint = if (showConsole) StudioAccent else StudioTextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (onSwitchToChat != null) {
                            TextButton(
                                onClick = onSwitchToChat,
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text("Chat", color = StudioAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Open Full-Screen Chat", tint = StudioAccent, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Viewport-Constrained Live WebView
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF06080C)),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val widthMod = when (viewport) {
                        PreviewViewport.MOBILE -> Modifier
                            .widthIn(max = 390.dp)
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                        PreviewViewport.TABLET -> Modifier
                            .widthIn(max = 700.dp)
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                        PreviewViewport.DESKTOP -> Modifier.fillMaxSize()
                    }
                    if (serverBaseUrl.isNotBlank()) {
                        val targetUrl = "$serverBaseUrl/$entryPoint?v=$reloadNonce"
                        AndroidView(
                            modifier = widthMod,
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.databaseEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = true
                                    settings.mediaPlaybackRequiresUserGesture = false
                                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    settings.userAgentString = "${settings.userAgentString} HostAIModelPreview/1.0"

                                    webChromeClient = object : WebChromeClient() {
                                        override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                                            if (msg != null) {
                                                onConsoleLog(
                                                    ConsoleLogEntry(
                                                        level = msg.messageLevel().name,
                                                        message = msg.message(),
                                                        line = msg.lineNumber()
                                                    )
                                                )
                                            }
                                            return true
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: android.webkit.RenderProcessGoneDetail?
                                        ): Boolean {
                                            return true
                                        }

                                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                            val u = request?.url?.toString() ?: return false
                                            if (u.startsWith("http://127.0.0.1")) return false
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                                            } catch (_: Exception) {
                                            }
                                            return true
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                onPreviewError(error?.description?.toString() ?: "Preview failed to load")
                                            }
                                        }
                                    }
                                    tag = targetUrl
                                    loadUrl(targetUrl)
                                    webView = this
                                    onWebViewCreated(this)
                                }
                            },
                            update = { view ->
                                if (view.tag != targetUrl) {
                                    view.tag = targetUrl
                                    view.loadUrl(targetUrl)
                                }
                            }
                        )
                    }

                    if (previewError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.align(Alignment.Center).padding(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Preview Error: $previewError", color = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(onClick = onReload) { Text("Reload preview") }
                            }
                        }
                    }
                }

                // Collapsible Dev & Server Console
                if (showConsole) {
                    Surface(
                        color = Color(0xFF0A0F1A),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth().height(150.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Console & Server Logs (${consoleLogs.size})", color = StudioTextMuted, style = MaterialTheme.typography.labelSmall)
                                TextButton(onClick = onClearConsole, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                    Text("Clear", color = StudioAccent, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            LazyColumn(modifier = Modifier.weight(1f)) {
                                items(consoleLogs) { entry ->
                                    val col = when (entry.level) {
                                        "ERROR" -> Color(0xFFF87171)
                                        "WARNING" -> Color(0xFFFBBF24)
                                        "API" -> Color(0xFF34D399)
                                        else -> Color(0xFFCBD5E1)
                                    }
                                    Text(
                                        text = "[${entry.level}] ${entry.message}",
                                        color = col,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Virtual File System Tree + Code Editor
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = StudioSurface, border = BorderStroke(1.dp, StudioBorder)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        files.forEach { file ->
                            val isSelected = file.path == selectedFilePath
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectFile(file.path) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioAccent,
                                    selectedLabelColor = Color.White,
                                    containerColor = StudioSurfaceElevated,
                                    labelColor = StudioTextMuted
                                ),
                                label = {
                                    Text(
                                        text = if (isSelected && hasUnsavedEditorChanges) "${file.path}*" else file.path,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                        IconButton(onClick = onRequestNewFile) {
                            Icon(Icons.Default.Add, contentDescription = "Add File", tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onImportFile) {
                            Icon(Icons.Default.UploadFile, contentDescription = "Import File from Device", tint = StudioAccent, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onRequestRenameFile(selectedFilePath) }) {
                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename File", tint = StudioTextMuted, modifier = Modifier.size(18.dp))
                        }
                        if (files.size > 1) {
                            IconButton(onClick = { onDeleteFile(selectedFilePath) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete File", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$selectedFilePath (${editorBuffer.length} chars)",
                        color = StudioTextMuted,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Button(
                        enabled = hasUnsavedEditorChanges,
                        onClick = onSaveManualEdit,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 34.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save & Reload", style = MaterialTheme.typography.labelSmall)
                    }
                }

                val lineCount = remember(editorBuffer) { editorBuffer.lines().size.coerceAtLeast(1) }
                val scrollState = rememberScrollState()
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF090C12))
                        .verticalScroll(scrollState)
                        .padding(8.dp)
                ) {
                    Column(modifier = Modifier.padding(end = 10.dp)) {
                        for (i in 1..lineCount) {
                            Text(
                                text = i.toString(),
                                color = Color(0xFF475569),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                    BasicTextField(
                        value = editorBuffer,
                        onValueChange = onEditorChange,
                        textStyle = TextStyle(
                            color = Color(0xFFE2E8F0),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        ),
                        cursorBrush = SolidColor(StudioAccent),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        if (isGenerating && buildState is WebAppBuildState.Generating) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioBg.copy(alpha = 0.90f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    BrainLogo(
                        size = 84.dp,
                        animated = true,
                        variant = BrainLogoVariant.FULL,
                        pulseSpeed = BrainPulseSpeed.FAST,
                        contentDescription = "Gemini 4 Hydrogen is building your web app"
                    )
                    Text(
                        text = buildState.stage,
                        color = StudioTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (buildState.streamedChars > 0) {
                        Text(
                            text = "Writing source code (${buildState.streamedChars} chars)...",
                            color = StudioTextMuted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LovableFullScreenChatPanel(
    appName: String,
    modelName: String,
    modelType: String,
    chatMessages: List<BuilderChatMessage>,
    prompt: String,
    attachedFileNotice: String?,
    buildState: WebAppBuildState,
    onPromptChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onBuildFullApp: () -> Unit,
    onAttachFile: () -> Unit,
    onClearAttachedNotice: () -> Unit,
    onRetry: () -> Unit,
    onOpenFileInCode: (String) -> Unit,
    onOpenPreview: (() -> Unit)?
) {
    val isGenerating = buildState is WebAppBuildState.Generating
    val listState = rememberLazyListState()

    LaunchedEffect(chatMessages.size, buildState) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
    ) {
        // Subtle Project Context Ribbon (only 1 compact line)
        Surface(
            color = StudioSurface.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isGenerating) Color(0xFFF59E0B) else StudioLiveGreen)
                    )
                    Text(
                        text = "$appName • $modelName ($modelType)",
                        color = StudioTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onOpenPreview != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StudioSurfaceElevated,
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenPreview)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = "Open Web Preview", tint = StudioAccent, modifier = Modifier.size(13.dp))
                            Text("View App", color = StudioTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Full-Screen Scrollable Chat Stream
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            items(chatMessages, key = { it.id }) { msg ->
                if (msg.isAi) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = StudioSurfaceElevated,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                BrainLogo(
                                    size = 18.dp,
                                    animated = false,
                                    variant = BrainLogoVariant.ICON,
                                    contentDescription = "Gemini 4 Hydrogen Assistant"
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (msg.isError) Color(0xFF2D161B) else StudioSurface,
                            border = BorderStroke(1.dp, if (msg.isError) Color(0xFF7F1D1D) else StudioBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = msg.text,
                                    color = if (msg.isError) Color(0xFFFCA5A5) else StudioTextPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                                if (msg.changedFiles.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        msg.changedFiles.forEach { filePath ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = StudioAccent.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, StudioAccent.copy(alpha = 0.35f)),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onOpenFileInCode(filePath.substringBefore(" (")) }
                                            ) {
                                                Text(
                                                    text = filePath,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    color = Color(0xFFA5B4FC),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (onOpenPreview != null && msg.changedFiles.isNotEmpty() && !msg.isError) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = StudioSurfaceElevated,
                                        border = BorderStroke(1.dp, StudioBorder),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(onClick = onOpenPreview)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = StudioAccent, modifier = Modifier.size(14.dp))
                                            Text("Open Live Web Preview", color = StudioTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = StudioSurfaceElevated,
                            border = BorderStroke(1.dp, StudioAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.widthIn(max = 310.dp)
                        ) {
                            Text(
                                text = msg.text,
                                color = StudioTextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            if (isGenerating && buildState is WebAppBuildState.Generating) {
                item(key = "live_generating_status") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            BrainLogo(
                                size = 28.dp,
                                animated = true,
                                variant = BrainLogoVariant.ICON,
                                pulseSpeed = BrainPulseSpeed.FAST,
                                contentDescription = "Building"
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildState.stage,
                                    color = StudioTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (buildState.streamedChars > 0) {
                                    Text(
                                        text = "${buildState.streamedChars} characters generated...",
                                        color = StudioTextMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Error Banner with Retry
        if (buildState is WebAppBuildState.Error) {
            Surface(
                color = Color(0xFF2D161B),
                border = BorderStroke(1.dp, Color(0xFF7F1D1D)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = buildState.message,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (buildState.canRetry) {
                        TextButton(onClick = onRetry) {
                            Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Suggestion Chips Row (No emojis)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = StudioAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, StudioAccent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = !isGenerating) { onBuildFullApp() }
                    .testTag("step5_build_full_app_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFFA5B4FC), modifier = Modifier.size(14.dp))
                    Text("Rebuild App", color = StudioTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            listOf(
                "Add glassmorphism dark UI",
                "Connect /api/kv cloud persistence",
                "Add interactive prompt templates",
                "Polish mobile responsive layout"
            ).forEach { suggestion ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = !isGenerating) { onSend(suggestion) }
                ) {
                    Text(
                        text = suggestion,
                        color = StudioTextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        if (attachedFileNotice != null) {
            Surface(
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioBorder),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(attachedFileNotice, color = StudioTextPrimary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClearAttachedNotice) {
                        Icon(Icons.Default.Close, contentDescription = "Clear attachment", tint = StudioTextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Lovable Floating Gboard-Friendly Bottom Composer Pill
        Surface(
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                BasicTextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    textStyle = TextStyle(
                        color = StudioTextPrimary,
                        fontSize = 15.sp,
                        lineHeight = 21.sp
                    ),
                    cursorBrush = SolidColor(StudioAccent),
                    minLines = 1,
                    maxLines = 4,
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            if (prompt.isEmpty()) {
                                Text(
                                    text = "Ask Gemini 4 Hydrogen to build or edit your app...",
                                    color = StudioTextMuted,
                                    fontSize = 15.sp
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("step5_chat_input")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onAttachFile,
                            modifier = Modifier.testTag("step5_attach_file")
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Upload file from File Manager", tint = StudioTextMuted, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = "Gemini 4 Hydrogen",
                            color = StudioTextMuted,
                            fontSize = 11.sp
                        )
                    }

                    val canSend = prompt.isNotBlank() && !isGenerating
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (canSend) Brush.linearGradient(listOf(StudioAccent, StudioAccentViolet))
                                else Brush.linearGradient(listOf(StudioSurfaceElevated, StudioSurfaceElevated))
                            )
                            .clickable(enabled = canSend) { onSend(prompt) }
                            .testTag("step5_chat_send"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Send build instruction",
                            tint = if (canSend) Color.White else StudioTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
