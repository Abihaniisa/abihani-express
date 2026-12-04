package com.abihani.express.core

import com.abihaniisa.abihaniexpress.BuildConfig

object AppConfig {
    val supabaseUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/')
    val supabasePublishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    val adminEmail: String = BuildConfig.ADMIN_EMAIL.trim()
    const val STORAGE_BUCKET = "marketplace-media"

    /** Canonical public site — used for all outbound share links. */
    const val SITE_HOST = "abihaniexpress.com.ng"
    const val SITE_BASE_URL = "https://$SITE_HOST"

    /** Brand accent — used by Compose theme and native Notification builders.
     *  Keep in sync with ui/Theme.kt BrandRed. */
    const val BRAND_RED: Long = 0xFFCC171C
}
