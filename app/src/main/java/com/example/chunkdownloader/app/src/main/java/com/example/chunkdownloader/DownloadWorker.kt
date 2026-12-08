
package com.example.chunkdownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.content.pm.ServiceInfo
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DownloadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_URL = "url"
        const val KEY_START = "start"
        const val KEY_END = "end"
        const val KEY_PART = "part"
        const val KEY_FILENAME = "filename"

        private const val CHANNEL_ID = "chunk_downloads"
        private const val NOTIFICATION_ID = 4101
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    override suspend fun doWork() = withContext(Dispatchers.IO) {
        val url = inputData.getString(KEY_URL)
            ?: return@withContext Result.failure()

        val start = inputData.getLong(KEY_START, -1L)
        val end = inputData.getLong(KEY_END, -1L)
        val part = inputData.getInt(KEY_PART, 0)
        val originalName = inputData.getString(KEY_FILENAME)
            ?: "downloaded_file"

        if (start < 0 || end < start || part < 1) {
            return@withContext Result.failure()
        }

        val expected = end - start + 1L
        var outputUri: Uri? = null

        try {
            setForeground(createForegroundInfo(part, 0))

            val request = Request.Builder()
                .url(url)
                .header("Range", "bytes=$start-$end")
                .header("Accept-Encoding", "identity")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code != 206) {
                    throw IOException(
                        "الخادم لم يُرجع الجزء المطلوب: HTTP ${response.code}"
                    )
                }

                val contentRange = response.header("Content-Range")
                    ?: throw IOException("استجابة الخادم لا تحتوي Content-Range")

                if (!contentRange.startsWith("bytes $start-$end/")) {
                    throw IOException("نطاق البيانات المستلم غير صحيح")
                }

                val body = response.body
                    ?: throw IOException("استجابة الخادم فارغة")

                val values = ContentValues().apply {
                    put(
                        MediaStore.Downloads.DISPLAY_NAME,
                        "part_${part}.zip"
                    )
                    put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "Download/ChunkDownloader"
                    )
                    if (Build.VERSION.SDK_INT >= 29) {
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                }

                outputUri = applicationContext.contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values
                ) ?: throw IOException("تعذر إنشاء ملف ZIP")

                val output = applicationContext.contentResolver
                    .openOutputStream(outputUri!!, "w")
                    ?: throw IOException("تعذر فتح ملف ZIP")

                var copied = 0L
                var lastProgress = 0L

                output.use { fileStream ->
                    ZipOutputStream(fileStream).use { zip ->
                        zip.putNextEntry(
                            ZipEntry("part_${part}.bin")
                        )

                        body.byteStream().use { input ->
                            val buffer = ByteArray(128 * 1024)

                            while (true) {
                                if (isStopped) {
                                    throw IOException("تم إيقاف التنزيل")
                                }

                                val count = input.read(buffer)
                                if (count == -1) break

                                zip.write(buffer, 0, count)
                                copied += count

                                if (copied - lastProgress >= 1024 * 1024) {
                                    lastProgress = copied

                                    setProgress(
                                        workDataOf(
                                            "part" to part,
                                            "downloaded" to copied,
                                            "total" to expected
                                        )
                                    )

                                    setForeground(
                                        createForegroundInfo(part, copied)
                                    )
                                }
                            }
                        }

                        zip.closeEntry()
                    }
                }

                if (copied != expected) {
                    throw IOException(
                        "حجم الجزء غير مكتمل: $copied من $expected"
                    )
                }

                val completedValues = ContentValues().apply {
                    if (Build.VERSION.SDK_INT >= 29) {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                }

                applicationContext.contentResolver.update(
                    outputUri!!,
                    completedValues,
                    null,
                    null
                )
            }

            Result.success(
                workDataOf(
                    "part" to part,
                    "uri" to outputUri.toString()
                )
            )

        } catch (e: Exception) {
            outputUri?.let {
                runCatching {
                    applicationContext.contentResolver.delete(
                        it, null, null
                    )
                }
            }

            if (e is IOException && runAttemptCount < 3 && !isStopped) {
                Result.retry()
            } else {
                Result.failure(
                    workDataOf("error" to (e.message ?: "Download failed"))
                )
            }
        }
    }

    private fun createForegroundInfo(
        part: Int,
        downloaded: Long
    ): ForegroundInfo {
        val manager = applicationContext.getSystemService(
            Context.NOTIFICATION_SERVICE
        ) as NotificationManager

        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Chunk Downloader",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }

        val mb = downloaded / (1024L * 1024L)

        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(applicationContext, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(applicationContext)
        }.setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Chunk Downloader")
            .setContentText("تنزيل الجزء $part — $mb MB")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }
}
