package com.abihani.express.features.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.ProductPost
import com.abihani.express.core.ui.AbihaniBlack
import com.abihani.express.core.ui.AbihaniRed
import com.abihani.express.features.whatsapp.WhatsAppHelper

@Composable
fun MarketFeedScreen(
    forYouPosts: List<ProductPost>,
    followingPosts: List<ProductPost>,
    isLoading: Boolean,
    errorMessage: String?,
    isAuthenticated: Boolean,
    onRefresh: () -> Unit,
    onRequireAuth: () -> Unit,
    onToggleLike: (ProductPost) -> Unit,
    onToggleFollow: (ProductPost) -> Unit,
    onOpenComments: (ProductPost) -> Unit,
    onOpenSellerProfile: (ProductPost) -> Unit,
    onTrackWatchTime: (ProductPost, Long, Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val activePosts = if (selectedTab == 0) forYouPosts else followingPosts

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AbihaniBlack)
    ) {
        when {
            isLoading && activePosts.isEmpty() -> {
                CircularProgressIndicator(
                    color = AbihaniRed,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            errorMessage != null && activePosts.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(errorMessage, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onRefresh,
                        colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                    ) {
                        Text("Retry", color = Color.White)
                    }
                }
            }
            activePosts.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (selectedTab == 1) "Follow sellers to see their latest drops here."
                        else "No listings available right now.",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onRefresh) {
                        Text("Refresh Feed", color = Color.White)
                    }
                }
            }
            else -> {
                val pagerState = rememberPagerState(pageCount = { activePosts.size })

                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    val post = activePosts[pageIndex]
                    val isCurrentPage = pagerState.currentPage == pageIndex

                    LaunchedEffect(post.id, isCurrentPage) {
                        if (isCurrentPage) {
                            val startMs = System.currentTimeMillis()
                            try {
                                kotlinx.coroutines.delay(15000)
                            } finally {
                                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(250L)
                                onTrackWatchTime(post, elapsed, false)
                            }
                        }
                    }

                    FeedPostSlide(
                        post = post,
                        isCurrentPage = isCurrentPage,
                        isAuthenticated = isAuthenticated,
                        onRequireAuth = onRequireAuth,
                        onToggleLike = { onToggleLike(post) },
                        onToggleFollow = { onToggleFollow(post) },
                        onOpenComments = { onOpenComments(post) },
                        onShare = { WhatsAppHelper.shareListing(context, post) },
                        onBuyWhatsApp = { WhatsAppHelper.launchBuyOnWhatsApp(context, post) },
                        onOpenSeller = { onOpenSellerProfile(post) },
                        onVideoCompleted = { onTrackWatchTime(post, (post.videoDurationSec ?: 10) * 1000L, true) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("For You", "Following").forEachIndexed { idx, label ->
                val selected = selectedTab == idx
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedTab = idx }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(3.dp)
                            .background(if (selected) AbihaniRed else Color.Transparent, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedPostSlide(
    post: ProductPost,
    isCurrentPage: Boolean,
    isAuthenticated: Boolean,
    onRequireAuth: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onBuyWhatsApp: () -> Unit,
    onOpenSeller: () -> Unit,
    onVideoCompleted: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (post.mediaType == "video" && post.mediaUrls.isNotEmpty()) {
            VideoPlayerSurface(
                videoUrl = post.mediaUrls.first(),
                isActive = isCurrentPage,
                onVideoCompleted = onVideoCompleted
            )
        } else {
            val photos = post.mediaUrls.take(5)
            if (photos.size > 1) {
                val photoPager = rememberPagerState(pageCount = { photos.size })
                HorizontalPager(state = photoPager, modifier = Modifier.fillMaxSize()) { idx ->
                    MediaPlaceholderSurface(
                        url = photos[idx],
                        label = "${post.productName} (${idx + 1}/${photos.size})"
                    )
                }
            } else {
                MediaPlaceholderSurface(
                    url = photos.firstOrNull().orEmpty(),
                    label = post.productName
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.48f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 108.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(AbihaniRed)
                    .clickable(onClick = onOpenSeller),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = post.sellerName.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!post.isFollowedByMe) {
                Surface(
                    color = AbihaniRed,
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier.clickable {
                        if (!isAuthenticated) onRequireAuth() else onToggleFollow()
                    }
                ) {
                    Text(
                        text = "Follow",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = { if (!isAuthenticated) onRequireAuth() else onToggleLike() }) {
                    Icon(
                        imageVector = if (post.isLikedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (post.isLikedByMe) AbihaniRed else Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text("${post.likesCount}", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onOpenComments) {
                    Icon(
                        imageVector = Icons.Filled.ChatBubbleOutline,
                        contentDescription = "Comments",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text("${post.commentsCount}", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text("${post.sharesCount}", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clickable(onClick = onOpenSeller)
            ) {
                Text(
                    text = "@${post.sellerUsername}",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (post.sellerApproved) {
                    Surface(
                        color = AbihaniRed,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Verified Seller",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = post.productName,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "${post.currencyCode} ${String.format("%,.2f", post.priceAmount)}",
                color = Color(0xFFFF6B81),
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = "Product Location",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = post.productLocation,
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (post.description.isNotBlank()) {
                Text(
                    text = post.description,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))

            if (post.sellerApproved) {
                Button(
                    onClick = onBuyWhatsApp,
                    colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Buy on WhatsApp", color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else {
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "Official WhatsApp Checkout: Pending Seller Approval",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaPlaceholderSurface(url: String, label: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF23262F), Color(0xFF12141A))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(
                imageVector = Icons.Filled.PhotoLibrary,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(label, color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.SemiBold)
            if (url.isNotBlank()) {
                Text(
                    text = url,
                    color = Color.White.copy(alpha = 0.45f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
