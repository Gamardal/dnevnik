package ru.dnevnikplus.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import ru.dnevnikplus.app.model.AuthSession
import ru.dnevnikplus.app.model.DaySchedule
import ru.dnevnikplus.app.model.Lesson
import ru.dnevnikplus.app.ui.theme.BrandSuccess
import ru.dnevnikplus.app.ui.theme.gradeColor
import java.io.File
import java.time.LocalDate

@Composable
fun ScheduleScreen(
    session: AuthSession,
    schedule: List<DaySchedule>,
    onOpenGrades: () -> Unit,
    onOpenHomework: () -> Unit,
    onRefresh: () -> Unit = {},
    onOpenLivePortal: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloadingIds by remember { mutableStateOf(setOf<String>()) }
    var downloadedPaths by remember { mutableStateOf(mapOf<String, File>()) }
    var selectedLesson by remember { mutableStateOf<Lesson?>(null) }
    val todayIso = remember { LocalDate.now().toString() }
    var selectedDayIndex by remember(schedule) {
        val idx = schedule.indexOfFirst { it.date == todayIso }
            .takeIf { it >= 0 }
            ?: schedule.indexOfFirst { it.date >= todayIso }.takeIf { it >= 0 }
            ?: (schedule.size - 1).coerceAtLeast(0)
        mutableIntStateOf(idx)
    }
    val dayListState = rememberLazyListState()
    LaunchedEffect(selectedDayIndex, schedule.size) {
        if (schedule.isNotEmpty() && selectedDayIndex in schedule.indices) {
            dayListState.animateScrollToItem(selectedDayIndex)
        }
    }
    val activeDay = schedule.getOrNull(selectedDayIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Расписание",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${session.studentName} • ${session.regionName}",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (schedule.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            selectedDayIndex = schedule.indexOfFirst { it.date == todayIso }
                                .takeIf { it >= 0 }
                                ?: schedule.indexOfFirst { it.date >= todayIso }.takeIf { it >= 0 }
                                ?: (schedule.size - 1).coerceAtLeast(0)
                        },
                    ) {
                        Text("Сегодня", fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = if (session.isDemo) "ДЕМО" else "ЕСИА",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        LazyRow(
            state = dayListState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(schedule) { index, day ->
                val isSelected = index == selectedDayIndex
                val hasGrades = day.lessons.any { it.grades.isNotEmpty() }
                val dayNum = day.date.takeLast(2)
                val shortMonth = remember(day.date) {
                    runCatching {
                        val d = LocalDate.parse(day.date)
                        d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("ru"))
                            .trimEnd('.')
                            .lowercase()
                    }.getOrDefault("")
                }

                Surface(
                    modifier = Modifier
                        .width(58.dp)
                        .height(74.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { selectedDayIndex = index },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = day.shortDay,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = dayNum,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        )
                        if (shortMonth.isNotEmpty()) {
                            Text(
                                text = shortMonth,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        !hasGrades -> Color.Transparent
                                        isSelected -> Color.White
                                        else -> BrandSuccess
                                    },
                                ),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (activeDay != null) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        val dayTitleFormatted = remember(activeDay.date, activeDay.dayOfWeek) {
                            runCatching {
                                val d = LocalDate.parse(activeDay.date)
                                val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale("ru"))
                                "${activeDay.dayOfWeek}, ${d.format(fmt)}"
                            }.getOrDefault(activeDay.dayOfWeek)
                        }
                        Text(
                            text = dayTitleFormatted,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${activeDay.lessons.size} уроков",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                items(activeDay.lessons, key = { it.id }) { lesson ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedLesson = lesson },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            text = "${lesson.number}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                    Text(
                                        text = "${lesson.startTime} – ${lesson.endTime}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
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
                                            Icons.Default.LocationOn,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "каб. ${lesson.room}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = lesson.subject,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = lesson.teacher,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    lesson.grades.forEach { g ->
                                        val color = gradeColor(g.value)
                                        Surface(
                                            modifier = Modifier.clickable(onClick = onOpenGrades),
                                            color = color.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.Bottom,
                                            ) {
                                                Text(
                                                    text = "${g.value}",
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = color,
                                                )
                                                Text(
                                                    text = " ×${g.weight}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = color,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (!lesson.topic.isNullOrBlank()) {
                                Text(
                                    text = "Тема: ${lesson.topic}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            if (!lesson.homeworkSummary.isNullOrBlank()) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(onClick = onOpenHomework),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Book,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "ДЗ: ${lesson.homeworkSummary}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (lesson.hasAttachments) {
                                            Icon(
                                                Icons.Default.AttachFile,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            lesson.attachments.forEach { att ->
                                val isDownloading = att.id in downloadingIds
                                val downloadedFile = downloadedPaths[att.id]
                                val isDownloaded = downloadedFile != null
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !isDownloading) {
                                            scope.launch {
                                                if (downloadedFile != null) {
                                                    openLocalFile(context, downloadedFile, att.mimeType)
                                                } else {
                                                    downloadingIds = downloadingIds + att.id
                                                    val res = downloadAttachmentFile(context, att, session)
                                                    downloadingIds = downloadingIds - att.id
                                                    res.onSuccess { file ->
                                                        downloadedPaths = downloadedPaths + (att.id to file)
                                                        openLocalFile(context, file, att.mimeType)
                                                    }.onFailure { err ->
                                                        Toast.makeText(context, "Ошибка: ${err.message}", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                        },
                                    color = if (isDownloaded) BrandSuccess.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Description,
                                            contentDescription = null,
                                            tint = if (isDownloaded) BrandSuccess else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = att.name,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = att.sizeLabel,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (isDownloading) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(
                                                if (isDownloaded) Icons.Default.OpenInNew else Icons.Default.CloudDownload,
                                                contentDescription = null,
                                                tint = if (isDownloaded) BrandSuccess else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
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
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Расписание пока не загружено",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Нажмите «Обновить» или откройте встроенный портал с вашей сессией Госуслуг.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onRefresh) {
                            Text("Обновить")
                        }
                        if (!session.isDemo) {
                            Button(onClick = onOpenLivePortal) {
                                Text("Открыть портал")
                            }
                        }
                    }
                }
            }
        }
    }

    selectedLesson?.let { lesson ->
        AlertDialog(
            onDismissRequest = { selectedLesson = null },
            title = {
                Column {
                    Text(lesson.subject, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text(
                        text = "${lesson.number} урок • ${lesson.startTime} – ${lesson.endTime} • каб. ${lesson.room}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (lesson.teacher.isNotBlank()) {
                        Text("Преподаватель: ${lesson.teacher}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!lesson.topic.isNullOrBlank()) {
                        Text("Тема: ${lesson.topic}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Домашнее задание", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = lesson.homeworkSummary?.takeIf { it.isNotBlank() } ?: "Нет домашнего задания",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    if (lesson.attachments.isNotEmpty()) {
                        Text("Файлы (${lesson.attachments.size})", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        lesson.attachments.forEach { att ->
                            val isDownloading = att.id in downloadingIds
                            val downloadedFile = downloadedPaths[att.id]
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isDownloading) {
                                        scope.launch {
                                            if (downloadedFile != null) {
                                                openLocalFile(context, downloadedFile, att.mimeType)
                                            } else {
                                                downloadingIds = downloadingIds + att.id
                                                val res = downloadAttachmentFile(context, att, session)
                                                downloadingIds = downloadingIds - att.id
                                                res.onSuccess { file ->
                                                    downloadedPaths = downloadedPaths + (att.id to file)
                                                    openLocalFile(context, file, att.mimeType)
                                                }.onFailure { err ->
                                                    Toast.makeText(context, "Ошибка: ${err.message}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    },
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(att.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(att.sizeLabel, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (isDownloading) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedLesson = null }) { Text("Закрыть") }
            },
        )
    }
}
