package com.abihani.express.data

/**
 * Per-post engagement cache. Smart-lie architecture:
 *  - UI reads from here first (instant, honest-plausible).
 *  - Background refresh silently updates.
 *  - TTL prevents staleness from being permanent.
 * Aggressive but bounded: O(1) reads/writes, memory capped at 500 posts.
 */
object PostEngagementCache {
    private const val TTL_MS = 30_000L
    private const val MAX_ENTRIES = 500

    data class Engagement(
        val likes: Int,
        val comments: Int,
        val views: Int,
        val shares: Int,
        val isLikedByMe: Boolean,
        val isSavedByMe: Boolean,
        val isAuthorFollowedByMe: Boolean,
        val fetchedAt: Long,
    ) {
        fun isFresh() = System.currentTimeMillis() - fetchedAt < TTL_MS
    }

    private val map = java.util.concurrent.ConcurrentHashMap<String, Engagement>()

    fun get(postId: String): Engagement? {
        val e = map[postId] ?: return null
        return if (e.isFresh()) e else null
    }

    fun getStale(postId: String): Engagement? = map[postId]

    fun put(postId: String, e: Engagement) {
        if (map.size > MAX_ENTRIES) {
            // crude eviction: drop 10 oldest
            val oldest = map.entries.sortedBy { it.value.fetchedAt }.take(10).map { it.key }
            oldest.forEach { map.remove(it) }
        }
        map[postId] = e
    }

    fun updateFromPost(post: PostItem) {
        put(post.id, Engagement(
            likes = post.likesCount,
            comments = post.commentsCount,
            views = post.viewsCount,
            shares = post.sharesCount,
            isLikedByMe = post.isLikedByMe,
            isSavedByMe = post.isSavedByMe,
            isAuthorFollowedByMe = post.isAuthorFollowedByMe,
            fetchedAt = System.currentTimeMillis(),
        ))
    }

    fun optimisticLike(postId: String, liked: Boolean) {
        val e = map[postId] ?: return
        map[postId] = e.copy(
            likes = (e.likes + if (liked) 1 else -1).coerceAtLeast(0),
            isLikedByMe = liked,
            fetchedAt = System.currentTimeMillis(),
        )
    }

    fun optimisticSave(postId: String, saved: Boolean) {
        val e = map[postId] ?: return
        map[postId] = e.copy(isSavedByMe = saved, fetchedAt = System.currentTimeMillis())
    }

    fun optimisticComment(postId: String) {
        val e = map[postId] ?: return
        map[postId] = e.copy(comments = e.comments + 1, fetchedAt = System.currentTimeMillis())
    }

    fun invalidate(postId: String) { map.remove(postId) }
    fun clear() { map.clear() }
}
