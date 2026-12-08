
package com.example.chunkdownloader

import android.content.Context
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

object DownloadScheduler {

    fun downloadPart(
        context: Context,
        url: String,
        fileName: String,
        partNumber: Int,
        fileSize: Long,
        partSize: Long
    ) {
        require(partNumber >= 1)
        require(fileSize > 0L)
        require(partSize > 0L)

        val start = (partNumber - 1L) * partSize
        val end = minOf(start + partSize - 1L, fileSize - 1L)

        require(start <= end && start < fileSize)

        val input = Data.Builder()
            .putString(DownloadWorker.KEY_URL, url)
            .putString(DownloadWorker.KEY_FILENAME, fileName)
            .putInt(DownloadWorker.KEY_PART, partNumber)
            .putLong(DownloadWorker.KEY_START, start)
            .putLong(DownloadWorker.KEY_END, end)
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(input)
            .setConstraints(constraints)
            .addTag("chunk_download")
            .build()

        WorkManager.getInstance(context)
            .enqueue(request)
    }
}
