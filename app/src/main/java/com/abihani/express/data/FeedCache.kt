package com.abihani.express.data

/**
 * In-memory feed cache with TTL. Survives recomposition and screen rotations.
 * Designed to scale: reads/writes are O(1), memory-bound by list size.
 * On process death, cache dies — that is correct; SessionStore holds the fallback start index.
 */
object FeedCache {
    private const val TTL_MS = 60_000L
    @Volatile private var cached: List<PostItem>? = null
    @Volatile private var lastFetchMs: Long = 0L
    @Volatile private var cachedMode: String = ""

    fun isFresh(mode: String): Boolean {
        val list = cached ?: return false
        return cachedMode == mode && System.currentTimeMillis() - lastFetchMs < TTL_MS && list.isNotEmpty()
    }

    fun get(mode: String): List<PostItem>? = if (isFresh(mode)) cached else null

    fun put(mode: String, posts: List<PostItem>) {
        cached = posts
        cachedMode = mode
        lastFetchMs = System.currentTimeMillis()
    }

    fun invalidate() {
        cached = null
        lastFetchMs = 0L
        cachedMode = ""
    }
}
