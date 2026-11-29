package com.abihani.express.features.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.abihani.express.core.model.MarketplacePost
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Locale

object WhatsAppHelper {
    fun openOrderChat(context: Context, post: MarketplacePost) {
        val digits = post.whatsappNumber.filter { it.isDigit() }
        val ngn = NumberFormat.getCurrencyInstance(Locale("en", "NG")).format(post.priceNgn)
        val msg = "Hello ${post.sellerName}, I saw '${post.title}' ($ngn) on Abihani Express and want to order."
        val encodedMsg = URLEncoder.encode(msg, "UTF-8")
        val uri = Uri.parse("https://wa.me/$digits?text=$encodedMsg")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
