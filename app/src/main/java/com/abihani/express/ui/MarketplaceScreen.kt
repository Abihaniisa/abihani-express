package com.abihani.express.ui

import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.abihaniisa.abihaniexpress.R
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.AbihaniApplication
import com.abihani.express.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.util.Base64
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import org.json.JSONObject
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker

/* ---- swipe-to-profile engine (private, single source) ---- */
private const val COMMIT_FRACTION = 0.30f
private const val FLICK_PX_PER_SEC = 500f
private const val MIN_OPEN_PROGRESS = 0.02f

private enum class SwipeMode { None, Carousel, OpenProfile, CloseProfile }

@androidx.compose.runtime.Stable
private class SwipeToProfileState(
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val onOpenCommit: () -> Unit,
) {
    var profileProgress by androidx.compose.runtime.mutableFloatStateOf(0f); private set
    var photoDragPx by androidx.compose.runtime.mutableFloatStateOf(0f); private set
    var profileOpen by androidx.compose.runtime.mutableStateOf(false); private set

    private var settleJob: kotlinx.coroutines.Job? = null
    private var startProgress = 0f
    private var startPhotoDrag = 0f

    fun openProfile() { profileOpen = true; settleProgress(1f, 0f) }
    fun closeProfile() { profileOpen = false; settleProgress(0f, 0f) }

    internal fun onDown() {
        settleJob?.cancel()
        startProgress = profileProgress
        startPhotoDrag = photoDragPx
    }

    internal fun decideMode(overshoot: Float, photoIndex: Int, photoCount: Int): SwipeMode {
        val movingLeft = overshoot < 0f
        return when {
            profileOpen -> if (!movingLeft) SwipeMode.CloseProfile else SwipeMode.None
            movingLeft -> if (photoIndex < photoCount - 1) SwipeMode.Carousel else SwipeMode.OpenProfile
            else -> if (photoIndex > 0) SwipeMode.Carousel else SwipeMode.None
        }
    }

    internal fun onDrag(mode: SwipeMode, dx: Float, widthPx: Float, photoIndex: Int, photoCount: Int) {
        when (mode) {
            SwipeMode.Carousel -> {
                val min = if (photoIndex < photoCount - 1) -widthPx else 0f
                val max = if (photoIndex > 0) widthPx else 0f
                photoDragPx = (startPhotoDrag + dx).coerceIn(min, max)
            }
            SwipeMode.OpenProfile, SwipeMode.CloseProfile ->
                profileProgress = (startProgress - dx / widthPx).coerceIn(0f, 1f)
            SwipeMode.None -> Unit
        }
    }

    internal fun onRelease(
        mode: SwipeMode, velocityX: Float, widthPx: Float,
        photoIndex: Int, photoCount: Int, onPhotoIndexChange: (Int) -> Unit,
    ) {
        when (mode) {
            SwipeMode.Carousel -> {
                val d = photoDragPx
                val newIndex = when {
                    (d < -widthPx * COMMIT_FRACTION || velocityX < -FLICK_PX_PER_SEC) &&
                        photoIndex < photoCount - 1 -> photoIndex + 1
                    (d > widthPx * COMMIT_FRACTION || velocityX > FLICK_PX_PER_SEC) &&
                        photoIndex > 0 -> photoIndex - 1
                    else -> photoIndex
                }
                val compensated = d + (newIndex - photoIndex) * widthPx
                if (newIndex != photoIndex) onPhotoIndexChange(newIndex)
                photoDragPx = compensated
                settlePhoto(compensated, velocityX)
            }
            SwipeMode.OpenProfile -> {
                val shouldOpen = (profileProgress > COMMIT_FRACTION || velocityX < -FLICK_PX_PER_SEC) &&
                    profileProgress > MIN_OPEN_PROGRESS
                if (shouldOpen && !profileOpen) { profileOpen = true; onOpenCommit() }
                settleProgress(if (shouldOpen) 1f else 0f, velocityX / widthPx * -1f)
            }
            SwipeMode.CloseProfile -> {
                profileOpen = !(profileProgress < 1f - COMMIT_FRACTION || velocityX > FLICK_PX_PER_SEC)
                settleProgress(if (profileOpen) 1f else 0f, velocityX / widthPx * -1f)
            }
            SwipeMode.None -> Unit
        }
    }

    private val settleSpec = androidx.compose.animation.core.spring<Float>(
        androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
        androidx.compose.animation.core.Spring.StiffnessMediumLow,
    )

    private fun settleProgress(target: Float, velocity: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            androidx.compose.animation.core.animate(profileProgress, target, velocity, settleSpec) { v, _ -> profileProgress = v }
        }
    }

    private fun settlePhoto(from: Float, velocityPx: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            androidx.compose.animation.core.animate(from, 0f, velocityPx, settleSpec) { v, _ -> photoDragPx = v }
        }
    }
}

@androidx.compose.runtime.Composable
private fun rememberSwipeToProfileState(onOpenCommit: () -> Unit): SwipeToProfileState {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return androidx.compose.runtime.remember(scope) { SwipeToProfileState(scope, onOpenCommit) }
}

private fun Modifier.swipeToProfile(
    state: SwipeToProfileState,
    widthPx: () -> Float,
    photoIndex: () -> Int,
    photoCount: () -> Int,
    onPhotoIndexChange: (Int) -> Unit,
): Modifier = this.pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        state.onDown()
        var mode = SwipeMode.None
        var decided = false
        val tracker = VelocityTracker().apply {
            addPosition(down.uptimeMillis, down.position)
        }
        val slopChange = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overshoot ->
            if (!decided) {
                decided = true
                mode = state.decideMode(overshoot, photoIndex(), photoCount())
            }
            if (mode != SwipeMode.None) change.consume()
        } ?: return@awaitEachGesture
        if (mode == SwipeMode.None) return@awaitEachGesture
        var dx = 0f
        horizontalDrag(slopChange.id) { change ->
            dx += change.positionChange().x
            tracker.addPosition(change.uptimeMillis, change.position)
            change.consume()
            state.onDrag(mode, dx, widthPx(), photoIndex(), photoCount())
        }
        state.onRelease(mode, tracker.calculateVelocity().x, widthPx(), photoIndex(), photoCount(), onPhotoIndexChange)
    }
}
/* ---- end engine ---- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(
    deepLinkReelId: String? = null,
    onConsumeDeepLinkReel: () -> Unit = {},
    deepLinkProfileId: String? = null,
    onConsumeDeepLinkProfile: () -> Unit = {}
) {
    Box(Modifier.fillMaxSize().background(OnyxBlack)) {
    val context = LocalContext.current
    val app = context.applicationContext as AbihaniApplication
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var feedMode by remember { mutableStateOf("for_you") }
    var feedStartIndex by remember { mutableIntStateOf(app.sessionStore.loadFeedIndex()) }

    var session by remember { mutableStateOf<UserSession?>(app.sessionStore.loadSession()) }
    var profile by remember { mutableStateOf<UserProfile?>(null) }

    val posts = remember { mutableStateListOf<PostItem>() }
    val likeInFlightIds = remember { mutableStateListOf<String>() }
    val applications = remember { mutableStateListOf<SellerApplicationItem>() }
    val notifications = remember { mutableStateListOf<NotificationItem>() }
    val unreadCount = notifications.count { !it.isRead }

    var isLoadingFeed by remember { mutableStateOf(true) }
    LaunchedEffect(feedStartIndex) { app.sessionStore.saveFeedIndex(feedStartIndex) }
    var isBusy by remember { mutableStateOf(false) }

    // Active sheets / dialogs
    var activeCommentPost by remember { mutableStateOf<PostItem?>(null) }
    val activeComments = remember { mutableStateListOf<CommentItem>() }
    var isLoadingComments by remember { mutableStateOf(false) }

    var inspectedProfile by remember { mutableStateOf<UserProfile?>(null) }
    var activeAuthorId by remember { mutableStateOf<String?>(null) }
    val profileCache = remember { mutableStateMapOf<String, UserProfile>() }
    val swipeState = rememberSwipeToProfileState(onOpenCommit = {})
    var activePhotoIndex by remember { mutableIntStateOf(0) }
    var activePhotoCount by remember { mutableIntStateOf(1) }
    var widthPxReal by remember { mutableFloatStateOf(0f) }
    var guestGateAction by remember { mutableStateOf<String?>(null) }

    fun requireSignedIn(actionLabel: String): UserSession? {
        val current = session
        if (current == null) {
            guestGateAction = actionLabel
        }
        return current
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun friendlyError(t: Throwable, fallback: String = "Something went wrong"): String {
        val msg = t.message ?: return fallback
        return when {
            msg.contains("Unable to resolve host", true) ||
                msg.contains("UnknownHostException", true) ||
                msg.contains("ConnectException", true) ||
                msg.contains("timeout", true) ||
                msg.contains("No address", true) ||
                msg.contains("SocketTimeout", true) ->
                "No internet connection. Check your network."
            msg.contains("rate limit", true) || msg.contains("429", true) ->
                "We are getting a lot of activity right now. Please wait a minute and try again."
            msg.contains("already registered", true) || msg.contains("already exists", true) ->
                "This email is already registered. Try signing in instead."
            else -> msg.ifBlank { fallback }
        }
    }

    fun showMsg(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    LaunchedEffect(swipeState.profileOpen) {
        if (!swipeState.profileOpen) return@LaunchedEffect
        val authorId = activeAuthorId ?: return@LaunchedEffect
        if (inspectedProfile?.id == authorId) return@LaunchedEffect
        if (session?.userId != null && authorId == session?.userId) {
            swipeState.closeProfile(); selectedTab = 4; return@LaunchedEffect
        }
        // cache hit → instant
        profileCache[authorId]?.let { cached -> inspectedProfile = cached }
        // always refresh in background
        scope.launch {
            app.api.getProfileById(authorId, session)
                .onSuccess { p -> inspectedProfile = p; profileCache[authorId] = p }
                .onFailure { msg ->
                    if (profileCache[authorId] == null) {
                        showMsg(msg.message ?: "Profile unavailable"); swipeState.closeProfile()
                    }
                }
        }
    }

    fun isJwtExpiringSoon(jwt: String, bufferSeconds: Long = 300L): Boolean {
        return try {
            val parts = jwt.split(".")
            if (parts.size < 2) return false
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            val exp = JSONObject(String(payloadBytes, Charsets.UTF_8)).optLong("exp", 0L)
            if (exp <= 0L) return false
            val nowSec = System.currentTimeMillis() / 1000L
            nowSec >= (exp - bufferSeconds)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureFreshSession(activeSession: UserSession): Result<UserSession> {
        val latest = session?.takeIf { it.userId == activeSession.userId } ?: activeSession
        if (!isJwtExpiringSoon(latest.accessToken)) {
            return Result.success(latest)
        }
        if (latest.refreshToken.isBlank()) {
            return Result.success(latest)
        }
        return app.api.refreshSessionToken(latest).fold(
            onSuccess = { nextSession ->
                app.sessionStore.saveSession(nextSession)
                session = nextSession
                Result.success(nextSession)
            },
            onFailure = { err ->
                Result.failure(err)
            }
        )
    }

    suspend fun <T> withTokenRecovery(
        activeSession: UserSession,
        call: suspend (UserSession) -> Result<T>
    ): Result<T> {
        val candidate = ensureFreshSession(activeSession).getOrElse { activeSession }
        val first = call(candidate)
        if (first.isSuccess) return first
        val errMsg = first.exceptionOrNull()?.message.orEmpty().lowercase()
        val looksExpired = "jwt" in errMsg || "expired" in errMsg || "401" in errMsg || "invalid token" in errMsg || "session" in errMsg
        if (!looksExpired || activeSession.refreshToken.isBlank()) {
            return first
        }
        val refreshed = app.api.refreshSessionToken(activeSession)
        return refreshed.fold(
            onSuccess = { nextSession ->
                app.sessionStore.saveSession(nextSession)
                session = nextSession
                call(nextSession)
            },
            onFailure = {
                app.sessionStore.clearSession()
                session = null
                profile = null
                Result.failure(IllegalStateException("Session expired. Please sign in again."))
            }
        )
    }

    suspend fun refreshAll(forceNetwork: Boolean = false) {
        val cached = if (!forceNetwork) com.abihani.express.data.FeedCache.get(feedMode) else null
        if (cached != null) {
            posts.clear()
            posts.addAll(cached)
            isLoadingFeed = false
        } else {
            isLoadingFeed = true
        }
        val initial = session
        if (initial != null) {
            withTokenRecovery(initial) { activeSess -> app.api.getProfile(activeSess) }
                .onSuccess { profile = it }
            val currentAfterProfile = session
            if (currentAfterProfile != null) {
                withTokenRecovery(currentAfterProfile) { activeSess -> app.api.fetchNotifications(activeSess) }
                    .onSuccess {
                        notifications.clear()
                        notifications.addAll(it)
                    }
                val currentAfterNotif = session
                if (currentAfterNotif != null && (profile?.isAdmin == true || currentAfterNotif.email.equals("abihaniexpress@gmail.com", true))) {
                    withTokenRecovery(currentAfterNotif) { activeSess -> app.api.fetchSellerApplications(activeSess) }
                        .onSuccess {
                            applications.clear()
                            applications.addAll(it)
                        }
                }
            }
        } else {
            profile = null
            notifications.clear()
            applications.clear()
        }

        val feedSession = session
        val shouldFetchFeed = forceNetwork || cached == null
        if (shouldFetchFeed) {
            val postsResult = if (feedSession != null) {
                withTokenRecovery(feedSession) { activeSess -> app.api.fetchRankedPosts(activeSess) }
            } else {
                app.api.fetchRankedPosts(null)
            }
            postsResult
                .onSuccess { fetched ->
                    posts.clear()
                    posts.addAll(fetched)
                    com.abihani.express.data.FeedCache.put(feedMode, fetched)
                    fetched.forEach { com.abihani.express.data.PostEngagementCache.updateFromPost(it) }
                }
                .onFailure {
                    if (session == null && feedSession != null) {
                        app.api.fetchRankedPosts(null).onSuccess { fetched ->
                            posts.clear()
                            posts.addAll(fetched)
                            com.abihani.express.data.FeedCache.put(feedMode, fetched)
                        }
                    } else {
                        showMsg(friendlyError(it, "Unable to load feed"))
                    }
                }
        }
        isLoadingFeed = false
    }

val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val s = session
                if (s != null && isJwtExpiringSoon(s.accessToken)) {
                    scope.launch {
                        ensureFreshSession(s)
                        if (posts.isEmpty()) {
                            refreshAll()
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

        LaunchedEffect(selectedTab, unreadCount) {
        if (selectedTab == 3 && unreadCount > 0) {
            val s = session ?: return@LaunchedEffect
            scope.launch {
                app.api.markAllNotificationsRead(s).onSuccess {
                    notifications.replaceAll { it.copy(isRead = true) }
                }
            }
        }
    }
    LaunchedEffect(session?.userId) {
        refreshAll(forceNetwork = false)
        if (session != null) {
            app.syncFcmTokenIfLoggedIn()
        }
    }

    LaunchedEffect(deepLinkReelId, posts.size) {
        val targetId = deepLinkReelId ?: return@LaunchedEffect
        if (posts.isNotEmpty()) {
            val idx = posts.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
                feedMode = "for_you"
                feedStartIndex = idx
                selectedTab = 0
                onConsumeDeepLinkReel()
            }
        }
    }

    LaunchedEffect(deepLinkProfileId) {
        val targetId = deepLinkProfileId ?: return@LaunchedEffect
        // Own profile -> open Account tab (TikTok behaviour)
        if (session?.userId == targetId) {
            selectedTab = 4
            onConsumeDeepLinkProfile()
            return@LaunchedEffect
        }
        // Cache first
        profileCache[targetId]?.let { cached ->
            inspectedProfile = cached
            swipeState.openProfile()
            onConsumeDeepLinkProfile()
            return@LaunchedEffect
        }
        // Otherwise fetch
        app.api.getProfileById(targetId, session)
            .onSuccess { p ->
                inspectedProfile = p
                profileCache[targetId] = p
                swipeState.openProfile()
                onConsumeDeepLinkProfile()
            }
            .onFailure {
                showMsg("Couldn't load profile")
                onConsumeDeepLinkProfile()
            }
    }

    if (guestGateAction != null) {
        val actionText = guestGateAction.orEmpty()
        AlertDialog(
            onDismissRequest = { guestGateAction = null },
            containerColor = CharcoalSurface,
            title = {
                Text(
                    text = "Sign up on Abihani Express",
                    color = BoneLight,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Sign up on Abihani Express to $actionText.",
                    color = BoneLight.copy(alpha = 0.88f)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        guestGateAction = null
                        selectedTab = 4
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoralPulse,
                        contentColor = BoneLight
                    )
                ) {
                    Text("Sign Up", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { guestGateAction = null }) {
                    Text("Not now", color = TextSecondary)
                }
            }
        )
    }

    if (activeCommentPost != null) {
        val targetPost = activeCommentPost!!
        CommentsBottomSheet(
            post = targetPost,
            comments = activeComments,
            isLoading = isLoadingComments,
            onDismiss = { activeCommentPost = null },
            onSubmitComment = { text, parentComment ->
                val s = session
                if (s == null) {
                    showMsg("Sign in on Account to comment.")
                    return@CommentsBottomSheet
                }
                scope.launch {
                    withTokenRecovery(s) { active ->
                        app.api.addComment(
                            session = active,
                            post = targetPost,
                            content = text,
                            parentCommentId = parentComment?.id,
                            authorProfile = profile
                        )
                    }
                        .onSuccess { added ->
                            if (activeComments.none { it.id.isNotBlank() && it.id == added.id }) {
                                activeComments.add(0, added)  // prepend: newest first
                            }
                            val idx = posts.indexOfFirst { it.id == targetPost.id }
                            if (idx >= 0) {
                                val updated = posts[idx].copy(commentsCount = posts[idx].commentsCount + 1)
                                posts[idx] = updated
                                activeCommentPost = updated
                                com.abihani.express.data.PostEngagementCache.optimisticComment(targetPost.id)
                            }
                            app.api.fetchComments(targetPost.id, session)
                                .onSuccess { latest ->
                                    activeComments.clear()
                                    activeComments.addAll(latest)
                                }
                        }
                        .onFailure { showMsg(friendlyError(it, "Comment failed")) }
                }
            }
        )
    }

    // Live preview: show profile layer immediately when swipe begins
    if (swipeState.profileProgress > 0.01f && inspectedProfile == null) {
        val previewAuthorId = activeAuthorId
        val previewPost = posts.firstOrNull { it.authorId == previewAuthorId }
        Box(
            Modifier.fillMaxSize().zIndex(1f)
                .graphicsLayer { translationX = (1f - swipeState.profileProgress) * widthPxReal }
                .background(OnyxBlack)
        ) {
            if (previewPost != null) {
                // Live preview: real author data from cached feed
                Column(Modifier.fillMaxSize().padding(top = 48.dp, start = 16.dp, end = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(
                            avatarUrl = previewPost.authorAvatarUrl,
                            displayName = previewPost.authorName,
                            size = 88.dp,
                            onClick = null
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                previewPost.authorName,
                                color = BoneLight,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "@${previewPost.authorUsername}",
                                color = MutedSlate,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    CircularProgressIndicator(color = CoralPulse, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CoralPulse)
                }
            }
        }
    }

    if (inspectedProfile != null) {
        val target = inspectedProfile!!
        val userPosts = posts.filter {
            (target.id.isNotBlank() && it.authorId == target.id) ||
                it.authorUsername.equals(target.username, ignoreCase = true)
        }
        Box(Modifier.fillMaxSize().zIndex(if (swipeState.profileProgress > 0.5f) 1f else 0f).graphicsLayer { translationX = (1f - swipeState.profileProgress) * widthPxReal }.swipeToProfile(state = swipeState, widthPx = { if (widthPxReal > 0f) widthPxReal else 1f }, photoIndex = { 0 }, photoCount = { 1 }, onPhotoIndexChange = { })) {
        PublicProfileDialog(
            targetProfile = target,
            posts = userPosts,
            isOwnProfile = session != null && session?.userId == target.id,
            onDismiss = { swipeState.closeProfile() },
            onToggleFollow = {
                val s = session
                if (s == null) { showMsg("Sign in to follow"); return@PublicProfileDialog }
                val currently = target.isFollowedByMe
                // optimistic
                inspectedProfile = target.copy(
                    isFollowedByMe = !currently,
                    followersCount = (target.followersCount + if (currently) -1 else 1).coerceAtLeast(0)
                )
                scope.launch {
                    app.api.toggleFollow(s, target.id, currently)
                        .onSuccess { nowFollowing ->
                            // refresh with server truth
                            app.api.getProfileById(target.id, s).onSuccess { fresh -> inspectedProfile = fresh }
                        }
                        .onFailure { e ->
                            // rollback
                            inspectedProfile = target
                            showMsg(e.message ?: "Follow failed")
                        }
                }
            },
            onSelectPost = { chosenPost ->
                val idx = posts.indexOfFirst { it.id == chosenPost.id }
                if (idx >= 0) {
                    feedStartIndex = idx
                    selectedTab = 0
                    swipeState.closeProfile()
                }
            }
        )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { widthPxReal = it.width.toFloat() }
            .swipeToProfile(
                state = swipeState,
                widthPx = { if (widthPxReal > 0f) widthPxReal else 1f },
                photoIndex = { activePhotoIndex },
                photoCount = { activePhotoCount },
                onPhotoIndexChange = { }
            )
    ) {
    Scaffold(
        modifier = Modifier.graphicsLayer { translationX = -swipeState.profileProgress * widthPxReal },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
                    val isFeedTab = selectedTab == 0
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = ObsidianGround,
                            titleContentColor = BoneLight,
                            actionIconContentColor = BoneLight
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_logo_red_on_white),
                                    contentDescription = "Abihani Express",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                )
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(
                                            SpanStyle(
                                                color = BoneLight,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        ) {
                                            append("abihani")
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = BrandRedTint,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        ) {
                                            append("express")
                                        }
                                    },
                                    fontSize = 16.sp,
                                    letterSpacing = (-0.5).sp
                                )
                                if (isFeedTab) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 4.dp)
                                    ) {
                                        Text(
                                            text = "Following",
                                            color = if (feedMode == "following") BoneLight else BoneMuted,
                                            fontWeight = if (feedMode == "following") FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            modifier = Modifier.clickable { feedMode = "following" }
                                        )
                                        Text("|", color = MutedSlate, fontSize = 11.sp)
                                        Text(
                                            text = "For You",
                                            color = if (feedMode == "for_you") BoneLight else BoneMuted,
                                            fontWeight = if (feedMode == "for_you") FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            modifier = Modifier.clickable { feedMode = "for_you" }
                                        )
                                    }
                                } else if (profile?.hasSellerBadge == true) {
                                    SellerBadgeChip(compact = true)
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { selectedTab = 1 }) {
                                Icon(Icons.Filled.Search, contentDescription = "Discover")
                            }
                            IconButton(onClick = { selectedTab = 3 }) {
                                Icon(Icons.Filled.Notifications, contentDescription = "Activities")
                            }
                            if (!isFeedTab) {
                                TextButton(onClick = { scope.launch { refreshAll() } }) {
                                    Text("Refresh", color = BrandRed, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    )
        },
        bottomBar = {
            val activeRed = BrandRedTint
            val inactiveBone = BoneLight
            val barBg = ObsidianGround
            val borderDark = ChromeBorder

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
            ) {
                HorizontalDivider(thickness = 1.dp, color = borderDark)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(64.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    @Composable
                    fun NavSlot(
                        selected: Boolean,
                        label: String,
                        icon: androidx.compose.ui.graphics.vector.ImageVector,
                        isCenterPost: Boolean = false,
                        badgeCount: Int = 0,
                        onClick: () -> Unit
                    ) {
                        val tint = if (selected) activeRed else inactiveBone
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(onClick = onClick)
                                .padding(horizontal = 2.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (isCenterPost) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (selected) activeRed else BrandRed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = BoneLight,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                if (badgeCount > 0) {
                                    androidx.compose.material3.BadgedBox(
                                        badge = {
                                            androidx.compose.material3.Badge(
                                                containerColor = activeRed,
                                                contentColor = BoneLight
                                            ) {
                                                Text(
                                                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = tint,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = tint,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = label,
                                color = tint,
                                fontSize = 10.sp,
                                lineHeight = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }

                    NavSlot(
                        selected = selectedTab == 0,
                        label = "Market",
                        icon = Icons.Filled.Home,
                        onClick = { selectedTab = 0 }
                    )
                    NavSlot(
                        selected = selectedTab == 1,
                        label = "Discover",
                        icon = Icons.Filled.Explore,
                        onClick = { selectedTab = 1 }
                    )
                    NavSlot(
                        selected = selectedTab == 2,
                        label = "Post",
                        icon = Icons.Filled.AddCircle,
                        isCenterPost = true,
                        onClick = { selectedTab = 2 }
                    )
                    NavSlot(
                        selected = selectedTab == 3,
                        label = "Activities",
                        icon = Icons.Filled.Notifications,
                        badgeCount = unreadCount,
                        onClick = { selectedTab = 3 }
                    )
                    NavSlot(
                        selected = selectedTab == 4,
                        label = "Profile",
                        icon = Icons.Filled.Person,
                        onClick = { selectedTab = 4 }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> FeedTab(
                    posts = if (feedMode == "following" && session != null) {
                                val followingIds = posts.filter { it.isAuthorFollowedByMe }.map { it.authorId }.toSet()
                                posts.filter { it.authorId in followingIds }
                            } else {
                                posts
                            },
                    initialIndex = feedStartIndex,
                    currentUserId = session?.userId,
                    isLoading = isLoadingFeed,
                    onPageViewed = { post ->
                        activeAuthorId = post.authorId
                        val viewSession = session
                        if (viewSession != null && post.authorId != viewSession.userId) {
                            scope.launch {
                                app.api.recordView(post.id, viewSession.userId, viewSession.accessToken)
                            }
                        }
                        // pre-fetch profile in background so swipe opens instantly
                        val s = session
                        if (s != null && post.authorId.isNotBlank() && profileCache[post.authorId] == null) {
                            scope.launch {
                                app.api.getProfileById(post.authorId, s).onSuccess { p ->
                                    profileCache[post.authorId] = p
                                }
                            }
                        }
                    },
                                onToggleLike = { post ->
                                    val s = requireSignedIn("like reels") ?: return@FeedTab
                                    if (post.id in likeInFlightIds) return@FeedTab
                                    likeInFlightIds.add(post.id)
                                    // optimistic: bump cache + UI instantly
                                    val wasLiked = post.isLikedByMe
                                    com.abihani.express.data.PostEngagementCache.optimisticLike(post.id, !wasLiked)
                                    val optimisticIdx = posts.indexOfFirst { it.id == post.id }
                                    if (optimisticIdx >= 0) {
                                        posts[optimisticIdx] = post.copy(
                                            isLikedByMe = !wasLiked,
                                            likesCount = (post.likesCount + if (wasLiked) -1 else 1).coerceAtLeast(0)
                                        )
                                    }
                                    scope.launch {
                                        try {
                                            app.api.toggleLike(s, post)
                                                .onSuccess { updated ->
                                                    val idx = posts.indexOfFirst { it.id == updated.id }
                                                    if (idx >= 0) posts[idx] = updated
                                                    com.abihani.express.data.PostEngagementCache.updateFromPost(updated)
                                                }
                                                .onFailure { showMsg(friendlyError(it, "Like failed")) }
                                        } finally {
                                            likeInFlightIds.remove(post.id)
                                        }
                                    }
                                },
                                onToggleSave = { post ->
                                    val s = requireSignedIn("save items") ?: return@FeedTab
                                    // optimistic: instant UI + cache
                                    val wasSaved = post.isSavedByMe
                                    com.abihani.express.data.PostEngagementCache.optimisticSave(post.id, !wasSaved)
                                    val oIdx = posts.indexOfFirst { it.id == post.id }
                                    if (oIdx >= 0) posts[oIdx] = post.copy(isSavedByMe = !wasSaved)
                                    scope.launch {
                                        app.api.toggleSave(s, post)
                                            .onSuccess { updated ->
                                                val idx = posts.indexOfFirst { it.id == updated.id }
                                                if (idx >= 0) posts[idx] = updated
                                                com.abihani.express.data.PostEngagementCache.updateFromPost(updated)
                                                showMsg(if (updated.isSavedByMe) "Saved" else "Removed from saved")
                                            }
                                            .onFailure { e ->
                                                val rIdx = posts.indexOfFirst { it.id == post.id }
                                                if (rIdx >= 0) posts[rIdx] = post
                                                showMsg(friendlyError(e, "Save failed"))
                                            }
                                    }
                                },
                                onOpenComments = { post ->
                                    if (requireSignedIn("comment on reels") == null) return@FeedTab
                                    activeCommentPost = post
                                    activeComments.clear()
                                    isLoadingComments = true
                                    scope.launch {
                                        app.api.fetchComments(post.id, session)
                                            .onSuccess { fetched ->
                                                activeComments.clear()
                                                activeComments.addAll(fetched)
                                                val pIdx = posts.indexOfFirst { it.id == post.id }
                                                if (pIdx >= 0 && posts[pIdx].commentsCount != fetched.size) {
                                                    val synced = posts[pIdx].copy(commentsCount = fetched.size)
                                                    posts[pIdx] = synced
                                                    if (activeCommentPost?.id == post.id) {
                                                        activeCommentPost = synced
                                                    }
                                                }
                                            }
                                            .onFailure { showMsg(friendlyError(it, "Could not load comments")) }
                                        isLoadingComments = false
                                    }
                                },
                                onShareInApp = { post ->
                                    val s = requireSignedIn("repost reels") ?: return@FeedTab
                                    scope.launch {
                                        app.api.sharePostInApp(s, post)
                                            .onSuccess { updated ->
                                                val idx = posts.indexOfFirst { it.id == updated.id }
                                                if (idx >= 0) posts[idx] = updated
                                                showMsg("Reposted to feed")
                                                refreshAll()
                                            }
                                            .onFailure { showMsg(friendlyError(it, "Repost failed")) }
                                    }
                                },
                                onShareOut = { post ->
                                    app.api.sharePostOutNative(context, post)
                                },
                    onPhotoStateChanged = { idx, cnt -> activePhotoIndex = idx; activePhotoCount = cnt },
                    onOpenAuthorProfile = { authorId ->
                        if (authorId.isBlank()) return@FeedTab
                        activeAuthorId = authorId
                        if (session?.userId != null && authorId == session?.userId) {
                            selectedTab = 4
                            return@FeedTab
                        }
                        val fallbackPost = posts.firstOrNull { it.authorId == authorId }
                        scope.launch {
                            app.api.getProfileById(authorId, session)
                                .onSuccess { inspectedProfile = it; swipeState.openProfile() }
                                .onFailure {
                                    if (fallbackPost != null) {
                                        inspectedProfile = UserProfile(
                                            id = fallbackPost.authorId,
                                            email = "",
                                            displayName = fallbackPost.authorName,
                                            username = fallbackPost.authorUsername,
                                            avatarUrl = fallbackPost.authorAvatarUrl,
                                            bio = null,
                                            role = "user",
                                            isVerifiedSeller = fallbackPost.authorHasSellerBadge,
                                            whatsappNumber = fallbackPost.whatsappNumber,
                                            fcmToken = null,
                                            followersCount = 0,
                                            followingCount = 0,
                                            isFollowedByMe = fallbackPost.isAuthorFollowedByMe
                                        )
                                    } else {
                                        showMsg(friendlyError(it, "Profile unavailable"))
                                    }
                                }
                        }
                    },
                    profileOpen = swipeState.profileOpen || swipeState.profileProgress > 0.01f,
                    onBuyWhatsapp = { post ->
                        if (requireSignedIn("contact sellers on WhatsApp") == null) return@FeedTab
                        val cleanPhone = post.whatsappNumber.orEmpty().filter { it.isDigit() }
                        if (cleanPhone.isBlank()) return@FeedTab
                        scope.launch {
                            app.api.recordEngagement(post.id, incViews = false, incWhatsapp = true, accessToken = session?.accessToken)
                        }
                        val priceTag = post.priceNgn?.takeIf { it > 0 }?.let { " (₦${it.toLong()})" }.orEmpty()
                        val itemSummary = post.description.trim().lineSequence().firstOrNull()?.take(60)
                            ?.takeIf { it.isNotBlank() } ?: post.title.ifBlank { "your reel" }
                        val msg = Uri.encode("Hello ${post.authorName}, I saw '$itemSummary'$priceTag on Abihani Express and would like to buy.")
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$cleanPhone?text=$msg"))
                        runCatching { context.startActivity(intent) }
                            .onFailure { showMsg("Could not open WhatsApp") }
                    }
                )

                1 -> DiscoverTab(
                    posts = posts,
                    onSelectPost = { idx ->
                        feedStartIndex = idx
                        selectedTab = 0
                    }
                )

                2 -> CreatePostTab(
                    session = session,
                    profile = profile,
                    isBusy = isBusy,
                    onGoAccount = { selectedTab = 4 },
                    onPublish = { title, desc, price, cat, uri, mime, ext, mediaType, wa ->
                        val s = session ?: return@CreatePostTab
                        isBusy = true
                        scope.launch {
                            try {
                                val resolvedMime = context.contentResolver.getType(uri)
                                    ?: mime.ifBlank { if (mediaType == "video") "video/mp4" else "image/jpeg" }
                                val resolvedType = if (resolvedMime.startsWith("video")) "video" else "image"
                                val resolvedExt = ext.ifBlank {
                                    MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime)
                                        ?: if (resolvedType == "video") "mp4" else "jpg"
                                }
                                val bytes = withContext(Dispatchers.IO) {
                                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                }
                                if (bytes == null || bytes.isEmpty()) {
                                    showMsg("Unable to read selected file")
                                    return@launch
                                }
                                withTokenRecovery(s) { activeSess ->
                                    app.api.uploadMedia(activeSess, "posts", bytes, resolvedMime, resolvedExt)
                                        .mapCatching { uploadedUrl ->
                                            app.api.createPost(
                                                session = activeSess,
                                                title = title,
                                                description = desc,
                                                priceNgn = price,
                                                category = cat,
                                                mediaUrl = uploadedUrl,
                                                mediaType = resolvedType,
                                                whatsappNumber = wa
                                            ).getOrThrow()
                                        }
                                }
                                    .onSuccess {
                                        showMsg("Posted to feed!")
                                        refreshAll()
                                        feedStartIndex = 0
                                        selectedTab = 0
                                    }
                                    .onFailure { showMsg(friendlyError(it, "Publish failed")) }
                            } finally {
                                isBusy = false
                            }
                        }
                    }
                )

                3 -> AlertsTab(
                    session = session,
                    notifications = notifications,
                    onMarkRead = { item ->
                        val s = session ?: return@AlertsTab
                        scope.launch {
                            app.api.markNotificationRead(s, item.id).onSuccess {
                                val idx = notifications.indexOfFirst { it.id == item.id }
                                if (idx >= 0) notifications[idx] = item.copy(isRead = true)
                            }
                        }
                    },
                    onNotificationTap = { item ->
                        val pid = item.postId
                        if (pid.isNullOrBlank()) {
                            showMsg("No linked post")
                        } else {
                            val idx = posts.indexOfFirst { it.id == pid }
                            if (idx >= 0) {
                                feedStartIndex = idx
                                selectedTab = 0
                            } else {
                                showMsg("This post is no longer available")
                            }
                        }
                    }
                )

                4 -> AccountTab(
                    session = session,
                    profile = profile,
                    myPosts = posts.filter { session != null && it.authorId == session?.userId },
                    isBusy = isBusy,
                    onSignIn = { email, pass ->
                        isBusy = true
                        scope.launch {
                            try {
                                app.api.signIn(email, pass)
                                    .onSuccess { newSession ->
                                        app.sessionStore.saveSession(newSession)
                                        session = newSession
                                        app.syncFcmTokenIfLoggedIn()
                                        refreshAll()
                                        showMsg("Welcome back!")
                                    }
                                    .onFailure { showMsg(friendlyError(it, "Sign in failed")) }
                            } catch (e: Exception) {
                                showMsg(e.message ?: "Sign in error")
                            } finally {
                                isBusy = false
                            }
                        }
                    },
                    onSignUp = { email, pass, name ->
                        isBusy = true
                        scope.launch {
                            app.api.signUp(email, pass, name)
                                .onSuccess { showMsg(it) }
                                .onFailure { showMsg(friendlyError(it, "Sign up failed")) }
                            isBusy = false
                        }
                    },
                    onVerifySignUpOtp = { targetEmail, code ->
                        isBusy = true
                        scope.launch {
                            app.api.verifySignUpOtp(targetEmail, code)
                                .onSuccess { newSession ->
                                    if (newSession != null) {
                                        app.sessionStore.saveSession(newSession)
                                        session = newSession
                                        app.syncFcmTokenIfLoggedIn()
                                        refreshAll()
                                        showMsg("Account verified!")
                                    } else {
                                        showMsg("Email verified! Sign in with your password.")
                                    }
                                }
                                .onFailure { showMsg(friendlyError(it, "OTP verification failed")) }
                            isBusy = false
                        }
                    },
                    onResetPassword = { email ->
                        if (email.isBlank()) {
                            showMsg("Enter your email first")
                            return@AccountTab
                        }
                        isBusy = true
                        scope.launch {
                            app.api.sendPasswordReset(email)
                                .onSuccess { showMsg(it) }
                                .onFailure { showMsg(friendlyError(it, "Reset failed")) }
                            isBusy = false
                        }
                    },
                    onSignOut = {
                        app.sessionStore.clearSession()
                        session = null
                        profile = null
                        showMsg("Signed out")
                    },
                    onSendDeleteOtp = {
                        val s = session ?: return@AccountTab
                        isBusy = true
                        scope.launch {
                            app.api.sendDeletionOtp(s.email)
                                .onSuccess { showMsg(it) }
                                .onFailure { showMsg(friendlyError(it, "Could not send code")) }
                            isBusy = false
                        }
                    },
                    onDeleteAccountWithOtp = { code ->
                        val s = session ?: return@AccountTab
                        isBusy = true
                        scope.launch {
                            app.api.verifyAndDeleteAccount(s.email, code, s)
                                .onSuccess {
                                    app.sessionStore.clearSession()
                                    session = null
                                    profile = null
                                    refreshAll()
                                    showMsg("Account deleted")
                                }
                                .onFailure { showMsg(friendlyError(it, "Account deletion failed")) }
                            isBusy = false
                        }
                    },
                    onSaveProfile = { displayName, handle, bio, wa, avatarUri ->
                        val s = session ?: return@AccountTab
                        isBusy = true
                        scope.launch {
                            try {
                                var uploadedAvatarUrl: String? = null
                                if (avatarUri != null) {
                                    val mime = context.contentResolver.getType(avatarUri) ?: "image/jpeg"
                                    val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
                                    val bytes = withContext(Dispatchers.IO) {
                                        context.contentResolver.openInputStream(avatarUri)?.use { it.readBytes() }
                                    }
                                    if (bytes == null || bytes.isEmpty()) {
                                        showMsg("Unable to read selected profile photo")
                                        return@launch
                                    }
                                    val uploadRes = withTokenRecovery(s) { activeSess ->
                                        app.api.uploadMedia(activeSess, "avatars", bytes, mime, ext)
                                    }
                                    val url = uploadRes.getOrElse {
                                        showMsg(friendlyError(it, "Profile photo upload failed"))
                                        return@launch
                                    }
                                    uploadedAvatarUrl = url
                                }
                                app.api.updateProfileDetails(s, displayName, handle, bio, wa, uploadedAvatarUrl)
                                    .onSuccess {
                                        showMsg("Profile updated!")
                                        refreshAll()
                                    }
                                    .onFailure { showMsg(friendlyError(it, "Update failed")) }
                            } finally {
                                isBusy = false
                            }
                        }
                    },
                    onApplySellerBadge = { biz, wa, cat, bio ->
                        val s = session ?: return@AccountTab
                        isBusy = true
                        scope.launch {
                            try {
                                app.api.submitSellerBadgeApplication(s, biz, wa, cat, bio)
                                    .onSuccess { showMsg("Seller Badge request submitted!") }
                                    .onFailure { showMsg(friendlyError(it, "Submission failed")) }
                            } finally {
                                isBusy = false
                            }
                        }
                    },
                    canAccessAdmin = profile?.isAdmin == true ||
                        session?.email.equals("abihaniexpress@gmail.com", ignoreCase = true),
                    pendingApplicationsCount = applications.count {
                        it.status.equals("pending", ignoreCase = true)
                    },
                    onOpenAdminConsole = {
                        selectedTab = 5
                        val s = session
                        if (s != null) {
                            scope.launch {
                                app.api.fetchSellerApplications(s).onSuccess {
                                    applications.clear()
                                    applications.addAll(it)
                                }
                            }
                        }
                    },
                    onDeletePost = { targetPost ->
                        val s = session ?: return@AccountTab
                        isBusy = true
                        scope.launch {
                            try {
                                withTokenRecovery(s) { activeSess ->
                                    app.api.deletePost(activeSess, targetPost)
                                }.onSuccess {
                                    posts.removeAll { it.id == targetPost.id }
                                    if (activeCommentPost?.id == targetPost.id) {
                                        activeCommentPost = null
                                        activeComments.clear()
                                    }
                                    showMsg("Post deleted")
                                    refreshAll()
                                }.onFailure {
                                    showMsg(friendlyError(it, "Could not delete post"))
                                }
                            } finally {
                                isBusy = false
                            }
                        }
                    },
                    onToggleLikePost = { targetPost ->
                        val s = session ?: return@AccountTab
                        scope.launch {
                            withTokenRecovery(s) { activeSess ->
                                app.api.toggleLike(activeSess, targetPost)
                            }.onSuccess { updated ->
                                val idx = posts.indexOfFirst { it.id == updated.id }
                                if (idx >= 0) posts[idx] = updated
                            }.onFailure {
                                showMsg(friendlyError(it, "Could not update like"))
                            }
                        }
                    },
                    onOpenCommentsPost = { targetPost ->
                        activeCommentPost = targetPost
                        scope.launch {
                            app.api.fetchComments(targetPost.id, session).onSuccess { list ->
                                activeComments.clear()
                                activeComments.addAll(list)
                            }
                        }
                    },
                    onShowMessage = { msg -> showMsg(msg) }
                )

                5 -> {
                    BackHandler(enabled = true) { selectedTab = 4 }
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Admin Console",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { selectedTab = 4 }) {
                                Text("Back to Profile", color = BrandGold, fontWeight = FontWeight.Bold)
                            }
                        }
                        AdminTab(
                            applications = applications,
                            isBusy = isBusy,
                            onDecision = { appId, decision, note ->
                                val s = session ?: return@AdminTab
                                isBusy = true
                                scope.launch {
                                    try {
                                        app.api.reviewSellerApplication(s, appId, decision, note)
                                            .onSuccess { msg ->
                                                showMsg(msg)
                                                app.api.fetchSellerApplications(s).onSuccess {
                                                    applications.clear()
                                                    applications.addAll(it)
                                                }
                                                refreshAll()
                                            }
                                            .onFailure { showMsg(friendlyError(it, "Review failed")) }
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
    }
    androidx.activity.compose.BackHandler(enabled = swipeState.profileOpen) { swipeState.closeProfile() }
    LaunchedEffect(swipeState.profileOpen) { if (!swipeState.profileOpen) { kotlinx.coroutines.delay(200); if (!swipeState.profileOpen) inspectedProfile = null } }
    }
}
