package com.abihani.express.features.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.abihani.express.core.config.AppConfig
import com.abihani.express.core.model.ProductPost

object WhatsAppHelper {

    fun buildListingLink(post: ProductPost): String {
        val slug = post.shareSlug.ifBlank { post.id }
        return "${AppConfig.SHARE_BASE_URL}/$slug"
    }

    fun launchBuyOnWhatsApp(context: Context, post: ProductPost) {
        if (!post.sellerApproved) {
            Toast.makeText(
                context,
                "Official Buy on WhatsApp is only available for approved sellers.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val cleanDigits = post.sellerWhatsappNumber.filter { it.isDigit() }
        if (cleanDigits.isBlank()) {
            Toast.makeText(
                context,
                "Seller WhatsApp number is unavailable for this listing.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val listingLink = buildListingLink(post)
        val priceFormatted = "${post.currencyCode} ${String.format("%,.2f", post.priceAmount)}"
        val message = buildString {
            append("Hello ${post.sellerName}, I found your listing on Abihani Express:\n")
            append("• Product: ${post.productName}\n")
            append("• Price: $priceFormatted\n")
            append("• Location: ${post.productLocation}\n")
            append("• Link: $listingLink\n\n")
            append("Is this still available? Let's arrange payment and delivery.")
        }

        val encodedMsg = Uri.encode(message)
        val uri = Uri.parse("https://wa.me/$cleanDigits?text=$encodedMsg")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Unable to open WhatsApp on this device.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun shareListing(context: Context, post: ProductPost) {
        val link = buildListingLink(post)
        val shareText = "Check out \"${post.productName}\" (${post.currencyCode} ${post.priceAmount}) on Abihani Express: $link"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Share Listing"))
    }
}
