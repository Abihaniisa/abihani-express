package com.abihani.express

import android.app.Application
import com.abihani.express.data.SessionStore
import com.abihani.express.data.SupabaseMarketplaceApi
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AbihaniApplication : Application() {
    lateinit var sessionStore: SessionStore
        private set
    lateinit var api: SupabaseMarketplaceApi
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        sessionStore = SessionStore(this)
        api = SupabaseMarketplaceApi()
        syncFcmTokenIfLoggedIn()
    }

    fun syncFcmTokenIfLoggedIn() {
        val session = sessionStore.loadSession() ?: return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (!token.isNullOrBlank()) {
                sessionStore.savePendingFcmToken(token)
                appScope.launch {
                    api.updateFcmToken(session, token)
                }
            }
        }
    }
}
