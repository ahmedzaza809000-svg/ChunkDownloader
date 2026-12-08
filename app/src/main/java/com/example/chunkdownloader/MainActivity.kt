
package com.example.chunkdownloader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ChunkDownloaderApp()
            }
        }
    }
}

@Composable
fun ChunkDownloaderApp() {
    var arabic by remember { mutableStateOf(true) }
    var url by remember { mutableStateOf("") }
    var partSize by remember { mutableStateOf("200") }
    var status by remember {
        mutableStateOf("أدخل رابط الملف للبدء")
    }
    var selectedPage by remember { mutableIntStateOf(0) }

    val direction = if (arabic) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text("Chunk Downloader")
                    },
                    actions = {
                        TextButton(
                            onClick = { arabic = !arabic }
                        ) {
                            Text(if (arabic) "English" else "العربية")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = if (arabic)
                        "مدير التحميل الذكي"
                    else
                        "Smart Download Manager",
                    style = MaterialTheme.typography.headlineSmall
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedPage == 0,
                        onClick = { selectedPage = 0 },
                        label = {
                            Text(if (arabic) "تنزيل ملف" else "Download")
                        }
                    )

                    FilterChip(
                        selected = selectedPage == 1,
                        onClick = { selectedPage = 1 },
                        label = {
                            Text(if (arabic) "دمج الأجزاء" else "Merge parts")
                        }
                    )
                }

                if (selectedPage == 0) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(if (arabic) "رابط الملف" else "File URL")
                        },
                        placeholder = {
                            Text("https://example.com/file.zip")
                        },
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = partSize,
                        onValueChange = {
                            if (it.all { c -> c.isDigit() }) {
                                partSize = it
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(
                                if (arabic)
                                    "حجم الجزء بالميغابايت"
                                else
                                    "Part size in MB"
                            )
                        },
                        supportingText = {
                            Text(
                                if (arabic)
                                    "من 50 إلى 18432 MB — الافتراضي 200 MB"
                                else
                                    "50 to 18432 MB — default 200 MB"
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        singleLine = true
                    )

                    Button(
                        onClick = {
                            val size = partSize.toLongOrNull()
                            status = when {
                                url.isBlank() ->
                                    if (arabic) "أدخل رابط الملف أولاً"
                                    else "Enter the file URL first"

                                !url.startsWith("http://") &&
                                    !url.startsWith("https://") ->
                                    if (arabic) "الرابط غير صالح"
                                    else "Invalid URL"

                                size == null || size !in 50..18432 ->
                                    if (arabic) "حجم الجزء يجب أن يكون بين 50 و18432"
                                    else "Part size must be between 50 and 18432"

                                else ->
                                    if (arabic)
                                        "تم التحقق من المدخلات. سيُضاف محرك التنزيل في الخطوة التالية."
                                    else
                                        "Inputs validated. Download engine will be added next."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (arabic) "فحص الرابط" else "Check URL")
                    }
                } else {
                    Text(
                        if (arabic)
                            "اختر ملفات الأجزاء ZIP لدمجها واستعادة الملف الأصلي."
                        else
                            "Select ZIP part files to merge and restore the original file."
                    )

                    Button(
                        onClick = {
                            status = if (arabic)
                                "سيتم إضافة اختيار الملفات والدمج في الخطوات التالية."
                            else
                                "File selection and merging will be added next."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (arabic) "اختيار الأجزاء" else "Select parts")
                    }
                }

                HorizontalDivider()

                Text(
                    text = if (arabic) "حالة التطبيق" else "App status",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(status)

                Text(
                    text = if (arabic)
                        "يتم تنزيل جزء واحد في كل مرة، مع انتظار موافقتك قبل الجزء التالي."
                    else
                        "One part downloads at a time. Your approval is required before the next part.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
