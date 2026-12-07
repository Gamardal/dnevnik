package ru.dnevnikplus.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.dnevnikplus.app.model.Grade
import ru.dnevnikplus.app.model.GradeUtils
import ru.dnevnikplus.app.model.SubjectSummary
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
    var selectedSubject by remember { mutableStateOf<SubjectSummary?>(null) }

    selectedSubject?.let { subj ->
        SubjectDetailCalculatorScreen(
            summary = subj,
            onBack = { selectedSubject = null },
        )
        return
    }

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
                        text = GradeUtils.formatAvg(overallWeighted),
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedSubject = summary },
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
                                        text = "Оценок: ${summary.gradesCount} • Обычный ср.: ${GradeUtils.formatAvg(summary.simpleAverage)}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (summary.gradesCount > 0) GradeUtils.formatAvg(summary.weightedAverage) else "—",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = avgColor,
                                    )
                                    Text(
                                        text = if (summary.gradesCount > 0) "калькулятор ›" else "нет оценок",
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

private data class GradeOverride(
    val value: Int,
    val weight: Int,
    val excluded: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectDetailCalculatorScreen(
    summary: SubjectSummary,
    onBack: () -> Unit,
) {
    val targets = listOf(
        "До 3 (2.50)" to 2.50,
        "До 4 (3.50)" to 3.50,
        "До 5 (4.50)" to 4.50,
        "4.60" to 4.60,
        "4.75" to 4.75,
    )
    var targetAvg by remember { mutableDoubleStateOf(4.50) }
    var calcWeight by remember { mutableIntStateOf(1) }
    var simulated by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var overrides by remember { mutableStateOf<Map<String, GradeOverride>>(emptyMap()) }
    var editingGrade by remember { mutableStateOf<Grade?>(null) }

    val effectiveExisting = remember(summary.grades, overrides) {
        summary.grades.mapNotNull { g ->
            val ov = overrides[g.id]
            when {
                ov == null -> g
                ov.excluded -> null
                else -> g.copy(value = ov.value, weight = ov.weight, weightLabel = "×${ov.weight}")
            }
        }
    }

    val combinedGrades = remember(effectiveExisting, simulated) {
        effectiveExisting + simulated.mapIndexed { idx, (v, w) ->
            Grade(
                id = "sim-$idx",
                subject = summary.subject,
                value = v,
                date = "План",
                reason = "Симуляция",
                weight = w,
                weightLabel = "×$w",
            )
        }
    }
    val simAvg = remember(combinedGrades) { GradeUtils.calculateWeightedAverage(combinedGrades) }
    val need5 = remember(combinedGrades, targetAvg, calcWeight) {
        GradeUtils.marksNeededForTarget(combinedGrades, targetAvg, markValue = 5, weight = calcWeight)
    }
    val need4 = remember(combinedGrades, targetAvg, calcWeight) {
        if (targetAvg < 4.0) GradeUtils.marksNeededForTarget(combinedGrades, targetAvg, markValue = 4, weight = calcWeight) else -1
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
            }
            Text(
                text = summary.subject,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Текущий балл", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (summary.gradesCount > 0) GradeUtils.formatAvg(summary.weightedAverage) else "—",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Симуляция", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (combinedGrades.isNotEmpty()) GradeUtils.formatAvg(simAvg) else "—",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (simAvg >= targetAvg) BrandSuccess else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Сколько нужно до цели", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(targets) { (label, value) ->
                        FilterChip(
                            selected = targetAvg == value,
                            onClick = { targetAvg = value },
                            label = { Text(label, fontSize = 12.sp) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Вес:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(1, 2, 3).forEach { w ->
                        FilterChip(
                            selected = calcWeight == w,
                            onClick = { calcWeight = w },
                            label = { Text("×$w") },
                        )
                    }
                }
                when {
                    need5 == 0 -> Text(
                        text = "Цель ${String.format(Locale.US, "%.2f", targetAvg)} уже достигнута!",
                        fontWeight = FontWeight.Bold,
                        color = BrandSuccess,
                    )
                    need5 > 0 -> {
                        Text(
                            text = "Нужно ещё $need5 шт. «5» с весом ×$calcWeight",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (need4 > 0) {
                            Text(
                                text = "Или $need4 шт. «4» с весом ×$calcWeight",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Симулятор (Что если...)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    if (simulated.isNotEmpty() || overrides.isNotEmpty()) {
                        TextButton(onClick = {
                            simulated = emptyList()
                            overrides = emptyMap()
                        }) { Text("Сбросить") }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 4, 3, 2).forEach { v ->
                        val c = gradeColor(v)
                        Button(
                            onClick = { simulated = simulated + (v to calcWeight) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = c.copy(alpha = 0.16f), contentColor = c),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("+$v", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                if (simulated.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        simulated.forEachIndexed { idx, (v, w) ->
                            val c = gradeColor(v)
                            FilterChip(
                                selected = true,
                                onClick = { simulated = simulated.filterIndexed { i, _ -> i != idx } },
                                label = { Text("${v}×$w ✕", color = c, fontWeight = FontWeight.Bold) },
                            )
                        }
                    }
                }
            }
        }

        if (summary.grades.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Все оценки (${summary.grades.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Нажмите, чтобы изменить", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            summary.grades.forEach { g ->
                val ov = overrides[g.id]
                val displayVal = ov?.value ?: g.value
                val displayWeight = ov?.weight ?: g.weight
                val isExcluded = ov?.excluded == true
                val c = gradeColor(displayVal)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { editingGrade = g },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "$displayVal",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isExcluded) MaterialTheme.colorScheme.onSurfaceVariant else c,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(g.reason, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = buildString {
                                    append("${g.date} • Важность ×$displayWeight")
                                    if (ov != null) {
                                        append(if (isExcluded) " • Исключена" else " • Изм. (было ${g.value}×${g.weight})")
                                    }
                                },
                                fontSize = 11.sp,
                                color = if (ov != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    editingGrade?.let { g ->
        val currentOv = overrides[g.id] ?: GradeOverride(g.value, g.weight, false)
        var draftVal by remember(g.id) { mutableIntStateOf(currentOv.value) }
        var draftWeight by remember(g.id) { mutableIntStateOf(currentOv.weight) }
        var draftExcluded by remember(g.id) { mutableStateOf(currentOv.excluded) }

        AlertDialog(
            onDismissRequest = { editingGrade = null },
            title = { Text("Изменить оценку (${g.date})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Значение:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 4, 3, 2).forEach { v ->
                            FilterChip(
                                selected = draftVal == v,
                                onClick = { draftVal = v },
                                label = { Text("$v") },
                            )
                        }
                    }
                    Text("Важность:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(1, 2, 3, 4, 5)) { w ->
                            FilterChip(
                                selected = draftWeight == w,
                                onClick = { draftWeight = w },
                                label = { Text("×$w") },
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Исключить из расчёта", fontSize = 13.sp)
                        Switch(checked = draftExcluded, onCheckedChange = { draftExcluded = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        overrides = if (draftVal == g.value && draftWeight == g.weight && !draftExcluded) {
                            overrides - g.id
                        } else {
                            overrides + (g.id to GradeOverride(draftVal, draftWeight, draftExcluded))
                        }
                        editingGrade = null
                    },
                ) { Text("Применить") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        overrides = overrides - g.id
                        editingGrade = null
                    },
                ) { Text("Сбросить") }
            },
        )
    }
}
