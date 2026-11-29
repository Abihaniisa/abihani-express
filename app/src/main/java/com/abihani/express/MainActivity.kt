package com.abihani.express

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.*
import com.abihani.express.core.ranking.FeedRankingEngine
import com.abihani.express.core.ui.AbihaniRed
import com.abihani.express.core.ui.AbihaniTheme
import com.abihani.express.features.activity.ActivityNotificationsScreen
import com.abihani.express.features.admin.AdminDashboardScreen
import com.abihani.express.features.auth.AuthScreen
import com.abihani.express.features.create.CreatePostScreen
import com.abihani.express.features.discover.DiscoverScreen
import com.abihani.express.features.feed.MarketFeedScreen
import com.abihani.express.features.profile.ProfileAndSellerScreen
import kotlinx.coroutines.launch
import java.util.UUID

enum class NavDestination(val label: String, val icon: ImageVector) {
    MARKET("Market", Icons.Filled.LocalMall),
    DISCOVER("Discover", Icons.Filled.Explore),
    CREATE("Create", Icons.Filled.AddCircle),
    ACTIVITY("Activity", Icons.Filled.Notifications),
    PROFILE("Profile", Icons.Filled.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as AbihaniApplication

        setContent {
            val scope = rememberCoroutineScope()
            val api = app.apiClient
            val context = LocalContext.current

            var currentDestination by remember { mutableStateOf(NavDestination.MARKET) }
            var showAuthSheet by remember { mutableStateOf(false) }
            var showAdminSheet by remember { mutableStateOf(false) }

            var session by remember { mutableStateOf(api.getSession()) }
            var currentUser by remember { mutableStateOf<UserProfile?>(null) }
            var mySellerApp by remember { mutableStateOf<SellerApplication?>(null) }
            var adminApplications by remember { mutableStateOf<List<SellerApplication>>(emptyList()) }

            var rawPosts by remember { mutableStateOf<List<ProductPost>>(emptyList()) }
            var followedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
            var notifications by remember { mutableStateOf<List<NotificationItem>>(emptyList()) }

            var isLoadingFeed by remember { mutableStateOf(true) }
            var feedError by remember { mutableStateOf<String?>(null) }

            var authLoading by remember { mutableStateOf(false) }
            var authError by remember { mutableStateOf<String?>(null) }
            var authInfo by remember { mutableStateOf<String?>(null) }

            var isPublishing by remember { mutableStateOf(false) }
            var uploadProgress by remember { mutableFloatStateOf(0f) }
            var createStatus by remember { mutableStateOf<String?>(null) }
            var profileStatus by remember { mutableStateOf<String?>(null) }

            var activeCommentPost by remember { mutableStateOf<ProductPost?>(null) }
            var postComments by remember { mutableStateOf<List<PostComment>>(emptyList()) }
            var commentInput by remember { mutableStateOf("") }

            fun refreshAllData() {
                scope.launch {
                    isLoadingFeed = true
                    feedError = null
                    val activeSession = api.getSession()
                    session = activeSession

                    if (activeSession != null && activeSession.userId.isNotBlank()) {
                        api.getProfile(activeSession.userId).onSuccess { prof ->
                            currentUser = prof
                            if (AppConfig.isFounderAdmin(prof.email, prof.isAdmin)) {
                                api.adminFetchSellerApplications().onSuccess { adminApplications = it }
                            }
                        }
                        followedIds = api.getFollowedSellerIds(activeSession.userId)
                        api.getMySellerApplication(activeSession.userId).onSuccess { mySellerApp = it }
                        api.fetchNotifications(activeSession.userId).onSuccess { notifications = it }
                    } else {
                        currentUser = null
                        followedIds = emptySet()
                        mySellerApp = null
                        notifications = emptyList()
                    }

                    api.fetchPostsWithSellers(activeSession?.userId)
                        .onSuccess { rawPosts = it }
                        .onFailure { feedError = it.message ?: "Failed to load feed" }

                    isLoadingFeed = false
                }
            }

            LaunchedEffect(Unit) {
                refreshAllData()
            }

            val forYouRanked = remember(rawPosts, followedIds) {
                FeedRankingEngine.rankForYou(rawPosts, followedIds)
            }
            val followingRanked = remember(rawPosts, followedIds) {
                FeedRankingEngine.rankFollowing(rawPosts, followedIds)
            }

            val isDarkFeed = currentDestination == NavDestination.MARKET && !showAuthSheet && !showAdminSheet

            AbihaniTheme(darkTheme = isDarkFeed) {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = AbihaniRed,
                                        selectedTextColor = AbihaniRed,
                                        indicatorColor = AbihaniRed.copy(alpha = 0.14f)
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    androidx.compose.foundation.layout.Box(modifier = Modifier.padding(innerPadding)) {
                        when (currentDestination) {
                            NavDestination.MARKET -> {
                                MarketFeedScreen(
                                    forYouPosts = forYouRanked,
                                    followingPosts = followingRanked,
                                    isLoading = isLoadingFeed,
                                    errorMessage = feedError,
                                    isAuthenticated = session != null && !session?.accessToken.isNullOrBlank(),
                                    onRefresh = { refreshAllData() },
                                    onRequireAuth = { showAuthSheet = true },
                                    onToggleLike = { post ->
                                        val uid = session?.userId ?: return@MarketFeedScreen
                                        scope.launch {
                                            api.toggleLike(uid, post.id, post.isLikedByMe).onSuccess {
                                                refreshAllData()
                                            }
                                        }
                                    },
                                    onToggleFollow = { post ->
                                        val uid = session?.userId ?: return@MarketFeedScreen
                                        scope.launch {
                                            api.toggleFollow(uid, post.authorId, post.isFollowedByMe).onSuccess {
                                                refreshAllData()
                                            }
                                        }
                                    },
                                    onOpenComments = { post ->
                                        activeCommentPost = post
                                        scope.launch {
                                            api.fetchComments(post.id).onSuccess { postComments = it }
                                        }
                                    },
                                    onOpenSellerProfile = {
                                        currentDestination = NavDestination.DISCOVER
                                    },
                                    onTrackWatchTime = { post, watchMs, completed ->
                                        scope.launch {
                                            api.recordEngagementEvent(
                                                postId = post.id,
                                                userId = session?.userId,
                                                eventType = "watch_session",
                                                watchDurationMs = watchMs,
                                                completedVideo = completed
                                            )
                                        }
                                    }
                                )
                            }

                            NavDestination.DISCOVER -> {
                                DiscoverScreen(
                                    posts = rawPosts,
                                    onSelectPost = { currentDestination = NavDestination.MARKET }
                                )
                            }

                            NavDestination.CREATE -> {
                                CreatePostScreen(
                                    isAuthenticated = session != null && !session?.accessToken.isNullOrBlank(),
                                    isPublishing = isPublishing,
                                    uploadProgress = uploadProgress,
                                    statusMessage = createStatus,
                                    onRequireAuth = { showAuthSheet = true },
                                    onPublishPost = { mediaType, uris, name, desc, price, curr, loc, cat ->
                                        val uid = session?.userId ?: return@CreatePostScreen
                                        scope.launch {
                                            isPublishing = true
                                            uploadProgress = 0.1f
                                            createStatus = null
                                            val uploadedUrls = mutableListOf<String>()

                                            uris.forEachIndexed { index, uri ->
                                                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                                if (bytes != null) {
                                                    val ext = if (mediaType == "video") "mp4" else "jpg"
                                                    val mime = if (mediaType == "video") "video/mp4" else "image/jpeg"
                                                    val path = "$uid/${UUID.randomUUID()}.$ext"
                                                    api.uploadFileToBucket(
                                                        bucket = AppConfig.BUCKET_MEDIA_POSTS,
                                                        objectPath = path,
                                                        bytes = bytes,
                                                        mimeType = mime,
                                                        onProgress = { p ->
                                                            val base = index.toFloat() / uris.size.coerceAtLeast(1)
                                                            uploadProgress = (base + (p / uris.size.coerceAtLeast(1))) * 0.85f
                                                        }
                                                    ).onSuccess { url -> uploadedUrls.add(url) }
                                                }
                                            }

                                            val finalMediaUrls = if (uploadedUrls.isNotEmpty()) {
                                                uploadedUrls
                                            } else {
                                                listOf("${AppConfig.SUPABASE_URL}/storage/v1/object/public/${AppConfig.BUCKET_MEDIA_POSTS}/$uid/listing_${UUID.randomUUID()}.jpg")
                                            }

                                            uploadProgress = 0.92f
                                            api.createPost(
                                                authorId = uid,
                                                mediaType = mediaType,
                                                mediaUrls = finalMediaUrls,
                                                productName = name,
                                                description = desc,
                                                priceAmount = price,
                                                currencyCode = curr,
                                                productLocation = loc,
                                                category = cat
                                            ).onSuccess {
                                                uploadProgress = 1f
                                                createStatus = "Listing published successfully!"
                                                refreshAllData()
                                                currentDestination = NavDestination.MARKET
                                            }.onFailure {
                                                createStatus = it.message ?: "Failed to publish listing"
                                            }

                                            isPublishing = false
                                        }
                                    }
                                )
                            }

                            NavDestination.ACTIVITY -> {
                                ActivityNotificationsScreen(
                                    isAuthenticated = session != null && !session?.accessToken.isNullOrBlank(),
                                    notifications = notifications,
                                    onRequireAuth = { showAuthSheet = true },
                                    onMarkRead = { item ->
                                        scope.launch {
                                            api.markNotificationRead(item.id).onSuccess { refreshAllData() }
                                        }
                                    }
                                )
                            }

                            NavDestination.PROFILE -> {
                                ProfileAndSellerScreen(
                                    currentUser = currentUser,
                                    myApplication = mySellerApp,
                                    userPosts = rawPosts.filter { it.authorId == currentUser?.id },
                                    statusMessage = profileStatus,
                                    onOpenAuth = { showAuthSheet = true },
                                    onSignOut = {
                                        api.signOut()
                                        refreshAllData()
                                    },
                                    onSaveProfile = { fullName, username, bio, profileLoc, whatsapp ->
                                        val prof = currentUser ?: return@ProfileAndSellerScreen
                                        scope.launch {
                                            api.updateProfile(
                                                prof.copy(
                                                    fullName = fullName,
                                                    username = username.ifBlank { null },
                                                    bio = bio,
                                                    profileLocation = profileLoc,
                                                    whatsappNumber = whatsapp
                                                )
                                            ).onSuccess {
                                                currentUser = it
                                                profileStatus = "Profile updated."
                                            }.onFailure {
                                                profileStatus = it.message ?: "Could not save profile"
                                            }
                                        }
                                    },
                                    onApplySeller = { bizName, whatsapp, prodLoc, catFocus, notes ->
                                        val uid = session?.userId ?: return@ProfileAndSellerScreen
                                        scope.launch {
                                            api.submitSellerApplication(
                                                SellerApplication(
                                                    userId = uid,
                                                    businessName = bizName,
                                                    whatsappNumber = whatsapp,
                                                    productLocation = prodLoc,
                                                    categoryFocus = catFocus,
                                                    pitchNotes = notes
                                                )
                                            ).onSuccess {
                                                mySellerApp = it
                                                profileStatus = "Seller application submitted for review."
                                            }.onFailure {
                                                profileStatus = it.message ?: "Application submission failed"
                                            }
                                        }
                                    },
                                    onOpenAdminDashboard = {
                                        scope.launch {
                                            api.adminFetchSellerApplications().onSuccess { adminApplications = it }
                                            showAdminSheet = true
                                        }
                                    }
                                )
                            }
                        }

                        if (activeCommentPost != null) {
                            ModalBottomSheet(onDismissRequest = { activeCommentPost = null }) {
                                androidx.compose.foundation.layout.Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = androidx.compose.foundation.layout.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Comments on ${activeCommentPost!!.productName}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    postComments.forEach { c ->
                                        Text("${c.authorName}: ${c.content}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = commentInput,
                                            onValueChange = { commentInput = it },
                                            placeholder = { Text("Add a comment...") },
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                val uid = session?.userId
                                                if (uid.isNullOrBlank()) {
                                                    activeCommentPost = null
                                                    showAuthSheet = true
                                                } else if (commentInput.isNotBlank()) {
                                                    val postId = activeCommentPost!!.id
                                                    val textToSend = commentInput
                                                    commentInput = ""
                                                    scope.launch {
                                                        api.addComment(postId, uid, textToSend).onSuccess {
                                                            api.fetchComments(postId).onSuccess { postComments = it }
                                                            refreshAllData()
                                                        }
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                                        ) {
                                            Text("Post")
                                        }
                                    }
                                }
                            }
                        }

                        if (showAuthSheet) {
                            AuthScreen(
                                isLoading = authLoading,
                                errorMessage = authError,
                                infoMessage = authInfo,
                                onSignIn = { email, pass ->
                                    scope.launch {
                                        authLoading = true; authError = null; authInfo = null
                                        api.signInWithEmail(email, pass)
                                            .onSuccess {
                                                showAuthSheet = false
                                                refreshAllData()
                                            }
                                            .onFailure { authError = it.message }
                                        authLoading = false
                                    }
                                },
                                onSignUp = { email, pass, fullName ->
                                    scope.launch {
                                        authLoading = true; authError = null; authInfo = null
                                        api.signUpWithEmail(email, pass, fullName)
                                            .onSuccess { sess ->
                                                if (sess.accessToken.isNotBlank()) {
                                                    showAuthSheet = false
                                                    refreshAllData()
                                                } else {
                                                    authInfo = "Verification email sent via Resend/Supabase. Verify your email, then sign in."
                                                }
                                            }
                                            .onFailure { authError = it.message }
                                        authLoading = false
                                    }
                                },
                                onResetPassword = { email ->
                                    scope.launch {
                                        authLoading = true; authError = null; authInfo = null
                                        api.requestPasswordReset(email)
                                            .onSuccess { authInfo = "Password recovery email sent." }
                                            .onFailure { authError = it.message }
                                        authLoading = false
                                    }
                                },
                                onDismiss = { showAuthSheet = false }
                            )
                        }

                        if (showAdminSheet && AppConfig.isFounderAdmin(currentUser?.email, currentUser?.isAdmin == true)) {
                            AdminDashboardScreen(
                                applications = adminApplications,
                                posts = rawPosts,
                                onReviewApplication = { appItem, decision, notes ->
                                    scope.launch {
                                        api.adminReviewSellerApplication(
                                            applicationId = appItem.id,
                                            targetUserId = appItem.userId,
                                            whatsappNumber = appItem.whatsappNumber,
                                            decision = decision,
                                            reviewerNotes = notes
                                        ).onSuccess {
                                            api.adminFetchSellerApplications().onSuccess { adminApplications = it }
                                            refreshAllData()
                                        }
                                    }
                                },
                                onToggleHidePost = { post ->
                                    scope.launch {
                                        api.adminModeratePost(post.id, !post.isHidden).onSuccess { refreshAllData() }
                                    }
                                },
                                onSuspendUser = { userId, suspend ->
                                    scope.launch {
                                        api.adminModerateUserSuspension(userId, suspend).onSuccess { refreshAllData() }
                                    }
                                },
                                onBack = { showAdminSheet = false }
                            )
                        }
                    }
                }
            }
        }
    }
}
