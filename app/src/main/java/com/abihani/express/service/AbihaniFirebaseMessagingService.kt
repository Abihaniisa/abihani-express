package com.abihani.express.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.abihani.express.AbihaniApplication
import com.abihani.express.core.AppConfig
import com.abihani.express.MainActivity
import com.abihaniisa.abihaniexpress.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AbihaniFirebaseMessagingService : FirebaseMessagingService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = applicationContext as? AbihaniApplication ?: return
        val session = app.sessionStore.loadSession() ?: return
        serviceScope.launch {
            app.api.updateFcmToken(session, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title
            ?: message.data["title"]
            ?: "Abihani Express"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: "You have a new update on Abihani Express."
        val postId = message.data["post_id"]?.takeIf { it.isNotBlank() }
        showLocalNotification(title, body, postId)
    }

    private fun showLocalNotification(title: String, body: String, postId: String?) {
        val channelId = CHANNEL_ID
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 250)
            }
            manager.createNotificationChannel(channel)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!postId.isNullOrBlank()) {
                data = Uri.parse("abihaniexpress://reel/$postId")
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            postId.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_ah_red)
            .setLargeIcon(largeIcon(this))
            .setColor(AppConfig.BRAND_RED.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(postId.hashCode().takeIf { it != 0 } ?: System.currentTimeMillis().toInt(), notif)
    }

    companion object {
        private const val CHANNEL_ID = "abihani_express_alerts"
        private const val CHANNEL_NAME = "Abihani Express Alerts"

        @Volatile private var cachedLargeIcon: android.graphics.Bitmap? = null

        private fun largeIcon(ctx: Context): android.graphics.Bitmap? {
            cachedLargeIcon?.let { return it }
            return BitmapFactory.decodeResource(ctx.resources, R.drawable.ic_notif_large)
                ?.also { cachedLargeIcon = it }
        }
    }
}
