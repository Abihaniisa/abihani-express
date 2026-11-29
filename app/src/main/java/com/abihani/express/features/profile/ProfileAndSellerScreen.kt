package com.abihani.express.features.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.ProductPost
import com.abihani.express.core.model.SellerApplication
import com.abihani.express.core.model.UserProfile
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun ProfileAndSellerScreen(
    currentUser: UserProfile?,
    myApplication: SellerApplication?,
    userPosts: List<ProductPost>,
    statusMessage: String?,
    onOpenAuth: () -> Unit,
    onSignOut: () -> Unit,
    onSaveProfile: (fullName: String, username: String, bio: String, profileLocation: String, whatsappNumber: String) -> Unit,
    onApplySeller: (businessName: String, whatsappNumber: String, productLocation: String, categoryFocus: String, pitchNotes: String) -> Unit,
    onOpenAdminDashboard: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Profile & Seller Hub",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        if (currentUser == null) {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Browsing as Guest",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "You can explore the marketplace freely. Create an account or sign in to like, comment, follow, publish listings, or apply as a seller.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = onOpenAuth,
                        colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                    ) {
                        Text("Sign In / Create Account", color = Color.White)
                    }
                }
            }
            return
        }

        val isAdmin = AppConfig.isFounderAdmin(currentUser.email, currentUser.isAdmin)

        Card(shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(currentUser.displayName(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(currentUser.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isAdmin) {
                    Surface(color = AbihaniRed, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "FOUNDER & ADMINISTRATOR",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = "Followers: ${currentUser.followersCount} · Following: ${currentUser.followingCount} · Listings: ${userPosts.size}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = if (currentUser.isSellerApproved)
                        "Seller Status: Approved (Official Buy on WhatsApp Enabled)"
                    else
                        "Seller Status: Standard Publisher (Can publish posts; apply for official WhatsApp checkout)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isAdmin) {
            Button(
                onClick = onOpenAdminDashboard,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open Founder & Admin Dashboard")
            }
        }

        var fullName by remember(currentUser.id) { mutableStateOf(currentUser.fullName) }
        var username by remember(currentUser.id) { mutableStateOf(currentUser.username ?: "") }
        var bio by remember(currentUser.id) { mutableStateOf(currentUser.bio) }
        var profileLocation by remember(currentUser.id) { mutableStateOf(currentUser.profileLocation) }
        var whatsapp by remember(currentUser.id) { mutableStateOf(currentUser.whatsappNumber) }

        Card(shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Account & Profile Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = profileLocation, onValueChange = { profileLocation = it }, label = { Text("Profile Location (City / State)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number (with country code)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { onSaveProfile(fullName, username, bio, profileLocation, whatsapp) },
                    colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                ) {
                    Text("Save Profile", color = Color.White)
                }
            }
        }

        var bizName by remember { mutableStateOf(myApplication?.businessName ?: "") }
        var bizWhatsapp by remember { mutableStateOf(myApplication?.whatsappNumber ?: currentUser.whatsappNumber) }
        var bizLocation by remember { mutableStateOf(myApplication?.productLocation ?: currentUser.profileLocation) }
        var bizCategory by remember { mutableStateOf(myApplication?.categoryFocus ?: "General") }
        var bizNotes by remember { mutableStateOf(myApplication?.pitchNotes ?: "") }

        Card(shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Seller Approval Application", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (myApplication != null) {
                    Text(
                        text = "Latest Application Status: ${myApplication.status.uppercase()}",
                        fontWeight = FontWeight.SemiBold,
                        color = AbihaniRed
                    )
                    if (!myApplication.reviewerNotes.isNullOrBlank()) {
                        Text("Reviewer Note: ${myApplication.reviewerNotes}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text("Business / Store Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizWhatsapp, onValueChange = { bizWhatsapp = it }, label = { Text("Seller WhatsApp Contact *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizLocation, onValueChange = { bizLocation = it }, label = { Text("Primary Product Location *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizCategory, onValueChange = { bizCategory = it }, label = { Text("Category Focus") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bizNotes, onValueChange = { bizNotes = it }, label = { Text("What do you sell?") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (bizName.isNotBlank() && bizWhatsapp.isNotBlank() && bizLocation.isNotBlank()) {
                            onApplySeller(bizName, bizWhatsapp, bizLocation, bizCategory, bizNotes)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed)
                ) {
                    Text(if (myApplication == null) "Submit Seller Application" else "Update Application", color = Color.White)
                }
            }
        }

        if (statusMessage != null) {
            Text(statusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        }

        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
            Text("Sign Out")
        }
    }
}
