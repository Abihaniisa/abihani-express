package com.abihani.express.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.abihani.express.AbihaniApplication
import com.abihani.express.data.AppNotificationItem
import com.abihani.express.data.MarketplacePost
import com.abihani.express.data.SellerApplicationItem
import com.abihani.express.data.UserProfile
import com.abihani.express.data.UserSession
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MarketplaceScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as AbihaniApplication
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var session by remember { mutableStateOf<UserSession?>(app.sessionStore.loadSession()) }
    var profile by remember { mutableStateOf<UserProfile?>(null) }

    val posts = remember { mutableStateListOf<MarketplacePost>() }
    val applications = remember { mutableStateListOf<SellerApplicationItem>() }
    val notifications = remember { mutableStateListOf<AppNotificationItem>() }
    var isLoadingFeed by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }

    fun showMsg(text: String) {
        scope.launch { snackbarHostState.showSnackbar(text) }
    }

    suspend fun refreshAll() {
        isLoadingFeed = true
        val currentSession = session
        if (currentSession != null) {
            app.api.getProfile(currentSession).onSuccess { profile = it }
            app.api.fetchNotifications(currentSession).onSuccess {
                notifications.clear()
                notifications.addAll(it)
            }
            if (profile?.isAdmin == true || currentSession.email.equals("abihaniexpress@gmail.com", true)) {
                app.api.fetchSellerApplications(currentSession).onSuccess {
                    applications.clear()
                    applications.addAll(it)
                }
            }
        } else {
            profile = null
            notifications.clear()
            applications.clear()
        }

        app.api.fetchRankedPosts(currentSession?.userId, currentSession?.accessToken)
            .onSuccess {
                posts.clear()
                posts.addAll(it)
            }
            .onFailure {
                showMsg(it.message ?: "Unable to load marketplace feed")
            }
        isLoadingFeed = false
    }

    LaunchedEffect(session?.userId) {
        refreshAll()
        if (session != null) {
            app.syncFcmTokenIfLoggedIn()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Abihani Express", fontWeight = FontWeight.Bold)
                        if (profile != null) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = profile!!.role.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                actions = {
                    TextButton(onClick = { scope.launch { refreshAll() } }) {
                        Text("Refresh")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Filled.ShoppingBag, contentDescription = "Feed") },
                    label = { Text("Feed") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Filled.AddCircle, contentDescription = "Post") },
                    label = { Text("Post") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Filled.Notifications, contentDescription = "Alerts") },
                    label = { Text("Alerts") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Filled.Person, contentDescription = "Account") },
                    label = { Text("Account") }
                )
                if (profile?.isAdmin == true) {
                    NavigationBarItem(
                        selected = selectedTab == 4,
                        onClick = {
                            selectedTab = 4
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
                        icon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = "Admin") },
                        label = { Text("Admin") }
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
                0 -> FeedPagerTab(
                    posts = posts,
                    isLoading = isLoadingFeed,
                    onPageViewed = { post ->
                        scope.launch {
                            app.api.recordEngagement(post.id, incrementViews = true, incrementWhatsapp = false, accessToken = session?.accessToken)
                        }
                    },
                    onToggleLike = { post ->
                        val s = session
                        if (s == null) {
                            showMsg("Sign in on Account tab to like items.")
                            return@FeedPagerTab
                        }
                        scope.launch {
                            app.api.toggleLike(s, post).onSuccess { updated ->
                                val idx = posts.indexOfFirst { it.id == updated.id }
                                if (idx >= 0) posts[idx] = updated
                            }.onFailure { showMsg(it.message ?: "Like failed") }
                        }
                    },
                    onBuyWhatsapp = { post ->
                        scope.launch {
                            app.api.recordEngagement(post.id, incrementViews = false, incrementWhatsapp = true, accessToken = session?.accessToken)
                            val idx = posts.indexOfFirst { it.id == post.id }
                            if (idx >= 0) posts[idx] = post.copy(whatsappClicks = post.whatsappClicks + 1)
                        }
                        val cleanPhone = post.whatsappNumber.filter { it.isDigit() }
                        val msg = Uri.encode("Hello Abihani Express seller, I want to buy: ${post.title} (₦${post.priceNgn.toLong()})")
                        val uri = Uri.parse("https://wa.me/$cleanPhone?text=$msg")
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                        runCatching { context.startActivity(intent) }
                            .onFailure { showMsg("Could not open WhatsApp") }
                    }
                )

                1 -> CreateListingTab(
                    session = session,
                    profile = profile,
                    isBusy = isBusy,
                    onGoAccount = { selectedTab = 3 },
                    onPublish = { title, desc, price, category, mediaUri, mimeType, ext, mediaType, wa ->
                        val s = session ?: run {
                            showMsg("Sign in first")
                            return@CreateListingTab
                        }
                        if (profile?.canPost != true) {
                            showMsg("Seller approval required before posting listings.")
                            return@CreateListingTab
                        }
                        isBusy = true
                        scope.launch {
                            val bytes = context.contentResolver.openInputStream(mediaUri)?.use { it.readBytes() }
                            if (bytes == null || bytes.isEmpty()) {
                                isBusy = false
                                showMsg("Unable to read selected media file")
                                return@launch
                            }
                            app.api.uploadMedia(s, bytes, mimeType, ext)
                                .mapCatching { uploadedUrl ->
                                    app.api.createPost(
                                        session = s,
                                        title = title,
                                        description = desc,
                                        priceNgn = price,
                                        category = category,
                                        mediaUrl = uploadedUrl,
                                        mediaType = mediaType,
                                        whatsappNumber = wa
                                    ).getOrThrow()
                                }
                                .onSuccess {
                                    showMsg("Listing published to feed!")
                                    refreshAll()
                                    selectedTab = 0
                                }
                                .onFailure { showMsg(it.message ?: "Publish failed") }
                            isBusy = false
                        }
                    }
                )

                2 -> NotificationsTab(
                    session = session,
                    notifications = notifications,
                    onMarkRead = { item ->
                        val s = session ?: return@NotificationsTab
                        scope.launch {
                            app.api.markNotificationRead(s, item.id).onSuccess {
                                val idx = notifications.indexOfFirst { it.id == item.id }
                                if (idx >= 0) notifications[idx] = item.copy(isRead = true)
                            }
                        }
                    }
                )

                3 -> AccountAndSellerTab(
                    session = session,
                    profile = profile,
                    isBusy = isBusy,
                    onSignIn = { email, pass ->
                        isBusy = true
                        scope.launch {
                            app.api.signIn(email, pass)
                                .onSuccess { newSession ->
                                    app.sessionStore.saveSession(newSession)
                                    session = newSession
                                    app.syncFcmTokenIfLoggedIn()
                                    refreshAll()
                                    showMsg("Signed in as ${newSession.email}")
                                }
                                .onFailure { showMsg(it.message ?: "Sign in failed") }
                            isBusy = false
                        }
                    },
                    onSignUp = { email, pass, name ->
                        isBusy = true
                        scope.launch {
                            app.api.signUp(email, pass, name)
                                .onSuccess { showMsg(it) }
                                .onFailure { showMsg(it.message ?: "Sign up failed") }
                            isBusy = false
                        }
                    },
                    onResetPassword = { email ->
                        if (email.isBlank()) {
                            showMsg("Enter your email first")
                            return@AccountAndSellerTab
                        }
                        isBusy = true
                        scope.launch {
                            app.api.sendPasswordReset(email)
                                .onSuccess { showMsg(it) }
                                .onFailure { showMsg(it.message ?: "Reset failed") }
                            isBusy = false
                        }
                    },
                    onSignOut = {
                        app.sessionStore.clearSession()
                        session = null
                        profile = null
                        showMsg("Signed out")
                    },
                    onApplySeller = { biz, wa, cat, bio ->
                        val s = session ?: return@AccountAndSellerTab
                        isBusy = true
                        scope.launch {
                            app.api.submitSellerApplication(s, biz, wa, cat, bio)
                                .onSuccess { showMsg("Seller application submitted for admin review!") }
                                .onFailure { showMsg(it.message ?: "Submission failed") }
                            isBusy = false
                        }
                    }
                )

                4 -> AdminReviewTab(
                    applications = applications,
                    isBusy = isBusy,
                    onDecision = { appId, decision, note ->
                        val s = session ?: return@AdminReviewTab
                        isBusy = true
                        scope.launch {
                            app.api.reviewSellerApplication(s, appId, decision, note)
                                .onSuccess { msg ->
                                    showMsg(msg)
                                    app.api.fetchSellerApplications(s).onSuccess {
                                        applications.clear()
                                        applications.addAll(it)
                                    }
                                    refreshAll()
                                }
                                .onFailure { showMsg(it.message ?: "Review failed") }
                            isBusy = false
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedPagerTab(
    posts: List<MarketplacePost>,
    isLoading: Boolean,
    onPageViewed: (MarketplacePost) -> Unit,
    onToggleLike: (MarketplacePost) -> Unit,
    onBuyWhatsapp: (MarketplacePost) -> Unit
) {
    if (isLoading && posts.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (posts.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No active listings yet. Verified sellers can post from the Post tab.")
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { posts.size })
    LaunchedEffect(pagerState.currentPage, posts.size) {
        if (posts.isNotEmpty() && pagerState.currentPage in posts.indices) {
            onPageViewed(posts[pagerState.currentPage])
        }
    }

    VerticalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val post = posts[page]
        val isCurrentPage = pagerState.currentPage == page
        FeedPostCard(
            post = post,
            isActivePage = isCurrentPage,
            onToggleLike = { onToggleLike(post) },
            onBuyWhatsapp = { onBuyWhatsapp(post) }
        )
    }
}

@Composable
private fun FeedPostCard(
    post: MarketplacePost,
    isActivePage: Boolean,
    onToggleLike: () -> Unit,
    onBuyWhatsapp: () -> Unit
) {
    val context = LocalContext.current
    val ngnFormatter = remember { NumberFormat.getNumberInstance(Locale("en", "NG")) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (post.mediaType == "video" && post.mediaUrl.isNotBlank()) {
            val exoPlayer = remember(post.mediaUrl) {
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(post.mediaUrl))
                    repeatMode = Player.REPEAT_MODE_ONE
                    prepare()
                }
            }
            LaunchedEffect(isActivePage) {
                exoPlayer.playWhenReady = isActivePage
            }
            DisposableEffect(exoPlayer) {
                onDispose { exoPlayer.release() }
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AsyncImage(
                model = post.mediaUrl,
                contentDescription = post.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                        startY = 300f
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = post.category.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF90CAF9)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = post.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "₦${ngnFormatter.format(post.priceNgn.toLong())}",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF80CBC4),
                fontWeight = FontWeight.Bold
            )
            if (post.description.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = post.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 3
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleLike) {
                        Icon(
                            imageVector = if (post.isLikedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (post.isLikedByMe) Color(0xFFFF5252) else Color.White
                        )
                    }
                    Text("${post.likesCount}", color = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${post.viewsCount} views", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                }

                Button(onClick = onBuyWhatsapp) {
                    Text("Buy on WhatsApp")
                }
            }
        }
    }
}

@Composable
private fun CreateListingTab(
    session: UserSession?,
    profile: UserProfile?,
    isBusy: Boolean,
    onGoAccount: () -> Unit,
    onPublish: (String, String, Double, String, Uri, String, String, String, String) -> Unit
) {
    if (session == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Sign in required to publish listings.")
            Spacer(Modifier.height(12.dp))
            Button(onClick = onGoAccount) { Text("Go to Account") }
        }
        return
    }

    if (profile?.canPost != true) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Verified Seller Access Required", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Submit a seller application on the Account tab and wait for admin approval.")
            Spacer(Modifier.height(12.dp))
            Button(onClick = onGoAccount) { Text("Apply to Sell") }
        }
        return
    }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var whatsapp by remember { mutableStateOf(profile?.whatsappNumber.orEmpty()) }
    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var mediaType by remember { mutableStateOf("image") }
    var mimeType by remember { mutableStateOf("image/jpeg") }
    var extension by remember { mutableStateOf("jpg") }

    val context = LocalContext.current
    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            mediaUri = uri
            val detectedMime = context.contentResolver.getType(uri) ?: "image/jpeg"
            mimeType = detectedMime
            if (detectedMime.startsWith("video/")) {
                mediaType = "video"
                extension = detectedMime.substringAfter("/").substringBefore(";").ifBlank { "mp4" }
            } else {
                mediaType = "image"
                extension = detectedMime.substringAfter("/").substringBefore(";").ifBlank { "jpg" }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("New Marketplace Listing", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Product Title") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter { ch -> ch.isDigit() || ch == '.' } }, label = { Text("Price (NGN)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number (e.g. 2348012345678)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { mediaPicker.launch("*/*") }) {
                Text(if (mediaUri == null) "Pick Photo or Video" else "Change Media ($mediaType)")
            }
            if (mediaUri != null) {
                Spacer(Modifier.width(12.dp))
                Text("Selected (${extension.uppercase()})", style = MaterialTheme.typography.bodySmall)
            }
        }

        Button(
            enabled = !isBusy && title.isNotBlank() && mediaUri != null && whatsapp.isNotBlank(),
            onClick = {
                val price = priceText.toDoubleOrNull() ?: 0.0
                onPublish(title, description, price, category, mediaUri!!, mimeType, extension, mediaType, whatsapp)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp)) else Text("Publish Listing")
        }
    }
}

@Composable
private fun NotificationsTab(
    session: UserSession?,
    notifications: List<AppNotificationItem>,
    onMarkRead: (AppNotificationItem) -> Unit
) {
    if (session == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Sign in on the Account tab to view notifications.")
        }
        return
    }
    if (notifications.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No notifications yet.")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(notifications, key = { it.id }) { item ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (!item.isRead) onMarkRead(item) },
                colors = CardDefaults.cardColors(
                    containerColor = if (item.isRead) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                )
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        Text(if (item.isRead) "Read" else "New", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun AccountAndSellerTab(
    session: UserSession?,
    profile: UserProfile?,
    isBusy: Boolean,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit,
    onResetPassword: (String) -> Unit,
    onSignOut: () -> Unit,
    onApplySeller: (String, String, String, String) -> Unit
) {
    var email by remember { mutableStateOf(session?.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var isRegisterMode by remember { mutableStateOf(false) }

    var bizName by remember { mutableStateOf("") }
    var waNumber by remember { mutableStateOf(profile?.whatsappNumber.orEmpty()) }
    var category by remember { mutableStateOf("General") }
    var bio by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (session == null) {
            Text(
                text = if (isRegisterMode) "Create Abihani Express Account" else "Sign In to Abihani Express",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (isRegisterMode) {
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display Name") }, modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                enabled = !isBusy && email.isNotBlank() && password.isNotBlank(),
                onClick = {
                    if (isRegisterMode) onSignUp(email, password, displayName)
                    else onSignIn(email, password)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(20.dp))
                else Text(if (isRegisterMode) "Sign Up" else "Sign In")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { isRegisterMode = !isRegisterMode }) {
                    Text(if (isRegisterMode) "Have an account? Sign in" else "Need an account? Sign up")
                }
                TextButton(onClick = { onResetPassword(email) }) {
                    Text("Forgot password?")
                }
            }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(profile?.displayName?.ifBlank { session.email } ?: session.email, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Email: ${session.email}", style = MaterialTheme.typography.bodySmall)
                    Text("Role: ${profile?.role ?: "buyer"} | Verified Seller: ${profile?.isVerifiedSeller == true}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onSignOut) { Text("Sign Out") }
                }
            }

            if (profile?.canPost != true) {
                Text("Apply to Become a Seller", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text("Business / Store Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = waNumber, onValueChange = { waNumber = it }, label = { Text("WhatsApp Number") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Main Category") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("What do you sell?") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Button(
                    enabled = !isBusy && bizName.isNotBlank() && waNumber.isNotBlank(),
                    onClick = { onApplySeller(bizName, waNumber, category, bio) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Submit Seller Application")
                }
            }
        }
    }
}

@Composable
private fun AdminReviewTab(
    applications: List<SellerApplicationItem>,
    isBusy: Boolean,
    onDecision: (String, String, String?) -> Unit
) {
    if (applications.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No seller applications found.")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(applications, key = { it.id }) { appItem ->
            var note by remember(appItem.id) { mutableStateOf(appItem.adminNote.orEmpty()) }
            Card(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(appItem.businessName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Status: ${appItem.status.uppercase()} • WhatsApp: ${appItem.whatsappNumber}")
                    Text("Category: ${appItem.category}", style = MaterialTheme.typography.bodySmall)
                    if (appItem.bio.isNotBlank()) Text(appItem.bio, style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Admin Note (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            enabled = !isBusy,
                            onClick = { onDecision(appItem.id, "approved", note.ifBlank { null }) }
                        ) { Text("Approve") }
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { onDecision(appItem.id, "rejected", note.ifBlank { null }) }
                        ) { Text("Reject") }
                    }
                }
            }
        }
    }
}
