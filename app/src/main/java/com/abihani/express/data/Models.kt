package com.abihani.express.data

import com.abihani.express.core.AppConfig

data class UserSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String
)

data class UserProfile(
    val id: String,
    val email: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String?,
    val bio: String?,
    val role: String,
    val isVerifiedSeller: Boolean,
    val whatsappNumber: String?,
    val fcmToken: String?,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val isFollowedByMe: Boolean = false
) {
    val isAdmin: Boolean
        get() = role.equals("admin", ignoreCase = true) ||
            email.equals(AppConfig.adminEmail, ignoreCase = true)

    val hasSellerBadge: Boolean
        get() = isVerifiedSeller || isAdmin

    val handle: String
        get() = "@" + username.ifBlank { email.substringBefore("@") }
}

data class PostItem(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorUsername: String,
    val authorAvatarUrl: String?,
    val authorHasSellerBadge: Boolean,
    val title: String,
    val description: String,
    val priceNgn: Double?,
    val category: String,
    val mediaUrl: String,
    val mediaType: String,
    val whatsappNumber: String?,
    val likesCount: Int,
    val commentsCount: Int,
    val sharesCount: Int = 0,
    val viewsCount: Int,
    val whatsappClicks: Int,
    val isProduct: Boolean = true,
    val repostedFromPostId: String? = null,
    val createdAt: String,
    val isLikedByMe: Boolean = false,
    val isSavedByMe: Boolean = false,
    val isAuthorFollowedByMe: Boolean = false
) {
    val canBuyOnWhatsapp: Boolean
        get() = authorHasSellerBadge && !whatsappNumber.isNullOrBlank()

    val hasWhatsappContact: Boolean
        get() = !whatsappNumber.isNullOrBlank()

    fun rankScore(): Double =
        (likesCount * 3.0) +
            (commentsCount * 4.0) +
            (sharesCount * 4.5) +
            (whatsappClicks * 5.0) +
            (viewsCount * 0.25)
}

data class CommentItem(
    val id: String,
    val postId: String,
    val userId: String,
    val authorName: String,
    val authorUsername: String,
    val authorAvatarUrl: String?,
    val authorHasSellerBadge: Boolean,
    val content: String,
    val createdAt: String,
    val parentCommentId: String? = null
)

data class SellerApplicationItem(
    val id: String,
    val userId: String,
    val applicantEmail: String,
    val businessName: String,
    val whatsappNumber: String,
    val category: String,
    val bio: String,
    val status: String,
    val adminNote: String?,
    val createdAt: String
)

data class NotificationItem(
    val id: String,
    val recipientId: String,
    val title: String,
    val body: String,
    val isRead: Boolean,
    val createdAt: String,
    val type: String = "",
    val postId: String? = null
)
