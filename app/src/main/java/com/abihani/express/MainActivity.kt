package com.abihani.express

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.abihani.express.core.model.*
import com.abihani.express.core.network.SupabaseApiClient
import com.abihani.express.core.ranking.FeedRankingEngine
import com.abihani.express.core.ui.AbihaniTheme
import com.abihani.express.features.activity.ActivityNotificationsScreen
import com.abihani.express.features.create.CreatePostScreen
import com.abihani.express.features.discover.DiscoverScreen
import com.abihani.express.features.feed.MarketFeedScreen
import com.abihani.express.features.profile.ProfileAndSellerScreen
import com.abihani.express.service.AbihaniFirebaseMessagingService
import kotlinx.coroutines.launch

private enum class AppTab(val label: String, val icon: ImageVector) {
    FEED("Feed", Icons.Filled.PlayArrow),
    DISCOVER("Discover", Icons.Filled.Search),
    CREATE("Post", Icons.Filled.AddCircle),
    ACTIVITY("Activity", Icons.Filled.Notifications),
    PROFILE("Profile", Icons.Filled.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AbihaniTheme {
                AbihaniExpressApp()
            }
        }
    }
}

@Composable
private fun AbihaniExpressApp() {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(AppTab.FEED) }

    var session by remember { mutableStateOf<AuthSession?>(null) }
    var profile by remember { mutableStateOf<UserProfile?>(null) }
    var isAuthLoading by remember { mutableStateOf(false) }
    var authMessage by remember { mutableStateOf<String?>(null) }

    var rawPosts by remember { mutableStateOf<List<MarketplacePost>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    var notifications by remember { mutableStateOf<List<NotificationItem>>(emptyList()) }
    var pendingApplications by remember { mutableStateOf<List<SellerApplicationItem>>(emptyList()) }

    var isPublishing by remember { mutableStateOf(false) }
    var publishStatus by remember { mutableStateOf<String?>(null) }
    var sellerMessage by remember { mutableStateOf<String?>(null) }

    fun refreshFeed() {
        scope.launch {
            SupabaseApiClient.fetchFeedPosts(session).onSuccess { rawPosts = it }
        }
    }

    fun refreshUserData(currentSession: AuthSession, currentProfile: UserProfile) {
        scope.launch {
            SupabaseApiClient.fetchNotifications(currentSession).onSuccess { notifications = it }
            if (currentProfile.isAdmin) {
                SupabaseApiClient.fetchPendingSellerApplications(currentSession).onSuccess { pendingApplications = it }
            }
            AbihaniFirebaseMessagingService.TokenHolder.latestToken?.let { tok ->
                SupabaseApiClient.updateFcmToken(currentSession, tok)
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshFeed()
    }

    val rankedPosts = remember(rawPosts, searchQuery, selectedCategory) {
        FeedRankingEngine.rankPosts(rawPosts, searchQuery, selectedCategory)
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = {
                            selectedTab = tab
                            if (tab == AppTab.FEED || tab == AppTab.DISCOVER) refreshFeed()
                            val s = session
                            val p = profile
                            if (s != null && p != null && (tab == AppTab.ACTIVITY || tab == AppTab.PROFILE)) {
                                refreshUserData(s, p)
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                AppTab.FEED -> MarketFeedScreen(
                    posts = rankedPosts,
                    onToggleLike = { post ->
                        val s = session ?: run {
                            authMessage = "Sign in to like products."
                            selectedTab = AppTab.PROFILE
                            return@MarketFeedScreen
                        }
                        scope.launch {
                            SupabaseApiClient.toggleLike(s, post).onSuccess { updated ->
                                rawPosts = rawPosts.map { if (it.id == updated.id) updated else it }
                            }
                        }
                    },
                    onOrderWhatsApp = { post ->
                        scope.launch {
                            SupabaseApiClient.recordWhatsAppClick(post, session)
                        }
                    }
                )

                AppTab.DISCOVER -> DiscoverScreen(
                    posts = rankedPosts,
                    query = searchQuery,
                    selectedCategory = selectedCategory,
                    onQueryChange = { searchQuery = it },
                    onCategoryChange = { selectedCategory = it },
                    onSelectPost = { selectedTab = AppTab.FEED }
                )

                AppTab.CREATE -> CreatePostScreen(
                    canPost = profile?.canPost == true,
                    defaultWhatsApp = profile?.whatsappNumber ?: "",
                    isSubmitting = isPublishing,
                    statusMessage = publishStatus,
                    onPublish = { title, desc, price, cat, wa, bytes, ext, mime, mediaType ->
                        val s = session ?: return@CreatePostScreen
                        isPublishing = true
                        publishStatus = null
                        scope.launch {
                            val uploaded = SupabaseApiClient.uploadMediaBytes(s, bytes, ext, mime)
                            uploaded.fold(
                                onSuccess = { url ->
                                    val created = SupabaseApiClient.createPost(s, title, desc, price, cat, url, mediaType, wa)
                                    created.fold(
                                        onSuccess = {
                                            publishStatus = "Published to feed."
                                            refreshFeed()
                                        },
                                        onFailure = { publishStatus = it.message }
                                    )
                                },
                                onFailure = { publishStatus = it.message }
                            )
                            isPublishing = false
                        }
                    }
                )

                AppTab.ACTIVITY -> ActivityNotificationsScreen(
                    isSignedIn = session != null,
                    items = notifications,
                    onRefresh = {
                        val s = session
                        val p = profile
                        if (s != null && p != null) refreshUserData(s, p)
                    }
                )

                AppTab.PROFILE -> ProfileAndSellerScreen(
                    profile = profile,
                    isAuthLoading = isAuthLoading,
                    authMessage = authMessage,
                    sellerMessage = sellerMessage,
                    pendingApplications = pendingApplications,
                    onSignIn = { email, pw ->
                        isAuthLoading = true
                        authMessage = null
                        scope.launch {
                            SupabaseApiClient.signIn(email, pw).fold(
                                onSuccess = { s ->
                                    session = s
                                    SupabaseApiClient.fetchProfile(s).fold(
                                        onSuccess = { p ->
                                            profile = p
                                            refreshUserData(s, p)
                                        },
                                        onFailure = { authMessage = it.message }
                                    )
                                },
                                onFailure = { authMessage = it.message }
                            )
                            isAuthLoading = false
                        }
                    },
                    onSignUp = { email, pw, name ->
                        isAuthLoading = true
                        authMessage = null
                        scope.launch {
                            SupabaseApiClient.signUp(email, pw, name).fold(
                                onSuccess = { s ->
                                    if (s != null) {
                                        session = s
                                        SupabaseApiClient.fetchProfile(s).onSuccess { p ->
                                            profile = p
                                            refreshUserData(s, p)
                                        }
                                    } else {
                                        authMessage = "Account created. Confirm email if required, then sign in."
                                    }
                                },
                                onFailure = { authMessage = it.message }
                            )
                            isAuthLoading = false
                        }
                    },
                    onSignOut = {
                        session = null
                        profile = null
                        notifications = emptyList()
                        pendingApplications = emptyList()
                    },
                    onApplySeller = { biz, wa, cat, bio ->
                        val s = session ?: return@ProfileAndSellerScreen
                        sellerMessage = null
                        scope.launch {
                            SupabaseApiClient.submitSellerApplication(s, biz, wa, cat, bio).fold(
                                onSuccess = { sellerMessage = "Seller application submitted for admin review." },
                                onFailure = { sellerMessage = it.message }
                            )
                        }
                    },
                    onReviewApplication = { appId, decision ->
                        val s = session
                        val p = profile
                        if (s != null && p != null) {
                            scope.launch {
                                SupabaseApiClient.reviewSellerApplication(s, appId, decision).onSuccess {
                                    refreshUserData(s, p)
                                }
                            }
                        }
                    },
                    onRefreshAdmin = {
                        val s = session
                        if (s != null) {
                            scope.launch {
                                SupabaseApiClient.fetchPendingSellerApplications(s).onSuccess { pendingApplications = it }
                            }
                        }
                    }
                )
            }
        }
    }
}
