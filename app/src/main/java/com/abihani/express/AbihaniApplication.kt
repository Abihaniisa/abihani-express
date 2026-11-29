package com.abihani.express

import android.app.Application
import com.abihani.express.core.network.SupabaseApiClient

class AbihaniApplication : Application() {
    lateinit var apiClient: SupabaseApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        apiClient = SupabaseApiClient(applicationContext)
    }
}
