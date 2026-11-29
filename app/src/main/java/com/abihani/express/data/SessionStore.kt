package com.abihani.express.data

import android.content.Context

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("abihani_session_prefs", Context.MODE_PRIVATE)

    fun saveSession(session: UserSession) {
        prefs.edit()
            .putString("access_token", session.accessToken)
            .putString("refresh_token", session.refreshToken)
            .putString("user_id", session.userId)
            .putString("email", session.email)
            .apply()
    }

    fun loadSession(): UserSession? {
        val token = prefs.getString("access_token", null) ?: return null
        val refresh = prefs.getString("refresh_token", "") ?: ""
        val uid = prefs.getString("user_id", null) ?: return null
        val email = prefs.getString("email", "") ?: ""
        if (token.isBlank() || uid.isBlank()) return null
        return UserSession(token, refresh, uid, email)
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    fun savePendingFcmToken(token: String) {
        prefs.edit().putString("pending_fcm_token", token).apply()
    }

    fun loadPendingFcmToken(): String? = prefs.getString("pending_fcm_token", null)
}
