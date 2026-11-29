package com.abihani.express.features.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.SellerApplicationItem

@Composable
fun AdminDashboardScreen(
    applications: List<SellerApplicationItem>,
    isBusy: Boolean,
    onReview: (applicationId: String, decision: String) -> Unit,
    onRefresh: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Admin Seller Approvals", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onRefresh) { Text("Refresh") }
        }
        Spacer(Modifier.height(8.dp))

        if (applications.isEmpty()) {
            Text("No pending seller applications.")
            return
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(applications, key = { it.id }) { app ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(app.businessName, fontWeight = FontWeight.Bold)
                        Text("Applicant: ${app.applicantEmail}")
                        Text("WhatsApp: ${app.whatsappNumber} • Category: ${app.category}")
                        if (app.bio.isNotBlank()) Text(app.bio, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            Button(enabled = !isBusy, onClick = { onReview(app.id, "approved") }) {
                                Text("Approve")
                            }
                            OutlinedButton(enabled = !isBusy, onClick = { onReview(app.id, "rejected") }) {
                                Text("Reject")
                            }
                        }
                    }
                }
            }
        }
    }
}
