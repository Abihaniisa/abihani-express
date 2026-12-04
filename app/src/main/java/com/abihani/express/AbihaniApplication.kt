package com.abihani.express

import android.app.Application
import com.abihani.express.data.SessionStore
import com.abihani.express.data.SupabaseClient
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AbihaniApplication : Application() {
    val sessionStore by lazy { SessionStore(this) }
    val api by lazy { SupabaseClient() }
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun syncFcmTokenIfLoggedIn() {
        val session = sessionStore.loadSession() ?: return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            if (!token.isNullOrBlank()) {
                appScope.launch {
                    api.updateFcmToken(session, token)
                }
            }
        }
    }
}
