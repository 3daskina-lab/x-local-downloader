package com.local.xdownloader.ui.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {

    private val dateFormatter = SimpleDateFormat("d MMM HH:mm", Locale("tr", "TR"))

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(seconds: Double?): String? {
        if (seconds == null || !seconds.isFinite() || seconds <= 0.0) return null
        val totalSec = seconds.toInt()
        val m = totalSec / 60
        val s = totalSec % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }

    fun formatDate(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        return dateFormatter.format(Date(timestampMs))
    }

    fun openVideo(context: Context, contentUri: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(contentUri), "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Videoyu Aç"))
        } catch (_: Exception) {
            Toast.makeText(context, "Video oynatılamadı veya silinmiş olabilir.", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareVideo(context: Context, contentUri: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, Uri.parse(contentUri))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Videoyu Paylaş"))
        } catch (_: Exception) {
            Toast.makeText(context, "Video paylaşılamadı.", Toast.LENGTH_SHORT).show()
        }
    }
}
