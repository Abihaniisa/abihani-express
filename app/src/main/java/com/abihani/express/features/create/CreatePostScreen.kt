package com.abihani.express.features.create

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.abihani.express.core.ui.AbihaniRed

@Composable
fun CreatePostScreen(
    isAuthenticated: Boolean,
    isPublishing: Boolean,
    uploadProgress: Float,
    statusMessage: String?,
    onRequireAuth: () -> Unit,
    onPublishPost: (
        mediaType: String,
        selectedUris: List<Uri>,
        productName: String,
        description: String,
        priceAmount: Double,
        currencyCode: String,
        productLocation: String,
        category: String
    ) -> Unit
) {
    var mediaType by remember { mutableStateOf("photo") }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var productName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("NGN") }
    var productLocation by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        selectedUris = uris.take(AppConfig.MAX_PHOTOS_PER_POST)
    }

    val singleVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedUris = if (uri != null) listOf(uri) else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Create Listing",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Every registered account can publish posts. Up to 5 photos or 1 video per listing.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = mediaType == "photo",
                onClick = {
                    mediaType = "photo"
                    selectedUris = selectedUris.take(AppConfig.MAX_PHOTOS_PER_POST)
                },
                label = { Text("Photos (Max 5)") }
            )
            FilterChip(
                selected = mediaType == "video",
                onClick = {
                    mediaType = "video"
                    selectedUris = selectedUris.take(AppConfig.MAX_VIDEOS_PER_POST)
                },
                label = { Text("Video (Max 1)") }
            )
        }

        OutlinedButton(
            onClick = {
                if (!isAuthenticated) {
                    onRequireAuth()
                } else if (mediaType == "photo") {
                    multiPhotoPicker.launch("image/*")
                } else {
                    singleVideoPicker.launch("video/*")
                }
            },
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                if (selectedUris.isEmpty()) {
                    if (mediaType == "photo") "Select Up to 5 Photos" else "Select 1 Video"
                } else {
                    "Selected ${selectedUris.size} ${if (mediaType == "photo") "photo(s)" else "video"} (Tap to change)"
                }
            )
        }

        OutlinedTextField(
            value = productName,
            onValueChange = { productName = it },
            label = { Text("Product Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("Price *") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = currency,
                onValueChange = { currency = it },
                label = { Text("Currency") },
                singleLine = true,
                modifier = Modifier.width(110.dp)
            )
        }

        OutlinedTextField(
            value = productLocation,
            onValueChange = { productLocation = it },
            label = { Text("Actual Product Location *") },
            placeholder = { Text("e.g., Wuse II, Abuja or Ikeja, Lagos") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = category,
            onValueChange = { category = it },
            label = { Text("Category") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Product Description") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        if (isPublishing) {
            LinearProgressIndicator(
                progress = { uploadProgress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = AbihaniRed
            )
            Text(
                text = "Publishing listing... ${(uploadProgress * 100).toInt()}%",
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (validationError != null) {
            Text(validationError!!, color = AbihaniRed, style = MaterialTheme.typography.bodySmall)
        }

        if (statusMessage != null) {
            Text(statusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                if (!isAuthenticated) {
                    onRequireAuth()
                    return@Button
                }
                val price = priceText.toDoubleOrNull()
                if (productName.isBlank() || price == null || price < 0.0 || productLocation.isBlank()) {
                    validationError = "Please provide product name, valid non-negative price, and product location."
                    return@Button
                }
                validationError = null
                onPublishPost(
                    mediaType,
                    selectedUris,
                    productName,
                    description,
                    price,
                    currency,
                    productLocation,
                    category
                )
            },
            enabled = !isPublishing,
            colors = ButtonDefaults.buttonColors(containerColor = AbihaniRed),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Publish Listing", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
