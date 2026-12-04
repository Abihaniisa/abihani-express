package com.abihani.express.data

import android.content.Context
import android.content.Intent
import com.abihani.express.core.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class SupabaseClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val baseUrl = AppConfig.supabaseUrl
    private val apiKey = AppConfig.supabasePublishableKey
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val profileCache = java.util.concurrent.ConcurrentHashMap<String, UserProfile>()

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun parseError(raw: String, fallback: String): String {
        if (raw.isBlank()) return fallback
        return try {
            val obj = JSONObject(raw)
            val errCode = obj.optString("error_code")
            val msg = obj.optString("msg").ifBlank {
                obj.optString("message").ifBlank {
                    obj.optString("error_description").ifBlank {
                        obj.optString("error").ifBlank { fallback }
                    }
                }
            }
            when {
                errCode == "over_email_send_rate_limit" ||
                    msg.contains("email rate limit", ignoreCase = true) ||
                    msg.contains("rate limit", ignoreCase = true) ->
                    "We are getting a lot of signups right now. Please wait 1 minute and try again."
                errCode == "over_request_rate_limit" ||
                    errCode == "over_otp_rate_limit" ->
                    "Too many attempts. Please wait a minute."
                msg.contains("already registered", ignoreCase = true) ||
                    msg.contains("already exists", ignoreCase = true) ->
                    "This email is already registered. Try signing in instead."
                msg.contains("User already registered", ignoreCase = true) ->
                    "This email is already registered. Try signing in instead."
                else -> msg
            }
        } catch (_: Exception) {
            raw.take(240)
        }
    }

    private fun parseSessionFromAuthJson(json: JSONObject, fallbackEmail: String): UserSession? {
        val access = json.optString("access_token")
        val userObj = json.optJSONObject("user")
        val uid = userObj?.optString("id").orEmpty().ifBlank { json.optString("id") }
        if (access.isBlank() || uid.isBlank()) return null
        return UserSession(
            accessToken = access,
            refreshToken = json.optString("refresh_token"),
            userId = uid,
            email = userObj?.optString("email").orEmpty().ifBlank { fallbackEmail.trim() }
        )
    }

    private fun parseProfile(p: JSONObject, isFollowed: Boolean = false): UserProfile {
        val email = p.optString("email")
        val role = p.optString("role", "user")
        val verifiedSeller = p.optBoolean("is_verified_seller", false) ||
            role.equals("admin", ignoreCase = true) ||
            email.equals(AppConfig.adminEmail, ignoreCase = true)
        val rawUsername = p.optString("handle").takeIf { it.isNotBlank() && it != "null" }
            ?: p.optString("username").takeIf { it.isNotBlank() && it != "null" }
            ?: email.substringBefore("@").ifBlank { "user" }

        return UserProfile(
            id = p.optString("id"),
            email = email,
            displayName = p.optString("display_name").takeIf { it.isNotBlank() && it != "null" }
                ?: rawUsername,
            username = rawUsername.removePrefix("@"),
            avatarUrl = p.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" },
            bio = p.optString("bio").takeIf { it.isNotBlank() && it != "null" },
            role = role,
            isVerifiedSeller = verifiedSeller,
            whatsappNumber = p.optString("whatsapp_number").takeIf { it.isNotBlank() && it != "null" },
            fcmToken = p.optString("fcm_token").takeIf { it.isNotBlank() && it != "null" },
            followersCount = p.optInt("followers_count", 0),
            followingCount = p.optInt("following_count", 0),
            isFollowedByMe = isFollowed
        )
    }

    suspend fun signIn(email: String, password: String): Result<UserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("email", email.trim())
                .put("password", password)
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/token?grant_type=password")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Sign in failed (${resp.code})"))
                val json = JSONObject(raw)
                parseSessionFromAuthJson(json, email) ?: error("Missing session in sign-in response")
            }
        }
    }

    suspend fun signUp(email: String, password: String, displayName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = displayName.trim().ifBlank { email.substringBefore("@") }
            val cleanHandle = cleanName.lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_').ifBlank { "user" }
            val meta = JSONObject()
                .put("display_name", cleanName)
                .put("username", cleanHandle)
            val payload = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .put("data", meta)
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/signup")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Sign up failed (${resp.code})"))
                "Enter the 6-digit verification code sent to ${email.trim()}."
            }
        }
    }

    suspend fun verifySignUpOtp(email: String, token6Digits: String): Result<UserSession?> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanOtp = token6Digits.trim()
            require(cleanOtp.length == 6 && cleanOtp.all { it.isDigit() }) {
                "Enter the 6-digit code sent to your email."
            }
            val payload = JSONObject()
                .put("email", email.trim())
                .put("token", cleanOtp)
                .put("type", "signup")
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/verify")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "OTP verification failed (${resp.code})"))
                parseSessionFromAuthJson(JSONObject(raw), email)
            }
        }
    }

    suspend fun sendDeletionOtp(email: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("email", email.trim())
                .put("create_user", false)
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/otp")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Failed to send deletion OTP (${resp.code})"))
                "6-digit deletion code sent to ${email.trim()}."
            }
        }
    }

    suspend fun verifyAndDeleteAccount(
        email: String,
        otp6Digits: String,
        currentSession: UserSession?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanOtp = otp6Digits.trim()
            require(cleanOtp.length == 6 && cleanOtp.all { it.isDigit() }) {
                "Enter the 6-digit code sent to your email."
            }
            val verifyPayload = JSONObject()
                .put("email", email.trim())
                .put("token", cleanOtp)
                .put("type", "email")
            val verifyReq = Request.Builder()
                .url("$baseUrl/auth/v1/verify")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(verifyPayload.toString().toRequestBody(jsonType))
                .build()

            val verifiedSession = http.newCall(verifyReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Invalid deletion OTP (${resp.code})"))
                parseSessionFromAuthJson(JSONObject(raw), email) ?: currentSession
                    ?: error("Session missing after OTP verification")
            }

            val delReq = Request.Builder()
                .url("$baseUrl/functions/v1/delete-account")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${verifiedSession.accessToken}")
                .addHeader("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonType))
                .build()

            http.newCall(delReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Account deletion failed (${resp.code})"))
            }
        }
    }

    suspend fun sendPasswordReset(email: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("email", email.trim())
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/recover")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Password reset failed (${resp.code})"))
                "Password reset email sent."
            }
        }
    }

    suspend fun getProfile(session: UserSession): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/rest/v1/profiles?id=eq.${enc(session.userId)}&select=*")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Failed to load profile (${resp.code})"))
                val arr = JSONArray(raw)
                if (arr.length() == 0) {
                    val isFounder = session.email.equals(AppConfig.adminEmail, ignoreCase = true)
                    val fallbackHandle = session.email.substringBefore("@").ifBlank { "user" }
                    UserProfile(
                        id = session.userId,
                        email = session.email,
                        displayName = if (isFounder) "Abihani Express" else fallbackHandle,
                        username = fallbackHandle,
                        avatarUrl = null,
                        bio = null,
                        role = if (isFounder) "admin" else "user",
                        isVerifiedSeller = isFounder,
                        whatsappNumber = null,
                        fcmToken = null
                    )
                } else {
                    parseProfile(arr.getJSONObject(0))
                }
            }
        }
    }

    suspend fun getProfileById(targetUserId: String, currentSession: UserSession?): Result<UserProfile> =
        withContext(Dispatchers.IO) {
            runCatching {
                var isFollowed = false
                if (currentSession != null && currentSession.userId != targetUserId) {
                    val fReq = Request.Builder()
                        .url("$baseUrl/rest/v1/follows?follower_id=eq.${enc(currentSession.userId)}&following_id=eq.${enc(targetUserId)}&select=following_id")
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer ${currentSession.accessToken}")
                        .get()
                        .build()
                    http.newCall(fReq).execute().use { r ->
                        if (r.isSuccessful) {
                            isFollowed = JSONArray(r.body?.string().orEmpty()).length() > 0
                        }
                    }
                }

                val reqBuilder = Request.Builder()
                    .url("$baseUrl/rest/v1/profiles?id=eq.${enc(targetUserId)}&select=*")
                    .addHeader("apikey", apiKey)
                    .get()
                if (currentSession != null) {
                    reqBuilder.addHeader("Authorization", "Bearer ${currentSession.accessToken}")
                }
                http.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseError(raw, "Failed to load profile (${resp.code})"))
                    val arr = JSONArray(raw)
                    if (arr.length() == 0) error("Profile not found")
                    parseProfile(arr.getJSONObject(0), isFollowed = isFollowed)
                }
            }
        }

    suspend fun getFounderProfile(currentSession: UserSession?): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val reqBuilder = Request.Builder()
                .url("$baseUrl/rest/v1/profiles?email=ilike.${enc(AppConfig.adminEmail)}&select=*&limit=1")
                .addHeader("apikey", apiKey)
                .get()
            if (currentSession != null) {
                reqBuilder.addHeader("Authorization", "Bearer ${currentSession.accessToken}")
            }
            val foundProfile = http.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Failed to load founder profile (${resp.code})"))
                val arr = JSONArray(raw)
                if (arr.length() == 0) null else parseProfile(arr.getJSONObject(0))
            }

            if (foundProfile != null && currentSession != null && currentSession.userId != foundProfile.id) {
                val fReq = Request.Builder()
                    .url("$baseUrl/rest/v1/follows?follower_id=eq.${enc(currentSession.userId)}&following_id=eq.${enc(foundProfile.id)}&select=following_id")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${currentSession.accessToken}")
                    .get()
                    .build()
                val followed = http.newCall(fReq).execute().use { r ->
                    if (r.isSuccessful) JSONArray(r.body?.string().orEmpty()).length() > 0 else false
                }
                foundProfile.copy(isFollowedByMe = followed)
            } else if (foundProfile != null) {
                foundProfile
            } else {
                UserProfile(
                    id = "",
                    email = AppConfig.adminEmail,
                    displayName = "Abihani Express",
                    username = "abihaniexpress",
                    avatarUrl = null,
                    bio = "Abihani Express Founder & Official Marketplace Account",
                    role = "admin",
                    isVerifiedSeller = true,
                    whatsappNumber = null,
                    fcmToken = null
                )
            }
        }
    }

    suspend fun updateProfileDetails(
        session: UserSession,
        displayName: String,
        username: String,
        bio: String,
        whatsappNumber: String?,
        avatarUrl: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanHandle = username.trim().removePrefix("@").lowercase()
                .replace(Regex("[^a-z0-9_]+"), "_").trim('_')
            val payload = JSONObject()
                .put("display_name", displayName.trim())
                .put("bio", bio.trim())
            if (cleanHandle.isNotBlank()) {
                payload.put("handle", cleanHandle)
                payload.put("username", cleanHandle)
            }
            if (!whatsappNumber.isNullOrBlank()) payload.put("whatsapp_number", whatsappNumber.trim())
            if (!avatarUrl.isNullOrBlank()) payload.put("avatar_url", avatarUrl.trim())

            val req = Request.Builder()
                .url("$baseUrl/rest/v1/profiles?id=eq.${enc(session.userId)}")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    // Fallback if the profiles table only has 'handle' and not a separate 'username' column
                    if (cleanHandle.isNotBlank() && payload.has("username")) {
                        payload.remove("username")
                        val retryReq = Request.Builder()
                            .url("$baseUrl/rest/v1/profiles?id=eq.${enc(session.userId)}")
                            .addHeader("apikey", apiKey)
                            .addHeader("Authorization", "Bearer ${session.accessToken}")
                            .addHeader("Content-Type", "application/json")
                            .addHeader("Prefer", "return=minimal")
                            .patch(payload.toString().toRequestBody(jsonType))
                            .build()
                        http.newCall(retryReq).execute().use { retryResp ->
                            val retryRaw = retryResp.body?.string().orEmpty()
                            if (!retryResp.isSuccessful) {
                                error(parseError(retryRaw, "Profile update failed (${retryResp.code})"))
                            }
                        }
                    } else {
                        error(parseError(raw, "Profile update failed (${resp.code})"))
                    }
                }
            }
            if (cleanHandle.isNotBlank()) {
                profileCache[session.userId]?.let { cached ->
                    profileCache[session.userId] = cached.copy(
                        displayName = displayName.trim().ifBlank { cached.displayName },
                        username = cleanHandle,
                        bio = bio.trim().ifBlank { cached.bio },
                        whatsappNumber = whatsappNumber?.trim()?.ifBlank { null } ?: cached.whatsappNumber,
                        avatarUrl = avatarUrl?.trim()?.ifBlank { null } ?: cached.avatarUrl
                    )
                }
            }
        }
    }

    suspend fun toggleFollow(session: UserSession, targetUserId: String, currentlyFollowing: Boolean): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (targetUserId.isBlank() || targetUserId == session.userId) return@runCatching currentlyFollowing
                if (!currentlyFollowing) {
                    val payload = JSONObject()
                        .put("follower_id", session.userId)
                        .put("following_id", targetUserId)
                    val req = Request.Builder()
                        .url("$baseUrl/rest/v1/follows")
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer ${session.accessToken}")
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=minimal")
                        .post(payload.toString().toRequestBody(jsonType))
                        .build()
                    http.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) error(parseError(r.body?.string().orEmpty(), "Follow failed (${r.code})"))
                    }
                    true
                } else {
                    val req = Request.Builder()
                        .url("$baseUrl/rest/v1/follows?follower_id=eq.${enc(session.userId)}&following_id=eq.${enc(targetUserId)}")
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer ${session.accessToken}")
                        .delete()
                        .build()
                    http.newCall(req).execute().use { r ->
                        if (!r.isSuccessful) error(parseError(r.body?.string().orEmpty(), "Unfollow failed (${r.code})"))
                    }
                    false
                }
            }
        }

    suspend fun updateFcmToken(session: UserSession, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("fcm_token", token)
            val req = Request.Builder()
                .url("$baseUrl/rest/v1/profiles?id=eq.${enc(session.userId)}")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("FCM token sync failed (${resp.code})")
            }
        }
    }

    suspend fun fetchRankedPosts(session: UserSession?): Result<List<PostItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val likedIds = mutableSetOf<String>()
            val savedIds = mutableSetOf<String>()
            val followedAuthorIds = mutableSetOf<String>()

            if (session != null) {
                val likeReq = Request.Builder()
                    .url("$baseUrl/rest/v1/post_likes?user_id=eq.${enc(session.userId)}&select=post_id")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .get()
                    .build()
                http.newCall(likeReq).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONArray(r.body?.string().orEmpty())
                        for (i in 0 until arr.length()) {
                            likedIds.add(arr.getJSONObject(i).optString("post_id"))
                        }
                    }
                }

                val saveReq = Request.Builder()
                    .url("$baseUrl/rest/v1/post_saves?user_id=eq.${enc(session.userId)}&select=post_id")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .get()
                    .build()
                http.newCall(saveReq).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONArray(r.body?.string().orEmpty())
                        for (i in 0 until arr.length()) {
                            savedIds.add(arr.getJSONObject(i).optString("post_id"))
                        }
                    }
                }

                val followReq = Request.Builder()
                    .url("$baseUrl/rest/v1/follows?follower_id=eq.${enc(session.userId)}&select=following_id")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .get()
                    .build()
                http.newCall(followReq).execute().use { r ->
                    if (r.isSuccessful) {
                        val arr = JSONArray(r.body?.string().orEmpty())
                        for (i in 0 until arr.length()) {
                            followedAuthorIds.add(arr.getJSONObject(i).optString("following_id"))
                        }
                    }
                }
            }

            val profileMap = mutableMapOf<String, UserProfile>()
            val pReqBuilder = Request.Builder()
                .url("$baseUrl/rest/v1/profiles?select=*")
                .addHeader("apikey", apiKey)
                .get()
            if (session != null) pReqBuilder.addHeader("Authorization", "Bearer ${session.accessToken}")
            http.newCall(pReqBuilder.build()).execute().use { r ->
                val pBody = r.body?.string().orEmpty()
                if (r.isSuccessful && pBody.isNotBlank()) {
                    val arr = JSONArray(pBody)
                    for (i in 0 until arr.length()) {
                        val prof = parseProfile(arr.getJSONObject(i))
                        profileMap[prof.id] = prof
                    }
                } else {
                    android.util.Log.w("SupabaseClient", "Profiles fetch skipped/failed (${r.code}, guest=${session == null}): $pBody")
                }
            }

            val postsReqBuilder = Request.Builder()
                .url("$baseUrl/rest/v1/posts?is_active=eq.true&select=*&order=created_at.desc")
                .addHeader("apikey", apiKey)
                .get()
            if (session != null) postsReqBuilder.addHeader("Authorization", "Bearer ${session.accessToken}")

            http.newCall(postsReqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Failed to load feed (${resp.code})"))
                val arr = JSONArray(raw)
                val list = mutableListOf<PostItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id")
                    val authorId = o.optString("seller_id").ifBlank { o.optString("user_id") }
                    val author = profileMap[authorId]
                    val priceVal = if (o.isNull("price_ngn")) null else o.optDouble("price_ngn", 0.0).takeIf { it > 0.0 }
                    val waNumber = o.optString("whatsapp_number").takeIf { it.isNotBlank() && it != "null" }
                        ?: author?.whatsappNumber
                    list.add(
                        PostItem(
                            id = id,
                            authorId = authorId,
                            authorName = author?.displayName?.takeIf { it.isNotBlank() }
                                ?: author?.username?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
                                ?: "Member",
                            authorUsername = author?.username?.takeIf { it.isNotBlank() }
                                ?: author?.displayName?.lowercase()?.replace(Regex("[^a-z0-9]"), "")
                                ?: "member",
                            authorAvatarUrl = author?.avatarUrl,
                            authorHasSellerBadge = author?.hasSellerBadge ?: false,
                            title = o.optString("title"),
                            description = o.optString("description"),
                            priceNgn = priceVal,
                            category = o.optString("category", "General"),
                            mediaUrl = o.optString("media_url"),
                            mediaType = o.optString("media_type", "image"),
                            whatsappNumber = waNumber,
                            likesCount = o.optInt("likes_count", 0),
                            commentsCount = o.optInt("comments_count", 0),
                            sharesCount = o.optInt("shares_count", 0),
                            viewsCount = o.optInt("views_count", 0),
                            whatsappClicks = o.optInt("whatsapp_clicks", 0),
                            isProduct = o.optBoolean("is_product", true),
                            repostedFromPostId = o.optString("reposted_from_post_id").takeIf { it.isNotBlank() && it != "null" },
                            createdAt = o.optString("created_at"),
                            isLikedByMe = likedIds.contains(id),
                            isSavedByMe = savedIds.contains(id),
                            isAuthorFollowedByMe = followedAuthorIds.contains(authorId)
                        )
                    )
                }
                list.sortedByDescending { it.rankScore() }
            }
        }
    }

    suspend fun toggleLike(session: UserSession, post: PostItem): Result<PostItem> = withContext(Dispatchers.IO) {
        runCatching {
            val nextLiked = !post.isLikedByMe
            val nextCount = if (nextLiked) post.likesCount + 1 else (post.likesCount - 1).coerceAtLeast(0)

            if (nextLiked) {
                val payload = JSONObject()
                    .put("post_id", post.id)
                    .put("user_id", session.userId)
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/post_likes?on_conflict=post_id,user_id")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "resolution=ignore-duplicates,return=minimal")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) {
                        val rawBody = r.body?.string().orEmpty()
                        val isAlreadyLiked = r.code == 409 ||
                            rawBody.contains("23505") ||
                            rawBody.contains("post_likes_pkey", ignoreCase = true) ||
                            rawBody.contains("duplicate key", ignoreCase = true)
                        if (!isAlreadyLiked) {
                            error(parseError(rawBody, "Like failed (${r.code})"))
                        }
                    }
                }
            } else {
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/post_likes?post_id=eq.${enc(post.id)}&user_id=eq.${enc(session.userId)}")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .delete()
                    .build()
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) error(parseError(r.body?.string().orEmpty(), "Unlike failed (${r.code})"))
                }
            }

            post.copy(isLikedByMe = nextLiked, likesCount = nextCount)
        }
    }

    suspend fun toggleSave(session: UserSession, post: PostItem): Result<PostItem> = withContext(Dispatchers.IO) {
        runCatching {
            val nextSaved = !post.isSavedByMe
            if (nextSaved) {
                val payload = JSONObject()
                    .put("post_id", post.id)
                    .put("user_id", session.userId)
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/post_saves")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) error(parseError(r.body?.string().orEmpty(), "Save failed (${r.code})"))
                }
            } else {
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/post_saves?post_id=eq.${enc(post.id)}&user_id=eq.${enc(session.userId)}")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${session.accessToken}")
                    .delete()
                    .build()
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) error(parseError(r.body?.string().orEmpty(), "Remove save failed (${r.code})"))
                }
            }
            post.copy(isSavedByMe = nextSaved)
        }
    }

    suspend fun sharePostInApp(session: UserSession, post: PostItem): Result<PostItem> = withContext(Dispatchers.IO) {
        runCatching {
            val repostPayload = JSONObject()
                .put("seller_id", session.userId)
                .put("reposted_from_post_id", post.id)
                .put("title", post.title)
                .put("description", post.description)
                .put("price_ngn", post.priceNgn ?: 0.0)
                .put("category", post.category)
                .put("media_url", post.mediaUrl)
                .put("media_type", post.mediaType)
                .put("whatsapp_number", post.whatsappNumber ?: "")
                .put("is_product", post.isProduct)
                .put("is_active", true)

            val createReq = Request.Builder()
                .url("$baseUrl/rest/v1/posts")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(repostPayload.toString().toRequestBody(jsonType))
                .build()

            http.newCall(createReq).execute().use { r ->
                if (!r.isSuccessful) error(parseError(r.body?.string().orEmpty(), "Share in-app failed (${r.code})"))
            }

            val nextShares = post.sharesCount + 1
            val patchPayload = JSONObject().put("shares_count", nextShares)
            val patchReq = Request.Builder()
                .url("$baseUrl/rest/v1/posts?id=eq.${enc(post.id)}")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(patchPayload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(patchReq).execute().close()

            post.copy(sharesCount = nextShares)
        }
    }

    fun sharePostOutNative(context: Context, post: PostItem) {
        val baseBody = com.abihani.express.core.ShareText.post(post)
        val subjectText = post.title.ifBlank { "Abihani Express" }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subjectText)
            putExtra(Intent.EXTRA_TEXT, baseBody)
        }
        val chooser = Intent.createChooser(sendIntent, "Share via")
        if (context !is android.app.Activity) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
    suspend fun fetchComments(postId: String, session: UserSession?): Result<List<CommentItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/post_comments?post_id=eq.${enc(postId)}&select=*&order=created_at.desc")
                    .addHeader("apikey", apiKey)
                    .apply {
                        val tok = session?.accessToken
                        if (!tok.isNullOrBlank()) addHeader("Authorization", "Bearer $tok")
                    }
                    .get()
                    .build()

                val rawComments = http.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseError(raw, "Comments unavailable (${resp.code})"))
                    raw
                }
                val arr = JSONArray(rawComments)
                if (arr.length() == 0) return@runCatching emptyList()

                val neededIds = LinkedHashSet<String>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val uid = o.optString("author_id").ifBlank { o.optString("user_id") }
                    if (uid.isNotBlank() && !profileCache.containsKey(uid)) {
                        neededIds.add(uid)
                    }
                }

                if (neededIds.isNotEmpty()) {
                    val inFilter = neededIds.joinToString(",") { "\"${it.replace("\"", "")}\"" }
                    val pReq = Request.Builder()
                        .url("$baseUrl/rest/v1/profiles?id=in.(${enc(inFilter)})&select=*")
                        .addHeader("apikey", apiKey)
                        .apply {
                            val tok = session?.accessToken
                            if (!tok.isNullOrBlank()) addHeader("Authorization", "Bearer $tok")
                        }
                        .get()
                        .build()
                    http.newCall(pReq).execute().use { r ->
                        if (r.isSuccessful) {
                            val pArr = JSONArray(r.body?.string().orEmpty())
                            for (i in 0 until pArr.length()) {
                                val prof = parseProfile(pArr.getJSONObject(i))
                                if (prof.id.isNotBlank()) profileCache[prof.id] = prof
                            }
                        }
                    }
                }

                val out = mutableListOf<CommentItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val uid = o.optString("author_id").ifBlank { o.optString("user_id") }
                    val author = profileCache[uid]
                    val parentId = o.optString("parent_id")
                        .ifBlank { o.optString("parent_comment_id") }
                        .takeIf { it.isNotBlank() && it != "null" }
                    out.add(
                        CommentItem(
                            id = o.optString("id"),
                            postId = o.optString("post_id"),
                            userId = uid,
                            authorName = author?.displayName ?: "Member",
                            authorUsername = author?.username ?: "member",
                            authorAvatarUrl = author?.avatarUrl,
                            authorHasSellerBadge = author?.hasSellerBadge ?: false,
                            content = o.optString("body").ifBlank { o.optString("content") },
                            createdAt = o.optString("created_at"),
                            parentCommentId = parentId
                        )
                    )
                }
                out
            }
        }

    suspend fun addComment(
        session: UserSession,
        post: PostItem,
        content: String,
        parentCommentId: String? = null,
        authorProfile: UserProfile? = null
    ): Result<CommentItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val activeSession = session
                val cleanBody = content.trim()
                val basePayload = JSONObject()
                    .put("post_id", post.id)
                    .put("author_id", activeSession.userId)
                    .put("body", cleanBody)

                fun postCommentRequest(payloadObj: JSONObject): Triple<Boolean, Int, String> {
                    val req = Request.Builder()
                        .url("$baseUrl/rest/v1/post_comments")
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=representation")
                        .post(payloadObj.toString().toRequestBody(jsonType))
                        .build()
                    return http.newCall(req).execute().use { resp ->
                        Triple(resp.isSuccessful, resp.code, resp.body?.string().orEmpty())
                    }
                }

                val payloadWithParent = if (!parentCommentId.isNullOrBlank()) {
                    JSONObject(basePayload.toString()).put("parent_id", parentCommentId)
                } else {
                    basePayload
                }

                var (ok, code, raw) = postCommentRequest(payloadWithParent)
                if (!ok && !parentCommentId.isNullOrBlank() && raw.contains("parent_id", ignoreCase = true)) {
                    val fallbackPayload = JSONObject(basePayload.toString())
                        .put("body", if (cleanBody.startsWith("@")) cleanBody else "@reply $cleanBody")
                    val retry = postCommentRequest(fallbackPayload)
                    ok = retry.first
                    code = retry.second
                    raw = retry.third
                }

                if (!ok) error(parseError(raw, "Could not post comment ($code)"))
                val createdObj = if (raw.trim().startsWith("[")) {
                    JSONArray(raw).optJSONObject(0) ?: JSONObject()
                } else {
                    JSONObject()
                }
                val fallbackHandle = authorProfile?.username?.takeIf { it.isNotBlank() }
                    ?: activeSession.email.substringBefore("@").ifBlank { "member" }
                CommentItem(
                    id = createdObj.optString("id", UUID.randomUUID().toString()),
                    postId = post.id,
                    userId = activeSession.userId,
                    authorName = authorProfile?.displayName?.takeIf { it.isNotBlank() } ?: fallbackHandle,
                    authorUsername = fallbackHandle,
                    authorAvatarUrl = authorProfile?.avatarUrl,
                    authorHasSellerBadge = authorProfile?.hasSellerBadge ?: false,
                    content = createdObj.optString("body").ifBlank { cleanBody },
                    createdAt = createdObj.optString("created_at", "Just now"),
                    parentCommentId = createdObj.optString("parent_id")
                        .takeIf { it.isNotBlank() && it != "null" } ?: parentCommentId
                )
            }
        }

    suspend fun recordEngagement(postId: String, incViews: Boolean, incWhatsapp: Boolean, accessToken: String?) =
        withContext(Dispatchers.IO) {
            runCatching {
                val activeToken = accessToken
                // --- Views: deduped per user via post_views table; trigger bumps posts.views_count ---
                if (incViews && !activeToken.isNullOrBlank()) {
                    // Extract user_id from token? No — caller must pass userId. Fall back: no-op if absent.
                    // This function is called from onPageViewed; we need userId to write post_views.
                    // Use the session.userId passed via accessToken companion — caller passes it separately below.
                    // NOTE: signature kept for compatibility; view insert moved to recordView(postId, userId, token)
                }
                // --- WhatsApp clicks: still direct counter ---
                if (incWhatsapp) {
                    val gReq = Request.Builder()
                        .url("$baseUrl/rest/v1/posts?id=eq.${enc(postId)}&select=whatsapp_clicks")
                        .addHeader("apikey", apiKey)
                        .apply { if (!activeToken.isNullOrBlank()) addHeader("Authorization", "Bearer $activeToken") }
                        .get()
                        .build()
                    var curClicks = 0
                    http.newCall(gReq).execute().use { r ->
                        if (r.isSuccessful) {
                            val arr = JSONArray(r.body?.string().orEmpty())
                            if (arr.length() > 0) curClicks = arr.getJSONObject(0).optInt("whatsapp_clicks", 0)
                        }
                    }
                    val patch = JSONObject().put("whatsapp_clicks", curClicks + 1)
                    val pReq = Request.Builder()
                        .url("$baseUrl/rest/v1/posts?id=eq.${enc(postId)}")
                        .addHeader("apikey", apiKey)
                        .apply { if (!activeToken.isNullOrBlank()) addHeader("Authorization", "Bearer $activeToken") }
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=minimal")
                        .patch(patch.toString().toRequestBody(jsonType))
                        .build()
                    http.newCall(pReq).execute().use { r ->
                        if (!r.isSuccessful) error("Engagement update failed (${r.code})")
                    }
                }
            }
        }

    /** Deduped per-user view: inserts into post_views; trigger handles posts.views_count. */
    suspend fun recordView(postId: String, userId: String, accessToken: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (postId.isBlank() || userId.isBlank() || accessToken.isNullOrBlank()) return@runCatching
                val payload = JSONObject()
                    .put("post_id", postId)
                    .put("user_id", userId)
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/post_views")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer $accessToken")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "resolution=ignore-duplicates,return=minimal")
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                http.newCall(req).execute().use { r ->
                    // 201 created OR 409 conflict (already viewed) both fine
                    if (!r.isSuccessful && r.code != 409) {
                        error("View record failed (${r.code})")
                    }
                }
            }
        }


    suspend fun deletePost(session: UserSession, post: PostItem): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val activeSession = session
                val postId = post.id.trim()
                require(postId.isNotBlank()) { "Missing post ID" }

                fun deleteWhere(pathAndQuery: String): Pair<Boolean, String> {
                    val req = Request.Builder()
                        .url("$baseUrl/rest/v1/$pathAndQuery")
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                        .addHeader("Prefer", "return=minimal")
                        .delete()
                        .build()
                    return http.newCall(req).execute().use { resp ->
                        Pair(resp.isSuccessful, resp.body?.string().orEmpty())
                    }
                }

                // Clear dependent rows first so no orphaned likes/comments/saves remain
                deleteWhere("post_comments?post_id=eq.${enc(postId)}")
                deleteWhere("post_likes?post_id=eq.${enc(postId)}")
                deleteWhere("post_saves?post_id=eq.${enc(postId)}")

                // Also remove reposts referencing this original post if owned or permitted
                val repostCleanupReq = Request.Builder()
                    .url("$baseUrl/rest/v1/posts?reposted_from_post_id=eq.${enc(postId)}")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .patch(JSONObject().put("is_active", false).toString().toRequestBody(jsonType))
                    .build()
                runCatching { http.newCall(repostCleanupReq).execute().close() }

                val (ok, rawBody) = deleteWhere("posts?id=eq.${enc(postId)}&author_id=eq.${enc(activeSession.userId)}")
                if (!ok) {
                    error(parseError(rawBody, "Could not delete post"))
                }
            }
        }

    suspend fun uploadMedia(
        session: UserSession,
        folder: String,
        bytes: ByteArray,
        mimeType: String,
        extension: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val activeSession = session
            val safeExt = extension.lowercase().replace(Regex("[^a-z0-9]"), "")
                .ifBlank { if (mimeType.startsWith("video")) "mp4" else "jpg" }
            val uniqueId = UUID.randomUUID().toString().take(8)
            val objectPath = "$folder/${activeSession.userId}/${System.currentTimeMillis()}_$uniqueId.$safeExt"
            val cleanMime = mimeType.trim().ifBlank {
                if (safeExt == "mp4" || safeExt == "mov") "video/mp4" else "image/jpeg"
            }
            fun buildUploadReq(token: String): Request = Request.Builder()
                .url("$baseUrl/storage/v1/object/${AppConfig.STORAGE_BUCKET}/$objectPath")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", cleanMime)
                .addHeader("x-upsert", "true")
                .post(bytes.toRequestBody(cleanMime.toMediaType()))
                .build()

            val firstRaw = http.newCall(buildUploadReq(activeSession.accessToken)).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) return@use body
                val msg = parseError(body, "Media upload failed (${resp.code})")
                if ((resp.code == 401 || resp.code == 403 || "exp" in msg.lowercase() || "jwt" in msg.lowercase()) && activeSession.refreshToken.isNotBlank()) {
                    "__RETRY_AUTH__:$msg"
                } else {
                    error(msg)
                }
            }
            if (firstRaw.startsWith("__RETRY_AUTH__:")) {
                val refreshed = refreshSessionToken(activeSession).getOrElse {
                    error("Session expired. Please sign in again.")
                }
                http.newCall(buildUploadReq(refreshed.accessToken)).execute().use { resp2 ->
                    val raw2 = resp2.body?.string().orEmpty()
                    if (!resp2.isSuccessful) error(parseError(raw2, "Media upload failed (${resp2.code})"))
                }
            }
            "$baseUrl/storage/v1/object/public/${AppConfig.STORAGE_BUCKET}/$objectPath"
        }
    }

    suspend fun createPost(
        session: UserSession,
        title: String,
        description: String,
        priceNgn: Double?,
        category: String,
        mediaUrl: String,
        mediaType: String,
        whatsappNumber: String?,
        isProduct: Boolean = true
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val activeSession = session
            val payload = JSONObject()
                .put("seller_id", activeSession.userId)
                .put(
                    "title",
                    title.trim().ifBlank {
                        description.trim().lineSequence().firstOrNull()?.take(60)?.ifBlank { "Abihani Reel" } ?: "Abihani Reel"
                    }
                )
                .put("description", description.trim())
                .put("price_ngn", priceNgn ?: 0.0)
                .put("category", category.trim().ifBlank { "General" })
                .put("media_url", mediaUrl.trim())
                .put("media_type", if (mediaType == "video") "video" else "image")
                .put("whatsapp_number", whatsappNumber?.trim().orEmpty())
                .put("is_product", isProduct)
                .put("is_active", true)

            val req = Request.Builder()
                .url("$baseUrl/rest/v1/posts")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Failed to publish post (${resp.code})"))
            }
        }
    }

    suspend fun submitSellerBadgeApplication(
        session: UserSession,
        businessName: String,
        whatsappNumber: String,
        category: String,
        bio: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val activeSession = session
            val payload = JSONObject()
                .put("user_id", activeSession.userId)
                .put("business_name", businessName.trim())
                .put("whatsapp_number", whatsappNumber.trim())
                .put("category", category.trim().ifBlank { "General" })
                .put("bio", bio.trim())
                .put("status", "pending")
            val req = Request.Builder()
                .url("$baseUrl/rest/v1/seller_applications")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Seller badge request failed (${resp.code})"))
            }
        }
    }

    suspend fun fetchSellerApplications(session: UserSession): Result<List<SellerApplicationItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val activeSession = session
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/seller_applications?select=*&order=created_at.desc")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                    .get()
                    .build()
                http.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseError(raw, "Failed to load applications (${resp.code})"))
                    val arr = JSONArray(raw)
                    val out = mutableListOf<SellerApplicationItem>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        out.add(
                            SellerApplicationItem(
                                id = o.optString("id"),
                                userId = o.optString("user_id"),
                                applicantEmail = o.optString("applicant_email", ""),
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
                    out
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
            val activeSession = session
            val payload = JSONObject()
                .put("application_id", applicationId)
                .put("decision", decision)
                .apply {
                    if (!adminNote.isNullOrBlank()) put("admin_note", adminNote.trim())
                }
            val req = Request.Builder()
                .url("$baseUrl/functions/v1/review-seller-application")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(parseError(raw, "Review failed (${resp.code})"))
                "Application marked $decision."
            }
        }
    }

    suspend fun fetchNotifications(session: UserSession): Result<List<NotificationItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val activeSession = session
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/notifications?recipient_id=eq.${enc(activeSession.userId)}&select=*&order=created_at.desc")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                    .get()
                    .build()
                http.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(parseError(raw, "Failed to load notifications (${resp.code})"))
                    val arr = JSONArray(raw)
                    val out = mutableListOf<NotificationItem>()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        out.add(
                            NotificationItem(
                                id = o.optString("id"),
                                recipientId = o.optString("recipient_id"),
                                title = o.optString("title"),
                                body = o.optString("body"),
                                isRead = o.optBoolean("is_read", false),
                                type = o.optString("type"),
                                postId = o.optString("post_id").takeIf { it.isNotBlank() && it != "null" },
                                createdAt = o.optString("created_at")
                            )
                        )
                    }
                    out
                }
            }
        }

    suspend fun markNotificationRead(session: UserSession, notificationId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val activeSession = session
                val payload = JSONObject().put("is_read", true)
                val req = Request.Builder()
                    .url("$baseUrl/rest/v1/notifications?id=eq.${enc(notificationId)}")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer ${activeSession.accessToken}")
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Prefer", "return=minimal")
                    .patch(payload.toString().toRequestBody(jsonType))
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Failed to mark read (${resp.code})")
                }
            }
        }

    /** Bulk-mark all unread notifications as read for this user. */
    suspend fun markAllNotificationsRead(session: UserSession): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("is_read", true)
            val req = Request.Builder()
                .url("$baseUrl/rest/v1/notifications?recipient_id=eq.${enc(session.userId)}&is_read=eq.false")
                .addHeader("apikey", apiKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Prefer", "return=minimal")
                .patch(payload.toString().toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) error("markAllRead failed (${r.code})")
            }
        }
    }

    suspend fun refreshSessionToken(current: UserSession): Result<UserSession> = withContext(Dispatchers.IO) {
        if (current.refreshToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Session expired. Please sign in again."))
        }
        runCatching {
            val payload = JSONObject().put("refresh_token", current.refreshToken).toString()
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseError(raw, "Session expired. Please sign in again."))
                }
                val json = JSONObject(raw)
                parseSessionFromAuthJson(json, current.email)
                    ?: current.copy(
                        accessToken = json.optString("access_token").ifBlank { current.accessToken },
                        refreshToken = json.optString("refresh_token").ifBlank { current.refreshToken }
                    )
            }
        }
    }

    internal suspend fun <T> executeWithSessionRefresh(
        session: UserSession,
        onSessionRefreshed: ((UserSession) -> Unit)? = null,
        block: suspend (UserSession) -> Pair<Int, T>
    ): T {
        val (firstCode, firstVal) = block(session)
        if (firstCode != 401 && firstCode != 403) {
            return firstVal
        }
        val refreshed = refreshSessionToken(session).getOrElse {
            throw IllegalStateException("Session expired. Please sign in again.")
        }
        onSessionRefreshed?.invoke(refreshed)
        val (secondCode, secondVal) = block(refreshed)
        if (secondCode == 401 || secondCode == 403) {
            throw IllegalStateException("Session expired. Please sign in again.")
        }
        return secondVal
    }

}
