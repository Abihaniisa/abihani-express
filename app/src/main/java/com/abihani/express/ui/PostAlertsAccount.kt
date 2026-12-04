package com.abihani.express.ui

import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import android.app.DownloadManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.painterResource
import com.abihaniisa.abihaniexpress.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.abihani.express.data.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.rememberModalBottomSheetState

@Composable
fun CreatePostTab(
    session: UserSession?,
    profile: UserProfile?,
    isBusy: Boolean,
    onGoAccount: () -> Unit,
    onPublish: (
        title: String,
        description: String,
        priceNgn: Double?,
        category: String,
        mediaUri: Uri,
        mimeType: String,
        extension: String,
        mediaType: String,
        whatsappNumber: String?
    ) -> Unit
) {
    val context = LocalContext.current
    if (session == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Sign in to post photos or videos on Abihani Express.", color = TextSecondary)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onGoAccount) { Text("Sign In / Create Account") }
        }
        return
    }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var whatsapp by remember(profile?.whatsappNumber) { mutableStateOf(profile?.whatsappNumber.orEmpty()) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedMime by remember { mutableStateOf("image/jpeg") }
    var pickedExt by remember { mutableStateOf("jpg") }
    var mediaType by remember { mutableStateOf("image") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pickedUri = uri
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            pickedMime = mime
            mediaType = if (mime.startsWith("video")) "video" else "image"
            pickedExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?: if (mediaType == "video") "mp4" else "jpg"
        }
    }

    val hasBadge = profile?.hasSellerBadge == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Create Post", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        // Live media preview stage while composing
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ElevatedCard)
                .border(BorderStroke(1.5.dp, ChromeBorder), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            val uri = pickedUri
            if (uri == null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        "Live Media Preview",
                        color = BoneLight,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Pick a photo or video below to preview it before posting.",
                        color = BoneMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else if (mediaType == "video") {
                val exoPlayer = remember(uri) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(uri))
                        repeatMode = Player.REPEAT_MODE_ONE
                        playWhenReady = true
                        prepare()
                    }
                }
                DisposableEffect(exoPlayer) {
                    onDispose { exoPlayer.release() }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AsyncImage(
                    model = uri,
                    contentDescription = "Post preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        OutlinedButton(
            onClick = { picker.launch("*/*") },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (pickedUri == null) "Select Photo or Video"
                else "Selected (${mediaType.uppercase()}): ${pickedUri?.lastPathSegment ?: "Media ready"}"
            )
        }

        OutlinedTextField(
            value = priceText,
            onValueChange = { raw ->
                priceText = raw.filter { it.isDigit() || it == '.' }
                title = if (priceText.isBlank()) "" else "₦$priceText"
            },
            label = { Text("Price (₦) — Optional") },
            placeholder = { Text("Leave blank for social reel or chat to negotiate") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Caption") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = category,
            onValueChange = { category = it },
            label = { Text("Category") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (hasBadge) {
            Surface(
                color = EmeraldTrust.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SellerBadgeChip()
                        Spacer(Modifier.width(8.dp))
                        Text("Buy on WhatsApp Enabled", fontWeight = FontWeight.Bold, color = EmeraldTrust)
                    }
                    OutlinedTextField(
                        value = whatsapp,
                        onValueChange = { whatsapp = it },
                        label = { Text("WhatsApp Number (e.g. 2348012345678)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = whatsapp,
                onValueChange = { whatsapp = it },
                label = { Text("WhatsApp Number (Optional — for chat/negotiation)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Anyone can post socially or add WhatsApp to negotiate. Request a Seller Badge on Account for verified seller status.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Button(
            enabled = !isBusy && pickedUri != null,
            onClick = {
                val uri = pickedUri ?: return@Button
                val parsedPrice = priceText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
                val cleanTitle = title.trim().ifBlank {
                    parsedPrice?.let { "₦${it.toLong()}" }
                        ?: description.trim().lineSequence().firstOrNull()?.take(48)?.ifBlank { "Abihani Reel" }
                        ?: "Abihani Reel"
                }
                onPublish(
                    cleanTitle,
                    description,
                    parsedPrice,
                    category,
                    uri,
                    pickedMime,
                    pickedExt,
                    mediaType,
                    whatsapp.trim().ifBlank { null }
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isBusy) "Publishing..." else "Publish Post")
        }
    }
}

@Composable
fun AlertsTab(
    session: UserSession?,
    notifications: List<NotificationItem>,
    onMarkRead: (NotificationItem) -> Unit,
    onNotificationTap: (NotificationItem) -> Unit = {}
) {
    if (session == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Sign in on Profile to see your activities and updates.", color = TextSecondary)
        }
        return
    }
    if (notifications.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No notifications yet.", color = TextSecondary)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(notifications) { item ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (item.isRead) CharcoalSurface else ElevatedCard
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (!item.isRead) onMarkRead(item)
                        onNotificationTap(item)
                    }
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.title, fontWeight = FontWeight.Bold)
                        if (!item.isRead) {
                            Text("NEW", color = CoralPulse, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(item.body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AccountTab(
    session: UserSession?,
    profile: UserProfile?,
    myPosts: List<PostItem>,
    isBusy: Boolean,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit,
    onVerifySignUpOtp: (email: String, otp: String) -> Unit,
    onResetPassword: (String) -> Unit,
    onSignOut: () -> Unit,
    onSendDeleteOtp: () -> Unit,
    onDeleteAccountWithOtp: (otp: String) -> Unit,
    onSaveProfile: (displayName: String, username: String, bio: String, whatsapp: String, avatarUri: Uri?) -> Unit,
    onApplySellerBadge: (businessName: String, whatsapp: String, category: String, bio: String) -> Unit,
    canAccessAdmin: Boolean = false,
    pendingApplicationsCount: Int = 0,
    onOpenAdminConsole: () -> Unit = {},
    onDeletePost: (PostItem) -> Unit = {},
    onToggleLikePost: (PostItem) -> Unit = {},
    onOpenCommentsPost: (PostItem) -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var pendingDeletePost by remember { mutableStateOf<PostItem?>(null) }
    var selectedViewerIndex by remember { mutableStateOf<Int?>(null) }
    var captionExpanded by remember { mutableStateOf(false) }


    if (session == null) {
        var isRegister by remember { mutableStateOf(false) }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        var displayName by remember { mutableStateOf("") }
        var pendingOtpEmail by remember { mutableStateOf<String?>(null) }
        var otpCode by remember { mutableStateOf("") }

        var showForgotOtpCard by remember { mutableStateOf(false) }
        var resetOtpSent by remember { mutableStateOf(false) }
        var passwordMismatchError by remember { mutableStateOf<String?>(null) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_logo_red_on_white),
                    contentDescription = "Abihani Express",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                )
                Column {
                    Text(
                        text = if (isRegister) "Create Your Account" else "Welcome Back",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = BoneLight
                    )
                    Text(
                        text = if (isRegister) {
                            "Activate with a 6-digit OTP code sent to your email."
                        } else {
                            "Sign in with your email and password."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            if (isRegister) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    passwordMismatchError = null
                },
                label = { Text("Email Address") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    passwordMismatchError = null
                },
                label = { Text("Password (min 6 chars)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            if (isRegister) {
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        passwordMismatchError = null
                    },
                    label = { Text("Confirm Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (passwordMismatchError != null) {
                Text(
                    text = passwordMismatchError.orEmpty(),
                    color = CoralPulse,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                enabled = !isBusy && email.isNotBlank() && password.length >= 6 &&
                    (!isRegister || confirmPassword.isNotBlank()),
                onClick = {
                    if (isRegister) {
                        if (password != confirmPassword) {
                            passwordMismatchError = "Passwords do not match."
                            return@Button
                        }
                        pendingOtpEmail = email.trim()
                        onSignUp(email.trim(), password, displayName.trim())
                    } else {
                        onSignIn(email.trim(), password)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isBusy) "Please wait..." else if (isRegister) "Create Account & Send 6-Digit OTP" else "Sign In",
                    fontWeight = FontWeight.Bold
                )
            }

            if (isRegister || pendingOtpEmail != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                    border = BorderStroke(1.dp, ChromeBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Activate Account with 6-Digit OTP",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            color = BoneLight
                        )
                        Text(
                            text = "Enter the 6-digit OTP code sent to ${(pendingOtpEmail ?: email).ifBlank { "your email" }}. After activation, sign in anytime with your email and password.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
                            label = { Text("6-Digit OTP Code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = !isBusy && (pendingOtpEmail ?: email).isNotBlank() && otpCode.length == 6,
                            onClick = { onVerifySignUpOtp((pendingOtpEmail ?: email).trim(), otpCode) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Verify 6-Digit OTP", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (!isRegister && showForgotOtpCard) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                    border = BorderStroke(1.dp, ChromeBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Forgot Password — 6-Digit OTP",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            color = BoneLight
                        )
                        Text(
                            text = "Receive a 6-digit recovery OTP code by email to verify and recover access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Button(
                            enabled = !isBusy && email.isNotBlank(),
                            onClick = {
                                resetOtpSent = true
                                onResetPassword(email.trim())
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (resetOtpSent) "Resend 6-Digit Recovery OTP" else "Send 6-Digit Recovery OTP",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (resetOtpSent) {
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
                                label = { Text("Enter 6-Digit Recovery OTP") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                enabled = !isBusy && email.isNotBlank() && otpCode.length == 6,
                                onClick = { onVerifySignUpOtp(email.trim(), otpCode) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Verify Recovery Code")
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = {
                        isRegister = !isRegister
                        passwordMismatchError = null
                        showForgotOtpCard = false
                    }
                ) {
                    Text(if (isRegister) "Already have an account? Sign In" else "New here? Sign Up")
                }
                if (!isRegister) {
                    TextButton(
                        onClick = { showForgotOtpCard = !showForgotOtpCard }
                    ) {
                        Text("Forgot Password?")
                    }
                }
            }
        }
        return
    }

    val p = profile
    var editMode by remember { mutableStateOf(false) }
    var editName by remember(p?.displayName) { mutableStateOf(p?.displayName.orEmpty()) }
    var editHandle by remember(p?.username) { mutableStateOf(p?.username.orEmpty()) }
    var editBio by remember(p?.bio) { mutableStateOf(p?.bio.orEmpty()) }
    var editWa by remember(p?.whatsappNumber) { mutableStateOf(p?.whatsappNumber.orEmpty()) }
    var newAvatarUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) newAvatarUri = uri
    }

    var showSellerForm by remember { mutableStateOf(false) }
    var bizName by remember { mutableStateOf("") }
    var sellerWa by remember(p?.whatsappNumber) { mutableStateOf(p?.whatsappNumber.orEmpty()) }
    var sellerCat by remember { mutableStateOf("General") }
    var sellerBio by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
            border = BorderStroke(1.dp, ChromeBorder)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UserAvatar(
                        avatarUrl = p?.avatarUrl,
                        displayName = p?.displayName ?: session.email,
                        size = 62.dp
                    )
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = p?.displayName ?: session.email.substringBefore("@"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (p?.hasSellerBadge == true) {
                                Spacer(Modifier.width(6.dp))
                                SellerBadgeChip()
                            }
                        }
                        Text(p?.handle ?: "@user", color = BrandGold, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${p?.followersCount ?: 0} Followers • ${p?.followingCount ?: 0} Following • ${myPosts.size} Posts",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    IconButton(onClick = {
                        val userId = p?.id
                        val body = if (userId.isNullOrBlank()) {
                            "Check out this profile on Abihani Express!\n\n${com.abihani.express.core.AppConfig.SITE_BASE_URL}"
                        } else {
                            com.abihani.express.core.ShareText.profile(
                                userId = userId,
                                displayName = p?.displayName,
                                handle = p?.handle
                            )
                        }
                        shareTextExternally(context, "Abihani Express Profile", body)
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share Profile")
                    }
                }

                if (!p?.bio.isNullOrBlank()) {
                    Text(p?.bio.orEmpty(), style = MaterialTheme.typography.bodySmall)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editMode = !editMode }) {
                        Text(if (editMode) "Cancel Edit" else "Edit Profile")
                    }
                    TextButton(onClick = onSignOut) {
                        Text("Sign Out", color = CoralPulse)
                    }
                }
            }
        }

        if (canAccessAdmin) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedCard),
                border = BorderStroke(1.dp, BrandGold.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Admin Console",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = BrandGold
                        )
                        Text(
                            text = if (pendingApplicationsCount > 0) {
                                "$pendingApplicationsCount pending seller application${if (pendingApplicationsCount == 1) "" else "s"}"
                            } else {
                                "Review seller badge applications & moderation"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = onOpenAdminConsole,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandGold,
                            contentColor = ObsidianGround
                        )
                    ) {
                        Text("Open", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (editMode) {
            Card(colors = CardDefaults.cardColors(containerColor = ElevatedCard)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            UserAvatar(
                                avatarUrl = newAvatarUri?.toString() ?: p?.avatarUrl,
                                displayName = editName.ifBlank { p?.displayName ?: session.email },
                                size = 54.dp
                            )
                            OutlinedButton(onClick = { avatarPicker.launch("image/*") }) {
                                Text(if (newAvatarUri == null) "Choose Display Picture" else "Change Photo")
                            }
                        }
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editHandle, onValueChange = { editHandle = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editBio, onValueChange = { editBio = it }, label = { Text("Bio") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editWa, onValueChange = { editWa = it }, label = { Text("WhatsApp Number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    Button(
                        enabled = !isBusy && editName.isNotBlank(),
                        onClick = {
                            onSaveProfile(editName, editHandle, editBio, editWa, newAvatarUri)
                            editMode = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Profile")
                    }
                }
            }
        }

        // Seller Badge Request (for accounts that do not yet have the Seller Badge)
        if (p?.hasSellerBadge != true) {
            Card(
            colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
            border = BorderStroke(1.dp, ChromeBorder)
        ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Get the Seller Badge", fontWeight = FontWeight.Bold)
                    Text(
                        "Want the 'Buy on WhatsApp' button active on your posts? Apply for a Seller Badge.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (!showSellerForm) {
                        Button(
                            onClick = { showSellerForm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldTrust, contentColor = ObsidianGround)
                        ) {
                            Text("Request Seller Badge", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text("Brand / Store Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sellerWa, onValueChange = { sellerWa = it }, label = { Text("WhatsApp Number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sellerCat, onValueChange = { sellerCat = it }, label = { Text("Main Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sellerBio, onValueChange = { sellerBio = it }, label = { Text("What do you sell?") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        Button(
                            enabled = !isBusy && bizName.isNotBlank() && sellerWa.isNotBlank(),
                            onClick = {
                                onApplySellerBadge(bizName, sellerWa, sellerCat, sellerBio)
                                showSellerForm = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Submit Request")
                        }
                    }
                }
            }
        }

        var showDeleteSection by remember { mutableStateOf(false) }
            var deleteOtp by remember { mutableStateOf("") }

            Card(
            colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
            border = BorderStroke(1.dp, ChromeBorder)
        ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Account Security", fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showDeleteSection = !showDeleteSection }) {
                            Text(if (showDeleteSection) "Hide" else "Delete Account", color = CoralPulse)
                        }
                    }
                    if (showDeleteSection) {
                        Text(
                            "Request a 6-digit verification code to permanently delete your account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedButton(enabled = !isBusy, onClick = onSendDeleteOtp, modifier = Modifier.fillMaxWidth()) {
                            Text("Send 6-Digit Deletion Code")
                        }
                        OutlinedTextField(
                            value = deleteOtp,
                            onValueChange = { deleteOtp = it.filter(Char::isDigit).take(6) },
                            label = { Text("Enter 6-Digit Code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = !isBusy && deleteOtp.length == 6,
                            colors = ButtonDefaults.buttonColors(containerColor = CoralPulse, contentColor = BoneLight),
                            onClick = { onDeleteAccountWithOtp(deleteOtp) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Confirm Account Deletion", fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // TikTok-style 3-column grid of user's own posts
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Posts (${myPosts.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (myPosts.isNotEmpty()) {
                Text(
                    text = "Tap to watch & scroll",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        if (myPosts.isEmpty()) {
            Text("You haven't posted anything yet.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        } else {
            val rows = myPosts.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEachIndexed { rowIdx, rowPosts ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowPosts.forEachIndexed { colIdx, post ->
                            val flatIndex = rowIdx * 3 + colIdx
                            val captionText = post.description.ifBlank { post.title.ifBlank { "Untitled video" } }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                                border = BorderStroke(1.dp, ChromeBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable {
                                        captionExpanded = false
                                        selectedViewerIndex = flatIndex
                                    }
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(145.dp)
                                            .background(ObsidianGround)
                                    ) {
                                        if (post.mediaUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = post.mediaUrl,
                                                contentDescription = captionText,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        if (post.mediaType == "video") {
                                            Surface(
                                                color = ObsidianGround.copy(alpha = 0.7f),
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier
                                                    .align(Alignment.Center)
                                                    .size(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Filled.PlayArrow,
                                                        contentDescription = "Play",
                                                        tint = BoneLight,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(
                                            enabled = !isBusy,
                                            onClick = { pendingDeletePost = post },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(30.dp)
                                                .padding(2.dp)
                                                .background(ObsidianGround.copy(alpha = 0.72f), CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Delete,
                                                contentDescription = "Delete post",
                                                tint = CoralPulse,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = "${post.viewsCount} views",
                                            color = BoneLight,
                                            fontSize = 10.sp,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .background(ObsidianGround.copy(alpha = 0.72f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.padding(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = captionText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BoneLight,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${post.likesCount} likes • ${post.commentsCount} comments",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        repeat(3 - rowPosts.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        val viewerStart = selectedViewerIndex
        if (viewerStart != null && myPosts.isNotEmpty()) {
            val safeStart = viewerStart.coerceIn(0, myPosts.lastIndex)
            val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { myPosts.size })
            val currentPost = myPosts.getOrElse(pagerState.currentPage) { myPosts[safeStart] }
            val currentCaption = currentPost.description.ifBlank { currentPost.title.ifBlank { "Untitled video" } }

            BackHandler(enabled = true) { selectedViewerIndex = null }

            Dialog(
                onDismissRequest = { selectedViewerIndex = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
            Surface(
                color = ObsidianGround,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIdx ->
                        val item = myPosts[pageIdx]
                        val isCurrent = pagerState.currentPage == pageIdx
                        if (item.mediaType == "video" && item.mediaUrl.isNotBlank()) {
                            val exoPlayer = remember(item.id, item.mediaUrl) {
                                runCatching {
                                    ExoPlayer.Builder(context).build().apply {
                                        setMediaItem(MediaItem.fromUri(item.mediaUrl))
                                        repeatMode = Player.REPEAT_MODE_ONE
                                    }
                                }.getOrNull()
                            }
                            LaunchedEffect(isCurrent, exoPlayer) {
                                if (exoPlayer != null) {
                                    runCatching {
                                        if (isCurrent) {
                                            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                                                exoPlayer.prepare()
                                            }
                                            exoPlayer.playWhenReady = true
                                        } else {
                                            exoPlayer.playWhenReady = false
                                        }
                                    }
                                }
                            }
                            DisposableEffect(exoPlayer) {
                                onDispose {
                                    if (exoPlayer != null) {
                                        runCatching {
                                            exoPlayer.playWhenReady = false
                                            exoPlayer.release()
                                        }
                                    }
                                }
                            }
                            if (exoPlayer != null) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            player = exoPlayer
                                            useController = true
                                        }
                                    },
                                    update = { view -> view.player = exoPlayer },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                AsyncImage(
                                    model = item.mediaUrl,
                                    contentDescription = item.description.ifBlank { item.title },
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            AsyncImage(
                                model = item.mediaUrl,
                                contentDescription = item.description.ifBlank { item.title },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Top bar: close & video position
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(ObsidianGround.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedViewerIndex = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close viewer", tint = BoneLight)
                        }
                        Text(
                            text = "My Video ${pagerState.currentPage + 1} / ${myPosts.size}",
                            color = BoneLight,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        IconButton(
                            enabled = !isBusy,
                            onClick = { pendingDeletePost = currentPost }
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete video", tint = CoralPulse)
                        }
                    }

                    // Right action rail: Like, Comment, Share, Download (same as any user)
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { onToggleLikePost(currentPost) },
                                modifier = Modifier
                                    .background(CharcoalSurface.copy(alpha = 0.85f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = "Like",
                                    tint = if (currentPost.isLikedByMe) CoralPulse else BoneLight
                                )
                            }
                            Text("${currentPost.likesCount}", color = BoneLight, style = MaterialTheme.typography.labelSmall)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = { onOpenCommentsPost(currentPost) },
                                modifier = Modifier
                                    .background(CharcoalSurface.copy(alpha = 0.85f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ChatBubbleOutline,
                                    contentDescription = "Comments",
                                    tint = BoneLight
                                )
                            }
                            Text("${currentPost.commentsCount}", color = BoneLight, style = MaterialTheme.typography.labelSmall)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = {
                                    val shareBody = com.abihani.express.core.ShareText.post(currentPost)
                                    shareTextExternally(context, currentPost.title.ifBlank { "Abihani Express" }, shareBody)
                                },
                                modifier = Modifier
                                    .background(CharcoalSurface.copy(alpha = 0.85f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share",
                                    tint = BoneLight
                                )
                            }
                            Text("Share", color = BoneLight, style = MaterialTheme.typography.labelSmall)
                        }

                        if (currentPost.mediaUrl.isNotBlank()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            val dm = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager
                                            val ext = if (currentPost.mediaType == "video") "mp4" else "jpg"
                                            val req = DownloadManager.Request(Uri.parse(currentPost.mediaUrl))
                                                .setTitle("Abihani_${currentPost.id.take(8)}.$ext")
                                                .setDescription(currentCaption.take(80))
                                                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                                .setDestinationInExternalPublicDir(
                                                    android.os.Environment.DIRECTORY_DOWNLOADS,
                                                    "Abihani_${currentPost.id.take(8)}.$ext"
                                                )
                                            dm.enqueue(req)
                                            onShowMessage("Downloading to Downloads...")
                                        }.onFailure {
                                            onShowMessage(it.message ?: "Could not start download")
                                        }
                                    },
                                    modifier = Modifier
                                        .background(CharcoalSurface.copy(alpha = 0.85f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = "Download",
                                        tint = BoneLight
                                    )
                                }
                                Text("Save", color = BoneLight, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    // Bottom caption with expand/collapse toggle
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(ObsidianGround.copy(alpha = 0.78f))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = p?.handle ?: "@user",
                            color = BrandGold,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { captionExpanded = !captionExpanded },
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = currentCaption,
                                color = BoneLight,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = if (captionExpanded) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (captionExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (captionExpanded) "Collapse caption" else "Expand caption",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }
            }
        }

        val postToDelete = pendingDeletePost
        if (postToDelete != null) {
            AlertDialog(
                onDismissRequest = { if (!isBusy) pendingDeletePost = null },
                containerColor = CharcoalSurface,
                title = {
                    Text("Delete post?", fontWeight = FontWeight.Bold, color = BoneLight)
                },
                text = {
                    Text(
                        "This permanently removes the post along with its likes, comments, and saves.",
                        color = TextSecondary
                    )
                },
                confirmButton = {
                    Button(
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = CoralPulse, contentColor = BoneLight),
                        onClick = {
                            val target = postToDelete
                            pendingDeletePost = null
                            if (selectedViewerIndex != null) {
                                selectedViewerIndex = null
                            }
                            onDeletePost(target)
                        }
                    ) {
                        Text("Delete", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isBusy,
                        onClick = { pendingDeletePost = null }
                    ) {
                        Text("Cancel", color = TextSecondary)
                    }
                }
            )
        }
    }
}

@Composable
@androidx.compose.material3.ExperimentalMaterial3Api
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun PublicProfileDialog(
    targetProfile: UserProfile,
    posts: List<PostItem>,
    isOwnProfile: Boolean,
    onDismiss: () -> Unit,
    onToggleFollow: () -> Unit = {},
    onSelectPost: (PostItem) -> Unit
) {
    val context = LocalContext.current
    androidx.activity.compose.BackHandler(enabled = true) { onDismiss() }
    var showNotifSheet by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = ObsidianGround) {
        Column(Modifier.fillMaxSize()) {

            // ---- Top bar ----
            Row(
                modifier = Modifier.fillMaxWidth()
                    .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = BoneLight)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    shareTextExternally(
                        context,
                        targetProfile.displayName,
                        com.abihani.express.core.ShareText.profile(
                            userId = targetProfile.id,
                            displayName = targetProfile.displayName,
                            handle = targetProfile.username
                        )
                    )
                }) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share", tint = BoneLight)
                }
            }

            // ---- Scrollable body ----
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
            ) {
                // Name + handle + avatar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = targetProfile.displayName,
                                color = BoneLight,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (targetProfile.isVerifiedSeller) {
                                Spacer(Modifier.width(6.dp))
                                SellerBadgeChip(compact = true)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "@${targetProfile.username}",
                            color = MutedSlate,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    UserAvatar(
                        avatarUrl = targetProfile.avatarUrl,
                        displayName = targetProfile.displayName,
                        size = 88.dp,
                        onClick = null
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Stats
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileStat(targetProfile.followingCount, "Following")
                    ProfileStat(targetProfile.followersCount, "Followers")
                    ProfileStat(posts.size, "Posts")
                }

                Spacer(Modifier.height(14.dp))

                // Action row
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isFollowing = targetProfile.isFollowedByMe
                    Surface(
                        onClick = if (isOwnProfile) ({ onDismiss() }) else onToggleFollow,
                        shape = RoundedCornerShape(50),
                        color = when {
                            isOwnProfile -> CharcoalSurface
                            isFollowing -> CharcoalSurface
                            else -> BrandRed
                        },
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = when {
                                    isOwnProfile -> "Edit profile"
                                    isFollowing -> "Following"
                                    else -> "Follow"
                                },
                                color = if (!isOwnProfile && !isFollowing) BoneLight else BoneLight,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                if (!targetProfile.bio.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = targetProfile.bio,
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = BoneLight,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Tab strip (single tab, honest)
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GridView,
                            contentDescription = null,
                            tint = BoneLight,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            tint = BoneLight,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.height(2.dp).width(48.dp)
                            .background(BoneLight, RoundedCornerShape(1.dp))
                            .align(Alignment.CenterHorizontally)
                    )
                }

                Spacer(Modifier.height(8.dp))

                // Grid
                if (posts.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text("No posts yet.", color = MutedSlate)
                    }
                } else {
                    val rows = (posts.size + 2) / 3
                    Column(Modifier.fillMaxWidth()) {
                        for (r in 0 until rows) {
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                for (c in 0 until 3) {
                                    val i = r * 3 + c
                                    if (i < posts.size) {
                                        val post = posts[i]
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(3f / 4f)
                                                .padding(1.dp)
                                                .background(CharcoalSurface)
                                                .clickable { onSelectPost(post) }
                                        ) {
                                            if (post.mediaType.equals("video", true)) {
                                                // Video: no AsyncImage on mp4 — dark tile with play icon
                                                Box(Modifier.fillMaxSize().background(ElevatedCard), contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = BoneMuted, modifier = Modifier.size(32.dp))
                                                }
                                            } else {
                                                val firstImg = post.mediaUrl.substringBefore(',').trim()
                                                if (firstImg.isNotBlank()) {
                                                    AsyncImage(
                                                        model = firstImg,
                                                        contentDescription = post.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Box(Modifier.fillMaxSize().background(ElevatedCard))
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PlayArrow,
                                                    contentDescription = null,
                                                    tint = BoneLight,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(Modifier.width(3.dp))
                                                Text(
                                                    formatCount(post.viewsCount),
                                                    color = BoneLight,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // ---- Notifications bottom sheet ----
    if (showNotifSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNotifSheet = false },
            containerColor = ElevatedCard,
            contentColor = BoneLight
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Notifications", color = BoneLight, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { showNotifSheet = false }) { Text("Cancel", color = MutedSlate) }
                }
                HorizontalDivider(color = ChromeBorder)
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UserAvatar(
                        avatarUrl = targetProfile.avatarUrl,
                        displayName = targetProfile.displayName,
                        size = 44.dp,
                        onClick = null
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(targetProfile.displayName, color = BoneLight, fontWeight = FontWeight.SemiBold)
                        Text("@${targetProfile.username}", color = MutedSlate, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Surface(
                    onClick = { showNotifSheet = false; onDismiss() },
                    shape = RoundedCornerShape(50),
                    color = BrandRed,
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (targetProfile.isFollowedByMe) "Following" else "Follow @${targetProfile.username}",
                            color = BoneLight,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStat(value: Int, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            formatCount(value),
            color = BoneLight,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.width(4.dp))
        Text(label, color = MutedSlate, style = MaterialTheme.typography.bodySmall)
    }
}

private fun formatCount(n: Int): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}


@Composable
fun AdminTab(
    applications: List<SellerApplicationItem>,
    isBusy: Boolean,
    onDecision: (applicationId: String, decision: String, note: String?) -> Unit
) {
    val pending = applications.filter { it.status.equals("pending", ignoreCase = true) }
    if (pending.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No pending Seller Badge requests.", color = TextSecondary)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(pending) { item ->
            var note by remember(item.id) { mutableStateOf("") }
            Card(
            colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
            border = BorderStroke(1.dp, ChromeBorder)
        ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.businessName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("WhatsApp: ${item.whatsappNumber} • ${item.category}", color = EmeraldTrust, style = MaterialTheme.typography.bodySmall)
                    if (item.bio.isNotBlank()) Text(item.bio, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Admin Note (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isBusy,
                            onClick = { onDecision(item.id, "approved", note) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldTrust, contentColor = ObsidianGround)
                        ) {
                            Text("Approve Badge", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { onDecision(item.id, "rejected", note) }
                        ) {
                            Text("Reject")
                        }
                    }
                }
            }
        }
    }
}