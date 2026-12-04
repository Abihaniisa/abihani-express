package com.abihani.express.core

import com.abihani.express.data.PostItem
import com.abihani.express.data.UserProfile

/**
 * Single source of truth for outbound share text.
 * Any screen that shares a post or profile must call these functions.
 * Never inline share strings elsewhere — this file is authoritative.
 */
object ShareText {

    /** Post share text. Format: "Check out {name} (@{handle}) on Abihani Express!\n\n{url}" */
    fun post(post: PostItem): String {
        val author = post.authorName.trim().ifBlank { null }
        val handle = post.authorUsername.trim().ifBlank { null }
        val link = "${AppConfig.SITE_BASE_URL}/reel/${post.id}"

        val lead = when {
            author != null && handle != null -> "Check out $author (@$handle) on Abihani Express!"
            author != null -> "Check out $author on Abihani Express!"
            else -> "Check this out on Abihani Express"
        }
        return "$lead\n\n$link"
    }

    /** Profile share text. Format: "Check out {name} (@{handle}) on Abihani Express!\n\n{url}" */
    fun profile(userId: String, displayName: String?, handle: String?): String {
        val link = "${AppConfig.SITE_BASE_URL}/profile/$userId"
        val name = displayName?.trim()?.ifBlank { null }
        val h = handle?.trim()?.ifBlank { null }?.let { if (it.startsWith("@")) it else "@$it" }

        val lead = when {
            name != null && h != null -> "Check out $name ($h) on Abihani Express!"
            name != null -> "Check out $name on Abihani Express!"
            h != null -> "Check out $h on Abihani Express!"
            else -> "Check out this profile on Abihani Express"
        }
        return "$lead\n\n$link"
    }
}
