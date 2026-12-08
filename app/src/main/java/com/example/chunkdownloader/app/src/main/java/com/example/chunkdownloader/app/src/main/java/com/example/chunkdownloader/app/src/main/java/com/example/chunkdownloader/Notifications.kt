
package com.example.chunkdownloader

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object Notifications {

    const val CHANNEL_ID = "chunk_downloads"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val manager = context.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Chunk Downloader",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعارات تنزيل أجزاء الملفات"
        }

        manager.createNotificationChannel(channel)
    }
}
