package com.abihani.express.features.create

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun CreatePostScreen(
    canPost: Boolean,
    defaultWhatsApp: String,
    isSubmitting: Boolean,
    statusMessage: String?,
    onPublish: (
        title: String,
        description: String,
        priceNgn: Double,
        category: String,
        whatsappNumber: String,
        mediaBytes: ByteArray,
        extension: String,
        mimeType: String,
        mediaType: String
    ) -> Unit
) {
    if (!canPost) {
        Box(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Text("Only approved sellers or admins can publish listings. Submit a seller application from your Profile tab.")
        }
        return
    }

    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var whatsapp by remember { mutableStateOf(defaultWhatsApp) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedMime by remember { mutableStateOf("image/jpeg") }
    var pickedMediaType by remember { mutableStateOf("image") }
    var pickedExt by remember { mutableStateOf("jpg") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pickedUri = uri
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            pickedMime = mime
            if (mime.startsWith("video/")) {
                pickedMediaType = "video"
                pickedExt = "mp4"
            } else {
                pickedMediaType = "image"
                pickedExt = if (mime.contains("png")) "png" else "jpg"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Publish Product Listing", style = MaterialTheme.typography.titleLarge)

        Button(onClick = { picker.launch("*/*") }) {
            Text(if (pickedUri == null) "Select Photo or Video" else "Change Selected Media")
        }

        if (pickedUri != null) {
            Text("Selected ($pickedMediaType): ${pickedUri.toString().takeLast(36)}", style = MaterialTheme.typography.bodySmall)
        }

        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Product Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = priceText, onValueChange = { priceText = it }, label = { Text("Price (NGN)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number (e.g. 2348012345678)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())

        Button(
            enabled = !isSubmitting && title.isNotBlank() && pickedUri != null,
            onClick = {
                val uri = pickedUri ?: return@Button
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@Button
                val price = priceText.toDoubleOrNull() ?: 0.0
                onPublish(title, description, price, category, whatsapp, bytes, pickedExt, pickedMime, pickedMediaType)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isSubmitting) "Uploading & Publishing..." else "Publish to Feed")
        }

        if (!statusMessage.isNullOrBlank()) {
            Text(statusMessage, color = MaterialTheme.colorScheme.secondary)
        }
    }
}
