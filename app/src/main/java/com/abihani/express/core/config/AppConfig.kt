package com.abihani.express.core.config

import com.abihani.express.BuildConfig

object AppConfig {
    const val SUPABASE_URL: String = BuildConfig.SUPABASE_URL
    const val SUPABASE_ANON_KEY: String = BuildConfig.SUPABASE_ANON_KEY
    const val FOUNDER_ADMIN_EMAIL: String = BuildConfig.FOUNDER_ADMIN_EMAIL
    const val SHARE_BASE_URL: String = "https://abihani.express/p"

    const val MAX_PHOTOS_PER_POST: Int = 5
    const val MAX_VIDEOS_PER_POST: Int = 1

    const val BUCKET_MEDIA_POSTS: String = "media-posts"
    const val BUCKET_AVATARS: String = "avatars"

    object RankingWeights {
        const val WATCH_TIME_WEIGHT: Double = 0.25
        const val COMPLETION_RATE_WEIGHT: Double = 0.25
        const val LIKES_WEIGHT: Double = 0.18
        const val COMMENTS_WEIGHT: Double = 0.15
        const val SHARES_WEIGHT: Double = 0.12
        const val RECENCY_HALF_LIFE_HOURS: Double = 24.0
        const val RECENCY_WEIGHT: Double = 0.30
        const val NEW_POST_DISCOVERY_BOOST: Double = 0.22
        const val NEW_POST_MAX_AGE_HOURS: Double = 18.0
        const val FOLLOWED_SELLER_BOOST: Double = 0.35
        const val SAME_SELLER_PENALTY_STEP: Double = 0.28
    }

    fun isFounderAdmin(email: String?, isAdminFlag: Boolean = false): Boolean {
        if (isAdminFlag) return true
        return !email.isNullOrBlank() && email.trim().equals(FOUNDER_ADMIN_EMAIL, ignoreCase = true)
    }
}
