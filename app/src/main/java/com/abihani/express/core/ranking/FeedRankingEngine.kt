package com.abihani.express.core.ranking

import com.abihani.express.core.model.MarketplacePost
import kotlin.math.ln

object FeedRankingEngine {
    fun rankPosts(posts: List<MarketplacePost>, query: String = "", category: String = "All"): List<MarketplacePost> {
        val q = query.trim().lowercase()
        return posts
            .filter { post ->
                val matchesCat = category == "All" || post.category.equals(category, ignoreCase = true)
                val matchesQuery = q.isEmpty() ||
                    post.title.lowercase().contains(q) ||
                    post.description.lowercase().contains(q) ||
                    post.sellerName.lowercase().contains(q) ||
                    post.category.lowercase().contains(q)
                matchesCat && matchesQuery
            }
            .sortedByDescending { scorePost(it) }
    }

    fun scorePost(post: MarketplacePost): Double {
        val engagement = (post.likesCount * 2.0) + (post.whatsappClicks * 4.0) + ln((post.viewsCount + 1).toDouble())
        val sellerBoost = if (post.isSellerVerified) 3.5 else 0.0
        val mediaBoost = if (post.mediaType.equals("video", true)) 1.5 else 0.5
        return engagement + sellerBoost + mediaBoost
    }
}
