package ru.dnevnikplus.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.dnevnikplus.app.model.Attachment
import ru.dnevnikplus.app.model.AuthSession
import ru.dnevnikplus.app.model.HomeworkItem
import ru.dnevnikplus.app.ui.theme.BrandSuccess
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private enum class HwFilter(val label: String) {
    ACTIVE("Актуальные"),
    FILES("С файлами"),
    DONE("Выполнено"),
    ALL("Все"),
}

private fun formatHwDateHeader(iso: String): String {
    return runCatching {
        val date = java.time.LocalDate.parse(iso)
        val today = java.time.LocalDate.now()
        val tomorrow = today.plusDays(1)
        val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMMM, EE", java.util.Locale("ru"))
        val label = date.format(fmt).replaceFirstChar { it.uppercase() }
        when (date) {
            today -> "Сегодня • $label"
            tomorrow -> "Завтра • $label"
            else -> label
        }
    }.getOrDefault(iso.ifBlank { "Без срока" })
}

@Composable
fun HomeworkScreen(
    session: AuthSession,
    homework: List<HomeworkItem>,
    onToggleCompleted: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(HwFilter.ACTIVE) }
    var selectedSubject by remember { mutableStateOf<String?>(null) }
    val todayStr = remember { java.time.LocalDate.now().toString() }
    val weekEndStr = remember { java.time.LocalDate.now().plusDays(7).toString() }
    var downloadingIds by remember { mutableStateOf(setOf<String>()) }
    var downloadedPaths by remember { mutableStateOf(mapOf<String, File>()) }
    var uploadingHwIds by remember { mutableStateOf(setOf<String>()) }
    var uploadedHwNames by remember { mutableStateOf(mapOf<String, String>()) }
    var uploadTargetHwId by remember { mutableStateOf<String?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val hwId = uploadTargetHwId ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            uploadingHwIds = uploadingHwIds + hwId
            val result = uploadHomeworkUri(context, uri, session)
            uploadingHwIds = uploadingHwIds - hwId
            result.onSuccess { fileName ->
                uploadedHwNames = uploadedHwNames + (hwId to fileName)
                Toast.makeText(context, "Отправлено: $fileName", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Ошибка отправки: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val baseFiltered = remember(homework, filter, todayStr) {
        when (filter) {
            HwFilter.ALL -> homework
            HwFilter.ACTIVE -> homework.filter { !it.isCompleted && (it.dueDate >= todayStr || it.dueDate.isBlank()) }
            HwFilter.FILES -> homework.filter { it.attachments.isNotEmpty() }
            HwFilter.DONE -> homework.filter { it.isCompleted }
        }
    }
    val availableSubjects = remember(baseFiltered) {
        baseFiltered.map { it.subject }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filtered = remember(baseFiltered, selectedSubject) {
        val subj = selectedSubject
        if (subj == null || subj !in availableSubjects) baseFiltered
        else baseFiltered.filter { it.subject == subj }
    }
    val grouped = remember(filtered, filter) {
        val map = filtered.groupBy { it.dueDate.ifBlank { "Без срока" } }.entries
        if (filter == HwFilter.ACTIVE || filter == HwFilter.FILES) {
            map.sortedWith(compareBy<Map.Entry<String, List<HomeworkItem>>> { it.key == "Без срока" }.thenBy { it.key })
        } else {
            map.sortedByDescending { it.key }
        }
    }
    val upcoming7Count = remember(homework, todayStr, weekEndStr) {
        homework.count { !it.isCompleted && it.dueDate in todayStr..weekEndStr }
    }
    val activeTotalCount = remember(homework, todayStr) {
        homework.count { !it.isCompleted && (it.dueDate >= todayStr || it.dueDate.isBlank()) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(
                text = "Домашние задания",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "На 7 дней: $upcoming7Count • Всего актуальных: $activeTotalCount",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(HwFilter.entries) { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text(item.label) },
                )
            }
        }

        if (availableSubjects.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = selectedSubject == null,
                        onClick = { selectedSubject = null },
                        label = { Text("Все предметы", fontSize = 12.sp) },
                    )
                }
                items(availableSubjects) { subj ->
                    FilterChip(
                        selected = selectedSubject == subj,
                        onClick = { selectedSubject = if (selectedSubject == subj) null else subj },
                        label = { Text(subj, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            grouped.forEach { (dateKey, dayItems) ->
                item(key = "hdr-$dateKey") {
                    Text(
                        text = formatHwDateHeader(dateKey),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                }
                items(dayItems, key = { it.id }) { item ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onToggleCompleted(item.id) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = item.isCompleted,
                                    onCheckedChange = { onToggleCompleted(item.id) },
                                )
                                Column {
                                    Text(
                                        text = item.subject,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                    )
                                    if (!item.topic.isNullOrBlank()) {
                                        Text(
                                            text = item.topic,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "до ${item.dueDate.takeLast(5)}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Text(
                            text = item.text,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        item.attachments.forEach { att ->
                            val isDownloading = att.id in downloadingIds
                            val downloadedFile = downloadedPaths[att.id]
                            val isDownloaded = downloadedFile != null

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isDownloading) {
                                        scope.launch {
                                            if (downloadedFile != null) {
                                                openLocalFile(context, downloadedFile, att.mimeType)
                                            } else {
                                                downloadingIds = downloadingIds + att.id
                                                val result = downloadAttachmentFile(context, att, session)
                                                downloadingIds = downloadingIds - att.id
                                                result.onSuccess { file ->
                                                    downloadedPaths = downloadedPaths + (att.id to file)
                                                    openLocalFile(context, file, att.mimeType)
                                                }.onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        "Ошибка: ${err.message}",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                color = if (isDownloaded) BrandSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Description,
                                        contentDescription = null,
                                        tint = if (isDownloaded) BrandSuccess else MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = att.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDownloaded) BrandSuccess else MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${att.sizeLabel} • ${if (isDownloaded) "Скачано — нажмите чтобы открыть" else "Нажмите чтобы скачать"}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isDownloading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isDownloaded) Icons.Default.OpenInNew else Icons.Default.CloudDownload,
                                            contentDescription = null,
                                            tint = if (isDownloaded) BrandSuccess else MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                        // Upload / Send file to teacher
                        val isUploading = item.id in uploadingHwIds
                        val uploadedName = uploadedHwNames[item.id]
                        if (item.attachStatus == "required") {
                            Text(
                                text = "Можно / нужно прикрепить файл",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else if (item.attachStatus == "none") {
                            Text(
                                text = "Прикрепление файла не требуется",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (item.attachStatus != "none" || uploadedName != null) {
                            OutlinedButton(
                                onClick = {
                                    uploadTargetHwId = item.id
                                    filePickerLauncher.launch(arrayOf("*/*"))
                                },
                                enabled = !isUploading,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                if (isUploading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Text(
                                        text = if (uploadedName != null) "Отправлено: $uploadedName" else "Прикрепить и отправить файл",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

internal suspend fun downloadAttachmentFile(
    context: Context,
    attachment: Attachment,
    session: AuthSession,
): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.filesDir, "diary_downloads").apply { mkdirs() }
        val safeName = attachment.name.replace(Regex("[^a-zA-Zа-яА-ЯёЁ0-9._-]"), "_")
        val idPrefix = attachment.id.replace(Regex("[^a-zA-Z0-9_-]"), "").take(24)
        val uniqueName = if (idPrefix.isNotBlank()) "${idPrefix}_$safeName" else safeName
        val outFile = File(dir, uniqueName)

        if (attachment.url.startsWith("demo://")) {
            outFile.writeText("Файл задания: ${attachment.name}\nСкачано в приложении Дневник+ (Android)")
        } else {
            val conn = (URL(attachment.url).openConnection() as HttpURLConnection).apply {
                session.accessToken?.let {
                    setRequestProperty("Access-Token", it)
                    setRequestProperty("Authorization", "Bearer $it")
                }
                session.cookies?.let { setRequestProperty("Cookie", it) }
                connectTimeout = 15_000
                readTimeout = 30_000
            }
            conn.inputStream.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
        outFile
    }
}

internal fun openLocalFile(context: Context, file: File, mimeType: String) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Открыть файл"))
    }.onFailure {
        Toast.makeText(context, "Файл сохранён: ${file.name}", Toast.LENGTH_SHORT).show()
    }
}

private suspend fun uploadHomeworkUri(
    context: Context,
    uri: Uri,
    session: AuthSession,
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        var fileName = "homework_file"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                fileName = cursor.getString(idx) ?: fileName
            }
        }

        if (session.isDemo) {
            return@runCatching fileName
        }

        val token = session.accessToken
            ?: throw IllegalStateException("Нет токена авторизации")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Не удалось прочитать файл")

        val boundary = "----DnevnikPlusBoundary${System.currentTimeMillis()}"
        val conn = (URL("https://api.dnevnik.ru/v2/files").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Access-Token", token)
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connectTimeout = 15_000
            readTimeout = 30_000
        }

        conn.outputStream.use { out ->
            out.write("--$boundary\r\n".toByteArray())
            out.write("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n".toByteArray())
            out.write("Content-Type: application/octet-stream\r\n\r\n".toByteArray())
            out.write(bytes)
            out.write("\r\n--$boundary--\r\n".toByteArray())
        }

        val code = conn.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code")
        }
        fileName
    }
}
