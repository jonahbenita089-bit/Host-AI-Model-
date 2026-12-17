package com.example.hostaimodel.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hostaimodel.data.AiModelItem
import com.example.hostaimodel.data.ProjectItem
import com.example.hostaimodel.data.PublishResult
import com.example.hostaimodel.data.SkillItem
import com.example.hostaimodel.data.WebAppBundle
import com.example.hostaimodel.data.WebAppFile
import com.example.hostaimodel.data.WebAppTemplate
import com.example.hostaimodel.data.WebAppTemplates
import com.example.hostaimodel.data.WebAppVersion
import com.example.hostaimodel.ui.components.BrainLoader
import com.example.hostaimodel.ui.components.BrainLoadingOverlay
import com.example.hostaimodel.ui.components.BrainLogo
import com.example.hostaimodel.ui.components.BrainLogoVariant
import com.example.hostaimodel.ui.components.BrainPulseSpeed
import com.example.hostaimodel.viewmodel.AiTaskState
import com.example.hostaimodel.viewmodel.HostAiViewModel
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostWizardScreen(
    viewModel: HostAiViewModel,
    preselectedModelId: String?,
    editProjectId: String?,
    templateId: String? = null,
    onFinish: () -> Unit,
    onOpenApp: (String, String, String, String) -> Unit,
    onBack: () -> Unit
) {
    val models by viewModel.models.collectAsState()
    val projects by viewModel.projects.collectAsState()
    val aiTaskState by viewModel.aiTaskState.collectAsState()
    val webAppBuildState by viewModel.webAppBuildState.collectAsState()
    val isSaving by viewModel.isLoading.collectAsState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val editingProject = remember(projects, editProjectId) {
        if (!editProjectId.isNullOrBlank()) projects.find { it.projectId == editProjectId } else null
    }

    var currentStep by remember { mutableIntStateOf(1) }
    var initializedFromInput by remember { mutableStateOf(false) }

    // Wizard state
    var selectedModel by remember { mutableStateOf<AiModelItem?>(null) }
    var projectName by remember { mutableStateOf("My AI Model") }
    var displayName by remember { mutableStateOf("Hosted AI App") }
    var description by remember { mutableStateOf("Deployed via Host AI Model platform") }
    var version by remember { mutableStateOf("1.0.0") }
    var tagsText by remember { mutableStateOf("llm, assistant") }
    var modelType by remember { mutableStateOf("LLM") }
    var visibility by remember { mutableStateOf("Public") }

    // Step 3: API Config
    var endpointFormat by remember { mutableStateOf("/v1/chat/completions") }
    var rateLimit by remember { mutableStateOf("60") }
    var authRequired by remember { mutableStateOf(true) }
    var maxTokens by remember { mutableStateOf("2048") }
    var temperature by remember { mutableStateOf("0.7") }
    var customParams by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var newParamKey by remember { mutableStateOf("") }
    var newParamValue by remember { mutableStateOf("") }

    // Step 4: Skills
    var skills by remember { mutableStateOf<List<SkillItem>>(emptyList()) }
    var showSkillModal by remember { mutableStateOf(false) }
    var editingSkillId by remember { mutableStateOf<String?>(null) }
    var lastAddedSkillId by remember { mutableStateOf<String?>(null) }
    var skillTabIndex by remember { mutableIntStateOf(0) }
    var skillName by remember { mutableStateOf("Custom Skill") }
    var skillDesc by remember { mutableStateOf("") }
    var skillLanguage by remember { mutableStateOf("Python") }
    var skillCode by remember { mutableStateOf("def run_skill(prompt: str) -> str:\n    \"\"\"Process user input.\"\"\"\n    return f\"Processed: {prompt}\"") }
    var skillAiPrompt by remember { mutableStateOf("") }
    var isReadingUpload by remember { mutableStateOf(false) }

    // Skill Test dialog
    var skillToTest by remember { mutableStateOf<SkillItem?>(null) }
    var testInputText by remember { mutableStateOf("Hello AI model!") }
    var testOutputText by remember { mutableStateOf<String?>(null) }

    // Step 5: Virtual File System, Version History & Lovable-style AI Chat
    var webAppEntryPoint by remember { mutableStateOf("index.html") }
    var webAppFiles by remember {
        mutableStateOf(
            WebAppBundle.buildStarterWebAppFiles(
                appName = "Hosted AI App",
                modelName = "AI Model",
                modelType = "LLM",
                description = "Interactive AI Web Application",
                endpointFormat = "/v1/chat/completions"
            )
        )
    }
    var webAppVersion by remember { mutableIntStateOf(1) }
    var versionHistory by remember { mutableStateOf<List<WebAppVersion>>(emptyList()) }
    var hasAutoTriggeredBuild by remember { mutableStateOf(false) }
    var aiChatPrompt by remember { mutableStateOf("") }
    var aiChatMessages by remember {
        mutableStateOf(
            listOf(
                BuilderChatMessage(
                    isAi = true,
                    text = "Gemini 4 Hydrogen is ready to build your web app. Describe any feature or upload a file, or tap 'Rebuild App' to regenerate from your model specs.",
                    changedFiles = listOf("index.html", "styles.css", "app.js")
                )
            )
        )
    }

    LaunchedEffect(currentStep) {
        if (currentStep == 5 && !hasAutoTriggeredBuild && webAppVersion <= 1) {
            hasAutoTriggeredBuild = true
            val activeModelName = selectedModel?.name ?: editingProject?.modelName ?: projectName
            val activeAppName = displayName.ifBlank { projectName }
            val initPrompt = "Build a complete Lovable-style interactive web application for $activeModelName ($modelType) with full model playground, chat, auth, API key vault, project manager, docs, and dark/light mode."
            aiChatMessages = aiChatMessages + BuilderChatMessage(isAi = false, text = initPrompt)
            viewModel.buildOrModifyWebApp(
                appName = activeAppName,
                modelName = activeModelName,
                modelType = modelType,
                description = description,
                endpointFormat = endpointFormat,
                skills = skills,
                currentFiles = webAppFiles,
                userRequest = initPrompt,
                chatHistorySummary = "User: $initPrompt",
                isInitialBuild = true
            ) { newFiles, newEntry, summary, changed ->
                val snapshot = WebAppVersion(
                    version = webAppVersion,
                    entryPoint = webAppEntryPoint,
                    files = webAppFiles,
                    modifiedBy = "ai",
                    summary = summary.take(80)
                )
                versionHistory = (versionHistory + snapshot).takeLast(10)
                webAppFiles = newFiles
                webAppEntryPoint = newEntry
                webAppVersion += 1
                aiChatMessages = aiChatMessages + BuilderChatMessage(
                    isAi = true,
                    text = summary,
                    changedFiles = changed
                )
            }
        }
    }

    // Step 6: Domain, Export & Publish
    var subdomain by remember { mutableStateOf("my-ai-app") }
    var customDomain by remember { mutableStateOf("") }
    var publishResult by remember { mutableStateOf<PublishResult?>(null) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var skillUploadStatus by remember { mutableStateOf<String?>(null) }

    val exportHtmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            try {
                val bundleHtml = WebAppBundle.compileSelfContainedHtml(webAppFiles, webAppEntryPoint)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bundleHtml.toByteArray(Charsets.UTF_8))
                }
                exportStatus = "Exported runnable standalone HTML file successfully."
            } catch (e: Exception) {
                exportStatus = "Export failed: ${e.localizedMessage}"
            }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            try {
                val activeModel = selectedModel?.name ?: editingProject?.modelName ?: projectName
                val activeTitle = displayName.ifBlank { projectName }
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    WebAppBundle.writeHostingZipBundle(
                        outputStream = out,
                        appName = activeTitle,
                        files = webAppFiles,
                        entryPoint = webAppEntryPoint,
                        endpointFormat = endpointFormat,
                        modelName = activeModel
                    )
                }
                exportStatus = "Exported deployable multi-file ZIP bundle (with firebase.json & vercel.json)."
            } catch (e: Exception) {
                exportStatus = "ZIP export failed: ${e.localizedMessage}"
            }
        }
    }

    fun applyTemplate(tpl: WebAppTemplate, jumpToBuilder: Boolean) {
        val existingModel = models.find { it.name.equals(tpl.modelName, ignoreCase = true) }
        selectedModel = existingModel ?: AiModelItem(
            modelId = "",
            name = tpl.modelName,
            type = tpl.modelType,
            size = if (tpl.modelType == "Video") "1.8 GB" else "1.2 GB",
            sizeBytes = if (tpl.modelType == "Video") 1_932_735_283L else 1_288_490_188L,
            source = "Host AI Catalog",
            description = tpl.description
        )
        projectName = tpl.name
        displayName = tpl.name
        description = tpl.description
        modelType = tpl.modelType
        endpointFormat = tpl.endpointFormat
        tagsText = "${tpl.category.lowercase()}, ${tpl.modelType.lowercase()}"
        val cleanSlug = tpl.name.lowercase()
            .replace(Regex("[^a-z0-9-]"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
            .ifBlank { "ai-webapp" }
        subdomain = cleanSlug
        val files = WebAppTemplates.buildFilesForTemplate(
            template = tpl,
            appName = tpl.name,
            subdomainUrl = "https://$cleanSlug.hostaimodel.app"
        )
        webAppFiles = files
        webAppEntryPoint = "index.html"
        hasAutoTriggeredBuild = true
        aiChatMessages = listOf(
            BuilderChatMessage(
                isAi = true,
                text = "Loaded template '${tpl.name}' with ${tpl.modelName}. Preview it on the left or ask Gemini 4 Hydrogen to customize any feature.",
                changedFiles = files.map { it.path }
            )
        )
        if (jumpToBuilder) {
            currentStep = 5
        }
    }

    LaunchedEffect(editingProject, models, preselectedModelId, templateId) {
        if (initializedFromInput) return@LaunchedEffect
        if (editingProject != null) {
            selectedModel = models.find { it.modelId == editingProject.modelId }
                ?: models.find { it.name.equals(editingProject.modelName, ignoreCase = true) }
            projectName = editingProject.name
            displayName = editingProject.displayName.ifBlank { editingProject.name }
            description = editingProject.description
            version = editingProject.version
            tagsText = editingProject.tags.joinToString(", ")
            modelType = editingProject.modelType
            visibility = editingProject.visibility
            endpointFormat = editingProject.apiEndpointFormat.ifBlank { "/v1/chat/completions" }
            rateLimit = editingProject.rateLimit.toString()
            authRequired = editingProject.authRequired
            maxTokens = editingProject.maxTokens.toString()
            temperature = editingProject.temperature.toString()
            customParams = editingProject.customParameters
            skills = editingProject.skills
            subdomain = editingProject.webAppUrl
                .removePrefix("https://")
                .substringBefore(".hostaimodel.app")
                .ifBlank { "my-ai-app" }
            webAppEntryPoint = editingProject.webAppEntryPoint.ifBlank { "index.html" }
            webAppVersion = editingProject.webAppVersion.coerceAtLeast(1)
            webAppFiles = when {
                editingProject.webAppFiles.isNotEmpty() -> editingProject.webAppFiles
                editingProject.htmlCode.isNotBlank() -> listOf(WebAppFile(webAppEntryPoint, editingProject.htmlCode))
                else -> WebAppBundle.buildStarterWebAppFiles(
                    appName = displayName,
                    modelName = editingProject.modelName,
                    modelType = modelType,
                    description = description,
                    endpointFormat = endpointFormat,
                    skills = skills,
                    subdomainUrl = "https://$subdomain.hostaimodel.app"
                )
            }
            initializedFromInput = true
        } else {
            val tpl = WebAppTemplates.findById(templateId)
            if (tpl != null) {
                applyTemplate(tpl, jumpToBuilder = true)
                initializedFromInput = true
            } else if (!preselectedModelId.isNullOrBlank()) {
                val found = models.find { it.modelId == preselectedModelId }
                if (found != null) {
                    selectedModel = found
                    projectName = found.name
                    displayName = found.name
                    description = found.description.ifBlank { "Hosted ${found.name} AI Web App" }
                    modelType = found.type
                    subdomain = found.name.lowercase().replace(Regex("[^a-z0-9-]"), "-").replace(Regex("-+"), "-").trim('-').ifBlank { "my-ai-app" }
                    webAppFiles = WebAppBundle.buildStarterWebAppFiles(
                        appName = displayName,
                        modelName = found.name,
                        modelType = found.type,
                        description = description,
                        endpointFormat = endpointFormat,
                        skills = skills,
                        subdomainUrl = "https://$subdomain.hostaimodel.app"
                    )
                    initializedFromInput = true
                }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isReadingUpload = true
            skillUploadStatus = null
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                if (text.isNotBlank()) {
                    skillCode = text.take(15000)
                    val pickedName = uri.lastPathSegment?.substringAfterLast("/") ?: "uploaded_file"
                    if (skillName.startsWith("Skill") || skillName == "Custom Skill" || skillName.isBlank()) {
                        skillName = pickedName.substringBeforeLast(".").ifBlank { "Uploaded Skill" }
                    }
                    skillUploadStatus = "Loaded $pickedName (${text.length} chars)"
                } else {
                    skillUploadStatus = "Selected file was empty or unreadable."
                }
            } catch (e: Exception) {
                android.util.Log.w("HostWizardScreen", "Failed reading uploaded file", e)
                skillUploadStatus = "Upload failed: ${e.localizedMessage}"
            } finally {
                isReadingUpload = false
            }
        }
    }

    BackHandler {
        if (currentStep > 1) currentStep-- else onBack()
    }

    val canAdvance = when (currentStep) {
        1 -> selectedModel != null || editingProject != null
        2 -> projectName.isNotBlank()
        6 -> subdomain.isNotBlank() && !isSaving
        else -> true
    }

    fun buildProjectFromWizard(isPublished: Boolean): ProjectItem {
        val cleanSub = subdomain.lowercase()
            .replace(Regex("[^a-z0-9-]"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
            .ifBlank { "my-ai-app" }
        val resolvedUrl = "https://$cleanSub.hostaimodel.app"
        val tagsList = tagsText.split(",").map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.take(5)
        val compiledHtml = WebAppBundle.compileSelfContainedHtml(webAppFiles, webAppEntryPoint)
        return (editingProject ?: ProjectItem()).copy(
            modelId = selectedModel?.modelId ?: editingProject?.modelId.orEmpty(),
            modelName = selectedModel?.name ?: editingProject?.modelName.orEmpty(),
            name = projectName.trim(),
            displayName = displayName.trim().ifBlank { projectName.trim() },
            description = description.trim(),
            version = version.trim().ifBlank { "1.0.0" },
            tags = tagsList,
            modelType = modelType,
            visibility = visibility,
            apiEndpointFormat = endpointFormat,
            rateLimit = (rateLimit.toIntOrNull() ?: 60).coerceAtLeast(1),
            authRequired = authRequired,
            maxTokens = (maxTokens.toIntOrNull() ?: 2048).coerceAtLeast(1),
            temperature = (temperature.toDoubleOrNull() ?: 0.7).coerceIn(0.0, 2.0),
            customParameters = customParams,
            skills = skills,
            webAppUrl = resolvedUrl,
            htmlCode = compiledHtml,
            webAppEntryPoint = webAppEntryPoint,
            webAppFiles = webAppFiles,
            webAppVersion = webAppVersion,
            status = if (isPublished) "hosted" else "draft"
        )
    }

    val isStep5FullStudio = currentStep == 5

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                if (!isStep5FullStudio) {
                    TopAppBar(
                        title = { Text("Host AI Model (Step $currentStep/6)") },
                        navigationIcon = {
                            IconButton(
                                onClick = { if (currentStep > 1) currentStep-- else onBack() },
                                modifier = Modifier.testTag("wizard_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        actions = {
                            TextButton(
                                enabled = projectName.isNotBlank() && !isSaving,
                                onClick = {
                                    viewModel.saveOrPublishProject(buildProjectFromWizard(isPublished = false), publishHosted = false) { res ->
                                        res.onSuccess { onBack() }
                                    }
                                }
                            ) {
                                Text("Save Draft")
                            }
                        }
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .then(if (isStep5FullStudio) Modifier else Modifier.padding(16.dp)),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                if (!isStep5FullStudio) {
                    LinearProgressIndicator(
                        progress = { currentStep / 6f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentStep) {
                        1 -> Step1SelectModel(
                            models = models,
                            selected = selectedModel,
                            onSelect = { model ->
                                selectedModel = model
                                if (editingProject == null) {
                                    projectName = model.name
                                    displayName = model.name
                                    description = model.description.ifBlank { "Hosted ${model.name} AI Web App" }
                                    modelType = model.type
                                    subdomain = model.name.lowercase().replace(Regex("[^a-z0-9-]"), "-").replace(Regex("-+"), "-").trim('-').ifBlank { "my-ai-app" }
                                    webAppFiles = WebAppBundle.buildStarterWebAppFiles(
                                        appName = displayName,
                                        modelName = model.name,
                                        modelType = model.type,
                                        description = description,
                                        endpointFormat = endpointFormat,
                                        skills = skills,
                                        subdomainUrl = "https://$subdomain.hostaimodel.app"
                                    )
                                }
                            },
                            onSelectTemplate = { tpl ->
                                applyTemplate(tpl, jumpToBuilder = true)
                            }
                        )
                        2 -> Step2Configure(
                            name = projectName,
                            displayName = displayName,
                            desc = description,
                            version = version,
                            tags = tagsText,
                            type = modelType,
                            vis = visibility,
                            onNameChange = { projectName = it },
                            onDisplayNameChange = { displayName = it },
                            onDescChange = { description = it },
                            onVersionChange = { version = it },
                            onTagsChange = { tagsText = it },
                            onTypeChange = { modelType = it },
                            onVisChange = { visibility = it }
                        )
                        3 -> Step3ApiConfig(
                            endpointFormat = endpointFormat,
                            rate = rateLimit,
                            authRequired = authRequired,
                            tokens = maxTokens,
                            temp = temperature,
                            customParams = customParams,
                            newKey = newParamKey,
                            newValue = newParamValue,
                            onEndpointChange = { endpointFormat = it },
                            onRateChange = { rateLimit = it },
                            onAuthChange = { authRequired = it },
                            onTokensChange = { maxTokens = it },
                            onTempChange = { temperature = it },
                            onNewKeyChange = { newParamKey = it },
                            onNewValueChange = { newParamValue = it },
                            onAddParam = {
                                if (newParamKey.isNotBlank()) {
                                    customParams = customParams + (newParamKey.trim() to newParamValue.trim())
                                    newParamKey = ""
                                    newParamValue = ""
                                }
                            },
                            onRemoveParam = { k -> customParams = customParams - k }
                        )
                        4 -> Step4Skills(
                            skills = skills,
                            lastAddedSkillId = lastAddedSkillId,
                            onAddClick = {
                                editingSkillId = null
                                skillName = "Skill ${skills.size + 1}"
                                skillDesc = ""
                                skillAiPrompt = ""
                                skillCode = "def run_skill(prompt: str) -> str:\n    \"\"\"Process user input.\"\"\"\n    return f\"Processed: {prompt}\""
                                skillTabIndex = 0
                                viewModel.clearAiTaskState()
                                showSkillModal = true
                            },
                            onEditClick = { skill ->
                                editingSkillId = skill.id
                                skillName = skill.name
                                skillDesc = skill.description
                                skillCode = skill.code
                                skillTabIndex = 0
                                viewModel.clearAiTaskState()
                                showSkillModal = true
                            },
                            onTestClick = { skill ->
                                skillToTest = skill
                                testOutputText = null
                                viewModel.clearAiTaskState()
                            },
                            onDelete = { id -> skills = skills.filterNot { it.id == id } }
                        )
                        5 -> {
                            val activeModelName = selectedModel?.name ?: editingProject?.modelName ?: projectName
                            val activeAppName = displayName.ifBlank { projectName }
                            LovableStep5WebApp(
                                projectId = editingProject?.projectId ?: "wizard_$subdomain",
                                appName = activeAppName,
                                modelName = activeModelName,
                                modelType = modelType,
                                description = description,
                                endpointFormat = endpointFormat,
                                temperature = temperature.toDoubleOrNull() ?: 0.7,
                                maxTokens = maxTokens.toIntOrNull() ?: 2048,
                                skills = skills,
                                files = webAppFiles,
                                entryPoint = webAppEntryPoint,
                                currentVersion = webAppVersion,
                                versionHistory = versionHistory,
                                chatMessages = aiChatMessages,
                                prompt = aiChatPrompt,
                                buildState = webAppBuildState,
                                viewModel = viewModel,
                                onPromptChange = { aiChatPrompt = it },
                                onSendBuildOrModify = { reqPrompt, isInitial ->
                                    val cleanPrompt = reqPrompt.trim()
                                    if (cleanPrompt.isNotBlank() || isInitial) {
                                        if (cleanPrompt.isNotBlank()) {
                                            aiChatMessages = aiChatMessages + BuilderChatMessage(isAi = false, text = cleanPrompt)
                                            aiChatPrompt = ""
                                        }
                                        val historyText = aiChatMessages.takeLast(8).joinToString("\n") {
                                            (if (it.isAi) "Assistant: " else "User: ") + it.text
                                        }
                                        viewModel.buildOrModifyWebApp(
                                            appName = activeAppName,
                                            modelName = activeModelName,
                                            modelType = modelType,
                                            description = description,
                                            endpointFormat = endpointFormat,
                                            skills = skills,
                                            currentFiles = webAppFiles,
                                            userRequest = cleanPrompt,
                                            chatHistorySummary = historyText,
                                            isInitialBuild = isInitial
                                        ) { newFiles, newEntry, summary, changed ->
                                            val snapshot = WebAppVersion(
                                                version = webAppVersion,
                                                entryPoint = webAppEntryPoint,
                                                files = webAppFiles,
                                                modifiedBy = "ai",
                                                summary = summary.take(80)
                                            )
                                            versionHistory = (versionHistory + snapshot).takeLast(10)
                                            webAppFiles = newFiles
                                            webAppEntryPoint = newEntry
                                            webAppVersion += 1
                                            aiChatMessages = aiChatMessages + BuilderChatMessage(
                                                isAi = true,
                                                text = summary,
                                                changedFiles = changed
                                            )
                                        }
                                    }
                                },
                                onFilesEditedManually = { updatedFiles, newEntry, summary ->
                                    val snapshot = WebAppVersion(
                                        version = webAppVersion,
                                        entryPoint = webAppEntryPoint,
                                        files = webAppFiles,
                                        modifiedBy = "user",
                                        summary = summary
                                    )
                                    versionHistory = (versionHistory + snapshot).takeLast(10)
                                    webAppFiles = updatedFiles
                                    webAppEntryPoint = newEntry
                                    webAppVersion += 1
                                },
                                onRollbackVersion = { ver ->
                                    webAppFiles = ver.files
                                    webAppEntryPoint = ver.entryPoint
                                    webAppVersion = ver.version
                                    aiChatMessages = aiChatMessages + BuilderChatMessage(
                                        isAi = true,
                                        text = "Rolled back web app to version v${ver.version}.",
                                        changedFiles = ver.files.map { it.path }
                                    )
                                },
                                onNavigateBackStep = { currentStep = 4 },
                                onOpenPublishStep = { currentStep = 6 },
                                onQuickDeployLive = {
                                    viewModel.saveOrPublishProject(
                                        project = buildProjectFromWizard(isPublished = true),
                                        publishHosted = true,
                                        customDomain = customDomain.trim()
                                    ) { result ->
                                        result.onSuccess { publishResult = it }
                                    }
                                },
                                onExportZip = {
                                    val slugName = subdomain.lowercase().replace(Regex("[^a-z0-9-]"), "-").ifBlank { "ai-webapp" }
                                    exportZipLauncher.launch("$slugName-hosting.zip")
                                },
                                onExportHtml = {
                                    val slugName = subdomain.lowercase().replace(Regex("[^a-z0-9-]"), "-").ifBlank { "ai-webapp" }
                                    exportHtmlLauncher.launch("$slugName.html")
                                },
                                subdomainSlug = subdomain,
                                isDeploying = isSaving
                            )
                        }
                        6 -> Step6Publish(
                            subdomain = subdomain,
                            customDomain = customDomain,
                            projectName = displayName.ifBlank { projectName },
                            modelName = selectedModel?.name ?: editingProject?.modelName ?: "Custom Model",
                            skillsCount = skills.size,
                            filesCount = webAppFiles.size,
                            versionNumber = webAppVersion,
                            exportStatus = exportStatus,
                            onSubdomainChange = { subdomain = it },
                            onCustomDomainChange = { customDomain = it },
                            onExportZip = {
                                val slugName = subdomain.lowercase().replace(Regex("[^a-z0-9-]"), "-").ifBlank { "ai-webapp" }
                                exportZipLauncher.launch("$slugName-hosting.zip")
                            },
                            onExportHtml = {
                                val slugName = subdomain.lowercase().replace(Regex("[^a-z0-9-]"), "-").ifBlank { "ai-webapp" }
                                exportHtmlLauncher.launch("$slugName.html")
                            }
                        )
                    }
                }

                if (!isStep5FullStudio) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (currentStep > 1) {
                            OutlinedButton(
                                onClick = { currentStep-- },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wizard_prev_button")
                            ) {
                                Text("Previous")
                            }
                        }
                        Button(
                            enabled = canAdvance,
                            onClick = {
                                if (currentStep < 6) {
                                    currentStep++
                                } else {
                                    viewModel.saveOrPublishProject(
                                        project = buildProjectFromWizard(isPublished = true),
                                        publishHosted = true,
                                        customDomain = customDomain.trim()
                                    ) { result ->
                                        result.onSuccess { publishResult = it }
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("wizard_next_button")
                        ) {
                            Text(if (currentStep == 6) "Publish Web App" else "Next")
                        }
                    }
                }
            }
        }

        // Full-screen deployment brain overlay during Step 6 publishing or draft save
        BrainLoadingOverlay(
            visible = isSaving,
            message = if (currentStep == 6) "Deploying your AI web app..." else "Saving project...",
            subtitle = if (currentStep == 6) "Provisioning subdomain & API gateway" else null,
            pulseSpeed = BrainPulseSpeed.NORMAL
        )
    }

    // Add / Edit Skill Modal (Code Editor | AI Assistant | File Upload)
    if (showSkillModal) {
        ModalBottomSheet(onDismissRequest = { showSkillModal = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (editingSkillId != null) "Edit Skill" else "Add Model Skill (${skills.size}/100)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                TabRow(selectedTabIndex = skillTabIndex) {
                    Tab(selected = skillTabIndex == 0, onClick = { skillTabIndex = 0 }, text = { Text("Code Editor") })
                    Tab(selected = skillTabIndex == 1, onClick = { skillTabIndex = 1 }, text = { Text("Gemini 4 Hydrogen") })
                    Tab(selected = skillTabIndex == 2, onClick = { skillTabIndex = 2 }, text = { Text("Upload File") })
                }

                OutlinedTextField(
                    value = skillName,
                    onValueChange = { skillName = it },
                    label = { Text("Skill Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = skillDesc,
                    onValueChange = { skillDesc = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )

                when (skillTabIndex) {
                    0 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Python", "JavaScript").forEach { lang ->
                                FilterChip(
                                    selected = skillLanguage == lang,
                                    onClick = {
                                        skillLanguage = lang
                                        if (editingSkillId == null) {
                                            skillCode = if (lang == "Python") {
                                                "def run_skill(prompt: str) -> str:\n    return f\"Processed: {prompt}\""
                                            } else {
                                                "export function runSkill(prompt) {\n  return `Processed: \${prompt}`;\n}"
                                            }
                                        }
                                    },
                                    label = { Text(lang) }
                                )
                            }
                        }
                    }
                    1 -> {
                        OutlinedTextField(
                            value = skillAiPrompt,
                            onValueChange = { skillAiPrompt = it },
                            label = { Text("Describe what this skill should do") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = skillAiPrompt.isNotBlank() && aiTaskState !is AiTaskState.Loading,
                            onClick = {
                                viewModel.generateSkillCode(skillAiPrompt, skillLanguage) { generated ->
                                    skillCode = generated
                                    if (skillDesc.isBlank()) skillDesc = skillAiPrompt
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            BrainLogo(
                                size = 20.dp,
                                animated = false,
                                variant = BrainLogoVariant.MONOCHROME,
                                tint = Color.White,
                                glowEnabled = false,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create with Gemini 4 Hydrogen")
                        }
                        if (aiTaskState is AiTaskState.Loading) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                BrainLoader(
                                    text = "AI is creating your skill...",
                                    size = 44.dp,
                                    pulseSpeed = BrainPulseSpeed.FAST,
                                    horizontal = true
                                )
                            }
                        }
                    }
                    2 -> {
                        OutlinedButton(
                            onClick = {
                                filePickerLauncher.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Browse File Manager (.py, .js, .json, .txt)")
                        }
                        if (skillUploadStatus != null) {
                            Text(
                                text = skillUploadStatus!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (isReadingUpload) {
                            BrainLoader(
                                text = "Reading uploaded skill file...",
                                size = 36.dp,
                                pulseSpeed = BrainPulseSpeed.NORMAL,
                                horizontal = true
                            )
                        }
                    }
                }

                if (aiTaskState is AiTaskState.Error) {
                    Text(
                        text = (aiTaskState as AiTaskState.Error).message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                OutlinedTextField(
                    value = skillCode,
                    onValueChange = { skillCode = it },
                    label = { Text("Skill Code") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = { showSkillModal = false }, modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(
                        enabled = skillName.isNotBlank() && (editingSkillId != null || skills.size < 100),
                        onClick = {
                            val typeLabel = when (skillTabIndex) {
                                1 -> "ai"
                                2 -> "file"
                                else -> "code"
                            }
                            if (editingSkillId != null) {
                                skills = skills.map { existing ->
                                    if (existing.id == editingSkillId) {
                                        existing.copy(
                                            name = skillName.trim(),
                                            type = typeLabel,
                                            code = skillCode,
                                            description = skillDesc.ifBlank { "Custom $typeLabel skill" }
                                        )
                                    } else existing
                                }
                                lastAddedSkillId = editingSkillId
                            } else {
                                val newId = UUID.randomUUID().toString()
                                skills = skills + SkillItem(
                                    id = newId,
                                    name = skillName.trim(),
                                    type = typeLabel,
                                    code = skillCode,
                                    description = skillDesc.ifBlank { "Custom $typeLabel skill" }
                                )
                                lastAddedSkillId = newId
                            }
                            showSkillModal = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Skill")
                    }
                }
            }
        }
    }

    // Skill Test Dialog with animated BrainLoader
    if (skillToTest != null) {
        val skill = skillToTest!!
        AlertDialog(
            onDismissRequest = { skillToTest = null },
            title = { Text("Test Skill: ${skill.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = testInputText,
                        onValueChange = { testInputText = it },
                        label = { Text("Sample Input") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (aiTaskState is AiTaskState.Loading) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            BrainLoader(
                                text = "Running skill with Gemini AI...",
                                size = 44.dp,
                                pulseSpeed = BrainPulseSpeed.FAST
                            )
                        }
                    }
                    if (aiTaskState is AiTaskState.Error) {
                        Text((aiTaskState as AiTaskState.Error).message, color = MaterialTheme.colorScheme.error)
                    }
                    if (testOutputText != null) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Text(
                                text = testOutputText!!,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = aiTaskState !is AiTaskState.Loading,
                    onClick = {
                        viewModel.testSkillWithAi(skill.name, skill.code, testInputText) { out ->
                            testOutputText = out
                        }
                    }
                ) {
                    Text("Run Test")
                }
            },
            dismissButton = {
                TextButton(onClick = { skillToTest = null }) {
                    Text("Close")
                }
            }
        )
    }

    // Celebratory Post-Publish Success Dialog with FULL pulsing + popping BrainLogo
    if (publishResult != null) {
        val res = publishResult!!
        val app = res.hostedApp
        AlertDialog(
            onDismissRequest = {},
            icon = {
                BrainLogo(
                    size = 72.dp,
                    animated = true,
                    variant = BrainLogoVariant.FULL,
                    pulseSpeed = BrainPulseSpeed.SLOW,
                    popTrigger = 1,
                    contentDescription = "Deployment complete"
                )
            },
            title = { Text("Web App Published!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your ${res.project.webAppFiles.size}-file AI web app (v${res.project.webAppVersion}) is live in Host AI Model and ready to run or export.", style = MaterialTheme.typography.bodyMedium)
                    Text("App Identifier: ${res.project.webAppUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    res.apiKey?.let { key ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("API Key: ${key.keyMasked}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = { clipboard.setText(AnnotatedString(key.fullKey)) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy API Key", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val slugName = subdomain.lowercase().replace(Regex("[^a-z0-9-]"), "-").ifBlank { "ai-webapp" }
                            exportHtmlLauncher.launch("$slugName.html")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export Runnable HTML Bundle")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val targetUrl = res.project.webAppUrl
                    val title = res.project.displayName.ifBlank { res.project.name }
                    val appId = app?.appId ?: ""
                    val projId = res.project.projectId
                    publishResult = null
                    onOpenApp(title, targetUrl, appId, projId)
                }) {
                    Text("Open Web App")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    publishResult = null
                    onFinish()
                }) {
                    Text("Go to Hosted")
                }
            }
        )
    }
}

@Composable
private fun Step1SelectModel(
    models: List<AiModelItem>,
    selected: AiModelItem?,
    onSelect: (AiModelItem) -> Unit,
    onSelectTemplate: (WebAppTemplate) -> Unit
) {
    val templates = remember { WebAppTemplates.allTemplates }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Create Web App Templates (10)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(templates, key = { it.id }) { tpl ->
                Card(
                    modifier = Modifier
                        .width(210.dp)
                        .clickable { onSelectTemplate(tpl) }
                        .testTag("wizard_template_${tpl.id}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(tpl.badge, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(tpl.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
                        Text(tpl.modelName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text("Or Select Downloaded AI Model", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (models.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Text(
                    text = "No downloaded models yet. Pick any Create Web App template above to start immediately, or download a model from Get AI Model.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(models, key = { it.modelId }) { model ->
                    val isSelected = selected?.modelId == model.modelId
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(model) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(if (isSelected) 4.dp else 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(model.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Source: ${model.source} | Size: ${model.size} | Type: ${model.type}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step2Configure(
    name: String,
    displayName: String,
    desc: String,
    version: String,
    tags: String,
    type: String,
    vis: String,
    onNameChange: (String) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onDescChange: (String) -> Unit,
    onVersionChange: (String) -> Unit,
    onTagsChange: (String) -> Unit,
    onTypeChange: (String) -> Unit,
    onVisChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text("Configure Model & App", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = name, onValueChange = onNameChange, label = { Text("Project Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = displayName, onValueChange = onDisplayNameChange, label = { Text("Display Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = desc, onValueChange = onDescChange, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = version, onValueChange = onVersionChange, label = { Text("Version") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = tags, onValueChange = onTagsChange, label = { Text("Tags (comma separated)") }, modifier = Modifier.fillMaxWidth())

        Text("Model Type", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("LLM", "Image", "Audio", "Vision").forEach { t ->
                FilterChip(selected = type == t, onClick = { onTypeChange(t) }, label = { Text(t) })
            }
        }

        Text("Visibility", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Public", "Private").forEach { v ->
                FilterChip(selected = vis == v, onClick = { onVisChange(v) }, label = { Text(v) })
            }
        }
    }
}

@Composable
private fun Step3ApiConfig(
    endpointFormat: String,
    rate: String,
    authRequired: Boolean,
    tokens: String,
    temp: String,
    customParams: Map<String, String>,
    newKey: String,
    newValue: String,
    onEndpointChange: (String) -> Unit,
    onRateChange: (String) -> Unit,
    onAuthChange: (Boolean) -> Unit,
    onTokensChange: (String) -> Unit,
    onTempChange: (String) -> Unit,
    onNewKeyChange: (String) -> Unit,
    onNewValueChange: (String) -> Unit,
    onAddParam: () -> Unit,
    onRemoveParam: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text("API Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Endpoint Format", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("/v1/chat/completions", "/v1/predict", "/v1/stream").forEach { ep ->
                FilterChip(selected = endpointFormat == ep, onClick = { onEndpointChange(ep) }, label = { Text(ep) })
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Require API Key Authentication")
            Switch(checked = authRequired, onCheckedChange = onAuthChange)
        }

        OutlinedTextField(value = rate, onValueChange = onRateChange, label = { Text("Rate Limit (Requests/min)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = tokens, onValueChange = onTokensChange, label = { Text("Max Tokens") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = temp, onValueChange = onTempChange, label = { Text("Temperature (0.0 - 2.0)") }, modifier = Modifier.fillMaxWidth())

        Text("Custom Parameters", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = newKey, onValueChange = onNewKeyChange, label = { Text("Key") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = newValue, onValueChange = onNewValueChange, label = { Text("Value") }, modifier = Modifier.weight(1f))
            Button(onClick = onAddParam) { Text("Add") }
        }
        customParams.forEach { (k, v) ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("$k = $v", style = MaterialTheme.typography.bodySmall)
                IconButton(onClick = { onRemoveParam(k) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove parameter", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun Step4Skills(
    skills: List<SkillItem>,
    lastAddedSkillId: String?,
    onAddClick: () -> Unit,
    onEditClick: (SkillItem) -> Unit,
    onTestClick: (SkillItem) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Model Skills (${skills.size} / 100)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Button(enabled = skills.size < 100, onClick = onAddClick) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Skill")
            }
        }
        if (skills.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Text(
                    text = "Optional: Add up to 100 custom skills via Code Editor, Gemini AI, or File Upload.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                items(skills, key = { it.id }) { skill ->
                    val isNewlyCreated = skill.id == lastAddedSkillId
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isNewlyCreated) {
                                BrainLogo(
                                    size = 24.dp,
                                    animated = false,
                                    variant = BrainLogoVariant.ICON,
                                    popTrigger = 1,
                                    contentDescription = "New skill created"
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(skill.name, fontWeight = FontWeight.Bold)
                                Text("${skill.type.uppercase()} • ${skill.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onTestClick(skill) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Test Skill", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onEditClick(skill) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Skill")
                            }
                            IconButton(onClick = { onDelete(skill.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Skill", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step6Publish(
    subdomain: String,
    customDomain: String,
    projectName: String,
    modelName: String,
    skillsCount: Int,
    filesCount: Int,
    versionNumber: Int,
    exportStatus: String?,
    onSubdomainChange: (String) -> Unit,
    onCustomDomainChange: (String) -> Unit,
    onExportZip: () -> Unit,
    onExportHtml: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text("Bundle & Publish", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = subdomain,
            onValueChange = onSubdomainChange,
            label = { Text("App Slug / Identifier") },
            suffix = { Text(".hostaimodel.app") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = customDomain,
            onValueChange = onCustomDomainChange,
            label = { Text("Custom Domain Note (Optional)") },
            placeholder = { Text("ai.yourdomain.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            val fullUrl = "https://${subdomain.lowercase().ifBlank { "my-ai-app" }}.hostaimodel.app"
            val clipboard = LocalClipboardManager.current

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Deployment Summary", fontWeight = FontWeight.Bold)
                Text("App Name: $projectName")
                Text("Model: $modelName")
                Text("Skills Attached: $skillsCount")
                Text("Virtual File System: $filesCount files (v$versionNumber)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("App Link: $fullUrl", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(fullUrl)) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy link", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
                Text(
                    text = "Publishing saves your live multi-file web app & API keys to Firestore so users can run it inside Host AI Model's full-stack HTTP sandbox (with Gemini inference + /api/kv store), or export a .zip/.html bundle for Firebase Hosting, Vercel, or Netlify.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onExportZip,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export Multi-File Bundle (.zip)")
                }
                OutlinedButton(
                    onClick = onExportHtml,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export Standalone index.html")
                }
                if (exportStatus != null) {
                    Text(
                        text = exportStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
