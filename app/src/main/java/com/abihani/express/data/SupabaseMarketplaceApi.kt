package com.abihani.express.data

import com.abihaniisa.abihaniexpress.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SupabaseMarketplaceApi(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()
) {
    private val baseUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val apiKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun parseError(bodyText: String, fallback: String): String {
        if (bodyText.isBlank()) return fallback
        return try {
            val obj = JSONObject(bodyText)
            obj.optString("msg").ifBlank {
                obj.optString("message").ifBlank {
                    obj.optString("error_description").ifBlank {
                        obj.optString("error").ifBlank { fallback }
                    }
                }
            }
        } catch (_: Exception) {
            bodyText.take(240)
        }
    }

    suspend fun signIn(email: String, password: String): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyJson = JSONObject()
                .put("email", email.trim())
                .put("password", password)
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/token?grant_type=password")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Sign in failed (${resp.code})"))
                val json = JSONObject(raw)
                val userObj = json.optJSONObject("user")
                UserSession(
                    accessToken = json.optString("access_token"),
                    refreshToken = json.optString("refresh_token"),
                    userId = userObj?.optString("id").orEmpty(),
                    email = userObj?.optString("email").orEmpty().ifBlank { email.trim() }
                )
            }
        }
    }

    suspend fun signUp(email: String, password: String, displayName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val meta = JSONObject().put("display_name", displayName.trim().ifBlank { email.substringBefore("@") })
            val bodyJson = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .put("data", meta)

            val req = Request.Builder()
                .url("$baseUrl/auth/v1/signup")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Sign up failed (${resp.code})"))
                "Account created. Check your email if confirmation is required, then sign in."
            }
        }
    }

    suspend fun sendPasswordReset(email: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyJson = JSONObject().put("email", email.trim())
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/recover")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Reset email failed (${resp.code})"))
                "Password reset email sent via Resend SMTP."
            }
        }
    }

    suspend fun getProfile(session: UserSession): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/rest/v1/profiles?id=eq.${session.userId}&select=*")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Failed to load profile (${resp.code})"))
                val arr = JSONArray(raw)
                if (arr.length() == 0) {
                    UserProfile(
                        id = session.userId,
                        email = session.email,
                        displayName = session.email.substringBefore("@"),
                        role = if (session.email.equals("abihaniexpress@gmail.com", true)) "admin" else "buyer",
                        isVerifiedSeller = session.email.equals("abihaniexpress@gmail.com", true),
                        whatsappNumber = null,
                        fcmToken = null
                    )
                } else {
                    val p = arr.getJSONObject(0)
                    UserProfile(
                        id = p.optString("id"),
                        email = p.optString("email"),
                        displayName = p.optString("display_name"),
                        role = p.optString("role", "buyer"),
                        isVerifiedSeller = p.optBoolean("is_verified_seller", false),
                        whatsappNumber = p.optString("whatsapp_number").takeIf { it.isNotBlank() && it != "null" },
                        fcmToken = p.optString("fcm_token").takeIf { it.isNotBlank() && it != "null" }
                    )
                }
            }
        }
    }

    suspend fun updateFcmToken(session: UserSession, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("fcm_token", token)
            val req = Request.Builder()
                .url("$baseUrl/rest/v1/profiles?id=eq.${session.userId}")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("FCM token sync failed (${resp.code})")
            }
        }
    }

    suspend fun fetchRankedPosts(currentUserId: String?, accessToken: String?): Result<List<MarketplacePost>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val likedIds = mutableSetOf<String>()
                if (!currentUserId.isNullOrBlank() && !accessToken.isNullOrBlank()) {
                    val likeReq = Request.Builder()
                        .url("$baseUrl/rest/v1/post_likes?user_id=eq.$currentUserId&select=post_id")
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer $accessToken")
                        .get()
                        .build()
                    httpClient.newCall(likeReq).execute().use { lResp ->
                        if (lResp.isSuccessful) {
                            val lArr = JSONArray(lResp.body?.string().orEmpty())
                            for (i in 0 until lArr.length()) {
                                likedIds.add(lArr.getJSONObject(i).optString("post_id"))
                            }
                        }
                    }
                }

                val reqBuilder = Request.Builder()
                    .url("$baseUrl/rest/v1/posts?is_active=eq.true&select=*&order=created_at.desc")
                    .addHeader("apikey", apiKey)
                    .get()
                if (!accessToken.isNullOrBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $accessToken")
                }

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseError(raw, "Failed to load feed (${resp.code})"))
                    val arr = JSONArray(raw)
                    val posts = mutableListOf<MarketplacePost>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.optString("id")
                        posts.add(
                            MarketplacePost(
                                id = id,
                                sellerId = o.optString("seller_id"),
                                title = o.optString("title"),
                                description = o.optString("description"),
                                priceNgn = o.optDouble("price_ngn", 0.0),
                                category = o.optString("category", "General"),
                                mediaUrl = o.optString("media_url"),
                                mediaType = o.optString("media_type", "image"),
                                whatsappNumber = o.optString("whatsapp_number"),
                                likesCount = o.optInt("likes_count", 0),
                                viewsCount = o.optInt("views_count", 0),
                                whatsappClicks = o.optInt("whatsapp_clicks", 0),
                                isActive = o.optBoolean("is_active", true),
                                createdAt = o.optString("created_at"),
                                isLikedByMe = likedIds.contains(id)
                            )
                        )
                    }
                    posts.sortedByDescending { it.engagementScore() }
                }
            }
        }

    suspend fun toggleLike(session: UserSession, post: MarketplacePost): Result<MarketplacePost> =
        withContext(Dispatchers.IO) {
            runCatching {
                val newLiked = !post.isLikedByMe
                val newLikesCount = if (newLiked) post.likesCount + 1 else (post.likesCount - 1).coerceAtLeast(0)

                if (newLiked) {
                    val insJson = JSONObject()
                        .put("post_id", post.id)
                        .put("user_id", session.userId)
                    val insReq = Request.Builder()
                        .url("$baseUrl/rest/v1/post_likes")
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer ${session.accessToken}")
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=minimal")
                        .post(insJson.toString().toRequestBody(jsonMediaType))
                        .build()
                    httpClient.newCall(insReq).execute().use { r ->
                        if (!r.isSuccessful) error("Could not like post (${r.code})")
                    }
                } else {
                    val delReq = Request.Builder()
                        .url("$baseUrl/rest/v1/post_likes?post_id=eq.${post.id}&user_id=eq.${session.userId}")
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer ${session.accessToken}")
                        .delete()
                        .build()
                    httpClient.newCall(delReq).execute().use { r ->
                        if (!r.isSuccessful) error("Could not unlike post (${r.code})")
                    }
                }

                val patchJson = JSONObject().put("likes_count", newLikesCount)
                val patchReq = Request.Builder()
                    .url("$baseUrl/rest/v1/posts?id=eq.${post.id}")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .patch(patchJson.toString().toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(patchReq).execute().use { r ->
                    if (!r.isSuccessful) error("Failed to sync like count (${r.code})")
                }

                post.copy(isLikedByMe = newLiked, likesCount = newLikesCount)
            }
        }

    suspend fun recordEngagement(postId: String, incrementViews: Boolean, incrementWhatsapp: Boolean, accessToken: String?) =
        withContext(Dispatchers.IO) {
            runCatching {
                val getReq = Request.Builder()
                    .url("$baseUrl/rest/v1/posts?id=eq.$postId&select=views_count,whatsapp_clicks")
                    .addHeader("apikey", apiKey)
                    .apply { if (!accessToken.isNullOrBlank()) addHeader("Authorization", "Bearer $accessToken") }
                    .get()
                    .build()

                var curViews = 0
                var curClicks = 0
                httpClient.newCall(getReq).execute().use { g ->
                    if (g.isSuccessful) {
                        val arr = JSONArray(g.body?.string().orEmpty())
                        if (arr.length() > 0) {
                            curViews = arr.getJSONObject(0).optInt("views_count", 0)
                            curClicks = arr.getJSONObject(0).optInt("whatsapp_clicks", 0)
                        }
                    }
                }

                val patch = JSONObject()
                if (incrementViews) patch.put("views_count", curViews + 1)
                if (incrementWhatsapp) patch.put("whatsapp_clicks", curClicks + 1)
                if (patch.length() == 0) return@runCatching

                val pReq = Request.Builder()
                    .url("$baseUrl/rest/v1/posts?id=eq.$postId")
                    .addHeader("apikey", apiKey)
                    .apply { if (!accessToken.isNullOrBlank()) addHeader("Authorization", "Bearer $accessToken") }
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .patch(patch.toString().toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(pReq).execute().close()
            }
        }

    suspend fun uploadMedia(
        session: UserSession,
        bytes: ByteArray,
        mimeType: String,
        extension: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val objectPath = "${session.userId}/${System.currentTimeMillis()}.$extension"
            val req = Request.Builder()
                .url("$baseUrl/storage/v1/object/marketplace-media/$objectPath")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", mimeType.ifBlank { "application/octet-stream" })
                .post(bytes.toRequestBody(mimeType.ifBlank { "application/octet-stream" }.toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Media upload failed (${resp.code})"))
                "$baseUrl/storage/v1/object/public/marketplace-media/$objectPath"
            }
        }
    }

    suspend fun createPost(
        session: UserSession,
        title: String,
        description: String,
        priceNgn: Double,
        category: String,
        mediaUrl: String,
        mediaType: String,
        whatsappNumber: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("seller_id", session.userId)
                .put("title", title.trim())
                .put("description", description.trim())
                .put("price_ngn", priceNgn)
                .put("category", category.trim().ifBlank { "General" })
                .put("media_url", mediaUrl.trim())
                .put("media_type", if (mediaType == "video") "video" else "image")
                .put("whatsapp_number", whatsappNumber.trim())
                .put("is_active", true)

            val req = Request.Builder()
                .url("$baseUrl/rest/v1/posts")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Failed to publish listing (${resp.code})"))
            }
        }
    }

    suspend fun submitSellerApplication(
        session: UserSession,
        businessName: String,
        whatsappNumber: String,
        category: String,
        bio: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("user_id", session.userId)
                .put("business_name", businessName.trim())
                .put("whatsapp_number", whatsappNumber.trim())
                .put("category", category.trim().ifBlank { "General" })
                .put("bio", bio.trim())
                .put("status", "pending")

            val req = Request.Builder()
                .url("$baseUrl/rest/v1/seller_applications")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Application failed (${resp.code})"))
            }
        }
    }

    suspend fun fetchSellerApplications(session: UserSession): Result<List<SellerApplicationItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/seller_applications?select=*&order=created_at.desc")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseError(raw, "Failed to load applications (${resp.code})"))
                    val arr = JSONArray(raw)
                    val list = mutableListOf<SellerApplicationItem>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            SellerApplicationItem(
                                id = o.optString("id"),
                                userId = o.optString("user_id"),
                                businessName = o.optString("business_name"),
                                whatsappNumber = o.optString("whatsapp_number"),
                                category = o.optString("category", "General"),
                                bio = o.optString("bio"),
                                status = o.optString("status", "pending"),
                                adminNote = o.optString("admin_note").takeIf { it.isNotBlank() && it != "null" },
                                createdAt = o.optString("created_at")
                            )
                        )
                    }
                    list
                }
            }
        }

    suspend fun reviewSellerApplication(
        session: UserSession,
        applicationId: String,
        decision: String,
        adminNote: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("application_id", applicationId)
                .put("decision", decision)
                .apply {
                    if (!adminNote.isNullOrBlank()) put("admin_note", adminNote.trim())
                }

            val req = Request.Builder()
                .url("$baseUrl/functions/v1/review-seller-application")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Review failed (${resp.code})"))
                "Application marked $decision (Resend email & notification triggered)."
            }
        }
    }

    suspend fun fetchNotifications(session: UserSession): Result<List<AppNotificationItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/notifications?recipient_id=eq.${session.userId}&select=*&order=created_at.desc")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseError(raw, "Failed to load notifications (${resp.code})"))
                    val arr = JSONArray(raw)
                    val list = mutableListOf<AppNotificationItem>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            AppNotificationItem(
                                id = o.optString("id"),
                                recipientId = o.optString("recipient_id"),
                                title = o.optString("title"),
                                body = o.optString("body"),
                                channel = o.optString("channel", "in_app"),
                                isRead = o.optBoolean("is_read", false),
                                createdAt = o.optString("created_at")
                            )
                        )
                    }
                    list
                }
            }
        }

    suspend fun markNotificationRead(session: UserSession, notificationId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().put("is_read", true)
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/notifications?id=eq.$notificationId")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .patch(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Failed to mark read (${resp.code})")
                }
            }
        }
}
