package com.abihani.express

import android.app.Application
import com.abihani.express.service.AbihaniFirebaseMessagingService
import com.google.firebase.messaging.FirebaseMessaging

class AbihaniApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            AbihaniFirebaseMessagingService.TokenHolder.latestToken = token
        }
    }
}
