package com.abihani.express

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.abihani.express.ui.AbihaniExpressTheme
import com.abihani.express.ui.MarketplaceScreen

class MainActivity : ComponentActivity() {
    private val pendingReelId = mutableStateOf<String?>(null)
    private val pendingProfileId = mutableStateOf<String?>(null)
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        extractDeepLink(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        (applicationContext as? AbihaniApplication)?.syncFcmTokenIfLoggedIn()

        setContent {
            AbihaniExpressTheme {
                MarketplaceScreen(
                    deepLinkReelId = pendingReelId.value,
                    onConsumeDeepLinkReel = { pendingReelId.value = null },
                    deepLinkProfileId = pendingProfileId.value,
                    onConsumeDeepLinkProfile = { pendingProfileId.value = null }
                )
            }
        }
    }

    private fun extractDeepLink(intent: Intent?) {
        val uri = intent?.data ?: return

        // Custom scheme: abihaniexpress://reel/{id}  or  abihaniexpress://profile/{id}
        if (uri.scheme == "abihaniexpress") {
            val id = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: return
            when (uri.host) {
                "reel" -> pendingReelId.value = id
                "profile" -> pendingProfileId.value = id
            }
            return
        }

        // HTTPS: https://abihaniexpress.com.ng/reel/{id}  or  /profile/{id}
        if (uri.scheme == "https" && uri.host == "abihaniexpress.com.ng") {
            val segs = uri.pathSegments
            if (segs.size < 2) return
            val id = segs[1].takeIf { it.isNotBlank() } ?: return
            when (segs[0]) {
                "reel" -> pendingReelId.value = id
                "profile" -> pendingProfileId.value = id
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }
}
