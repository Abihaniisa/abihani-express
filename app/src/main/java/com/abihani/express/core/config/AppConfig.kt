package com.abihani.express.core.config

import com.abihaniisa.abihaniexpress.BuildConfig

object AppConfig {
    val supabaseUrl: String get() = BuildConfig.SUPABASE_URL.trimEnd('/')
    val supabasePublishableKey: String get() = BuildConfig.SUPABASE_PUBLISHABLE_KEY
    val adminEmail: String get() = BuildConfig.ADMIN_EMAIL.lowercase()
    const val mediaBucket: String = "marketplace-media"
}
