package com.abihani.express.core.network

import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

object SupabaseApiClient {
    private val http = OkHttpClient()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun baseHeaders(bearerToken: String? = null): Map<String, String> {
        val auth = if (!bearerToken.isNullOrBlank()) "Bearer $bearerToken" else "Bearer ${AppConfig.supabasePublishableKey}"
        return mapOf(
            "apikey" to AppConfig.supabasePublishableKey,
            "Authorization" to auth,
            "Content-Type" to "application/json"
        )
    }

    private fun Request.Builder.applyHeaders(headers: Map<String, String>): Request.Builder {
        headers.forEach { (k, v) -> addHeader(k, v) }
        return this
    }

    suspend fun signIn(email: String, password: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("email", email.trim()).put("password", password).toString()
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/auth/v1/token?grant_type=password")
                .applyHeaders(baseHeaders())
                .post(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Sign-in failed (${resp.code}): $body")
                val obj = JSONObject(body)
                val userObj = obj.getJSONObject("user")
                AuthSession(
                    accessToken = obj.getString("access_token"),
                    refreshToken = obj.optString("refresh_token", ""),
                    userId = userObj.getString("id"),
                    email = userObj.optString("email", email.trim())
                )
            }
        }
    }

    suspend fun signUp(email: String, password: String, displayName: String): Result<AuthSession?> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .put("data", JSONObject().put("display_name", displayName.trim()))
                .toString()
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/auth/v1/signup")
                .applyHeaders(baseHeaders())
                .post(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Sign-up failed (${resp.code}): $body")
                val obj = JSONObject(body)
                val token = obj.optString("access_token", "")
                val userObj = obj.optJSONObject("user")
                if (token.isNotBlank() && userObj != null) {
                    AuthSession(
                        accessToken = token,
                        refreshToken = obj.optString("refresh_token", ""),
                        userId = userObj.getString("id"),
                        email = userObj.optString("email", email.trim())
                    )
                } else {
                    null
                }
            }
        }
    }

    suspend fun fetchProfile(session: AuthSession): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(session.userId, "UTF-8")
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/profiles?id=eq.$encodedId&select=*")
                .applyHeaders(baseHeaders(session.accessToken))
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Profile fetch failed (${resp.code}): $body")
                val arr = JSONArray(body)
                if (arr.length() == 0) {
                    UserProfile(
                        id = session.userId,
                        email = session.email,
                        displayName = session.email.substringBefore("@"),
                        role = if (session.email.lowercase() == AppConfig.adminEmail) "admin" else "buyer",
                        isVerifiedSeller = session.email.lowercase() == AppConfig.adminEmail
                    )
                } else {
                    val p = arr.getJSONObject(0)
                    UserProfile(
                        id = p.getString("id"),
                        email = p.optString("email", session.email),
                        displayName = p.optString("display_name", ""),
                        role = p.optString("role", "buyer"),
                        isVerifiedSeller = p.optBoolean("is_verified_seller", false),
                        whatsappNumber = p.optString("whatsapp_number", "").ifBlank { null },
                        fcmToken = p.optString("fcm_token", "").ifBlank { null }
                    )
                }
            }
        }
    }

    suspend fun updateFcmToken(session: AuthSession, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(session.userId, "UTF-8")
            val payload = JSONObject().put("fcm_token", token).toString()
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/profiles?id=eq.$encodedId")
                .applyHeaders(baseHeaders(session.accessToken))
                .patch(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Token update failed (${resp.code})")
            }
        }
    }

    suspend fun fetchFeedPosts(session: AuthSession? = null): Result<List<MarketplacePost>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/posts?is_active=eq.true&select=*,profiles!posts_seller_id_fkey(display_name,is_verified_seller)&order=created_at.desc")
                .applyHeaders(baseHeaders(session?.accessToken))
                .get()
                .build()

            val likedIds = mutableSetOf<String>()
            if (session != null) {
                val encUser = URLEncoder.encode(session.userId, "UTF-8")
                val likeReq = Request.Builder()
                    .url("${AppConfig.supabaseUrl}/rest/v1/post_likes?user_id=eq.$encUser&select=post_id")
                    .applyHeaders(baseHeaders(session.accessToken))
                    .get()
                    .build()
                http.newCall(likeReq).execute().use { lResp ->
                    if (lResp.isSuccessful) {
                        val lArr = JSONArray(lResp.body?.string().orEmpty())
                        for (i in 0 until lArr.length()) {
                            likedIds.add(lArr.getJSONObject(i).getString("post_id"))
                        }
                    }
                }
            }

            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Feed fetch failed (${resp.code}): $body")
                val arr = JSONArray(body)
                val out = mutableListOf<MarketplacePost>()
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val sellerObj = item.optJSONObject("profiles")
                    val id = item.getString("id")
                    out.add(
                        MarketplacePost(
                            id = id,
                            sellerId = item.getString("seller_id"),
                            sellerName = sellerObj?.optString("display_name", "Seller") ?: "Seller",
                            isSellerVerified = sellerObj?.optBoolean("is_verified_seller", false) ?: false,
                            title = item.optString("title", ""),
                            description = item.optString("description", ""),
                            priceNgn = item.optDouble("price_ngn", 0.0),
                            category = item.optString("category", "General"),
                            mediaUrl = item.optString("media_url", ""),
                            mediaType = item.optString("media_type", "image"),
                            whatsappNumber = item.optString("whatsapp_number", ""),
                            likesCount = item.optInt("likes_count", 0),
                            viewsCount = item.optInt("views_count", 0),
                            whatsappClicks = item.optInt("whatsapp_clicks", 0),
                            createdAt = item.optString("created_at", ""),
                            likedByMe = likedIds.contains(id)
                        )
                    )
                }
                out
            }
        }
    }

    suspend fun toggleLike(session: AuthSession, post: MarketplacePost): Result<MarketplacePost> = withContext(Dispatchers.IO) {
        runCatching {
            val nextLiked = !post.likedByMe
            if (nextLiked) {
                val insBody = JSONObject().put("post_id", post.id).put("user_id", session.userId).toString()
                val insReq = Request.Builder()
                    .url("${AppConfig.supabaseUrl}/rest/v1/post_likes")
                    .applyHeaders(baseHeaders(session.accessToken))
                    .post(insBody.toRequestBody(jsonType))
                    .build()
                http.newCall(insReq).execute().use { r -> if (!r.isSuccessful) error("Like failed (${r.code})") }
            } else {
                val encPost = URLEncoder.encode(post.id, "UTF-8")
                val encUser = URLEncoder.encode(session.userId, "UTF-8")
                val delReq = Request.Builder()
                    .url("${AppConfig.supabaseUrl}/rest/v1/post_likes?post_id=eq.$encPost&user_id=eq.$encUser")
                    .applyHeaders(baseHeaders(session.accessToken))
                    .delete()
                    .build()
                http.newCall(delReq).execute().use { r -> if (!r.isSuccessful) error("Unlike failed (${r.code})") }
            }

            val updatedLikes = (post.likesCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
            val encPost = URLEncoder.encode(post.id, "UTF-8")
            val patchReq = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/posts?id=eq.$encPost")
                .applyHeaders(baseHeaders(session.accessToken))
                .patch(JSONObject().put("likes_count", updatedLikes).toString().toRequestBody(jsonType))
                .build()
            http.newCall(patchReq).execute().use { r -> if (!r.isSuccessful) error("Count update failed (${r.code})") }

            post.copy(likesCount = updatedLikes, likedByMe = nextLiked)
        }
    }

    suspend fun recordWhatsAppClick(post: MarketplacePost, session: AuthSession?): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encPost = URLEncoder.encode(post.id, "UTF-8")
            val patchReq = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/posts?id=eq.$encPost")
                .applyHeaders(baseHeaders(session?.accessToken))
                .patch(JSONObject().put("whatsapp_clicks", post.whatsappClicks + 1).toString().toRequestBody(jsonType))
                .build()
            http.newCall(patchReq).execute().use { r -> if (!r.isSuccessful) error("Click track failed (${r.code})") }
        }
    }

    suspend fun uploadMediaBytes(
        session: AuthSession,
        bytes: ByteArray,
        extension: String,
        mimeType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val objectPath = "${session.userId}/${UUID.randomUUID()}.$extension"
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/storage/v1/object/${AppConfig.mediaBucket}/$objectPath")
                .addHeader("apikey", AppConfig.supabasePublishableKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", mimeType)
                .post(bytes.toRequestBody(mimeType.toMediaType()))
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Upload failed (${resp.code}): $body")
                "${AppConfig.supabaseUrl}/storage/v1/object/public/${AppConfig.mediaBucket}/$objectPath"
            }
        }
    }

    suspend fun createPost(
        session: AuthSession,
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
                .put("category", category.trim())
                .put("media_url", mediaUrl.trim())
                .put("media_type", mediaType)
                .put("whatsapp_number", whatsappNumber.trim())
                .toString()

            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/posts")
                .applyHeaders(baseHeaders(session.accessToken))
                .post(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Create post failed (${resp.code}): $body")
            }
        }
    }

    suspend fun submitSellerApplication(
        session: AuthSession,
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
                .put("category", category.trim())
                .put("bio", bio.trim())
                .toString()
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/seller_applications")
                .applyHeaders(baseHeaders(session.accessToken))
                .post(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Application failed (${resp.code}): $body")
            }
        }
    }

    suspend fun fetchPendingSellerApplications(session: AuthSession): Result<List<SellerApplicationItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/seller_applications?status=eq.pending&select=*,profiles!seller_applications_user_id_fkey(email)&order=created_at.desc")
                .applyHeaders(baseHeaders(session.accessToken))
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Applications fetch failed (${resp.code}): $body")
                val arr = JSONArray(body)
                val list = mutableListOf<SellerApplicationItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val pObj = o.optJSONObject("profiles")
                    list.add(
                        SellerApplicationItem(
                            id = o.getString("id"),
                            userId = o.getString("user_id"),
                            applicantEmail = pObj?.optString("email", "") ?: "",
                            businessName = o.optString("business_name", ""),
                            whatsappNumber = o.optString("whatsapp_number", ""),
                            category = o.optString("category", ""),
                            bio = o.optString("bio", ""),
                            status = o.optString("status", "pending"),
                            createdAt = o.optString("created_at", "")
                        )
                    )
                }
                list
            }
        }
    }

    suspend fun reviewSellerApplication(
        session: AuthSession,
        applicationId: String,
        decision: String,
        adminNote: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("application_id", applicationId)
                .put("decision", decision)
                .put("admin_note", adminNote ?: JSONObject.NULL)
                .toString()
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/functions/v1/review-seller-application")
                .applyHeaders(baseHeaders(session.accessToken))
                .post(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Review failed (${resp.code}): $body")
            }
        }
    }

    suspend fun fetchNotifications(session: AuthSession): Result<List<NotificationItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val encUser = URLEncoder.encode(session.userId, "UTF-8")
            val req = Request.Builder()
                .url("${AppConfig.supabaseUrl}/rest/v1/notifications?recipient_id=eq.$encUser&select=*&order=created_at.desc")
                .applyHeaders(baseHeaders(session.accessToken))
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Notifications fetch failed (${resp.code}): $body")
                val arr = JSONArray(body)
                val items = mutableListOf<NotificationItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    items.add(
                        NotificationItem(
                            id = o.getString("id"),
                            title = o.optString("title", ""),
                            body = o.optString("body", ""),
                            isRead = o.optBoolean("is_read", false),
                            createdAt = o.optString("created_at", "")
                        )
                    )
                }
                items
            }
        }
    }
}
