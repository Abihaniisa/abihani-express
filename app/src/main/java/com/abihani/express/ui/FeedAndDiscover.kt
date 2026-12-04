package com.abihani.express.ui

import android.content.Context
import android.content.Intent
import android.app.DownloadManager
import android.os.Environment
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.hypot
import kotlin.random.Random
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.abihani.express.data.CommentItem
import com.abihani.express.data.PostItem
import java.text.NumberFormat
import java.util.Locale
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.filled.Layers

@OptIn(ExperimentalFoundationApi::class)

private fun parsePostMediaItems(mediaUrl: String): List<String> {
    val trimmed = mediaUrl.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
        return trimmed.removeSurrounding("[", "]")
            .split(",")
            .map { it.trim().trim('"', '\'') }
            .filter { it.isNotEmpty() }
    }
    val sep = when {
        "|" in trimmed -> "|"
        "," in trimmed -> ","
        else -> null
    }
    return if (sep != null) {
        trimmed.split(sep).map { it.trim() }.filter { it.isNotEmpty() }
    } else {
        listOf(trimmed)
    }
}

@Composable
fun FeedTab(
    posts: List<PostItem>,
    initialIndex: Int,
    currentUserId: String?,
    isLoading: Boolean,
    onPageViewed: (PostItem) -> Unit,
    onToggleLike: (PostItem) -> Unit,
    onToggleSave: (PostItem) -> Unit,
    onOpenComments: (PostItem) -> Unit,
    onShareInApp: (PostItem) -> Unit,
    onShareOut: (PostItem) -> Unit,
    onOpenAuthorProfile: (String) -> Unit,
    onPhotoStateChanged: (index: Int, count: Int) -> Unit = { _, _ -> },
    onBuyWhatsapp: (PostItem) -> Unit,
    profileOpen: Boolean = false
) {
    if (isLoading && posts.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = CoralPulse)
        }
        return
    }

    if (posts.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "No posts yet. Tap Post below to share the first photo or video!",
                color = TextSecondary
            )
        }
        return
    }

    val safeStart = initialIndex.coerceIn(0, (posts.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { posts.size })

    LaunchedEffect(initialIndex) {
        if (initialIndex in posts.indices && pagerState.currentPage != initialIndex) {
            pagerState.scrollToPage(initialIndex)
        }
    }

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
        FeedCard(
            post = post,
            isActive = pagerState.currentPage == page,
            isSignedIn = currentUserId != null,
            onToggleLike = { onToggleLike(post) },
            onOpenComments = { onOpenComments(post) },
            onToggleSave = { onToggleSave(post) },
                onShareInApp = { onShareInApp(post) },
                onShareOut = { onShareOut(post) },
                    onPhotoStateChanged = onPhotoStateChanged,
            onOpenAuthorProfile = { onOpenAuthorProfile(post.authorId) },
            onBuyWhatsapp = { onBuyWhatsapp(post) },
            profileOpen = profileOpen
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedCard(
    post: PostItem,
    isActive: Boolean,
    isSignedIn: Boolean = false,
    isOwnPost: Boolean = false,
    onToggleLike: () -> Unit,
    onToggleFollow: () -> Unit = {},
    onToggleSave: () -> Unit,
    onOpenComments: () -> Unit,
    onShareInApp: () -> Unit,
    onShareOut: () -> Unit,
    onOpenAuthorProfile: () -> Unit,
    onPhotoStateChanged: (index: Int, count: Int) -> Unit = { _, _ -> },
    onBuyWhatsapp: () -> Unit,
    profileOpen: Boolean = false
) {
    val context = LocalContext.current
    val ngn = remember { NumberFormat.getNumberInstance(Locale("en", "NG")) }
    var isManuallyPaused by remember(post.id, isActive) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val heartSizePx = with(density) { 140.dp.toPx() }
    val maxTapDistancePx = with(density) { 65.dp.toPx() }
    val heartPool = remember(post.id) {
        Array<HeartBurstSpec?>(12) { null }
    }
    var poolSeq by remember(post.id) { mutableLongStateOf(0L) }
    var lastTapMs by remember(post.id) { mutableLongStateOf(0L) }
    var lastTapPos by remember(post.id) { mutableStateOf(Offset.Zero) }
    var lastBurstMs by remember(post.id) { mutableLongStateOf(0L) }
    var likeDispatched by remember(post.id, post.isLikedByMe) { mutableStateOf(false) }
    var frameClockNanos by remember(post.id) { mutableLongStateOf(0L) }

    fun spawnHeartBurst(tapOffset: Offset) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val nowNanos = System.nanoTime()
        val angle = Random.nextFloat() * 36f - 18f
        val driftX = with(density) { (Random.nextFloat() * 34f - 17f).dp.toPx() }
        val driftY = with(density) { (-70f - Random.nextFloat() * 30f).dp.toPx() }
        val nextId = poolSeq + 1L
        poolSeq = nextId

        var targetSlot = -1
        var oldestNanos = Long.MAX_VALUE
        var oldestSlot = 0
        for (i in heartPool.indices) {
            val slot = heartPool[i]
            if (slot == null || ((nowNanos - slot.startNanos) / 1_000_000f) >= 560f) {
                targetSlot = i
                break
            }
            if (slot.startNanos < oldestNanos) {
                oldestNanos = slot.startNanos
                oldestSlot = i
            }
        }
        if (targetSlot < 0) targetSlot = oldestSlot
        heartPool[targetSlot] = HeartBurstSpec(
            id = nextId,
            x = tapOffset.x,
            y = tapOffset.y,
            angleDeg = angle,
            driftX = driftX,
            driftY = driftY,
            startNanos = nowNanos
        )
        frameClockNanos = nowNanos
        if (isSignedIn && !post.isLikedByMe && !likeDispatched) {
            likeDispatched = true
            onToggleLike()
        }
    }

    LaunchedEffect(poolSeq, post.id) {
        if (poolSeq > 0L) {
            while (true) {
                var anyActive = false
                val now = withFrameNanos { frameTime ->
                    frameClockNanos = frameTime
                    frameTime
                }
                for (slot in heartPool) {
                    if (slot != null && sampleHeartMotion(slot, now) != null) {
                        anyActive = true
                        break
                    }
                }
                if (!anyActive) break
            }
        }
    }
    var currentPosMs by remember(post.id) { mutableLongStateOf(0L) }
    var durationMs by remember(post.id) { mutableLongStateOf(0L) }
    var isScrubbing by remember(post.id) { mutableStateOf(false) }
    var showShareSheet by remember(post.id) { mutableStateOf(false) }

    fun triggerVideoDownload() {
        val url = post.mediaUrl.trim()
        if (url.isBlank()) {
            Toast.makeText(context, "No video URL available to download", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val cleanName = post.title
                .lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "abihani_video" }
            val uri = android.net.Uri.parse(url)
            val request = DownloadManager.Request(uri)
                .setTitle("${post.title.ifBlank { "Abihani Express Video" }}.mp4")
                .setDescription("Downloading from Abihani Express")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "${cleanName}_${post.id.take(6)}.mp4")
            dm.enqueue(request)
            Toast.makeText(context, "Saving video to Downloads...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, e.message ?: "Unable to start download", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareToWhatsAppDirect() {
        val shareText = com.abihani.express.core.ShareText.post(post)
        try {
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage("com.whatsapp")
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(waIntent)
        } catch (_: Exception) {
            onShareOut()
        }
    }



    val exoPlayer = if (post.mediaType == "video" && post.mediaUrl.isNotBlank()) {
        remember(post.mediaUrl) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(post.mediaUrl))
                repeatMode = Player.REPEAT_MODE_ONE
                prepare()
            }
        }
    } else {
        null
    }

    if (exoPlayer != null) {
        LaunchedEffect(isActive, isManuallyPaused, profileOpen) {
            exoPlayer.playWhenReady = isActive && !isManuallyPaused && !profileOpen
        }
        LaunchedEffect(exoPlayer, isActive) {
            while (isActive) {
                if (!isScrubbing) {
                    currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                }
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                delay(200L)
            }
        }
        DisposableEffect(exoPlayer) {
            onDispose { exoPlayer.release() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OnyxBlack)
    ) {
        val photoItems = remember(post.id, post.mediaUrl, post.mediaType) {
            if (post.mediaType.equals("video", ignoreCase = true)) emptyList()
            else parsePostMediaItems(post.mediaUrl)
        }
        val photoPagerState = rememberPagerState(
            initialPage = 0,
            pageCount = { photoItems.size.coerceAtLeast(1) }
        )
        LaunchedEffect(photoPagerState.currentPage, photoItems.size) { onPhotoStateChanged(photoPagerState.currentPage, photoItems.size) }

        LaunchedEffect(post.id) {
            photoPagerState.scrollToPage(0)
        }

        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        isClickable = false
                        isFocusable = false
                    }
                },
                update = { view -> view.player = exoPlayer },
                modifier = Modifier.fillMaxSize()
            )
        } else if (photoItems.size > 1) {
            HorizontalPager(
                state = photoPagerState,
                userScrollEnabled = false,
                modifier = Modifier.fillMaxSize()
            ) { photoIdx ->
                AsyncImage(
                    model = photoItems[photoIdx],
                    contentDescription = post.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Surface(
                color = ObsidianGround.copy(alpha = 0.72f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 14.dp)
            ) {
                Text(
                    text = "${photoPagerState.currentPage + 1}/${photoItems.size}",
                    color = BoneLight,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        } else {
            AsyncImage(
                model = photoItems.firstOrNull() ?: post.mediaUrl,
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
                        colors = listOf(Color.Transparent, ObsidianGround.copy(alpha = 0.85f)),
                        startY = 340f
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 136.dp)
                .pointerInput(post.id, exoPlayer, isActive, isManuallyPaused) {
                    detectTapGestures(
                        onPress = { pressOffset ->
                            val nowMs = System.currentTimeMillis()
                            val dt = nowMs - lastTapMs
                            val dist = hypot(pressOffset.x - lastTapPos.x, pressOffset.y - lastTapPos.y)
                            if (lastTapMs > 0L && dt in 1L..320L && dist < maxTapDistancePx && (nowMs - lastBurstMs) > 220L) {
                                lastBurstMs = nowMs
                                spawnHeartBurst(pressOffset)
                            }
                            lastTapMs = nowMs
                            lastTapPos = pressOffset
                            tryAwaitRelease()
                        },
                        onDoubleTap = { offset ->
                            val nowMs = System.currentTimeMillis()
                            lastTapMs = nowMs
                            lastTapPos = offset
                            if ((nowMs - lastBurstMs) > 220L) {
                                lastBurstMs = nowMs
                                spawnHeartBurst(offset)
                            }
                        },
                        onTap = {
                            if (exoPlayer != null) {
                                val nextPaused = !isManuallyPaused
                                isManuallyPaused = nextPaused
                                exoPlayer.playWhenReady = isActive && !nextPaused && !profileOpen
                            }
                        }
                    )
                }
        )

        AnimatedVisibility(
            visible = exoPlayer != null && isManuallyPaused,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = ObsidianGround.copy(alpha = 0.65f),
                shape = CircleShape
            ) {
                Box(
                    modifier = Modifier.padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Paused — tap to resume",
                        tint = BoneLight.copy(alpha = 0.92f),
                        modifier = Modifier.size(46.dp)
                    )
                }
            }
        }

        val activeTick = frameClockNanos
        for (slot in heartPool) {
            val spec = slot ?: continue
            val frame = sampleHeartMotion(spec, activeTick) ?: continue
            PureVectorBurstHeart(
                modifier = Modifier
                    .size(140.dp)
                    .graphicsLayer {
                        translationX = spec.x - (heartSizePx * 0.5f) + frame.offsetX
                        translationY = spec.y - (heartSizePx * 0.5f) + frame.offsetY
                        scaleX = frame.scale
                        scaleY = frame.scale
                        rotationZ = frame.rotationDeg
                        alpha = frame.alpha
                    }
            )
        }

        if (exoPlayer != null && (isManuallyPaused || isScrubbing)) {
            val posSec = (currentPosMs / 1000L).toInt()
            val durSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            ) {
                Surface(
                    color = ObsidianGround.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%02d:%02d / %02d:%02d", posSec / 60, posSec % 60, durSec / 60, durSec % 60),
                        color = BoneLight,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                if (durationMs > 0L) {
                    val fraction = (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    Slider(
                        value = fraction,
                        onValueChange = { newFrac ->
                            isScrubbing = true
                            currentPosMs = (newFrac * durationMs).toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(currentPosMs)
                            isScrubbing = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = BoneLight,
                            activeTrackColor = BoneLight,
                            inactiveTrackColor = BoneLight.copy(alpha = 0.30f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                UserAvatar(
                    avatarUrl = post.authorAvatarUrl,
                    displayName = post.authorName,
                    size = 46.dp,
                    onClick = onOpenAuthorProfile
                )
                if (!isOwnPost && post.authorId.isNotBlank()) {
                    Surface(
                        onClick = onToggleFollow,
                        shape = CircleShape,
                        color = if (post.isAuthorFollowedByMe) EmeraldTrust else CoralPulse,
                        modifier = Modifier.offset(y = (-8).dp).size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (post.isAuthorFollowedByMe) Icons.Filled.Check else Icons.Filled.Add,
                                contentDescription = if (post.isAuthorFollowedByMe) "Following" else "Follow",
                                tint = BoneLight,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onToggleLike,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ObsidianGround.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = if (post.isLikedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (post.isLikedByMe) CoralPulse else BoneLight
                    )
                }
                Text("${post.likesCount}", color = BoneLight, style = MaterialTheme.typography.labelSmall)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onOpenComments,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ObsidianGround.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = "Comments",
                        tint = BoneLight
                    )
                }
                Text("${post.commentsCount}", color = BoneLight, style = MaterialTheme.typography.labelSmall)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onToggleSave,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ObsidianGround.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = if (post.isSavedByMe) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = "Save",
                        tint = if (post.isSavedByMe) EmeraldTrust else BoneLight
                    )
                }
                Text(
                    if (post.isSavedByMe) "Saved" else "Save",
                    color = BoneLight,
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = { showShareSheet = true },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ObsidianGround.copy(alpha = 0.45f))
                ) {
                    TikTokOutwardShareIcon(
                        tint = BoneLight,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text(
                    if (post.sharesCount > 0) "${post.sharesCount}" else "Share",
                    color = BoneLight,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.76f)
                .padding(start = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val displayCreator = post.authorName.ifBlank { "Abihani Member" }
                Text(
                    text = displayCreator,
                    color = BoneLight,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onOpenAuthorProfile() }
                )
                if (post.authorHasSellerBadge) {
                    SellerBadgeChip(compact = true)
                }
            }

            val captionSource = post.description.trim().ifBlank {
                post.title.trim().takeIf { it.isNotBlank() && !it.startsWith("₦") }.orEmpty()
            }
            if (captionSource.isNotBlank()) {
                Text(
                    text = formatCaptionWithHashtags(captionSource),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val hasPhone = !post.whatsappNumber.isNullOrBlank()
            val formattedPrice = post.priceNgn?.takeIf { it > 0.0 }?.let { "₦${ngn.format(it.toLong())}" }
            val hasSellerBadge = post.authorHasSellerBadge
            val canOpenChat = hasPhone && (hasSellerBadge || formattedPrice != null || post.isProduct)

            if (canOpenChat) {
                val pillLabel = if (formattedPrice != null) "$formattedPrice · Buy" else "Buy"

                Surface(
                    onClick = { onBuyWhatsapp() },
                    color = EmeraldTrust,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = pillLabel,
                        color = BoneLight,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (showShareSheet) {
            ModalBottomSheet(
                onDismissRequest = { showShareSheet = false },
                containerColor = CharcoalSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Share to",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = BoneLight
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable {
                                showShareSheet = false
                                onShareInApp()
                            }
                        ) {
                            Surface(
                                color = ObsidianGround,
                                shape = CircleShape,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Repeat, contentDescription = null, tint = CoralPulse)
                                }
                            }
                            Text("Repost", style = MaterialTheme.typography.labelMedium, color = BoneLight)
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable {
                                showShareSheet = false
                                shareToWhatsAppDirect()
                            }
                        ) {
                            Surface(
                                color = ObsidianGround,
                                shape = CircleShape,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    BrandedWhatsAppShareGlyph(modifier = Modifier.size(34.dp))
                                }
                            }
                            Text("WhatsApp", style = MaterialTheme.typography.labelMedium, color = BoneLight)
                        }

                        if (post.mediaType == "video" && post.mediaUrl.isNotBlank()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.clickable {
                                    showShareSheet = false
                                    triggerVideoDownload()
                                }
                            ) {
                                Surface(
                                    color = ObsidianGround,
                                    shape = CircleShape,
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Download, contentDescription = null, tint = BrandGold)
                                    }
                                }
                                Text("Download", style = MaterialTheme.typography.labelMedium, color = BoneLight)
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable {
                                showShareSheet = false
                                onShareOut()
                            }
                        ) {
                            Surface(
                                color = ObsidianGround,
                                shape = CircleShape,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    TikTokOutwardShareIcon(tint = BoneLight, modifier = Modifier.size(22.dp))
                                }
                            }
                            Text("More", style = MaterialTheme.typography.labelMedium, color = BoneLight)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DiscoverTab(
    posts: List<PostItem>,
    onSelectPost: (Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = remember(posts) {
        listOf("All") + posts.map { it.category.ifBlank { "General" } }.distinct()
    }

    val filtered = remember(posts, query, selectedCategory) {
        posts.mapIndexed { idx, item -> idx to item }.filter { (_, p) ->
            val matchCat = selectedCategory == "All" || p.category.equals(selectedCategory, ignoreCase = true)
            val q = query.trim()
            val matchQuery = q.isBlank() ||
                p.title.contains(q, ignoreCase = true) ||
                p.description.contains(q, ignoreCase = true) ||
                p.authorName.contains(q, ignoreCase = true) ||
                p.authorUsername.contains(q, ignoreCase = true)
            matchCat && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search items, creators, @handles...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No matching posts found.", color = TextSecondary)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered) { (originalIndex, post) ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                border = BorderStroke(1.dp, ChromeBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clickable { onSelectPost(originalIndex) }
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = post.mediaUrl,
                                contentDescription = post.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (post.mediaType == "video") {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Video",
                                    tint = BoneLight,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .background(ObsidianGround.copy(alpha = 0.55f), CircleShape)
                                        .padding(4.dp)
                                )
                            }
                            val gridNgn = remember { NumberFormat.getNumberInstance(Locale("en", "NG")) }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(ObsidianGround.copy(alpha = 0.72f))
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = post.title.ifBlank { post.description },
                                    color = BoneLight,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (post.priceNgn != null && post.priceNgn > 0.0) {
                                    Text(
                                        text = "₦${gridNgn.format(post.priceNgn.toLong())}",
                                        color = BrandGold,
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "@${post.authorUsername}",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                    if (post.authorHasSellerBadge) {
                                        Spacer(Modifier.width(4.dp))
                                        SellerBadgeChip(compact = true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private data class ThreadedCommentNode(
    val comment: CommentItem,
    val depth: Int
)

private fun buildCommentThreads(comments: List<CommentItem>): List<ThreadedCommentNode> {
    val byId = comments.associateBy { it.id }
    val childrenByParent = mutableMapOf<String?, MutableList<CommentItem>>()
    for (c in comments) {
        val parentKey = c.parentCommentId?.takeIf { it.isNotBlank() && byId.containsKey(it) }
        childrenByParent.getOrPut(parentKey) { mutableListOf() }.add(c)
    }
    val visited = mutableSetOf<String>()
    val result = mutableListOf<ThreadedCommentNode>()

    fun dfs(item: CommentItem, depth: Int) {
        if (!visited.add(item.id)) return
        result.add(ThreadedCommentNode(comment = item, depth = depth.coerceAtMost(4)))
        for (reply in childrenByParent[item.id].orEmpty()) {
            dfs(reply, depth + 1)
        }
    }

    for (root in childrenByParent[null].orEmpty()) {
        dfs(root, 0)
    }
    for (orphan in comments) {
        if (orphan.id !in visited) {
            dfs(orphan, 0)
        }
    }
    return result
}

private data class HeartBurstSpec(
    val id: Long,
    val x: Float,
    val y: Float,
    val angleDeg: Float,
    val driftX: Float,
    val driftY: Float,
    val startNanos: Long
)

private data class HeartMotionFrame(
    val alpha: Float,
    val scale: Float,
    val rotationDeg: Float,
    val offsetX: Float,
    val offsetY: Float
)

private fun sampleHeartMotion(spec: HeartBurstSpec, nowNanos: Long): HeartMotionFrame? {
    val elapsedMs = ((nowNanos - spec.startNanos).coerceAtLeast(0L)) / 1_000_000f
    val totalMs = 560f
    if (elapsedMs >= totalMs) return null
    val p = (elapsedMs / totalMs).coerceIn(0f, 1f)
    val angle = spec.angleDeg
    return when {
        p <= 0.16f -> {
            val t = (p / 0.16f).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t) * (1f - t)
            HeartMotionFrame(
                alpha = 0.25f + 0.75f * ease,
                scale = 0.2f + (1.18f - 0.2f) * ease,
                rotationDeg = angle * (0.5f + 0.5f * ease),
                offsetX = 0f,
                offsetY = -6f * ease
            )
        }
        p <= 0.32f -> {
            val t = ((p - 0.16f) / 0.16f).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t)
            HeartMotionFrame(
                alpha = 1f,
                scale = 1.18f + (0.96f - 1.18f) * ease,
                rotationDeg = angle * (1f - 0.06f * ease),
                offsetX = spec.driftX * 0.15f * ease,
                offsetY = -6f + (-6f) * ease
            )
        }
        p <= 0.50f -> {
            val t = ((p - 0.32f) / 0.18f).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t)
            HeartMotionFrame(
                alpha = 1f + (0.92f - 1f) * ease,
                scale = 0.96f + (1.15f - 0.96f) * ease,
                rotationDeg = angle * (0.94f + 0.06f * ease),
                offsetX = spec.driftX * (0.15f + 0.20f * ease),
                offsetY = -12f + (-12f) * ease
            )
        }
        else -> {
            val t = ((p - 0.50f) / 0.50f).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t)
            HeartMotionFrame(
                alpha = (0.92f * (1f - t)).coerceIn(0f, 1f),
                scale = 1.15f + (1.85f - 1.15f) * ease,
                rotationDeg = angle * (1f + 0.1f * ease),
                offsetX = spec.driftX * (0.35f + 0.65f * ease),
                offsetY = -24f + (spec.driftY + 24f) * ease
            )
        }
    }
}

@Composable
private fun PureVectorBurstHeart(
    modifier: Modifier = Modifier
) {
    val heartBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFFF5B82),
                Color(0xFFFE2C55),
                Color(0xFFE01942)
            )
        )
    }
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.50f, h * 0.89f)
            cubicTo(
                w * 0.484f, h * 0.89f,
                w * 0.109f, h * 0.628f,
                w * 0.109f, h * 0.350f
            )
            cubicTo(
                w * 0.109f, h * 0.2125f,
                w * 0.2156f, h * 0.109f,
                w * 0.3469f, h * 0.109f
            )
            cubicTo(
                w * 0.425f, h * 0.109f,
                w * 0.475f, h * 0.150f,
                w * 0.50f, h * 0.1906f
            )
            cubicTo(
                w * 0.525f, h * 0.150f,
                w * 0.575f, h * 0.109f,
                w * 0.6531f, h * 0.109f
            )
            cubicTo(
                w * 0.7844f, h * 0.109f,
                w * 0.8906f, h * 0.2125f,
                w * 0.8906f, h * 0.350f
            )
            cubicTo(
                w * 0.8906f, h * 0.628f,
                w * 0.5156f, h * 0.89f,
                w * 0.50f, h * 0.89f
            )
            close()
        }
        drawPath(path = path, brush = heartBrush)
    }
}

@Composable
private fun formatCaptionWithHashtags(raw: String): AnnotatedString {
    val hashtagRegex = Regex("#[A-Za-z0-9_]+")
    return buildAnnotatedString {
        var lastIndex = 0
        for (match in hashtagRegex.findAll(raw)) {
            if (match.range.first > lastIndex) {
                withStyle(SpanStyle(color = BoneLight.copy(alpha = 0.92f))) {
                    append(raw.substring(lastIndex, match.range.first))
                }
            }
            withStyle(SpanStyle(color = BrandGold, fontWeight = FontWeight.SemiBold)) {
                append(match.value)
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < raw.length) {
            withStyle(SpanStyle(color = BoneLight.copy(alpha = 0.92f))) {
                append(raw.substring(lastIndex))
            }
        }
    }
}

@Composable
private fun BrandedWhatsAppShareGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Branded WhatsApp green rounded badge + right-pointing outward share arrow
        drawRoundRect(
            color = EmeraldTrust,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.28f, h * 0.28f),
            size = size
        )
        val arrow = ComposePath().apply {
            moveTo(w * 0.62f, h * 0.20f)
            lineTo(w * 0.88f, h * 0.50f)
            lineTo(w * 0.62f, h * 0.80f)
            lineTo(w * 0.62f, h * 0.63f)
            cubicTo(w * 0.36f, h * 0.63f, w * 0.22f, h * 0.68f, w * 0.14f, h * 0.82f)
            cubicTo(w * 0.18f, h * 0.54f, w * 0.34f, h * 0.38f, w * 0.62f, h * 0.37f)
            close()
        }
        drawPath(path = arrow, color = BoneLight)
    }
}

@Composable
private fun TikTokOutwardShareIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val arrow = ComposePath().apply {
            // Modern curved forward/right share arrow matching TikTok silhouette
            moveTo(w * 0.56f, h * 0.14f)
            lineTo(w * 0.96f, h * 0.48f)
            lineTo(w * 0.56f, h * 0.82f)
            lineTo(w * 0.56f, h * 0.62f)
            cubicTo(
                w * 0.30f, h * 0.62f,
                w * 0.14f, h * 0.68f,
                w * 0.04f, h * 0.86f
            )
            cubicTo(
                w * 0.08f, h * 0.54f,
                w * 0.26f, h * 0.36f,
                w * 0.56f, h * 0.34f
            )
            close()
        }
        drawPath(path = arrow, color = tint)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CommentsBottomSheet(
    post: PostItem,
    comments: List<CommentItem>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onSubmitComment: (String, CommentItem?) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<CommentItem?>(null) }
    val threaded = remember(comments.size) { buildCommentThreads(comments) }
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val fullPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    val imePx = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(density).toFloat()
    val statusPx = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density).toFloat()

    // Sheet height: 70% of screen, but shrink when keyboard opens
    val availablePx = fullPx - imePx - statusPx - with(density) { 56.dp.toPx() }
    val sheetHeightDp: androidx.compose.ui.unit.Dp = with(density) {
        val minPx: Float = minOf(fullPx * 0.70f, availablePx.coerceAtLeast(0f))
        minPx.toDp()
    }

    // Disable autofill (password-manager strip) — the field is a comment field, not a credential
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val old = view.importantForAutofill
        view.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        onDispose { view.importantForAutofill = old }
    }

    fun closeSheet() {
        scope.launch {
            focus.clearFocus(force = true)
            keyboard?.hide()
            sheetState.hide()
        }.invokeOnCompletion { onDismiss() }
    }

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = { closeSheet() },
        sheetState = sheetState,
        containerColor = ObsidianGround,
        contentColor = BoneLight,
        dragHandle = {
            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(40.dp).height(4.dp).background(ChromeBorder, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
            }
        }
    ) {
        // imePadding BEFORE height — visible-above-keyboard = exactly sheetHeight
        Column(Modifier.imePadding().height(sheetHeightDp)) {

            // Header (fixed)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Layers, contentDescription = null, tint = BoneMuted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (comments.isEmpty()) "Comments" else "${formatCommentCount(comments.size)} comments",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = BoneLight,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { closeSheet() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = BoneMuted)
                }
            }
            HorizontalDivider(color = ChromeBorder, thickness = 0.5.dp)

            // Scrollable list (only middle)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isLoading && comments.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PremiumSpinner() }
                    }
                    comments.isEmpty() -> {
                        Column(
                            Modifier.fillMaxSize().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("No comments yet", color = BoneLight, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            Text("Be the first to comment.", color = BoneMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    else -> {
                        androidx.compose.foundation.lazy.LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                            items(threaded.size, key = { idx -> threaded[idx].comment.id }) { idx ->
                                val node = threaded[idx]
                                CommentRow(node.comment, emptyList(), replyingTo?.id, onReply = { replyingTo = node.comment }, indent = node.depth > 0)
                                HorizontalDivider(color = ChromeBorder.copy(alpha = 0.3f), thickness = 0.4.dp)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = ChromeBorder, thickness = 0.5.dp)

            // Bottom: reply chip + input (outside LazyColumn — always visible)
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
                if (replyingTo != null) {
                    Row(
                        Modifier.fillMaxWidth().background(CharcoalSurface).padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Replying to @${replyingTo!!.authorUsername}", color = BrandGold, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { replyingTo = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel reply", tint = BoneMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().background(ElevatedCard).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val options = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Send
                    )
                    androidx.compose.foundation.text.BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = false,
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = BoneLight),
                        keyboardOptions = options,
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = {
                            if (text.isNotBlank()) {
                                onSubmitComment(text.trim(), replyingTo)
                                text = ""
                                replyingTo = null
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .background(SoftStone, androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        decorationBox = { inner ->
                            Box {
                                if (text.isEmpty()) Text("Add comment...", color = BoneMuted, style = MaterialTheme.typography.bodyMedium)
                                inner()
                            }
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    val canSend = text.isNotBlank()
                    Surface(
                        onClick = {
                            if (canSend) {
                                onSubmitComment(text.trim(), replyingTo)
                                text = ""
                                replyingTo = null
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = if (canSend) BrandRed else CharcoalSurface,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = if (canSend) BoneLight else BoneMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    c: CommentItem,
    replies: List<CommentItem>,
    activeReplyId: String?,
    onReply: () -> Unit,
    indent: Boolean = false
) {
    val startPad = if (indent) 58.dp else 16.dp
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = startPad, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        UserAvatar(avatarUrl = c.authorAvatarUrl, displayName = c.authorName, size = if (indent) 32.dp else 40.dp, onClick = null)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.authorName,
                    color = BoneMuted,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (c.authorHasSellerBadge) {
                    Spacer(Modifier.width(4.dp))
                    SellerBadgeChip(compact = true)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                c.content,
                color = BoneLight,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    c.createdAt.take(10),
                    color = BoneMuted,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    "Reply",
                    color = BoneMuted,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onReply() }
                )
            }
        }
    }
}

@Composable
private fun PremiumSpinner() {
    val tick = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val start = android.os.SystemClock.uptimeMillis()
        while (true) {
            val now = android.os.SystemClock.uptimeMillis()
            tick.floatValue = ((now - start) % 900L) / 900f * 360f
            kotlinx.coroutines.delay(16L)
        }
    }
    val rot = tick.floatValue
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(48.dp)) {
            drawArc(
                color = CoralPulse,
                startAngle = rot,
                sweepAngle = 120f,
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }
        androidx.compose.foundation.Canvas(Modifier.size(32.dp)) {
            drawArc(
                color = BrandGold,
                startAngle = -rot * 1.5f,
                sweepAngle = 90f,
                useCenter = false,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }
    }
}

private fun formatCommentCount(n: Int): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}


