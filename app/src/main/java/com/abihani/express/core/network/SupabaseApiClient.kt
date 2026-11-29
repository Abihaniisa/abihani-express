package com.abihani.express.core.network

import android.content.Context
import android.content.SharedPreferences
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

@Serializable
data class AuthSession(
    val accessToken: String = "",
    val refreshToken: String = "",
    val userId: String = "",
    val email: String = ""
)

class SupabaseApiClient(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("abihani_session_prefs", Context.MODE_PRIVATE)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun getSession(): AuthSession? {
        val raw = prefs.getString("session_json", null) ?: return null
        return runCatching { json.decodeFromString<AuthSession>(raw) }.getOrNull()
    }

    fun saveSession(session: AuthSession?) {
        if (session == null || session.accessToken.isBlank()) {
            prefs.edit().remove("session_json").apply()
        } else {
            prefs.edit().putString("session_json", json.encodeToString(session)).apply()
        }
    }

    private fun authBearer(): String {
        val token = getSession()?.accessToken
        return if (!token.isNullOrBlank()) "Bearer $token" else "Bearer ${AppConfig.SUPABASE_ANON_KEY}"
    }

    private fun baseHeaders(builder: Request.Builder) {
        builder.header("apikey", AppConfig.SUPABASE_ANON_KEY)
        builder.header("Authorization", authBearer())
    }

    suspend fun signUpWithEmail(email: String, password: String, fullName: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("email", email.trim())
                    put("password", password)
                    put("data", buildJsonObject {
                        put("full_name", fullName.trim())
                    })
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/auth/v1/signup")
                    .header("apikey", AppConfig.SUPABASE_ANON_KEY)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Sign up failed"))
                    val obj = json.parseToJsonElement(bodyStr).jsonObject
                    val userObj = obj["user"]?.jsonObject
                    val session = AuthSession(
                        accessToken = obj["access_token"]?.jsonPrimitive?.content ?: "",
                        refreshToken = obj["refresh_token"]?.jsonPrimitive?.content ?: "",
                        userId = userObj?.get("id")?.jsonPrimitive?.content ?: "",
                        email = userObj?.get("email")?.jsonPrimitive?.content ?: email.trim()
                    )
                    if (session.accessToken.isNotBlank()) saveSession(session)
                    session
                }
            }
        }

    suspend fun signInWithEmail(email: String, password: String): Result<AuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("email", email.trim())
                    put("password", password)
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/auth/v1/token?grant_type=password")
                    .header("apikey", AppConfig.SUPABASE_ANON_KEY)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Invalid email or password"))
                    val obj = json.parseToJsonElement(bodyStr).jsonObject
                    val userObj = obj["user"]?.jsonObject
                    val session = AuthSession(
                        accessToken = obj["access_token"]?.jsonPrimitive?.content ?: error("Missing access token"),
                        refreshToken = obj["refresh_token"]?.jsonPrimitive?.content ?: "",
                        userId = userObj?.get("id")?.jsonPrimitive?.content ?: "",
                        email = userObj?.get("email")?.jsonPrimitive?.content ?: email.trim()
                    )
                    saveSession(session)
                    session
                }
            }
        }

    suspend fun requestPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("email", email.trim()) }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/auth/v1/recover")
                .header("apikey", AppConfig.SUPABASE_ANON_KEY)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Password recovery request failed"))
            }
        }
    }

    fun signOut() {
        saveSession(null)
    }

    suspend fun getProfile(userId: String): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.$userId&select=*")
                .also { baseHeaders(it) }
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Could not load profile"))
                json.decodeFromString<List<UserProfile>>(bodyStr).firstOrNull() ?: error("Profile not found")
            }
        }
    }

    suspend fun updateProfile(profile: UserProfile): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("full_name", profile.fullName)
                put("username", profile.username ?: "")
                put("bio", profile.bio)
                put("profile_location", profile.profileLocation)
                put("whatsapp_number", profile.whatsappNumber)
                profile.avatarUrl?.let { put("avatar_url", it) }
            }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.${profile.id}")
                .also { baseHeaders(it) }
                .header("Prefer", "return=representation")
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to update profile"))
                json.decodeFromString<List<UserProfile>>(bodyStr).firstOrNull() ?: profile
            }
        }
    }

    suspend fun updateFcmToken(userId: String, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("fcm_token", token) }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.$userId")
                .also { baseHeaders(it) }
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Failed to register push token")
            }
        }
    }

    suspend fun getFollowedSellerIds(followerId: String): Set<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/follows?follower_id=eq.$followerId&select=following_id")
                .also { baseHeaders(it) }
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext emptySet()
                val arr = json.parseToJsonElement(bodyStr).jsonArray
                arr.mapNotNull { it.jsonObject["following_id"]?.jsonPrimitive?.content }.toSet()
            }
        }.getOrDefault(emptySet())
    }

    suspend fun toggleFollow(followerId: String, targetSellerId: String, currentlyFollowing: Boolean): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (currentlyFollowing) {
                    val req = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/follows?follower_id=eq.$followerId&following_id=eq.$targetSellerId")
                        .also { baseHeaders(it) }
                        .delete()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Unfollow failed"))
                    }
                    false
                } else {
                    val payload = buildJsonObject {
                        put("follower_id", followerId)
                        put("following_id", targetSellerId)
                    }
                    val req = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/follows")
                        .also { baseHeaders(it) }
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Follow failed"))
                    }
                    true
                }
            }
        }

    suspend fun fetchPostsWithSellers(currentUserId: String? = null): Result<List<ProductPost>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val postsReq = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/posts?is_hidden=eq.false&order=created_at.desc&limit=100")
                    .also { baseHeaders(it) }
                    .get()
                    .build()

                val profilesReq = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?select=id,full_name,username,avatar_url,profile_location,whatsapp_number,is_seller_approved,followers_count")
                    .also { baseHeaders(it) }
                    .get()
                    .build()

                val likedPostIds = mutableSetOf<String>()
                if (!currentUserId.isNullOrBlank()) {
                    val likesReq = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/post_likes?user_id=eq.$currentUserId&select=post_id")
                        .also { baseHeaders(it) }
                        .get()
                        .build()
                    client.newCall(likesReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val arr = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonArray
                            arr.mapNotNullTo(likedPostIds) { it.jsonObject["post_id"]?.jsonPrimitive?.content }
                        }
                    }
                }

                val followedIds = if (!currentUserId.isNullOrBlank()) getFollowedSellerIds(currentUserId) else emptySet()

                val profilesMap = mutableMapOf<String, UserProfile>()
                client.newCall(profilesReq).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load sellers"))
                    json.decodeFromString<List<UserProfile>>(bodyStr).forEach { profilesMap[it.id] = it }
                }

                client.newCall(postsReq).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load marketplace feed"))
                    val rawPosts = json.decodeFromString<List<ProductPost>>(bodyStr)
                    rawPosts.map { post ->
                        val seller = profilesMap[post.authorId]
                        post.copy(
                            sellerName = seller?.displayName() ?: "Seller",
                            sellerUsername = seller?.username ?: "seller",
                            sellerAvatarUrl = seller?.avatarUrl,
                            sellerProfileLocation = seller?.profileLocation ?: "",
                            sellerWhatsappNumber = seller?.whatsappNumber ?: "",
                            sellerApproved = seller?.isSellerApproved ?: false,
                            sellerFollowersCount = seller?.followersCount ?: 0,
                            isLikedByMe = likedPostIds.contains(post.id),
                            isFollowedByMe = followedIds.contains(post.authorId)
                        )
                    }
                }
            }
        }

    suspend fun createPost(
        authorId: String,
        mediaType: String,
        mediaUrls: List<String>,
        productName: String,
        description: String,
        priceAmount: Double,
        currencyCode: String,
        productLocation: String,
        category: String,
        videoDurationSec: Int? = null
    ): Result<ProductPost> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("author_id", authorId)
                put("media_type", mediaType)
                put("media_urls", json.encodeToString(mediaUrls).let { json.parseToJsonElement(it) })
                videoDurationSec?.let { put("video_duration_sec", it) }
                put("product_name", productName.trim())
                put("description", description.trim())
                put("price_amount", priceAmount)
                put("currency_code", currencyCode.trim().uppercase())
                put("product_location", productLocation.trim())
                put("category", category.trim().ifBlank { "General" })
            }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/posts")
                .also { baseHeaders(it) }
                .header("Prefer", "return=representation")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to publish listing"))
                json.decodeFromString<List<ProductPost>>(bodyStr).first()
            }
        }
    }

    suspend fun toggleLike(userId: String, postId: String, currentlyLiked: Boolean): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (currentlyLiked) {
                    val req = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/post_likes?user_id=eq.$userId&post_id=eq.$postId")
                        .also { baseHeaders(it) }
                        .delete()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Unlike failed"))
                    }
                    false
                } else {
                    val payload = buildJsonObject {
                        put("user_id", userId)
                        put("post_id", postId)
                    }
                    val req = Request.Builder()
                        .url("${AppConfig.SUPABASE_URL}/rest/v1/post_likes")
                        .also { baseHeaders(it) }
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Like failed"))
                    }
                    true
                }
            }
        }

    suspend fun fetchComments(postId: String): Result<List<PostComment>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/post_comments?post_id=eq.$postId&order=created_at.asc")
                .also { baseHeaders(it) }
                .get()
                .build()

            val profilesReq = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?select=id,full_name,username")
                .also { baseHeaders(it) }
                .get()
                .build()

            val names = mutableMapOf<String, Pair<String, String>>()
            client.newCall(profilesReq).execute().use { pResp ->
                if (pResp.isSuccessful) {
                    json.decodeFromString<List<UserProfile>>(pResp.body?.string().orEmpty()).forEach {
                        names[it.id] = it.displayName() to (it.username ?: "member")
                    }
                }
            }

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load comments"))
                json.decodeFromString<List<PostComment>>(bodyStr).map { c ->
                    val info = names[c.userId]
                    c.copy(authorName = info?.first ?: "Member", authorUsername = info?.second ?: "member")
                }
            }
        }
    }

    suspend fun addComment(postId: String, userId: String, content: String): Result<PostComment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("post_id", postId)
                    put("user_id", userId)
                    put("content", content.trim())
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/post_comments")
                    .also { baseHeaders(it) }
                    .header("Prefer", "return=representation")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to post comment"))
                    json.decodeFromString<List<PostComment>>(bodyStr).first()
                }
            }
        }

    suspend fun recordEngagementEvent(
        postId: String,
        userId: String?,
        eventType: String,
        watchDurationMs: Long = 0L,
        completedVideo: Boolean = false
    ) {
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("post_id", postId)
                    if (!userId.isNullOrBlank()) put("user_id", userId)
                    put("event_type", eventType)
                    put("watch_duration_ms", watchDurationMs.coerceAtLeast(0L))
                    put("completed_video", completedVideo)
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/engagement_events")
                    .also { baseHeaders(it) }
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().close()
            }
        }
    }

    suspend fun uploadFileToBucket(
        bucket: String,
        objectPath: String,
        bytes: ByteArray,
        mimeType: String,
        onProgress: (Float) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.25f)
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/storage/v1/object/$bucket/$objectPath")
                .also { baseHeaders(it) }
                .header("Content-Type", mimeType)
                .header("x-upsert", "true")
                .post(bytes.toRequestBody(mimeType.toMediaType()))
                .build()

            onProgress(0.65f)
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Upload failed"))
                onProgress(1.0f)
                "${AppConfig.SUPABASE_URL}/storage/v1/object/public/$bucket/$objectPath"
            }
        }
    }

    suspend fun fetchNotifications(recipientId: String): Result<List<NotificationItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/notifications?recipient_id=eq.$recipientId&order=created_at.desc&limit=50")
                    .also { baseHeaders(it) }
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load notifications"))
                    json.decodeFromString<List<NotificationItem>>(bodyStr)
                }
            }
        }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("is_read", true) }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/notifications?id=eq.$notificationId")
                .also { baseHeaders(it) }
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Failed to update notification")
            }
        }
    }

    suspend fun submitSellerApplication(app: SellerApplication): Result<SellerApplication> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("user_id", app.userId)
                    put("business_name", app.businessName.trim())
                    put("whatsapp_number", app.whatsappNumber.trim())
                    put("product_location", app.productLocation.trim())
                    put("category_focus", app.categoryFocus.trim())
                    put("pitch_notes", app.pitchNotes.trim())
                }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/seller_applications?on_conflict=user_id")
                    .also { baseHeaders(it) }
                    .header("Prefer", "resolution=merge-duplicates,return=representation")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to submit seller application"))
                    json.decodeFromString<List<SellerApplication>>(bodyStr).first()
                }
            }
        }

    suspend fun getMySellerApplication(userId: String): Result<SellerApplication?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/seller_applications?user_id=eq.$userId&select=*")
                .also { baseHeaders(it) }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to check seller status"))
                json.decodeFromString<List<SellerApplication>>(bodyStr).firstOrNull()
            }
        }
    }

    suspend fun adminFetchSellerApplications(): Result<List<SellerApplication>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/seller_applications?order=created_at.desc")
                .also { baseHeaders(it) }
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseErrorMessage(bodyStr, "Failed to load seller applications"))
                json.decodeFromString<List<SellerApplication>>(bodyStr)
            }
        }
    }

    suspend fun adminReviewSellerApplication(
        applicationId: String,
        targetUserId: String,
        whatsappNumber: String,
        decision: String,
        reviewerNotes: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val fnPayload = buildJsonObject {
                put("application_id", applicationId)
                put("decision", decision)
                put("reviewer_notes", reviewerNotes)
            }
            val fnReq = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/functions/v1/review-seller-application")
                .also { baseHeaders(it) }
                .post(fnPayload.toString().toRequestBody(jsonMediaType))
                .build()

            val fnOk = client.newCall(fnReq).execute().use { it.isSuccessful }
            if (!fnOk) {
                val appUpdate = buildJsonObject {
                    put("status", decision)
                    put("reviewer_notes", reviewerNotes)
                }
                val patchApp = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/seller_applications?id=eq.$applicationId")
                    .also { baseHeaders(it) }
                    .patch(appUpdate.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(patchApp).execute().use { resp ->
                    if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Review update failed"))
                }

                val profUpdate = buildJsonObject {
                    put("is_seller_approved", decision == "approved")
                    if (decision == "approved" && whatsappNumber.isNotBlank()) {
                        put("whatsapp_number", whatsappNumber)
                    }
                }
                val patchProf = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.$targetUserId")
                    .also { baseHeaders(it) }
                    .patch(profUpdate.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(patchProf).execute().use { resp ->
                    if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Seller approval update failed"))
                }
            }
        }
    }

    suspend fun adminModeratePost(postId: String, hidePost: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("is_hidden", hidePost) }
            val req = Request.Builder()
                .url("${AppConfig.SUPABASE_URL}/rest/v1/posts?id=eq.$postId")
                .also { baseHeaders(it) }
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "Moderation update failed"))
            }
        }
    }

    suspend fun adminModerateUserSuspension(userId: String, suspendUser: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject { put("is_suspended", suspendUser) }
                val req = Request.Builder()
                    .url("${AppConfig.SUPABASE_URL}/rest/v1/profiles?id=eq.$userId")
                    .also { baseHeaders(it) }
                    .patch(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error(parseErrorMessage(resp.body?.string().orEmpty(), "User moderation failed"))
                }
            }
        }

    private fun parseErrorMessage(raw: String, fallback: String): String {
        return runCatching {
            val obj = json.parseToJsonElement(raw) as? JsonObject
            obj?.get("msg")?.jsonPrimitive?.content
                ?: obj?.get("message")?.jsonPrimitive?.content
                ?: obj?.get("error_description")?.jsonPrimitive?.content
                ?: fallback
        }.getOrDefault(fallback)
    }
}
