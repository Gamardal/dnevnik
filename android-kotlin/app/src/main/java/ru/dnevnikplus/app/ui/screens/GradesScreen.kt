package ru.dnevnikplus.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.dnevnikplus.app.model.Grade
import ru.dnevnikplus.app.model.GradeUtils
import ru.dnevnikplus.app.ui.theme.BrandSuccess
import ru.dnevnikplus.app.ui.theme.gradeColor
import ru.dnevnikplus.app.ui.theme.weightColor
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun GradesScreen(grades: List<Grade>, allSubjects: List<String> = emptyList()) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAllMonths by remember { mutableStateOf(false) }

    val currentMonthPrefix = remember { LocalDate.now().toString().take(7) }
    val currentMonthName = remember {
        LocalDate.now().month.getDisplayName(TextStyle.FULL_STANDALONE, Locale("ru"))
            .replaceFirstChar { it.uppercase() }
    }
    val visibleGrades = remember(grades, showAllMonths) {
        if (showAllMonths) grades else grades.filter { it.date.startsWith(currentMonthPrefix) }
    }

    val overallWeighted = remember(visibleGrades, grades, selectedTab) {
        GradeUtils.calculateWeightedAverage(if (selectedTab == 0) visibleGrades else grades)
    }
    val sortedGrades = remember(visibleGrades) { visibleGrades.sortedByDescending { it.date } }
    val summaries = remember(grades, allSubjects) { GradeUtils.groupBySubject(grades, allSubjects) }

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
            Text(
                text = "Оценки",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selectedTab == 0) {
                    FilterChip(
                        selected = !showAllMonths,
                        onClick = { showAllMonths = !showAllMonths },
                        label = { Text(if (showAllMonths) "Весь семестр" else currentMonthName, fontSize = 12.sp) },
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = "За семестр",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2f", overallWeighted),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                label = { Text("Лента (за что и вес)", fontSize = 13.sp) },
            )
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                label = { Text("По предметам", fontSize = 13.sp) },
            )
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectedTab == 0) {
                items(sortedGrades, key = { it.id }) { grade ->
                    val gColor = gradeColor(grade.value)
                    val wColor = weightColor(grade.weight)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                modifier = Modifier.size(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = gColor.copy(alpha = 0.14f),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${grade.value}",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = gColor,
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = grade.subject,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = grade.date,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Text(
                                    text = grade.reason,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                if (!grade.comment.isNullOrBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                Icons.Default.ChatBubbleOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = grade.comment,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    color = wColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Scale,
                                            contentDescription = null,
                                            tint = wColor,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = "Важность ×${grade.weight} • ${grade.weightLabel}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = wColor,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(summaries, key = { it.subject }) { summary ->
                    val needed = GradeUtils.fivesNeededForTarget(summary.grades, 4.5)
                    val avgColor = when {
                        summary.weightedAverage >= 4.5 -> BrandSuccess
                        summary.weightedAverage >= 3.5 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    }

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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = summary.subject,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "Оценок: %d • Обычный ср.: %.2f",
                                            summary.gradesCount,
                                            summary.simpleAverage,
                                        ),
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = String.format(Locale.US, "%.2f", summary.weightedAverage),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = avgColor,
                                    )
                                    Text(
                                        text = "с учётом веса",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                summary.grades.forEach { g ->
                                    val c = gradeColor(g.value)
                                    Surface(
                                        color = c.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.Bottom,
                                        ) {
                                            Text(
                                                text = "${g.value}",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = c,
                                            )
                                            Text(
                                                text = " ×${g.weight}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = c,
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = if (needed > 0) {
                                    "До «5» (4.50): нужно ещё $needed пятёрок с весом ×1"
                                } else {
                                    "Итоговый балл соответствует оценке «5»"
                                },
                                fontSize = 12.sp,
                                color = if (needed > 0) MaterialTheme.colorScheme.onSurfaceVariant else BrandSuccess,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}
