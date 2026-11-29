package com.abihani.express.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String = "",
    val email: String = "",
    @SerialName("full_name") val fullName: String = "",
    val username: String? = null,
    val bio: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("profile_location") val profileLocation: String = "",
    @SerialName("whatsapp_number") val whatsappNumber: String = "",
    @SerialName("is_seller_approved") val isSellerApproved: Boolean = false,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("is_suspended") val isSuspended: Boolean = false,
    @SerialName("followers_count") val followersCount: Int = 0,
    @SerialName("following_count") val followingCount: Int = 0
) {
    fun displayName(): String =
        fullName.ifBlank { username ?: email.substringBefore("@").ifBlank { "Member" } }
}

@Serializable
data class SellerApplication(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("business_name") val businessName: String = "",
    @SerialName("whatsapp_number") val whatsappNumber: String = "",
    @SerialName("product_location") val productLocation: String = "",
    @SerialName("category_focus") val categoryFocus: String = "General",
    @SerialName("pitch_notes") val pitchNotes: String = "",
    val status: String = "pending",
    @SerialName("reviewer_notes") val reviewerNotes: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class ProductPost(
    val id: String = "",
    @SerialName("author_id") val authorId: String = "",
    @SerialName("media_type") val mediaType: String = "photo",
    @SerialName("media_urls") val mediaUrls: List<String> = emptyList(),
    @SerialName("video_duration_sec") val videoDurationSec: Int? = null,
    @SerialName("product_name") val productName: String = "",
    val description: String = "",
    @SerialName("price_amount") val priceAmount: Double = 0.0,
    @SerialName("currency_code") val currencyCode: String = "NGN",
    @SerialName("product_location") val productLocation: String = "",
    val category: String = "General",
    @SerialName("share_slug") val shareSlug: String = "",
    @SerialName("likes_count") val likesCount: Int = 0,
    @SerialName("comments_count") val commentsCount: Int = 0,
    @SerialName("shares_count") val sharesCount: Int = 0,
    @SerialName("views_count") val viewsCount: Int = 0,
    @SerialName("avg_watch_ms") val avgWatchMs: Long = 0L,
    @SerialName("completion_rate") val completionRate: Float = 0f,
    @SerialName("is_hidden") val isHidden: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    val sellerName: String = "",
    val sellerUsername: String = "",
    val sellerAvatarUrl: String? = null,
    val sellerProfileLocation: String = "",
    val sellerWhatsappNumber: String = "",
    val sellerApproved: Boolean = false,
    val sellerFollowersCount: Int = 0,
    val isLikedByMe: Boolean = false,
    val isFollowedByMe: Boolean = false
)

@Serializable
data class PostComment(
    val id: String = "",
    @SerialName("post_id") val postId: String = "",
    @SerialName("user_id") val userId: String = "",
    val content: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val authorName: String = "",
    val authorUsername: String = ""
)

@Serializable
data class NotificationItem(
    val id: String = "",
    @SerialName("recipient_id") val recipientId: String = "",
    @SerialName("actor_id") val actorId: String? = null,
    @SerialName("notif_type") val notifType: String = "system",
    val title: String = "",
    val body: String = "",
    @SerialName("target_post_id") val targetPostId: String? = null,
    @SerialName("target_user_id") val targetUserId: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)
