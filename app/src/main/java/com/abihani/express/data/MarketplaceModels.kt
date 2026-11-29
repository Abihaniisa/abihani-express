package com.abihani.express.data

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
    val role: String,
    val isVerifiedSeller: Boolean,
    val whatsappNumber: String?,
    val fcmToken: String?
) {
    val canPost: Boolean
        get() = role == "seller" || role == "admin" || isVerifiedSeller

    val isAdmin: Boolean
        get() = role == "admin" || email.equals("abihaniexpress@gmail.com", ignoreCase = true)
}

data class MarketplacePost(
    val id: String,
    val sellerId: String,
    val title: String,
    val description: String,
    val priceNgn: Double,
    val category: String,
    val mediaUrl: String,
    val mediaType: String,
    val whatsappNumber: String,
    val likesCount: Int,
    val viewsCount: Int,
    val whatsappClicks: Int,
    val isActive: Boolean,
    val createdAt: String,
    val isLikedByMe: Boolean = false
) {
    fun engagementScore(): Double {
        val base = (likesCount * 3.0) + (whatsappClicks * 5.0) + (viewsCount * 0.2)
        val recencyBoost = if (createdAt.isNotBlank()) 10.0 else 0.0
        return base + recencyBoost
    }
}

data class SellerApplicationItem(
    val id: String,
    val userId: String,
    val businessName: String,
    val whatsappNumber: String,
    val category: String,
    val bio: String,
    val status: String,
    val adminNote: String?,
    val createdAt: String
)

data class AppNotificationItem(
    val id: String,
    val recipientId: String,
    val title: String,
    val body: String,
    val channel: String,
    val isRead: Boolean,
    val createdAt: String
)
