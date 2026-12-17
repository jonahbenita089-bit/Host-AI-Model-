package com.example.hostaimodel.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class HostAiRepository(context: Context) {
    private val appContext = context.applicationContext
    private val dbId = appContext.getString(R.string.firestore_database_id)
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(dbId)
    private val auth = Firebase.auth

    val currentUserId: String?
        get() = auth.currentUser?.uid

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User not signed in")

    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    // --- Real-time Observation Flows ---

    fun observeUserProfile(uid: String?): Flow<UserProfile?> {
        if (uid.isNullOrBlank()) return flowOf(null)
        val path = "users/$uid"
        return firestore.collection("users").document(uid)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, estimate)?.let {
                        if (it.userId.isBlank()) it.copy(userId = uid) else it
                    }
                } else null
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, path)
                emit(null)
            }
    }

    fun observePublicProfile(authorId: String): Flow<PublicProfile?> {
        if (authorId.isBlank() || currentUserId == null) return flowOf(null)
        val path = "publicProfiles/$authorId"
        return firestore.collection("publicProfiles").document(authorId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(PublicProfile::class.java, estimate)?.let {
                        if (it.userId.isBlank()) it.copy(userId = authorId) else it
                    }
                } else null
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, path)
                emit(null)
            }
    }

    fun observeModels(uid: String?): Flow<List<AiModelItem>> {
        if (uid.isNullOrBlank()) return flowOf(emptyList())
        val path = "models"
        return firestore.collection(path)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { it.toObject(AiModelItem::class.java, estimate) }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observeProjects(uid: String?): Flow<List<ProjectItem>> {
        if (uid.isNullOrBlank()) return flowOf(emptyList())
        val path = "projects"
        return firestore.collection(path)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { it.toObject(ProjectItem::class.java, estimate) }
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observeHostedApps(uid: String?): Flow<List<HostedApp>> {
        if (uid.isNullOrBlank()) return flowOf(emptyList())
        val path = "hostedApps"
        return firestore.collection(path)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { it.toObject(HostedApp::class.java, estimate) }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observeApiKeys(uid: String?): Flow<List<ApiKey>> {
        if (uid.isNullOrBlank()) return flowOf(emptyList())
        val path = "apiKeys"
        return firestore.collection(path)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { it.toObject(ApiKey::class.java, estimate) }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observeFeedPosts(uid: String?): Flow<List<FeedPost>> {
        if (uid.isNullOrBlank()) return flowOf(emptyList())
        val path = "feedPosts"
        return firestore.collection(path)
            .whereEqualTo("isActive", true)
            .whereEqualTo("isRemoved", false)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { it.toObject(FeedPost::class.java, estimate) }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observeFavoriteIds(uid: String?): Flow<Set<String>> {
        if (uid.isNullOrBlank()) return flowOf(emptySet())
        val path = "users/$uid/favorites"
        return firestore.collection("users").document(uid).collection("favorites")
            .snapshots()
            .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptySet())
            }
    }

    fun observeFollowingIds(uid: String?): Flow<Set<String>> {
        if (uid.isNullOrBlank()) return flowOf(emptySet())
        val path = "users/$uid/following"
        return firestore.collection("users").document(uid).collection("following")
            .snapshots()
            .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptySet())
            }
    }

    fun observeBlockedIds(uid: String?): Flow<Set<String>> {
        if (uid.isNullOrBlank()) return flowOf(emptySet())
        val path = "users/$uid/blocked"
        return firestore.collection("users").document(uid).collection("blocked")
            .snapshots()
            .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, path)
                emit(emptySet())
            }
    }

    // --- User Profile Mutations ---

    suspend fun ensureUserProfiles(): Result<UserProfile> {
        var step = "init"
        var currentPath = "users/${currentUserId}"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val userRef = firestore.collection("users").document(uid)
            val publicRef = firestore.collection("publicProfiles").document(uid)

            step = "read_user_profile"
            currentPath = "users/$uid"
            val snapshot = userRef.get().await()
            val profile = if (snapshot.exists()) {
                val parsed = snapshot.toObject(UserProfile::class.java, estimate)
                    ?: UserProfile(userId = uid)
                val storedUserId = snapshot.getString("userId")
                val storedLimit = snapshot.getLong("cloudStorageLimitBytes")
                val storedUsed = snapshot.getLong("cloudStorageUsedBytes")
                if (storedUserId != uid || parsed.userId != uid || storedLimit == null || storedLimit <= 0L || storedUsed == null || storedUsed < 0L) {
                    val repaired = parsed.copy(
                        userId = uid,
                        displayName = parsed.displayName.take(120),
                        email = parsed.email.take(200),
                        phoneNumber = parsed.phoneNumber.take(40),
                        photoUrl = parsed.photoUrl.take(1000),
                        bio = parsed.bio.take(300),
                        cloudStorageUsedBytes = (storedUsed ?: parsed.cloudStorageUsedBytes).coerceAtLeast(0L),
                        cloudStorageLimitBytes = (storedLimit ?: parsed.cloudStorageLimitBytes).coerceAtLeast(DEFAULT_CLOUD_STORAGE_LIMIT_BYTES)
                    )
                    step = "repair_user_profile"
                    userRef.set(repaired).await()
                    repaired
                } else {
                    parsed
                }
            } else {
                val created = UserProfile(
                    userId = uid,
                    displayName = (user?.displayName?.takeIf { it.isNotBlank() } ?: "AI Engineer").take(120),
                    email = (user?.email ?: "").take(200),
                    phoneNumber = "",
                    photoUrl = (user?.photoUrl?.toString() ?: "").take(1000),
                    bio = "Building & hosting AI web apps",
                    cloudStorageUsedBytes = 0L,
                    cloudStorageLimitBytes = DEFAULT_CLOUD_STORAGE_LIMIT_BYTES,
                    postsCount = 0,
                    darkThemeOverride = "system",
                    notificationsEnabled = true
                )
                step = "create_user_profile"
                userRef.set(created).await()
                created
            }

            step = "read_public_profile"
            currentPath = "publicProfiles/$uid"
            val publicSnap = publicRef.get().await()
            if (!publicSnap.exists()) {
                val publicProfile = PublicProfile(
                    userId = uid,
                    displayName = profile.displayName.ifBlank { "AI Engineer" }.take(120),
                    photoUrl = profile.photoUrl.take(1000),
                    bio = profile.bio.take(300),
                    postsCount = profile.postsCount.coerceAtLeast(0),
                    followersCount = 0,
                    followingCount = 0
                )
                step = "create_public_profile"
                publicRef.set(publicProfile).await()
            } else if (publicSnap.getString("userId") != uid) {
                val existingPublic = publicSnap.toObject(PublicProfile::class.java, estimate)
                    ?: PublicProfile(userId = uid)
                val repairedPublic = existingPublic.copy(
                    userId = uid,
                    displayName = existingPublic.displayName.ifBlank { profile.displayName.ifBlank { "AI Engineer" } }.take(120),
                    photoUrl = existingPublic.photoUrl.take(1000),
                    bio = existingPublic.bio.take(300)
                )
                step = "repair_public_profile"
                publicRef.set(repairedPublic).await()
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$currentPath ($step)")
            val uidTag = currentUserId?.take(6) ?: "null"
            Result.failure(IllegalStateException("[$step on $currentPath | uid=$uidTag | db=$dbId] ${e.localizedMessage ?: e.message}", e))
        }
    }

    suspend fun updateUserSettings(
        displayName: String? = null,
        bio: String? = null,
        darkThemeOverride: String? = null,
        notificationsEnabled: Boolean? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            ensureUserProfiles().getOrThrow()
            val userUpdates = mutableMapOf<String, Any>()
            val publicUpdates = mutableMapOf<String, Any>()
            displayName?.let {
                userUpdates["displayName"] = it.take(120)
                publicUpdates["displayName"] = it.take(120)
            }
            bio?.let {
                userUpdates["bio"] = it.take(300)
                publicUpdates["bio"] = it.take(300)
            }
            darkThemeOverride?.let { userUpdates["darkThemeOverride"] = it.take(20) }
            notificationsEnabled?.let { userUpdates["notificationsEnabled"] = it }

            if (userUpdates.isNotEmpty()) {
                firestore.collection("users").document(uid)
                    .set(userUpdates, SetOptions.merge()).await()
            }
            if (publicUpdates.isNotEmpty()) {
                firestore.collection("publicProfiles").document(uid)
                    .set(publicUpdates, SetOptions.merge()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${currentUserId}")
            Result.failure(e)
        }
    }

    // --- Model Mutations ---

    suspend fun downloadModel(model: AiModelItem): Result<AiModelItem> {
        var step = "ensure_profile"
        var currentPath = "users/${currentUserId}"
        return try {
            val uid = requireUserId()
            val profile = ensureUserProfiles().getOrThrow()
            val userRef = firestore.collection("users").document(uid)

            step = "read_user_quota"
            currentPath = "users/$uid"
            val userSnap = userRef.get().await()
            val currentUsed = (userSnap.getLong("cloudStorageUsedBytes") ?: profile.cloudStorageUsedBytes).coerceAtLeast(0L)
            val limit = (userSnap.getLong("cloudStorageLimitBytes") ?: profile.cloudStorageLimitBytes).coerceAtLeast(1L)
            val safeSizeBytes = model.sizeBytes.coerceAtLeast(0L)
            if (currentUsed + safeSizeBytes > limit) {
                return Result.failure(IllegalStateException("Insufficient cloud storage space (2000 GB limit reached)."))
            }

            val docRef = firestore.collection("models").document()
            val newModel = model.copy(
                modelId = docRef.id,
                userId = uid,
                name = model.name.trim().ifBlank { "AI Model" }.take(200),
                type = model.type.trim().ifBlank { "LLM" }.take(60),
                size = model.size.trim().ifBlank { "1.0 GB" }.take(40),
                sizeBytes = safeSizeBytes,
                source = model.source.trim().ifBlank { "Web" }.take(100),
                status = "completed",
                checksum = model.checksum.ifBlank { "sha256:" + UUID.randomUUID().toString().replace("-", "") }
            )

            step = "create_model"
            currentPath = "models/${docRef.id}"
            docRef.set(newModel).await()

            step = "update_storage_quota"
            currentPath = "users/$uid"
            val updatedProfile = profile.copy(
                userId = uid,
                displayName = profile.displayName.take(120),
                email = profile.email.take(200),
                phoneNumber = profile.phoneNumber.take(40),
                photoUrl = profile.photoUrl.take(1000),
                bio = profile.bio.take(300),
                cloudStorageUsedBytes = currentUsed + safeSizeBytes,
                cloudStorageLimitBytes = limit,
                postsCount = profile.postsCount.coerceAtLeast(0),
                darkThemeOverride = profile.darkThemeOverride.ifBlank { "system" }.take(20)
            )
            userRef.set(updatedProfile).await()

            Result.success(newModel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$currentPath ($step)")
            val msg = e.localizedMessage ?: e.message ?: "Download failed"
            val uidTag = currentUserId?.take(6) ?: "null"
            val detailed = if (msg.startsWith("[")) msg else "[$step on $currentPath | uid=$uidTag | db=$dbId] $msg"
            Result.failure(IllegalStateException(detailed, e))
        }
    }

    suspend fun deleteModel(model: AiModelItem): Result<Unit> {
        return try {
            val uid = requireUserId()
            val userRef = firestore.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val currentUsed = (userSnap.getLong("cloudStorageUsedBytes") ?: 0L).coerceAtLeast(0L)
            val updatedUsed = (currentUsed - model.sizeBytes).coerceAtLeast(0L)

            val batch = firestore.batch()
            batch.delete(firestore.collection("models").document(model.modelId))
            if (userSnap.exists() && userSnap.getString("userId") == uid) {
                batch.update(userRef, "cloudStorageUsedBytes", updatedUsed)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "models/${model.modelId}")
            Result.failure(e)
        }
    }

    // --- Project & Hosted App Mutations ---

    suspend fun saveOrPublishProject(
        project: ProjectItem,
        publishHosted: Boolean,
        customDomain: String = ""
    ): Result<PublishResult> {
        return try {
            val uid = requireUserId()
            val isNew = project.projectId.isBlank()
            val projRef = if (isNew) firestore.collection("projects").document()
            else firestore.collection("projects").document(project.projectId)

            val slug = project.name.lowercase()
                .replace(Regex("[^a-z0-9-]"), "-")
                .replace(Regex("-+"), "-")
                .trim('-')
                .ifBlank { "ai-app-${projRef.id.take(6).lowercase()}" }
            val resolvedUrl = project.webAppUrl.ifBlank { "https://$slug.hostaimodel.app" }.take(500)

            val safeName = project.name.trim().ifBlank { project.displayName.ifBlank { "AI Web App" } }.take(200)
            val cleanFiles = project.webAppFiles.take(30).map {
                it.copy(path = WebAppBundle.sanitizeRelativePath(it.path).take(160), content = it.content.take(150000))
            }.filter { it.path.isNotBlank() }
            val safeEntry = WebAppBundle.sanitizeRelativePath(project.webAppEntryPoint).ifBlank { "index.html" }
            val compiledHtml = if (cleanFiles.isNotEmpty()) {
                WebAppBundle.compileSelfContainedHtml(cleanFiles, safeEntry).take(350000)
            } else {
                project.htmlCode.take(350000)
            }
            val projectToSave = project.copy(
                projectId = projRef.id,
                userId = uid,
                name = safeName,
                displayName = project.displayName.ifBlank { safeName }.take(200),
                status = if (publishHosted) "hosted" else project.status.ifBlank { "draft" },
                webAppUrl = resolvedUrl,
                htmlCode = compiledHtml,
                webAppEntryPoint = safeEntry,
                webAppFiles = cleanFiles,
                webAppVersion = project.webAppVersion.coerceAtLeast(1),
                skills = project.skills.take(100),
                createdAt = project.createdAt ?: Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            projRef.set(projectToSave).await()

            var hostedAppResult: HostedApp? = null
            var apiKeyResult: ApiKey? = null

            if (publishHosted) {
                val existingHostedSnap = firestore.collection("hostedApps")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("projectId", projRef.id)
                    .get()
                    .await()
                val existingHosted = existingHostedSnap.documents.firstOrNull()?.toObject(HostedApp::class.java, estimate)
                val appRef = if (existingHosted != null) {
                    firestore.collection("hostedApps").document(existingHosted.appId)
                } else {
                    firestore.collection("hostedApps").document()
                }
                val hostedApp = (existingHosted ?: HostedApp()).copy(
                    appId = appRef.id,
                    projectId = projRef.id,
                    userId = uid,
                    name = projectToSave.displayName.ifBlank { projectToSave.name }.take(200),
                    modelName = projectToSave.modelName,
                    modelType = projectToSave.modelType,
                    url = resolvedUrl,
                    customDomain = customDomain,
                    status = "live",
                    htmlCode = projectToSave.htmlCode,
                    webAppEntryPoint = projectToSave.webAppEntryPoint,
                    webAppFiles = projectToSave.webAppFiles,
                    webAppVersion = projectToSave.webAppVersion
                )
                appRef.set(hostedApp).await()
                hostedAppResult = hostedApp

                val existingKeys = firestore.collection("apiKeys")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("projectId", projRef.id)
                    .get()
                    .await()
                if (existingKeys.isEmpty) {
                    apiKeyResult = createApiKeyInternal(uid, projRef.id, "${projectToSave.name} Default Key", projectToSave.rateLimit)
                } else {
                    apiKeyResult = existingKeys.documents.firstOrNull()?.toObject(ApiKey::class.java, estimate)
                }
            }

            Result.success(PublishResult(project = projectToSave, hostedApp = hostedAppResult, apiKey = apiKeyResult))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "projects")
            Result.failure(e)
        }
    }

    suspend fun cloneProject(project: ProjectItem): Result<ProjectItem> {
        return try {
            val uid = requireUserId()
            val docRef = firestore.collection("projects").document()
            val cloned = project.copy(
                projectId = docRef.id,
                userId = uid,
                name = "${project.name} (Copy)".take(200),
                displayName = "${project.displayName.ifBlank { project.name }} (Copy)",
                status = "draft",
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            docRef.set(cloned).await()
            Result.success(cloned)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "projects")
            Result.failure(e)
        }
    }

    suspend fun renameProject(projectId: String, newName: String): Result<Unit> {
        return try {
            requireUserId()
            firestore.collection("projects").document(projectId)
                .update(mapOf("name" to newName.take(200), "displayName" to newName.take(200), "updatedAt" to Timestamp.now()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "projects/$projectId")
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            firestore.collection("projects").document(projectId).delete().await()
            // Also clean up any linked hosted apps owned by the user
            val apps = firestore.collection("hostedApps")
                .whereEqualTo("userId", uid)
                .whereEqualTo("projectId", projectId)
                .get()
                .await()
            for (doc in apps.documents) {
                doc.reference.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "projects/$projectId")
            Result.failure(e)
        }
    }

    suspend fun updateHostedApp(app: HostedApp): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updated = app.copy(userId = uid)
            firestore.collection("hostedApps").document(app.appId).set(updated).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "hostedApps/${app.appId}")
            Result.failure(e)
        }
    }

    suspend fun deleteHostedApp(app: HostedApp): Result<Unit> {
        return try {
            requireUserId()
            if (app.feedPostId.isNotBlank()) {
                firestore.collection("feedPosts").document(app.feedPostId).delete().await()
            }
            firestore.collection("hostedApps").document(app.appId).delete().await()
            if (app.projectId.isNotBlank()) {
                firestore.collection("projects").document(app.projectId)
                    .update("status", "draft").await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "hostedApps/${app.appId}")
            Result.failure(e)
        }
    }

    suspend fun recordHostedAppRequest(appId: String): Result<Unit> {
        if (appId.isBlank() || currentUserId == null) return Result.success(Unit)
        return try {
            firestore.collection("hostedApps").document(appId)
                .update(
                    mapOf(
                        "requestsToday" to FieldValue.increment(1),
                        "totalRequests" to FieldValue.increment(1)
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- API Key Mutations ---

    private suspend fun createApiKeyInternal(uid: String, projectId: String, name: String, rateLimit: Int = 60): ApiKey {
        val docRef = firestore.collection("apiKeys").document()
        val fullKey = "sk-live-" + UUID.randomUUID().toString().replace("-", "")
        val masked = "sk-live-****..." + fullKey.takeLast(4)
        val apiKey = ApiKey(
            keyId = docRef.id,
            userId = uid,
            projectId = projectId,
            name = name.ifBlank { "API Key" }.take(120),
            keyMasked = masked,
            fullKey = fullKey,
            usageCount = 0,
            rateLimit = rateLimit.coerceAtLeast(1),
            isActive = true
        )
        docRef.set(apiKey).await()
        return apiKey
    }

    suspend fun createApiKey(projectId: String, name: String): Result<ApiKey> {
        return try {
            val uid = requireUserId()
            Result.success(createApiKeyInternal(uid, projectId, name))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "apiKeys")
            Result.failure(e)
        }
    }

    suspend fun toggleApiKeyActive(keyId: String, active: Boolean): Result<Unit> {
        return try {
            requireUserId()
            firestore.collection("apiKeys").document(keyId).update("isActive", active).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "apiKeys/$keyId")
            Result.failure(e)
        }
    }

    suspend fun deleteApiKey(keyId: String): Result<Unit> {
        return try {
            requireUserId()
            firestore.collection("apiKeys").document(keyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "apiKeys/$keyId")
            Result.failure(e)
        }
    }

    // --- Community Feed Mutations ---

    suspend fun publishFeedPost(
        app: HostedApp,
        title: String,
        description: String,
        tags: List<String>,
        category: String,
        license: String,
        allowClone: Boolean,
        allowUse: Boolean,
        showApiKeySetup: Boolean
    ): Result<FeedPost> {
        return try {
            val uid = requireUserId()
            val profile = ensureUserProfiles().getOrThrow()
            val docRef = firestore.collection("feedPosts").document()
            val cleanTitle = title.trim().take(60).ifBlank { app.name.take(60).ifBlank { "AI Web App" } }
            val cleanDesc = description.trim().take(300).ifBlank { "AI Web App powered by ${app.modelName}".take(300) }
            val cleanTags = tags.map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.take(5)

            // Look up project htmlCode & VFS files if HostedApp doesn't carry them yet
            var html = app.htmlCode
            var vfsFiles = app.webAppFiles
            var entryPoint = app.webAppEntryPoint
            var appVer = app.webAppVersion
            if ((html.isBlank() || vfsFiles.isEmpty()) && app.projectId.isNotBlank()) {
                val projSnap = firestore.collection("projects").document(app.projectId).get().await()
                val projObj = projSnap.toObject(ProjectItem::class.java, estimate)
                if (html.isBlank()) html = projObj?.htmlCode.orEmpty()
                if (vfsFiles.isEmpty()) vfsFiles = projObj?.webAppFiles.orEmpty()
                if (entryPoint.isBlank()) entryPoint = projObj?.webAppEntryPoint.orEmpty()
                if (appVer <= 1 && (projObj?.webAppVersion ?: 1) > 1) {
                    appVer = projObj?.webAppVersion ?: 1
                }
            }

            val newPost = FeedPost(
                postId = docRef.id,
                authorId = uid,
                authorName = profile.displayName.ifBlank { "AI Engineer" }.take(120),
                authorPhotoUrl = profile.photoUrl.take(1000),
                webAppId = app.appId,
                projectId = app.projectId,
                title = cleanTitle,
                description = cleanDesc,
                tags = cleanTags,
                category = category.ifBlank { "Chatbot" },
                webAppUrl = app.url.take(500),
                htmlCode = html.take(350000),
                webAppEntryPoint = entryPoint.ifBlank { "index.html" },
                webAppFiles = vfsFiles.take(30),
                webAppVersion = appVer.coerceAtLeast(1),
                modelName = app.modelName,
                modelType = app.modelType,
                license = license.ifBlank { "MIT" },
                allowClone = allowClone,
                allowUse = allowUse,
                showApiKeySetup = showApiKeySetup,
                isActive = true,
                isRemoved = false
            )
            val nextPostsCount = (profile.postsCount + 1).coerceAtLeast(1)
            val batch = firestore.batch()
            batch.set(docRef, newPost)
            batch.update(firestore.collection("hostedApps").document(app.appId), "feedPostId", docRef.id)
            batch.update(firestore.collection("users").document(uid), "postsCount", nextPostsCount)
            batch.update(firestore.collection("publicProfiles").document(uid), "postsCount", nextPostsCount)
            batch.commit().await()
            Result.success(newPost)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "feedPosts")
            Result.failure(e)
        }
    }

    suspend fun unpublishFeedPost(postId: String, webAppId: String? = null): Result<Unit> {
        return try {
            val uid = requireUserId()
            ensureUserProfiles().getOrThrow()
            val batch = firestore.batch()
            batch.delete(firestore.collection("feedPosts").document(postId))
            if (!webAppId.isNullOrBlank()) {
                batch.update(firestore.collection("hostedApps").document(webAppId), "feedPostId", "")
            }
            val userRef = firestore.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val currentPosts = (userSnap.getLong("postsCount") ?: 0L).toInt()
            val nextPosts = (currentPosts - 1).coerceAtLeast(0)
            batch.update(userRef, "postsCount", nextPosts)
            batch.update(firestore.collection("publicProfiles").document(uid), "postsCount", nextPosts)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "feedPosts/$postId")
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(post: FeedPost, isCurrentlyFavorited: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val favRef = firestore.collection("users").document(uid).collection("favorites").document(post.postId)
            val postRef = firestore.collection("feedPosts").document(post.postId)
            if (isCurrentlyFavorited) {
                val nextCount = (post.favoriteCount - 1L).coerceAtLeast(0L)
                favRef.delete().await()
                postRef.update("favoriteCount", nextCount).await()
            } else {
                favRef.set(mapOf("postId" to post.postId, "favoritedAt" to Timestamp.now())).await()
                postRef.update("favoriteCount", post.favoriteCount + 1L).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "feedPosts/${post.postId}")
            Result.failure(e)
        }
    }

    suspend fun incrementViewCount(postId: String): Result<Unit> {
        return try {
            requireUserId()
            firestore.collection("feedPosts").document(postId)
                .update("viewCount", FieldValue.increment(1))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "feedPosts/$postId")
            Result.failure(e)
        }
    }

    suspend fun clonePost(post: FeedPost, userHasModel: Boolean): Result<CloneOutcome> {
        return try {
            val uid = requireUserId()
            val newProjRef = firestore.collection("projects").document()
            val slug = (post.title.lowercase().replace(Regex("[^a-z0-9-]"), "-").trim('-').ifBlank { "cloned-app" }) + "-" + newProjRef.id.take(5).lowercase()
            val newUrl = "https://$slug.hostaimodel.app".take(500)
            val status = if (userHasModel) "hosted" else "needs_model"
            val safeTitle = post.title.ifBlank { "Cloned AI App" }
            val safeHtml = post.htmlCode.take(499000)

            val clonedProject = ProjectItem(
                projectId = newProjRef.id,
                userId = uid,
                name = "${safeTitle} (Clone)".take(200),
                displayName = safeTitle.take(200),
                description = post.description,
                tags = post.tags.take(5),
                status = status,
                webAppUrl = newUrl,
                htmlCode = safeHtml.take(350000),
                webAppEntryPoint = post.webAppEntryPoint.ifBlank { "index.html" },
                webAppFiles = post.webAppFiles.take(30),
                webAppVersion = post.webAppVersion.coerceAtLeast(1),
                modelName = post.modelName,
                modelType = post.modelType,
                clonedFromAuthor = post.authorName
            )
            newProjRef.set(clonedProject).await()

            var hostedApp: HostedApp? = null
            if (userHasModel) {
                val appRef = firestore.collection("hostedApps").document()
                hostedApp = HostedApp(
                    appId = appRef.id,
                    projectId = newProjRef.id,
                    userId = uid,
                    name = safeTitle.take(200),
                    modelName = post.modelName,
                    modelType = post.modelType,
                    url = newUrl,
                    status = "live",
                    htmlCode = safeHtml.take(350000),
                    webAppEntryPoint = post.webAppEntryPoint.ifBlank { "index.html" },
                    webAppFiles = post.webAppFiles.take(30),
                    webAppVersion = post.webAppVersion.coerceAtLeast(1)
                )
                appRef.set(hostedApp).await()
            }
            val apiKey = createApiKeyInternal(uid, newProjRef.id, "${post.title} Clone Key")
            firestore.collection("feedPosts").document(post.postId)
                .update("cloneCount", post.cloneCount + 1L)
                .await()

            Result.success(CloneOutcome(clonedProject, hostedApp, apiKey, userHasModel))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "projects")
            Result.failure(e)
        }
    }

    suspend fun toggleFollow(authorId: String, isCurrentlyFollowing: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (uid == authorId) return Result.success(Unit)
            val myFollowingRef = firestore.collection("users").document(uid).collection("following").document(authorId)
            val theirFollowerRef = firestore.collection("users").document(authorId).collection("followers").document(uid)
            val authorPublicRef = firestore.collection("publicProfiles").document(authorId)
            val myPublicRef = firestore.collection("publicProfiles").document(uid)

            val authorSnap = authorPublicRef.get().await()
            val currentFollowers = (authorSnap.getLong("followersCount") ?: 0L).toInt()
            val mySnap = myPublicRef.get().await()
            val currentFollowing = (mySnap.getLong("followingCount") ?: 0L).toInt()

            if (isCurrentlyFollowing) {
                myFollowingRef.delete().await()
                theirFollowerRef.delete().await()
                if (authorSnap.exists()) {
                    authorPublicRef.update("followersCount", (currentFollowers - 1).coerceAtLeast(0)).await()
                }
                if (mySnap.exists()) {
                    myPublicRef.update("followingCount", (currentFollowing - 1).coerceAtLeast(0)).await()
                }
            } else {
                val now = Timestamp.now()
                myFollowingRef.set(mapOf("followedId" to authorId, "followedAt" to now)).await()
                theirFollowerRef.set(mapOf("followerId" to uid, "followedAt" to now)).await()
                if (authorSnap.exists()) {
                    authorPublicRef.update("followersCount", currentFollowers + 1).await()
                }
                if (mySnap.exists()) {
                    myPublicRef.update("followingCount", currentFollowing + 1).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$authorId/followers")
            Result.failure(e)
        }
    }

    suspend fun reportPost(postId: String, reason: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = firestore.collection("reports").document()
            val report = PostReport(
                reportId = docRef.id,
                reporterId = uid,
                postId = postId,
                reason = reason.trim().take(500).ifBlank { "Inappropriate content" },
                status = "pending"
            )
            docRef.set(report).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    suspend fun blockUser(blockedUserId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (uid == blockedUserId) return Result.success(Unit)
            firestore.collection("users").document(uid).collection("blocked").document(blockedUserId)
                .set(mapOf("blockedUserId" to blockedUserId, "blockedAt" to Timestamp.now()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${currentUserId}/blocked/$blockedUserId")
            Result.failure(e)
        }
    }
}

data class PublishResult(
    val project: ProjectItem,
    val hostedApp: HostedApp?,
    val apiKey: ApiKey?
)

data class CloneOutcome(
    val project: ProjectItem,
    val hostedApp: HostedApp?,
    val apiKey: ApiKey,
    val isLiveReady: Boolean
)
