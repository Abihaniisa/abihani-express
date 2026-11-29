package com.abihani.express.features.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.abihani.express.core.model.MarketplacePost
import java.text.NumberFormat
import java.util.Locale

@Composable
fun DiscoverScreen(
    posts: List<MarketplacePost>,
    query: String,
    selectedCategory: String,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onSelectPost: (MarketplacePost) -> Unit
) {
    val categories = listOf("All", "Fashion", "Electronics", "Beauty", "Home", "General")

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("Search products or sellers") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { onCategoryChange(cat) },
                    label = { Text(cat) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(posts, key = { it.id }) { post ->
                val ngn = NumberFormat.getCurrencyInstance(Locale("en", "NG")).format(post.priceNgn)
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelectPost(post) }) {
                    Row(modifier = Modifier.padding(10.dp)) {
                        AsyncImage(
                            model = post.mediaUrl,
                            contentDescription = post.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(post.title, fontWeight = FontWeight.Bold)
                            Text(ngn, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                            Text("${post.category} • @${post.sellerName}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
