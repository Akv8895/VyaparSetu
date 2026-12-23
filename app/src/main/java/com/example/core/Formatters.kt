package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.google.firebase.Timestamp
import java.net.URLEncoder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val indianLocale = Locale.forLanguageTag("en-IN")
private val shortDateFormat = SimpleDateFormat("dd MMM yy, hh:mm a", indianLocale)
private val dayOnlyFormat = SimpleDateFormat("dd MMM yyyy", indianLocale)

fun formatInr(amount: Double): String {
    val negative = amount < 0
    val absVal = kotlin.math.abs(amount)
    val rounded = kotlin.math.round(absVal * 100.0) / 100.0
    val whole = rounded.toLong()
    val paise = kotlin.math.round((rounded - whole) * 100.0).toInt()
    val wholeStr = whole.toString()
    val grouped = if (wholeStr.length <= 3) {
        wholeStr
    } else {
        val lastThree = wholeStr.takeLast(3)
        val rest = wholeStr.dropLast(3)
        val restGrouped = rest.reversed().chunked(2).joinToString(",").reversed()
        "$restGrouped,$lastThree"
    }
    val decimalPart = if (paise > 0) String.format(Locale.US, ".%02d", paise) else ""
    return "${if (negative) "-" else ""}₹$grouped$decimalPart"
}

fun formatQty(qty: Double): String =
    if (qty % 1.0 == 0.0) qty.toLong().toString() else String.format(Locale.US, "%.2f", qty)

fun formatTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: Date()
    return shortDateFormat.format(date)
}

fun formatDateOnly(ts: Timestamp?): String {
    val date = ts?.toDate() ?: Date()
    return dayOnlyFormat.format(date)
}

fun shareTextOnWhatsApp(context: Context, phone: String?, message: String) {
    val cleanPhone = phone.orEmpty().filter { it.isDigit() }
    val waPhone = when {
        cleanPhone.length == 10 -> "91$cleanPhone"
        cleanPhone.length > 10 -> cleanPhone
        else -> ""
    }
    try {
        if (waPhone.isNotEmpty()) {
            val encoded = URLEncoder.encode(message, "UTF-8")
            val uri = Uri.parse("https://wa.me/$waPhone?text=$encoded")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } else {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share via"))
        }
    } catch (_: Exception) {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        try {
            context.startActivity(Intent.createChooser(fallback, "Share Message"))
        } catch (_: Exception) {
            Toast.makeText(context, "No sharing app available", Toast.LENGTH_SHORT).show()
        }
    }
}

fun shareFileUri(context: Context, uri: Uri, mimeType: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, title))
    } catch (_: Exception) {
        Toast.makeText(context, "No app available to open or share file", Toast.LENGTH_SHORT).show()
    }
}
