package com.local.xdownloader

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.local.xdownloader.engine.YtDlpEngine

class XLocalApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        // Non-blocking background initialization of local yt-dlp + FFmpeg binaries
        YtDlpEngine.initAsync(applicationContext)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                "Yerel İndirmeler",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "İndirilen X videoları için yerel bildirimler"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "xlocaldl_downloads"
    }
}
