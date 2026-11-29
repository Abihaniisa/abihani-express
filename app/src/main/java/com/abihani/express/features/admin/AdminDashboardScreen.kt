package com.abihani.express.features.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.ProductPost
import com.abihani.express.core.model.SellerApplication
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun AdminDashboardScreen(
    applications: List<SellerApplication>,
    posts: List<ProductPost>,
    onReviewApplication: (SellerApplication, decision: String, notes: String) -> Unit,
    onToggleHidePost: (ProductPost) -> Unit,
    onSuspendUser: (userId: String, suspend: Boolean) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Founder & Admin Console",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onBack) { Text("Close") }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(
                    text = "Seller Applications (${applications.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(applications, key = { it.id }) { appItem ->
                var notes by remember(appItem.id) { mutableStateOf(appItem.reviewerNotes ?: "") }
                Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(appItem.businessName, fontWeight = FontWeight.Bold)
                        Text("WhatsApp: ${appItem.whatsappNumber} · Location: ${appItem.productLocation}", style = MaterialTheme.typography.bodySmall)
                        Text("Status: ${appItem.status.uppercase()}", color = AbihaniRed, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Reviewer Notes") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onReviewApplication(appItem, "approved", notes) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text("Approve", color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { onReviewApplication(appItem, "rejected", notes) }
                            ) {
                                Text("Reject")
                            }
                            TextButton(
                                onClick = { onSuspendUser(appItem.userId, true) }
                            ) {
                                Text("Suspend User", color = AbihaniRed)
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Listing Moderation (${posts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(posts, key = { "mod_${it.id}" }) { post ->
                Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(post.productName, fontWeight = FontWeight.SemiBold)
                            Text("${post.sellerName} · ${post.productLocation}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onToggleHidePost(post) }) {
                            Text(if (post.isHidden) "Unhide" else "Hide", color = AbihaniRed)
                        }
                    }
                }
            }
        }
    }
}
