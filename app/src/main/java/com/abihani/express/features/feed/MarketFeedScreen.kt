package com.abihani.express.features.feed

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.abihani.express.core.model.MarketplacePost
import com.abihani.express.features.whatsapp.WhatsAppHelper
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarketFeedScreen(
    posts: List<MarketplacePost>,
    onToggleLike: (MarketplacePost) -> Unit,
    onOrderWhatsApp: (MarketplacePost) -> Unit
) {
    if (posts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Text("No active products in feed yet.", color = Color.White)
        }
        return
    }

    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { posts.size })

    VerticalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        val post = posts[page]
        val isCurrent = pagerState.currentPage == page
        val ngn = NumberFormat.getCurrencyInstance(Locale("en", "NG")).format(post.priceNgn)

        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            if (post.mediaType.equals("video", true)) {
                VideoPlayerSurface(videoUrl = post.mediaUrl, isActivePage = isCurrent)
            } else {
                AsyncImage(
                    model = post.mediaUrl,
                    contentDescription = post.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(0.82f)
                    .padding(start = 16.dp, bottom = 28.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "@${post.sellerName}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    if (post.isSellerVerified) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = "Verified Seller",
                            tint = Color(0xFF00D4AA),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(post.title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(ngn, color = Color(0xFF00D4AA), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (post.description.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(post.description, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall, maxLines = 3)
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                IconButton(onClick = { onToggleLike(post) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (post.likedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (post.likedByMe) Color(0xFFFF4D6D) else Color.White
                        )
                        Text("${post.likesCount}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }

                FloatingActionButton(
                    onClick = {
                        onOrderWhatsApp(post)
                        WhatsAppHelper.openOrderChat(context, post)
                    },
                    containerColor = Color(0xFF25D366),
                    contentColor = Color.White
                ) {
                    Icon(imageVector = Icons.Filled.Chat, contentDescription = "Order on WhatsApp")
                }
            }
        }
    }
}
