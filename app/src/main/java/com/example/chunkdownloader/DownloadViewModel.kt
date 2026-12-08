
package com.example.chunkdownloader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class DownloadInfo(
    val url: String = "",
    val fileName: String = "",
    val fileSize: Long = 0L,
    val partSize: Long = 200L * 1024L * 1024L,
    val totalParts: Int = 0,
    val currentPart: Int = 1,
    val supportsRanges: Boolean = false,
    val isChecking: Boolean = false,
    val message: String = "أدخل رابط الملف"
)

class DownloadViewModel(application: Application) :
    AndroidViewModel(application) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val preferences = application.getSharedPreferences(
        "chunk_downloader",
        Application.MODE_PRIVATE
    )

    private val _state = MutableStateFlow(
        DownloadInfo(
            partSize = preferences.getLong(
                "part_size",
                200L * 1024L * 1024L
            )
        )
    )

    val state: StateFlow<DownloadInfo> = _state

    fun inspect(url: String, sizeInMb: Long) {
        if (sizeInMb !in 50L..18432L) {
            updateMessage("حجم الجزء يجب أن يكون بين 50 و18432 MB")
            return
        }

        if (!url.startsWith("https://") &&
            !url.startsWith("http://")) {
            updateMessage("رابط الملف غير صالح")
            return
        }

        _state.value = _state.value.copy(
            url = url,
            partSize = sizeInMb * 1024L * 1024L,
            isChecking = true,
            message = "جارٍ فحص الخادم..."
        )

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .head()
                    .header("Accept-Encoding", "identity")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw Exception(
                            "الخادم رفض الطلب: HTTP ${response.code}"
                        )
                    }

                    val length = response.header("Content-Length")
                        ?.toLongOrNull()
                        ?: throw Exception(
                            "الخادم لم يرسل حجم الملف"
                        )

                    if (length <= 0L) {
                        throw Exception("حجم الملف غير صالح")
                    }

                    if (length > 18L * 1024L * 1024L * 1024L) {
                        throw Exception(
                            "الحد الأقصى لحجم الملف في هذه النسخة 18GB"
                        )
                    }

                    val ranges = response.header("Accept-Ranges")
                        ?.contains("bytes", ignoreCase = true) == true

                    if (!ranges) {
                        throw Exception(
                            "الخادم لا يدعم استكمال التنزيل بنظام Range"
                        )
                    }

                    val partSize = _state.value.partSize
                    val parts = ((length + partSize - 1) / partSize)
                        .toInt()

                    val fileName = url.substringAfterLast("/")
                        .substringBefore("?")
                        .ifBlank { "downloaded_file" }

                    preferences.edit()
                        .putString("url", url)
                        .putString("file_name", fileName)
                        .putLong("file_size", length)
                        .putLong("part_size", partSize)
                        .putInt("total_parts", parts)
                        .putInt("next_part", 1)
                        .apply()

                    _state.value = _state.value.copy(
                        fileName = fileName,
                        fileSize = length,
                        totalParts = parts,
                        currentPart = 1,
                        supportsRanges = true,
                        isChecking = false,
                        message = "تم فحص الرابط بنجاح. عدد الأجزاء: $parts"
                    )
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isChecking = false,
                    message = e.message ?: "حدث خطأ أثناء فحص الرابط"
                )
            }
        }
    }

    fun updateMessage(message: String) {
        _state.value = _state.value.copy(message = message)
    }

    fun clear() {
        preferences.edit().clear().apply()
        _state.value = DownloadInfo()
    }
}
