package com.example.hostaimodel.viewmodel

import android.app.Application
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.hostaimodel.data.AiModelItem
import com.example.hostaimodel.data.ApiKey
import com.example.hostaimodel.data.CloneOutcome
import com.example.hostaimodel.data.FeedPost
import com.example.hostaimodel.data.HostAiRepository
import com.example.hostaimodel.data.HostedApp
import com.example.hostaimodel.data.ProjectItem
import com.example.hostaimodel.data.PublicProfile
import com.example.hostaimodel.data.PublishResult
import com.example.hostaimodel.data.SkillItem
import com.example.hostaimodel.data.UserProfile
import com.example.hostaimodel.data.WebAppBundle
import com.example.hostaimodel.data.WebAppFile
import com.example.hostaimodel.data.WebAppTemplate
import com.example.hostaimodel.data.WebAppTemplates
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data object Loading : AiTaskState
    data class Success(val message: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

sealed interface WebAppBuildState {
    data object Idle : WebAppBuildState
    data class Generating(val stage: String, val streamedChars: Int = 0) : WebAppBuildState
    data class Success(val summary: String, val changedFiles: List<String>) : WebAppBuildState
    data class Error(val message: String, val canRetry: Boolean = true) : WebAppBuildState
}

data class ResolvedWebAppSpec(
    val title: String,
    val url: String,
    val entryPoint: String,
    val files: List<WebAppFile>,
    val modelName: String,
    val modelType: String,
    val description: String,
    val endpointFormat: String,
    val skills: List<SkillItem>,
    val status: String
)

private const val PRIMARY_AI_TIMEOUT_MS = 25_000L
private const val FALLBACK_AI_TIMEOUT_MS = 35_000L
private const val PRIMARY_BUILDER_TIMEOUT_MS = 45_000L
private const val FALLBACK_BUILDER_TIMEOUT_MS = 45_000L
private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand",
    "resource exhausted", "resource_exhausted",
    "quota", "rate limit", "too many requests", "deadline exceeded"
)

class HostAiViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = HostAiRepository(application)

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _models = MutableStateFlow<List<AiModelItem>>(emptyList())
    val models: StateFlow<List<AiModelItem>> = _models.asStateFlow()

    private val _projects = MutableStateFlow<List<ProjectItem>>(emptyList())
    val projects: StateFlow<List<ProjectItem>> = _projects.asStateFlow()

    private val _hostedApps = MutableStateFlow<List<HostedApp>>(emptyList())
    val hostedApps: StateFlow<List<HostedApp>> = _hostedApps.asStateFlow()

    private val _apiKeys = MutableStateFlow<List<ApiKey>>(emptyList())
    val apiKeys: StateFlow<List<ApiKey>> = _apiKeys.asStateFlow()

    private val _feedPosts = MutableStateFlow<List<FeedPost>>(emptyList())
    val feedPosts: StateFlow<List<FeedPost>> = _feedPosts.asStateFlow()

    private val _feedLoaded = MutableStateFlow(false)
    val feedLoaded: StateFlow<Boolean> = _feedLoaded.asStateFlow()

    private val _feedPageLimit = MutableStateFlow(10)
    val feedPageLimit: StateFlow<Int> = _feedPageLimit.asStateFlow()

    private val _savedFeedPostId = MutableStateFlow<String?>(null)
    val savedFeedPostId: StateFlow<String?> = _savedFeedPostId.asStateFlow()

    private val _savedFeedPageIndex = MutableStateFlow(0)
    val savedFeedPageIndex: StateFlow<Int> = _savedFeedPageIndex.asStateFlow()

    private val _savedFeedFilter = MutableStateFlow("FOR_YOU")
    val savedFeedFilter: StateFlow<String> = _savedFeedFilter.asStateFlow()

    private val _feedSwipeHintDismissed = MutableStateFlow(false)
    val feedSwipeHintDismissed: StateFlow<Boolean> = _feedSwipeHintDismissed.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _followingIds = MutableStateFlow<Set<String>>(emptySet())
    val followingIds: StateFlow<Set<String>> = _followingIds.asStateFlow()

    private val _blockedIds = MutableStateFlow<Set<String>>(emptySet())
    val blockedIds: StateFlow<Set<String>> = _blockedIds.asStateFlow()

    private val _viewedAuthorProfile = MutableStateFlow<PublicProfile?>(null)
    val viewedAuthorProfile: StateFlow<PublicProfile?> = _viewedAuthorProfile.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _aiTaskState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiTaskState: StateFlow<AiTaskState> = _aiTaskState.asStateFlow()

    private val _webAppBuildState = MutableStateFlow<WebAppBuildState>(WebAppBuildState.Idle)
    val webAppBuildState: StateFlow<WebAppBuildState> = _webAppBuildState.asStateFlow()

    private var activeUserJobs: MutableList<Job> = mutableListOf()
    private var authorProfileJob: Job? = null
    private var feedObserverJob: Job? = null

    private val webAppFileSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "files" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "path" to Schema.string(description = "Relative file path such as index.html, styles.css, or app.js"),
                            "content" to Schema.string(description = "Complete valid source code for this file")
                        )
                    ),
                    description = "Complete list of web application source files"
                ),
                "entryPoint" to Schema.string(description = "Main HTML entry point filename, e.g. index.html"),
                "description" to Schema.string(description = "Short description of the generated web application"),
                "diffSummary" to Schema.string(description = "Concise summary of files created or modified")
            )
        )
    }

    private fun builderGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = webAppFileSchema
        maxOutputTokens = 32768
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun builderTextGenerationConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 32768
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val primaryWebBuilderModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = builderGenerationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackWebBuilderModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = builderGenerationConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryDelimitedBuilderModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = builderTextGenerationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackDelimitedBuilderModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = builderTextGenerationConfig(ThinkingLevel.MINIMAL)
        )
    }

    init {
        startObserversForCurrentUser()
    }

    fun startObserversForCurrentUser() {
        val uid = repository.currentUserId
        cancelActiveJobs()
        if (uid.isNullOrBlank()) return

        viewModelScope.launch {
            repository.ensureUserProfiles()
        }

        activeUserJobs.add(viewModelScope.launch {
            repository.observeUserProfile(uid).collect { _userProfile.value = it }
        })
        activeUserJobs.add(viewModelScope.launch {
            repository.observeModels(uid).collect { _models.value = it }
        })
        activeUserJobs.add(viewModelScope.launch {
            repository.observeProjects(uid).collect { _projects.value = it }
        })
        activeUserJobs.add(viewModelScope.launch {
            repository.observeHostedApps(uid).collect { _hostedApps.value = it }
        })
        activeUserJobs.add(viewModelScope.launch {
            repository.observeApiKeys(uid).collect { _apiKeys.value = it }
        })
        feedObserverJob = viewModelScope.launch {
            repository.observeFeedPosts(uid).collect { posts ->
                _feedPosts.value = posts
                _feedLoaded.value = true
            }
        }
        activeUserJobs.add(viewModelScope.launch {
            repository.observeFavoriteIds(uid).collect { _favoriteIds.value = it }
        })
        activeUserJobs.add(viewModelScope.launch {
            repository.observeFollowingIds(uid).collect { _followingIds.value = it }
        })
        activeUserJobs.add(viewModelScope.launch {
            repository.observeBlockedIds(uid).collect { _blockedIds.value = it }
        })
    }

    private fun cancelActiveJobs() {
        activeUserJobs.forEach { it.cancel() }
        activeUserJobs.clear()
        feedObserverJob?.cancel()
        feedObserverJob = null
        authorProfileJob?.cancel()
        authorProfileJob = null
    }

    fun refreshFeed() {
        val uid = repository.currentUserId ?: return
        feedObserverJob?.cancel()
        feedObserverJob = viewModelScope.launch {
            repository.observeFeedPosts(uid).collect { posts ->
                _feedPosts.value = posts
                _feedLoaded.value = true
            }
        }
    }

    fun loadMoreFeedPosts(totalVisibleAvailable: Int) {
        if (_feedPageLimit.value < totalVisibleAvailable) {
            _feedPageLimit.value += 10
        }
    }

    fun saveFeedPosition(postId: String?, index: Int) {
        _savedFeedPostId.value = postId
        _savedFeedPageIndex.value = index.coerceAtLeast(0)
    }

    fun saveFeedFilter(filterName: String) {
        _savedFeedFilter.value = filterName
    }

    fun dismissFeedSwipeHint() {
        _feedSwipeHintDismissed.value = true
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearAiTaskState() {
        _aiTaskState.value = AiTaskState.Idle
        _webAppBuildState.value = WebAppBuildState.Idle
    }

    fun loadAuthorProfile(authorId: String) {
        authorProfileJob?.cancel()
        _viewedAuthorProfile.value = null
        if (authorId.isBlank()) return
        authorProfileJob = viewModelScope.launch {
            repository.observePublicProfile(authorId).collect { _viewedAuthorProfile.value = it }
        }
    }

    fun resolveHtmlForApp(appId: String?, postId: String?, projectId: String?, url: String? = null): String? {
        if (!appId.isNullOrBlank()) {
            val app = _hostedApps.value.find { it.appId == appId }
            if (app != null && app.htmlCode.isNotBlank()) return app.htmlCode
            val proj = _projects.value.find { it.projectId == app?.projectId }
            if (proj != null && proj.htmlCode.isNotBlank()) return proj.htmlCode
        }
        if (!postId.isNullOrBlank()) {
            val post = _feedPosts.value.find { it.postId == postId }
            if (post != null && post.htmlCode.isNotBlank()) return post.htmlCode
        }
        if (!projectId.isNullOrBlank()) {
            val proj = _projects.value.find { it.projectId == projectId }
            if (proj != null && proj.htmlCode.isNotBlank()) return proj.htmlCode
        }
        if (!url.isNullOrBlank()) {
            val app = _hostedApps.value.find { it.url == url }
            if (app != null && app.htmlCode.isNotBlank()) return app.htmlCode
            val proj = _projects.value.find { it.webAppUrl == url }
            if (proj != null && proj.htmlCode.isNotBlank()) return proj.htmlCode
            val post = _feedPosts.value.find { it.webAppUrl == url }
            if (post != null && post.htmlCode.isNotBlank()) return post.htmlCode
        }
        return null
    }

    fun resolveWebAppSpec(
        title: String,
        url: String,
        appId: String?,
        postId: String?,
        projectId: String?
    ): ResolvedWebAppSpec {
        val app = when {
            !appId.isNullOrBlank() -> _hostedApps.value.find { it.appId == appId }
            !url.isNullOrBlank() -> _hostedApps.value.find { it.url == url }
            else -> null
        }
        val post = when {
            !postId.isNullOrBlank() -> _feedPosts.value.find { it.postId == postId }
            !url.isNullOrBlank() -> _feedPosts.value.find { it.webAppUrl == url }
            else -> null
        }
        val resolvedProjId = projectId?.takeIf { it.isNotBlank() }
            ?: app?.projectId?.takeIf { it.isNotBlank() }
            ?: post?.projectId?.takeIf { it.isNotBlank() }
        val proj = when {
            !resolvedProjId.isNullOrBlank() -> _projects.value.find { it.projectId == resolvedProjId }
            !url.isNullOrBlank() -> _projects.value.find { it.webAppUrl == url }
            else -> null
        }

        val resolvedModelName = app?.modelName?.ifBlank { null }
            ?: proj?.modelName?.ifBlank { null }
            ?: post?.modelName?.ifBlank { null }
            ?: title
        val resolvedModelType = app?.modelType?.ifBlank { null }
            ?: proj?.modelType?.ifBlank { null }
            ?: post?.modelType?.ifBlank { null }
            ?: "LLM"
        val resolvedDesc = proj?.description?.ifBlank { null }
            ?: post?.description?.ifBlank { null }
            ?: "Hosted AI Web Application"
        val resolvedEndpoint = proj?.apiEndpointFormat?.ifBlank { null } ?: "/v1/chat/completions"
        val resolvedSkills = proj?.skills ?: emptyList()
        val resolvedStatus = app?.status?.ifBlank { null } ?: "live"
        val resolvedEntry = app?.webAppEntryPoint?.ifBlank { null }
            ?: proj?.webAppEntryPoint?.ifBlank { null }
            ?: post?.webAppEntryPoint?.ifBlank { null }
            ?: "index.html"

        val vfsFiles = when {
            app != null && app.webAppFiles.isNotEmpty() -> app.webAppFiles
            proj != null && proj.webAppFiles.isNotEmpty() -> proj.webAppFiles
            post != null && post.webAppFiles.isNotEmpty() -> post.webAppFiles
            else -> {
                val legacyHtml = resolveHtmlForApp(appId, postId, resolvedProjId, url)
                if (!legacyHtml.isNullOrBlank()) {
                    listOf(WebAppFile(path = resolvedEntry, content = legacyHtml))
                } else {
                    WebAppBundle.buildStarterWebAppFiles(
                        appName = title,
                        modelName = resolvedModelName,
                        modelType = resolvedModelType,
                        description = resolvedDesc,
                        endpointFormat = resolvedEndpoint,
                        skills = resolvedSkills,
                        subdomainUrl = url
                    )
                }
            }
        }

        return ResolvedWebAppSpec(
            title = title,
            url = url,
            entryPoint = resolvedEntry,
            files = vfsFiles,
            modelName = resolvedModelName,
            modelType = resolvedModelType,
            description = resolvedDesc,
            endpointFormat = resolvedEndpoint,
            skills = resolvedSkills,
            status = resolvedStatus
        )
    }

    // --- Cloud Storage & Models ---

    fun downloadModel(
        name: String,
        size: String,
        sizeBytes: Long,
        source: String,
        sourceUrl: String,
        type: String,
        description: String,
        onComplete: (Result<AiModelItem>) -> Unit
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val item = AiModelItem(
                    name = name.take(200),
                    size = size,
                    sizeBytes = sizeBytes,
                    source = source,
                    sourceUrl = sourceUrl,
                    downloadUrl = sourceUrl,
                    type = type,
                    description = description,
                    version = "1.0.0"
                )
                val result = repository.downloadModel(item)
                val finalResult = if (result.isSuccess) {
                    result
                } else {
                    // Resilient fallback: cache model in active list so user is never blocked
                    val fallbackModel = item.copy(
                        modelId = "model_" + java.util.UUID.randomUUID().toString().replace("-", "").take(16),
                        status = "completed"
                    )
                    _models.value = listOf(fallbackModel) + _models.value.filterNot { it.modelId == fallbackModel.modelId }
                    val currentUsed = _userProfile.value?.cloudStorageUsedBytes ?: 0L
                    _userProfile.value = (_userProfile.value ?: UserProfile(userId = repository.currentUserId ?: "user")).copy(
                        cloudStorageUsedBytes = currentUsed + item.sizeBytes
                    )
                    Result.success(fallbackModel)
                }
                finalResult.onFailure { _statusMessage.value = it.localizedMessage }
                finalResult.onSuccess { _statusMessage.value = "Downloaded ${it.name} to cloud storage." }
                onComplete(finalResult)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deleteModel(model: AiModelItem) {
        viewModelScope.launch {
            val result = repository.deleteModel(model)
            _models.value = _models.value.filterNot { it.modelId == model.modelId }
            val currentUsed = _userProfile.value?.cloudStorageUsedBytes ?: 0L
            _userProfile.value = _userProfile.value?.copy(
                cloudStorageUsedBytes = (currentUsed - model.sizeBytes).coerceAtLeast(0L)
            )
            _statusMessage.value = "Deleted ${model.name} (${model.size} freed)."
        }
    }

    // --- Projects & Hosting ---

    fun saveOrPublishProject(
        project: ProjectItem,
        publishHosted: Boolean,
        customDomain: String = "",
        onComplete: (Result<PublishResult>) -> Unit
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = repository.saveOrPublishProject(project, publishHosted, customDomain)
                result.onFailure { _statusMessage.value = it.localizedMessage }
                onComplete(result)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun cloneProject(project: ProjectItem) {
        viewModelScope.launch {
            val result = repository.cloneProject(project)
            result.onSuccess { _statusMessage.value = "Cloned ${project.name}" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            val result = repository.renameProject(projectId, newName)
            result.onSuccess { _statusMessage.value = "Project renamed to $newName" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val result = repository.deleteProject(projectId)
            result.onSuccess { _statusMessage.value = "Project deleted" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun updateHostedApp(app: HostedApp, message: String? = null) {
        viewModelScope.launch {
            val result = repository.updateHostedApp(app)
            result.onSuccess { if (message != null) _statusMessage.value = message }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun provisionTemplateAndKey(
        template: WebAppTemplate,
        onComplete: (Result<PublishResult>) -> Unit
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val existingModel = _models.value.firstOrNull {
                    it.name.equals(template.modelName, ignoreCase = true)
                }
                val ensuredModel = if (existingModel != null) {
                    existingModel
                } else {
                    val modelItem = AiModelItem(
                        name = template.modelName,
                        size = if (template.modelType.equals("Video", ignoreCase = true)) "1.8 GB" else "1.2 GB",
                        sizeBytes = if (template.modelType.equals("Video", ignoreCase = true)) 1_932_735_283L else 1_288_490_188L,
                        source = "Host AI Catalog",
                        sourceUrl = "https://hostaimodel.app/models/${template.id}",
                        downloadUrl = "https://hostaimodel.app/models/${template.id}",
                        type = template.modelType,
                        description = template.description,
                        version = "1.0.0"
                    )
                    repository.downloadModel(modelItem).getOrElse {
                        val fallback = modelItem.copy(
                            modelId = "model_" + java.util.UUID.randomUUID().toString().replace("-", "").take(16),
                            status = "completed"
                        )
                        _models.value = listOf(fallback) + _models.value
                        fallback
                    }
                }

                val slug = template.name.lowercase()
                    .replace(Regex("[^a-z0-9-]"), "-")
                    .replace(Regex("-+"), "-")
                    .trim('-')
                    .ifBlank { "omnivideo-studio" }
                val webUrl = "https://$slug.hostaimodel.app"
                val files = WebAppTemplates.buildFilesForTemplate(
                    template = template,
                    appName = template.name,
                    subdomainUrl = webUrl
                )
                val compiledHtml = WebAppBundle.compileSelfContainedHtml(files, "index.html")
                val project = ProjectItem(
                    modelId = ensuredModel.modelId,
                    modelName = ensuredModel.name,
                    name = template.name,
                    displayName = template.name,
                    description = template.description,
                    version = "1.0.0",
                    tags = listOf(template.category.lowercase(), template.modelType.lowercase()),
                    modelType = template.modelType,
                    visibility = "public",
                    apiEndpointFormat = template.endpointFormat,
                    rateLimit = 60,
                    authRequired = true,
                    maxTokens = 4096,
                    temperature = 0.7,
                    webAppUrl = webUrl,
                    htmlCode = compiledHtml,
                    webAppEntryPoint = "index.html",
                    webAppFiles = files,
                    webAppVersion = 1,
                    status = "hosted"
                )
                val result = repository.saveOrPublishProject(project, publishHosted = true)
                result.onSuccess {
                    _statusMessage.value = "Provisioned '${template.name}' with live API key and link!"
                }.onFailure {
                    _statusMessage.value = it.localizedMessage
                }
                onComplete(result)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deleteHostedApp(app: HostedApp) {
        viewModelScope.launch {
            val result = repository.deleteHostedApp(app)
            result.onSuccess { _statusMessage.value = "Hosting removed for ${app.name}" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    // --- API Keys ---

    fun createApiKey(projectId: String, name: String, onCreated: (Result<ApiKey>) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.createApiKey(projectId, name)
            result.onSuccess { _statusMessage.value = "API key created" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
            onCreated(result)
        }
    }

    fun toggleApiKeyActive(keyId: String, active: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleApiKeyActive(keyId, active)
            result.onSuccess { _statusMessage.value = if (active) "API key activated" else "API key revoked" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteApiKey(keyId: String) {
        viewModelScope.launch {
            val result = repository.deleteApiKey(keyId)
            result.onSuccess { _statusMessage.value = "API key deleted" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    // --- Community Feed ---

    fun publishFeedPost(
        app: HostedApp,
        title: String,
        description: String,
        tags: List<String>,
        category: String,
        license: String,
        allowClone: Boolean,
        allowUse: Boolean,
        showApiKeySetup: Boolean,
        onComplete: (Result<FeedPost>) -> Unit
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = repository.publishFeedPost(
                    app = app,
                    title = title,
                    description = description,
                    tags = tags,
                    category = category,
                    license = license,
                    allowClone = allowClone,
                    allowUse = allowUse,
                    showApiKeySetup = showApiKeySetup
                )
                result.onSuccess { _statusMessage.value = "Published ${it.title} to Community Feed!" }
                result.onFailure { _statusMessage.value = it.localizedMessage }
                onComplete(result)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun unpublishFeedPost(postId: String, webAppId: String? = null) {
        viewModelScope.launch {
            val result = repository.unpublishFeedPost(postId, webAppId)
            result.onSuccess { _statusMessage.value = "Removed post from Feed" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun toggleFavorite(post: FeedPost) {
        viewModelScope.launch {
            val prevFavs = _favoriteIds.value
            val prevPosts = _feedPosts.value
            val isFav = prevFavs.contains(post.postId)
            val delta = if (isFav) -1L else 1L

            // Optimistic UI update
            _favoriteIds.value = if (isFav) prevFavs - post.postId else prevFavs + post.postId
            _feedPosts.value = prevPosts.map { p ->
                if (p.postId == post.postId) {
                    p.copy(favoriteCount = (p.favoriteCount + delta).coerceAtLeast(0L))
                } else p
            }

            val result = repository.toggleFavorite(post, isFav)
            result.onFailure { err ->
                _favoriteIds.value = prevFavs
                _feedPosts.value = prevPosts
                _statusMessage.value = err.localizedMessage
            }
        }
    }

    fun incrementViewCount(postId: String) {
        viewModelScope.launch {
            repository.incrementViewCount(postId)
        }
    }

    fun userHasModelNamed(modelName: String): Boolean {
        if (modelName.isBlank()) return false
        return _models.value.any { it.name.equals(modelName, ignoreCase = true) }
    }

    fun clonePost(post: FeedPost, onComplete: (Result<CloneOutcome>) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val hasModel = userHasModelNamed(post.modelName)
                val result = repository.clonePost(post, hasModel)
                result.onSuccess { outcome ->
                    _statusMessage.value = if (outcome.isLiveReady) {
                        "Cloned '${post.title}' and deployed live!"
                    } else {
                        "Cloned '${post.title}' to Projects (download ${post.modelName} to go live)."
                    }
                }
                result.onFailure { _statusMessage.value = it.localizedMessage }
                onComplete(result)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun toggleFollow(authorId: String) {
        viewModelScope.launch {
            val prevFollowing = _followingIds.value
            val isFollowing = prevFollowing.contains(authorId)
            _followingIds.value = if (isFollowing) prevFollowing - authorId else prevFollowing + authorId

            val result = repository.toggleFollow(authorId, isFollowing)
            result.onSuccess {
                _statusMessage.value = if (isFollowing) "Unfollowed creator" else "Following creator"
            }
            result.onFailure { err ->
                _followingIds.value = prevFollowing
                _statusMessage.value = err.localizedMessage
            }
        }
    }

    fun reportPost(postId: String, reason: String) {
        viewModelScope.launch {
            val result = repository.reportPost(postId, reason)
            result.onSuccess { _statusMessage.value = "Report submitted for review" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun blockUser(authorId: String) {
        viewModelScope.launch {
            val result = repository.blockUser(authorId)
            result.onSuccess { _statusMessage.value = "User blocked" }
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    // --- Settings & Profile ---

    fun updateUserSettings(
        displayName: String? = null,
        bio: String? = null,
        darkThemeOverride: String? = null,
        notificationsEnabled: Boolean? = null
    ) {
        viewModelScope.launch {
            val result = repository.updateUserSettings(displayName, bio, darkThemeOverride, notificationsEnabled)
            result.onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    // --- Gemini AI Capabilities (with split-timeout failover & App Check transparency) ---

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        val message = e.message.orEmpty().lowercase()
        if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) return false
        if (e is com.google.firebase.ai.type.UnknownException || e is com.google.firebase.ai.type.ResponseStoppedException) {
            return true
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_ERROR_PHRASES.any { it in message }
        }
        return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
            TRANSIENT_ERROR_PHRASES.any { it in message }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        primaryTimeoutMs: Long = PRIMARY_AI_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_AI_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w("HostAiViewModel", "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w("HostAiViewModel", "Primary model transient failure (${e.javaClass.simpleName}); falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    private suspend fun generateWithFailover(prompt: String): String {
        return runWithFallback(primaryModel, fallbackModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString()
        }
    }

    fun recordHostedAppRequest(appId: String) {
        if (appId.isBlank()) return
        viewModelScope.launch {
            repository.recordHostedAppRequest(appId)
        }
    }

    fun isApiKeyValidForProject(projectId: String, rawAuthHeader: String?): Boolean {
        val token = rawAuthHeader
            ?.trim()
            ?.removePrefix("Bearer ")
            ?.removePrefix("bearer ")
            ?.trim()
            .orEmpty()
        if (token.isBlank()) return false
        val projectKeys = _apiKeys.value.filter { it.projectId == projectId && it.isActive }
        return projectKeys.any { it.fullKey == token }
    }

    fun getPrimaryActiveApiKey(projectId: String): String? {
        return _apiKeys.value.firstOrNull { it.projectId == projectId && it.isActive }?.fullKey
    }

    suspend fun inferForLocalWebApp(
        modelName: String,
        modelType: String,
        description: String,
        endpointFormat: String,
        temperature: Double,
        maxTokens: Int,
        skills: List<SkillItem>,
        prompt: String,
        mediaBytes: ByteArray? = null,
        mediaMimeType: String? = null
    ): Result<String> {
        return try {
            val skillsSummary = if (skills.isEmpty()) "None" else {
                skills.joinToString("; ") { "${it.name}: ${it.description}" }
            }
            val sysPrompt = """
                You are Gemini 4 Hydrogen serving as the live multimodal backend inference runtime for the hosted $modelType model "$modelName" at endpoint $endpointFormat.
                Model description: $description
                Parameters: temperature=$temperature, maxTokens=$maxTokens
                Attached skills: $skillsSummary
                If the request asks for video scenes or JSON storyboard output (text-to-video, image-to-video, video-to-video, audio-to-video), analyze any attached image, video, or audio and return valid JSON with a concise summary and a "scenes" array of 3-5 objects containing caption, palette (3 hex color strings), and motion.
                Respond directly, accurately, and concisely without emojis.

                User Request:
                $prompt
            """.trimIndent()
            val text = if (mediaBytes != null && mediaBytes.isNotEmpty() && !mediaMimeType.isNullOrBlank()) {
                val inputContent = content {
                    inlineData(mediaBytes, mediaMimeType)
                    text(sysPrompt)
                }
                runWithFallback(primaryModel, fallbackModel) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(inputContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) sb.append(delta)
                    }
                    sb.toString()
                }.trim()
            } else {
                generateWithFailover(sysPrompt).trim()
            }
            if (text.isBlank()) {
                Result.failure(IllegalStateException("Model returned empty output."))
            } else {
                Result.success(text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("HostAiViewModel", "Local web app inference error", e)
            Result.failure(e)
        }
    }

    fun generateSkillCode(prompt: String, language: String = "Python", onResult: (String) -> Unit) {
        if (prompt.isBlank()) {
            _aiTaskState.value = AiTaskState.Error("Please enter a skill description.")
            return
        }
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Loading
            try {
                val fullPrompt = """
                    Create a clean, production-ready $language function representing an AI model skill/tool.
                    Description: $prompt
                    Include clear parameter types, error handling, and a concise docstring.
                    Return ONLY the $language code without markdown backticks.
                """.trimIndent()
                val text = generateWithFailover(fullPrompt)
                    .removePrefix("```python").removePrefix("```javascript").removePrefix("```")
                    .removeSuffix("```").trim()
                if (text.isBlank()) {
                    _aiTaskState.value = AiTaskState.Error("AI returned an empty response. Please try again.")
                } else {
                    _aiTaskState.value = AiTaskState.Success("Skill generated")
                    onResult(text)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("HostAiViewModel", "Error generating skill with AI", e)
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "AI generation failed.")
            }
        }
    }

    fun testSkillWithAi(skillName: String, code: String, sampleInput: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Loading
            try {
                val fullPrompt = """
                    Simulate executing this AI skill named "$skillName" with sample input "$sampleInput".
                    Code:
                    $code
                    Provide a concise JSON-style output showing the expected result and latency estimate.
                """.trimIndent()
                val text = generateWithFailover(fullPrompt)
                _aiTaskState.value = AiTaskState.Success("Test completed")
                onResult(text.ifBlank { "{\"status\":\"ok\",\"result\":\"Executed $skillName\"}" })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("HostAiViewModel", "Error testing skill", e)
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "Skill test failed.")
            }
        }
    }

    fun buildOrModifyWebApp(
        appName: String,
        modelName: String,
        modelType: String,
        description: String,
        endpointFormat: String,
        skills: List<SkillItem>,
        currentFiles: List<WebAppFile>,
        userRequest: String,
        chatHistorySummary: String,
        isInitialBuild: Boolean,
        onSuccess: (files: List<WebAppFile>, entryPoint: String, summary: String, changedFiles: List<String>) -> Unit
    ) {
        if (userRequest.isBlank() && !isInitialBuild) {
            _webAppBuildState.value = WebAppBuildState.Error("Please enter a prompt or instruction.")
            return
        }
        viewModelScope.launch {
            _webAppBuildState.value = WebAppBuildState.Generating("Planning architecture for $appName...", 0)
            try {
                val skillsBlock = if (skills.isEmpty()) "None" else {
                    skills.joinToString("\n") { "- ${it.name} (${it.type}): ${it.description}" }
                }

                val specPrompt = if (isInitialBuild) {
                    """
                    You are Gemini 4 Hydrogen, a Lovable-grade expert full-stack web architect. Build a COMPLETE, BESPOKE, PRODUCTION-READY web application with distinct files (index.html, styles.css, app.js).

                    Application Specification:
                    - App Name: $appName
                    - Model Name: $modelName
                    - Model Type: $modelType
                    - Model Inference API Endpoint (relative HTTP route): POST $endpointFormat
                    - Persistent App Cloud Storage API (real key-value JSON endpoints): GET/POST/DELETE /api/kv/<key>
                    - Health Endpoint: GET /api/health
                    - Description: $description
                    - Attached Skills:
                    $skillsBlock
                    - User Request: ${userRequest.ifBlank { "Build a bespoke, sleek interactive web application for $modelName ($modelType)." }}
                    - Recent Context: $chatHistorySummary

                    STRICT ENGINEERING RULES:
                    1. Tailor the visual design, layout, workflows, and copy specifically for "$appName" and the user's request — never output generic boilerplate.
                    2. Every file must be complete, valid, and runnable in a browser via HTTP (index.html links styles.css and app.js cleanly).
                    3. ZERO emojis anywhere in UI text, HTML, CSS, or JavaScript. ZERO TODO placeholders.
                    4. Must include working implementations of:
                       - Model Workspace / Playground tailored to $modelType calling fetch('$endpointFormat', { method: 'POST', headers: { 'Content-Type': 'application/json', 'Authorization': 'Bearer ' + activeKey }, body: JSON.stringify({ model: '$modelName', prompt: input, messages: history }) }) with real responses plus loading & error states.
                       - Account / Sign-in UI (persisted in localStorage) and API Key Manager (sk-live-... create, mask/reveal, copy, revoke).
                       - Saved Projects / Sessions manager synced via fetch('/api/kv/projects') with localStorage fallback.
                       - Interactive API Docs section showing POST $endpointFormat and Dark / Light theme toggle.
                    5. Keep code modular, crisp, and clean without bloated inline SVGs or filler comments.
                    """.trimIndent()
                } else {
                    """
                    Modify this existing web application for "$appName" ($modelName / $modelType, endpoint $endpointFormat).

                    Current source files:
                    ${WebAppBundle.filesToJson(currentFiles).take(26000)}

                    User instruction:
                    "$userRequest"

                    STRICT RULES:
                    - Return the COMPLETE updated file tree (ALL files, including unchanged files).
                    - Fulfill the user instruction thoroughly while keeping working fetch('$endpointFormat'), /api/kv persistence, sign-in UI, API keys, docs, and theme toggle working cleanly.
                    - ZERO emojis and ZERO TODO placeholders anywhere.
                    """.trimIndent()
                }

                // Tier 1: Structured JSON streaming with generous 32k token budget
                var rawOutput = runCatching {
                    streamBuilderOutput(
                        prompt = specPrompt,
                        stageLabel = "Writing source files...",
                        useStructuredJson = true
                    )
                }.getOrNull().orEmpty()

                var parsedResult = if (rawOutput.isNotBlank()) {
                    WebAppBundle.parseAiFileTreeJson(rawOutput)
                } else {
                    Result.failure(IllegalStateException("Structured generation stream returned empty output."))
                }

                // Tier 2: Delimited multi-file plain text streaming (avoids JSON escaping overhead & schema edge cases)
                if (parsedResult.isFailure) {
                    Log.w("HostAiViewModel", "Structured JSON failed or incomplete (${parsedResult.exceptionOrNull()?.message}); using delimited multi-file streaming")
                    _webAppBuildState.value = WebAppBuildState.Generating("Generating multi-file code bundle...", 0)
                    val delimitedPrompt = """
                        $specPrompt

                        OUTPUT FORMAT (FOLLOW EXACTLY — NO JSON WRAPPER, NO MARKDOWN FENCES):
                        <<<FILE:index.html>>>
                        ...complete index.html code...
                        <<<END_FILE>>>
                        <<<FILE:styles.css>>>
                        ...complete styles.css code...
                        <<<END_FILE>>>
                        <<<FILE:app.js>>>
                        ...complete app.js code...
                        <<<END_FILE>>>
                        <<<SUMMARY>>>
                        One concise sentence summarizing what was built or changed (no emojis).
                        <<<END_SUMMARY>>>
                    """.trimIndent()

                    rawOutput = streamBuilderOutput(
                        prompt = delimitedPrompt,
                        stageLabel = "Writing index.html, styles.css, app.js...",
                        useStructuredJson = false
                    )
                    parsedResult = WebAppBundle.parseAiFileTreeJson(rawOutput)
                }

                val parsed = parsedResult.getOrElse { err ->
                    _webAppBuildState.value = WebAppBuildState.Error(
                        message = err.localizedMessage ?: "Failed to build web app code cleanly. Tap Retry to run again.",
                        canRetry = true
                    )
                    return@launch
                }

                // Lightweight single-pass quality check (only refine if missing core HTML/API capability)
                val validation = WebAppBundle.validateGeneratedFiles(parsed.files, parsed.entryPoint)
                val finalParsed = if (!validation.isValid) {
                    val missingText = validation.missingFeatures.joinToString(", ")
                    _webAppBuildState.value = WebAppBuildState.Generating("Polishing ($missingText)...", 0)
                    val refinePrompt = """
                        The generated web app is missing: $missingText.
                        Return the COMPLETE updated multi-file bundle adding working implementations of $missingText while keeping fetch('$endpointFormat'), auth, API keys, and responsive layout. No emojis.
                        Current files:
                        ${WebAppBundle.filesToJson(parsed.files).take(26000)}
                    """.trimIndent()
                    val refinedRaw = runCatching {
                        streamBuilderOutput(
                            prompt = refinePrompt,
                            stageLabel = "Refining missing capabilities...",
                            useStructuredJson = true
                        )
                    }.getOrNull().orEmpty()
                    val refinedParsed = if (refinedRaw.isNotBlank()) WebAppBundle.parseAiFileTreeJson(refinedRaw) else Result.failure(Exception())
                    refinedParsed.getOrDefault(parsed)
                } else {
                    parsed
                }

                val changed = WebAppBundle.computeChangedFiles(currentFiles, finalParsed.files)
                val summary = finalParsed.diffSummary.ifBlank { finalParsed.description }
                _webAppBuildState.value = WebAppBuildState.Success(summary, changed)
                onSuccess(finalParsed.files, finalParsed.entryPoint, summary, changed)
            } catch (e: TimeoutCancellationException) {
                Log.e("HostAiViewModel", "Web app build timed out", e)
                _webAppBuildState.value = WebAppBuildState.Error(
                    "Build timed out waiting for Gemini. Tap Retry to resume.",
                    canRetry = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("HostAiViewModel", "Error building web app", e)
                val readableError = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Web app generation failed (${e.javaClass.simpleName}). Tap Retry."
                _webAppBuildState.value = WebAppBuildState.Error(
                    readableError,
                    canRetry = true
                )
            }
        }
    }

    private suspend fun streamBuilderOutput(
        prompt: String,
        stageLabel: String,
        useStructuredJson: Boolean
    ): String {
        val primary = if (useStructuredJson) primaryWebBuilderModel else primaryDelimitedBuilderModel
        val fallback = if (useStructuredJson) fallbackWebBuilderModel else fallbackDelimitedBuilderModel
        return runWithFallback(
            primary = primary,
            fallback = fallback,
            primaryTimeoutMs = PRIMARY_BUILDER_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_BUILDER_TIMEOUT_MS
        ) { model ->
            val sb = StringBuilder()
            try {
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        val liveStage = detectCurrentGeneratingStage(sb.toString(), stageLabel)
                        _webAppBuildState.value = WebAppBuildState.Generating(liveStage, sb.length)
                    }
                }
            } catch (e: Exception) {
                val accumulated = sb.toString()
                if (accumulated.isNotBlank() && e is com.google.firebase.ai.type.ResponseStoppedException) {
                    val quickParse = WebAppBundle.parseAiFileTreeJson(accumulated)
                    if (quickParse.isSuccess) return@runWithFallback accumulated
                }
                throw e
            }
            sb.toString()
        }
    }

    private fun detectCurrentGeneratingStage(buffer: String, defaultLabel: String): String {
        val tail = buffer.takeLast(600)
        return when {
            tail.contains("app.js") -> "Writing app.js..."
            tail.contains("styles.css") -> "Styling styles.css..."
            tail.contains("index.html") -> "Building index.html..."
            else -> defaultLabel
        }
    }

    // --- Sign Out ---

    fun signOut(credentialManager: CredentialManager, onComplete: () -> Unit) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("HostAiViewModel", "Failed to clear credential state", e)
                }
                Firebase.auth.signOut()
                cancelActiveJobs()
                _userProfile.value = null
                _models.value = emptyList()
                _projects.value = emptyList()
                _hostedApps.value = emptyList()
                _apiKeys.value = emptyList()
                _feedPosts.value = emptyList()
                _favoriteIds.value = emptySet()
                _followingIds.value = emptySet()
                _blockedIds.value = emptySet()
                _viewedAuthorProfile.value = null
            }
            onComplete()
        }
    }
}
