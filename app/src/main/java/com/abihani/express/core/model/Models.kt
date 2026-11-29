package com.abihani.express.core.model

data class UserProfile(
    val id: String,
    val email: String,
    val displayName: String,
    val role: String,
    val isVerifiedSeller: Boolean,
    val whatsappNumber: String? = null,
    val fcmToken: String? = null
) {
    val isAdmin: Boolean get() = role.equals("admin", true) || email.lowercase() == "abihaniexpress@gmail.com"
    val canPost: Boolean get() = isAdmin || isVerifiedSeller || role.equals("seller", true)
}

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String
)

data class MarketplacePost(
    val id: String,
    val sellerId: String,
    val sellerName: String,
    val isSellerVerified: Boolean,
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
    val createdAt: String,
    val likedByMe: Boolean = false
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
    val createdAt: String
)

data class NotificationItem(
    val id: String,
    val title: String,
    val body: String,
    val isRead: Boolean,
    val createdAt: String
)
