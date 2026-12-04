package com.abihani.express.data

import android.content.Context

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("abihani_express_session_v1", Context.MODE_PRIVATE)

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
        val userId = prefs.getString("user_id", null) ?: return null
        val email = prefs.getString("email", null) ?: ""
        val refresh = prefs.getString("refresh_token", null) ?: ""
        if (token.isBlank() || userId.isBlank()) return null
        return UserSession(
            accessToken = token,
            refreshToken = refresh,
            userId = userId,
            email = email
        )
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    fun saveFeedIndex(idx: Int) {
        prefs.edit().putInt("feed_index", idx).apply()
    }

    fun loadFeedIndex(): Int = prefs.getInt("feed_index", 0)
}
