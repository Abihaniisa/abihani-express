package com.abihani.express.core.ranking

import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.ProductPost
import java.time.Duration
import java.time.Instant
import kotlin.math.ln
import kotlin.math.pow

object FeedRankingEngine {

    fun rankForYou(
        posts: List<ProductPost>,
        followedSellerIds: Set<String>,
        nowInstant: Instant = Instant.now()
    ): List<ProductPost> {
        val w = AppConfig.RankingWeights
        val scored = posts.map { post ->
            val ageHours = parseAgeHours(post.createdAt, nowInstant).coerceAtLeast(0.0)
            val watchSeconds = (post.avgWatchMs / 1000.0).coerceAtLeast(0.0)

            val watchScore = ln(1.0 + watchSeconds) * w.WATCH_TIME_WEIGHT
            val completionScore = post.completionRate.coerceIn(0f, 1f) * w.COMPLETION_RATE_WEIGHT
            val likesScore = ln(1.0 + post.likesCount.coerceAtLeast(0)) * w.LIKES_WEIGHT
            val commentsScore = ln(1.0 + post.commentsCount.coerceAtLeast(0)) * w.COMMENTS_WEIGHT
            val sharesScore = ln(1.0 + post.sharesCount.coerceAtLeast(0)) * w.SHARES_WEIGHT

            val recencyDecay = 0.5.pow(ageHours / w.RECENCY_HALF_LIFE_HOURS) * w.RECENCY_WEIGHT
            val discoveryBoost = if (ageHours <= w.NEW_POST_MAX_AGE_HOURS && post.viewsCount < 25) {
                w.NEW_POST_DISCOVERY_BOOST
            } else {
                0.0
            }
            val followedBoost = if (followedSellerIds.contains(post.authorId) || post.isFollowedByMe) {
                w.FOLLOWED_SELLER_BOOST
            } else {
                0.0
            }

            val baseScore = watchScore + completionScore + likesScore + commentsScore +
                sharesScore + recencyDecay + discoveryBoost + followedBoost
            post to baseScore
        }.sortedByDescending { it.second }.map { it.first }

        val remaining = scored.toMutableList()
        val ordered = mutableListOf<ProductPost>()
        val recentAuthors = ArrayDeque<String>()

        while (remaining.isNotEmpty()) {
            var bestIndex = 0
            var bestAdjustedScore = Double.NEGATIVE_INFINITY

            for (i in remaining.indices) {
                val candidate = remaining[i]
                val repeatCount = recentAuthors.count { it == candidate.authorId }
                val penalty = repeatCount * w.SAME_SELLER_PENALTY_STEP
                val rawIndexBonus = (remaining.size - i) * 0.01
                val adjusted = rawIndexBonus - penalty

                if (adjusted > bestAdjustedScore) {
                    bestAdjustedScore = adjusted
                    bestIndex = i
                }
            }

            val chosen = remaining.removeAt(bestIndex)
            ordered.add(chosen)
            recentAuthors.addLast(chosen.authorId)
            if (recentAuthors.size > 3) {
                recentAuthors.removeFirst()
            }
        }

        return ordered
    }

    fun rankFollowing(
        posts: List<ProductPost>,
        followedSellerIds: Set<String>
    ): List<ProductPost> {
        return posts
            .filter { followedSellerIds.contains(it.authorId) || it.isFollowedByMe }
            .sortedByDescending { it.createdAt }
    }

    private fun parseAgeHours(isoTimestamp: String, now: Instant): Double {
        return try {
            val parsed = Instant.parse(isoTimestamp)
            Duration.between(parsed, now).toMinutes() / 60.0
        } catch (_: Exception) {
            12.0
        }
    }
}
