package ru.dnevnikplus.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.dnevnikplus.app.worker.TomorrowScheduleNotification
import ru.dnevnikplus.app.data.AppUpdater
import ru.dnevnikplus.app.data.UpdateCheckResult
import ru.dnevnikplus.app.model.AuthSession
import ru.dnevnikplus.app.ui.theme.BrandDanger
import ru.dnevnikplus.app.ui.theme.BrandSuccess
import ru.dnevnikplus.app.ui.theme.BrandWarning
import ru.dnevnikplus.app.ui.theme.weightColor

private val WEIGHT_LEGEND = listOf(
    Triple(1, "×1 Обычная", "Домашнее задание, ответ на уроке"),
    Triple(2, "×2 Повышенная", "Самостоятельная или проверочная работа"),
    Triple(3, "×3 Важная работа", "Лабораторная, аудирование, проект"),
    Triple(4, "×4 Контрольная", "Контрольная работа, диктант, сочинение"),
    Triple(5, "×5 Итоговая / КР", "Итоговая контрольная или четвертной зачёт"),
)

@Composable
fun ProfileScreen(
    session: AuthSession,
    onLogout: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Профиль и регион",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Column {
                        Text(
                            text = session.studentName,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${session.schoolName} • ${session.className}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Регион / система", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(session.regionName, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Авторизация", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (session.isDemo) "Демо-режим" else "Госуслуги (ЕСИА)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (session.isDemo) BrandWarning else BrandSuccess,
                    )
                }
            }
        }

        Text(
            text = "КАК РАБОТАЕТ ВАЖНОСТЬ ОЦЕНОК",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WEIGHT_LEGEND.forEach { (w, title, desc) ->
                    val color = weightColor(w)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            color = color.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = color,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Text(
                            text = desc,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        var isCheckingUpdate by remember { mutableStateOf(false) }

        OutlinedButton(
            onClick = {
                scope.launch {
                    isCheckingUpdate = true
                    val res = AppUpdater.checkAndDownloadUpdateResult(ctx)
                    isCheckingUpdate = false
                    when (res) {
                        is UpdateCheckResult.Available -> AppUpdater.installApk(ctx, res.info.apkFile)
                        is UpdateCheckResult.UpToDate -> Toast.makeText(
                            ctx,
                            "Установлена актуальная версия v${res.currentVersion}",
                            Toast.LENGTH_SHORT,
                        ).show()
                        is UpdateCheckResult.Error -> Toast.makeText(
                            ctx,
                            res.message,
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            },
            enabled = !isCheckingUpdate,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            if (isCheckingUpdate) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text("Проверить обновления (v${AppUpdater.currentVersionName(ctx)})", fontWeight = FontWeight.Bold)
            }
        }

        if (!session.isDemo) {
            var reminderEnabled by remember { mutableStateOf(TomorrowScheduleNotification.isEnabled(ctx)) }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Расписание на завтра", fontWeight = FontWeight.Bold)
                        Text("Уведомление вечером после 20:00", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = reminderEnabled, onCheckedChange = {
                        reminderEnabled = it
                        TomorrowScheduleNotification.setEnabled(ctx, it)
                        if (it) {
                            ru.dnevnikplus.app.data.DiaryCache.load(ctx)?.schedule?.let { cachedSchedule ->
                                TomorrowScheduleNotification.showIfDue(ctx, cachedSchedule)
                            }
                        }
                    })
                }
            }
        }

        Button(
            onClick = onLogout,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = BrandDanger.copy(alpha = 0.14f),
                contentColor = BrandDanger,
            ),
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Сменить регион или выйти", fontWeight = FontWeight.Bold)
        }
    }
}
