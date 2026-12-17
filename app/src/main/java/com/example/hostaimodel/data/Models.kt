package com.example.hostaimodel.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

const val DEFAULT_CLOUD_STORAGE_LIMIT_BYTES: Long = 2000L * 1024L * 1024L * 1024L

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val cloudStorageUsedBytes: Long = 0L,
    val cloudStorageLimitBytes: Long = DEFAULT_CLOUD_STORAGE_LIMIT_BYTES,
    val postsCount: Int = 0,
    val darkThemeOverride: String = "system",
    val notificationsEnabled: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    val postsCount: Int = 0,
    val followersCount: Int = 0,
    val followingCount: Int = 0
)

@Keep
@IgnoreExtraProperties
data class AiModelItem(
    @DocumentId val modelId: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = "LLM",
    val size: String = "4.2 GB",
    val sizeBytes: Long = 4509715660L,
    val source: String = "Hugging Face",
    val sourceUrl: String = "",
    val downloadUrl: String = "",
    val status: String = "completed",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val version: String = "1.0.0",
    val checksum: String = "",
    val description: String = ""
)

@Keep
@IgnoreExtraProperties
data class SkillItem(
    val id: String = "",
    val name: String = "",
    val type: String = "code",
    val code: String = "",
    val description: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Keep
@IgnoreExtraProperties
data class ApiKey(
    @DocumentId val keyId: String = "",
    val userId: String = "",
    val projectId: String = "",
    val name: String = "",
    val keyMasked: String = "",
    val fullKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val lastUsed: Timestamp? = null,
    val usageCount: Int = 0,
    val rateLimit: Int = 60,
    @get:PropertyName("isActive")
    @field:PropertyName("isActive")
    val isActive: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class WebAppFile(
    val path: String = "",
    val content: String = ""
)

@Keep
@IgnoreExtraProperties
data class WebAppVersion(
    val version: Int = 1,
    val entryPoint: String = "index.html",
    val files: List<WebAppFile> = emptyList(),
    val modifiedBy: String = "ai",
    val summary: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

@Keep
@IgnoreExtraProperties
data class ProjectItem(
    @DocumentId val projectId: String = "",
    val userId: String = "",
    val modelId: String = "",
    val name: String = "",
    val status: String = "hosted",
    val modelName: String = "",
    val displayName: String = "",
    val description: String = "",
    val version: String = "1.0.0",
    val tags: List<String> = emptyList(),
    val modelType: String = "LLM",
    val visibility: String = "Public",
    val apiEndpointFormat: String = "/v1/chat/completions",
    val rateLimit: Int = 60,
    val authRequired: Boolean = true,
    val maxTokens: Int = 2048,
    val temperature: Double = 0.7,
    val customParameters: Map<String, String> = emptyMap(),
    val skills: List<SkillItem> = emptyList(),
    val webAppUrl: String = "",
    val htmlCode: String = "",
    val webAppEntryPoint: String = "index.html",
    val webAppFiles: List<WebAppFile> = emptyList(),
    val webAppVersion: Int = 1,
    val clonedFromAuthor: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HostedApp(
    @DocumentId val appId: String = "",
    val projectId: String = "",
    val userId: String = "",
    val name: String = "",
    val modelName: String = "",
    val modelType: String = "LLM",
    val url: String = "",
    val customDomain: String = "",
    val status: String = "live",
    val requestsToday: Int = 0,
    val totalRequests: Int = 0,
    val monetizeEnabled: Boolean = false,
    val pricePerRequest: Double = 0.001,
    val subscriptionPrice: Double = 9.99,
    val htmlCode: String = "",
    val webAppEntryPoint: String = "index.html",
    val webAppFiles: List<WebAppFile> = emptyList(),
    val webAppVersion: Int = 1,
    val feedPostId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeedPost(
    @DocumentId val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorPhotoUrl: String = "",
    val webAppId: String = "",
    val projectId: String = "",
    val title: String = "",
    val description: String = "",
    val tags: List<String> = emptyList(),
    val category: String = "Chatbot",
    val thumbnailUrl: String = "",
    val webAppUrl: String = "",
    val htmlCode: String = "",
    val webAppEntryPoint: String = "index.html",
    val webAppFiles: List<WebAppFile> = emptyList(),
    val webAppVersion: Int = 1,
    val modelName: String = "",
    val modelType: String = "LLM",
    val license: String = "MIT",
    val allowClone: Boolean = true,
    val allowUse: Boolean = true,
    val showApiKeySetup: Boolean = false,
    @get:PropertyName("isActive")
    @field:PropertyName("isActive")
    val isActive: Boolean = true,
    @get:PropertyName("isRemoved")
    @field:PropertyName("isRemoved")
    val isRemoved: Boolean = false,
    val viewCount: Long = 0L,
    val cloneCount: Long = 0L,
    val favoriteCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteEntry(
    @DocumentId val postId: String = "",
    @ServerTimestamp val favoritedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostReport(
    @DocumentId val reportId: String = "",
    val reporterId: String = "",
    val postId: String = "",
    val reason: String = "",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null
)
