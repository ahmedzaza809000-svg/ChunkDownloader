
package com.example.chunkdownloader

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.IOException
import java.util.zip.ZipInputStream

object FileMerger {

    suspend fun merge(
        context: Context,
        partUris: List<Uri>,
        destinationUri: Uri,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Result<Unit> {

        if (partUris.isEmpty()) {
            return Result.failure(
                IOException("لم يتم اختيار ملفات الأجزاء")
            )
        }

        return try {
            val sortedParts = partUris.sortedBy { uri ->
                val name = getDisplayName(context, uri)
                Regex("""part_(\d+)\.zip""")
                    .find(name)
                    ?.groupValues
                    ?.get(1)
                    ?.toIntOrNull()
                    ?: Int.MAX_VALUE
            }

            val output = context.contentResolver
                .openOutputStream(destinationUri, "w")
                ?: throw IOException("تعذر إنشاء الملف النهائي")

            output.use { destination ->
                val buffer = ByteArray(128 * 1024)

                sortedParts.forEachIndexed { index, uri ->

                    val name = getDisplayName(context, uri)

                    if (!name.matches(
                            Regex("""part_\d+\.zip""")
                        )
                    ) {
                        throw IOException(
                            "اسم ملف الجزء غير صحيح: $name"
                        )
                    }

                    val input = context.contentResolver
                        .openInputStream(uri)
                        ?: throw IOException(
                            "تعذر فتح ملف الجزء: $name"
                        )

                    input.use { stream ->
                        ZipInputStream(stream).use { zip ->

                            val entry = zip.nextEntry
                                ?: throw IOException(
                                    "ملف ZIP فارغ أو تالف: $name"
                                )

                            var count: Int

                            while (true) {
                                count = zip.read(buffer)
                                if (count == -1) break

                                destination.write(buffer, 0, count)
                            }

                            zip.closeEntry()

                            if (zip.nextEntry != null) {
                                throw IOException(
                                    "ملف الجزء يحتوي على بيانات إضافية: $name"
                                )
                            }
                        }
                    }

                    onProgress(index + 1, sortedParts.size)
                }
            }

            Result.success(Unit)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun getDisplayName(
        context: Context,
        uri: Uri
    ): String {
        var name = "unknown.zip"

        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(
                    OpenableColumns.DISPLAY_NAME
                )

                if (index >= 0) {
                    name = cursor.getString(index) ?: name
                }
            }
        }

        return name
    }
}
