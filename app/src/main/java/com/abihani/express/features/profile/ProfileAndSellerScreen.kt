package com.abihani.express.features.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abihani.express.core.model.SellerApplicationItem
import com.abihani.express.core.model.UserProfile
import com.abihani.express.features.admin.AdminDashboardScreen
import com.abihani.express.features.auth.AuthScreen

@Composable
fun ProfileAndSellerScreen(
    profile: UserProfile?,
    isAuthLoading: Boolean,
    authMessage: String?,
    sellerMessage: String?,
    pendingApplications: List<SellerApplicationItem>,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit,
    onSignOut: () -> Unit,
    onApplySeller: (businessName: String, whatsapp: String, category: String, bio: String) -> Unit,
    onReviewApplication: (applicationId: String, decision: String) -> Unit,
    onRefreshAdmin: () -> Unit
) {
    if (profile == null) {
        AuthScreen(
            isLoading = isAuthLoading,
            message = authMessage,
            onSignIn = onSignIn,
            onSignUp = onSignUp
        )
        return
    }

    var businessName by remember { mutableStateOf("") }
    var whatsapp by remember { mutableStateOf(profile.whatsappNumber ?: "") }
    var category by remember { mutableStateOf("General") }
    var bio by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(profile.email, style = MaterialTheme.typography.bodyMedium)
                Text("Role: ${profile.role} • Verified Seller: ${if (profile.isVerifiedSeller) "Yes" else "No"}")
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onSignOut) { Text("Sign Out") }
            }
        }

        if (!profile.canPost) {
            Text("Apply to Become a Seller", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = businessName, onValueChange = { businessName = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Store Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("What do you sell?") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Button(
                enabled = businessName.isNotBlank() && whatsapp.isNotBlank(),
                onClick = { onApplySeller(businessName, whatsapp, category, bio) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Submit Seller Application")
            }
            if (!sellerMessage.isNullOrBlank()) {
                Text(sellerMessage, color = MaterialTheme.colorScheme.secondary)
            }
        }

        if (profile.isAdmin) {
            HorizontalDivider()
            Box(modifier = Modifier.height(420.dp)) {
                AdminDashboardScreen(
                    applications = pendingApplications,
                    isBusy = isAuthLoading,
                    onReview = onReviewApplication,
                    onRefresh = onRefreshAdmin
                )
            }
        }
    }
}
