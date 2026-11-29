package com.abihani.express.features.activity

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.NotificationItem

@Composable
fun ActivityNotificationsScreen(
    isSignedIn: Boolean,
    items: List<NotificationItem>,
    onRefresh: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Activity & Notifications", style = MaterialTheme.typography.titleLarge)
            if (isSignedIn) {
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (!isSignedIn) {
            Text("Sign in from Profile to receive seller approval, order, and push notifications.")
            return
        }
        if (items.isEmpty()) {
            Text("No notifications yet.")
            return
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { n ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(n.title, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(n.body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
