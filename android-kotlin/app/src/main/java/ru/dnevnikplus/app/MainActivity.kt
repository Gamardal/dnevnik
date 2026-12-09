package ru.dnevnikplus.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import ru.dnevnikplus.app.data.SessionStorage
import ru.dnevnikplus.app.model.Grade
import ru.dnevnikplus.app.model.GradeUtils
import ru.dnevnikplus.app.widget.DiaryWidgetProvider
import ru.dnevnikplus.app.worker.GradeSyncWorker
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.viewinterop.AndroidView
import ru.dnevnikplus.app.data.DemoData
import ru.dnevnikplus.app.data.DiarySnapshot
import ru.dnevnikplus.app.data.DnevnikRuRepository
import ru.dnevnikplus.app.model.AuthSession
import ru.dnevnikplus.app.model.RegionConfig
import ru.dnevnikplus.app.model.RegionSystemId
import ru.dnevnikplus.app.ui.screens.*
import ru.dnevnikplus.app.ui.theme.DnevnikPlusTheme

class MainActivity : ComponentActivity() {
    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            DnevnikPlusTheme {
                DnevnikPlusRoot()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ru.dnevnikplus.app.data.AppUpdater.resumePendingInstallIfPermitted(this)
    }
}

private enum class MainTab(val label: String) {
    SCHEDULE("Расписание"),
    GRADES("Оценки"),
    HOMEWORK("Задания"),
    PROFILE("Профиль"),
}

@Composable
private fun DnevnikPlusRoot() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var session by remember { mutableStateOf(SessionStorage.load(context)) }
    var gosuslugiTarget by remember { mutableStateOf<Pair<RegionConfig, String>?>(null) }
    var activeTab by remember { mutableStateOf(MainTab.SCHEDULE) }

    var snapshot by remember { mutableStateOf(DiarySnapshot(emptyList(), emptyList(), emptyList())) }
    var homework by remember { mutableStateOf(snapshot.homework) }
    var isLoadingData by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showLivePortal by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<ru.dnevnikplus.app.data.AppUpdateInfo?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        availableUpdate = ru.dnevnikplus.app.data.AppUpdater.checkAndDownloadUpdate(context)
    }

    availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            title = { Text("Доступно обновление ${update.version}") },
            text = { Text("Новая версия Дневник+ уже скачана в фоне и готова к установке без потери данных.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        ru.dnevnikplus.app.data.AppUpdater.installApk(context, update.apkFile)
                        availableUpdate = null
                    },
                ) {
                    Text("Установить")
                }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }) {
                    Text("Позже")
                }
            },
        )
    }

    fun refreshSessionData(activeSession: AuthSession) {
        scope.launch {
            isLoadingData = true
            loadError = null
            if (activeSession.isDemo) {
                val demo = DemoData.build()
                snapshot = demo
                homework = demo.homework
            } else {
                val res = DnevnikRuRepository.fetchLive(activeSession)
                val mergedHw = ru.dnevnikplus.app.data.DiaryCache.applyCompletedHomework(context, res.snapshot.homework)
                val freshSnapshot = res.snapshot.copy(homework = mergedHw)
                val hasFreshData = freshSnapshot.schedule.isNotEmpty() || freshSnapshot.grades.isNotEmpty()
                if (hasFreshData) {
                    snapshot = freshSnapshot
                    homework = mergedHw
                    ru.dnevnikplus.app.data.DiaryCache.save(context, freshSnapshot)
                    notifyNewGradesAndroid(context, freshSnapshot.grades)
                    syncWidgetAndroid(context, freshSnapshot)
                    ru.dnevnikplus.app.worker.TomorrowScheduleNotification.showIfDue(context, freshSnapshot.schedule)
                }
                loadError = res.errorMessage
                if (!res.studentName.isNullOrBlank()) {
                    val updated = activeSession.copy(
                        studentName = res.studentName,
                        schoolName = res.schoolName ?: activeSession.schoolName,
                        className = res.className ?: activeSession.className,
                    )
                    session = updated
                    SessionStorage.save(context, updated)
                }
            }
            isLoadingData = false
        }
    }

    LaunchedEffect(session?.systemId, session?.isDemo, session?.cookies, session?.accessToken) {
        val active = session ?: return@LaunchedEffect
        SessionStorage.save(context, active)
        if (!active.isDemo) {
            ru.dnevnikplus.app.data.DiaryCache.load(context)?.let { cached ->
                if (snapshot.schedule.isEmpty() && cached.schedule.isNotEmpty()) {
                    val mergedHw = ru.dnevnikplus.app.data.DiaryCache.applyCompletedHomework(context, cached.homework)
                    val mergedCached = cached.copy(homework = mergedHw)
                    snapshot = mergedCached
                    homework = mergedHw
                    syncWidgetAndroid(context, mergedCached)
                }
            }
            GradeSyncWorker.schedule(context)
        }
        refreshSessionData(active)
    }

    when {
        gosuslugiTarget != null -> {
            val (region, serverUrl) = gosuslugiTarget!!
            GosuslugiAuthScreen(
                region = region,
                customServerUrl = serverUrl,
                onBack = { gosuslugiTarget = null },
                onAuthenticated = { newSession ->
                    session = newSession
                    gosuslugiTarget = null
                },
            )
        }
        session == null -> {
            LoginScreen(
                onGosuslugiLogin = { region, serverUrl ->
                    gosuslugiTarget = region to serverUrl
                },
                onDemoLogin = { region ->
                    session = AuthSession(
                        systemId = RegionSystemId.DEMO,
                        regionName = "${region.shortName} (Демо)",
                        studentName = "Алексей Смирнов",
                        schoolName = "Гимназия №1",
                        className = "9 «А» класс",
                        isDemo = true,
                    )
                },
            )
        }
        else -> {
            val activeSession = session!!
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = activeTab == MainTab.SCHEDULE,
                            onClick = { activeTab = MainTab.SCHEDULE },
                            icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                            label = { Text(MainTab.SCHEDULE.label) },
                        )
                        NavigationBarItem(
                            selected = activeTab == MainTab.GRADES,
                            onClick = { activeTab = MainTab.GRADES },
                            icon = { Icon(Icons.Default.Grade, contentDescription = null) },
                            label = { Text(MainTab.GRADES.label) },
                        )
                        NavigationBarItem(
                            selected = activeTab == MainTab.HOMEWORK,
                            onClick = { activeTab = MainTab.HOMEWORK },
                            icon = { Icon(Icons.Default.Description, contentDescription = null) },
                            label = { Text(MainTab.HOMEWORK.label) },
                        )
                        NavigationBarItem(
                            selected = activeTab == MainTab.PROFILE,
                            onClick = { activeTab = MainTab.PROFILE },
                            icon = { Icon(Icons.Default.Person, contentDescription = null) },
                            label = { Text(MainTab.PROFILE.label) },
                        )
                    }
                },
            ) { innerPadding ->
                Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                    if (isLoadingData) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (!loadError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = loadError!!,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                )
                                TextButton(onClick = { showLivePortal = true }) {
                                    Text("Портал")
                                }
                            }
                        }
                    }
                    if (showLivePortal) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Живой портал (${activeSession.regionName})", fontSize = 14.sp)
                                TextButton(
                                    onClick = {
                                        val cm = android.webkit.CookieManager.getInstance()
                                        val merged = listOf(
                                            "https://dnevnik.ru",
                                            "https://schools.dnevnik.ru",
                                            "https://login.dnevnik.ru",
                                        ).mapNotNull { cm.getCookie(it) }
                                            .filter { it.isNotBlank() }
                                            .joinToString("; ")
                                        if (merged.isNotBlank()) {
                                            val updated = activeSession.copy(cookies = merged)
                                            session = updated
                                            SessionStorage.save(context, updated)
                                            refreshSessionData(updated)
                                        }
                                        showLivePortal = false
                                    },
                                ) {
                                    Text("Готово")
                                }
                            }
                            AndroidView(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        webViewClient = WebViewClient()
                                        val portalUrl = when (activeSession.systemId) {
                                            RegionSystemId.DNEVNIK_RU -> "https://dnevnik.ru/userfeed"
                                            else -> activeSession.serverUrl ?: "https://dnevnik.ru/userfeed"
                                        }
                                        loadUrl(portalUrl)
                                    }
                                },
                            )
                        }
                    } else {
                        Box(modifier = Modifier.weight(1f)) {
                            when (activeTab) {
                                MainTab.SCHEDULE -> ScheduleScreen(
                                    session = activeSession,
                                    schedule = snapshot.schedule,
                                    onOpenGrades = { activeTab = MainTab.GRADES },
                                    onOpenHomework = { activeTab = MainTab.HOMEWORK },
                                    onRefresh = { refreshSessionData(activeSession) },
                                    onOpenLivePortal = { showLivePortal = true },
                                )
                                MainTab.GRADES -> GradesScreen(grades = snapshot.grades, allSubjects = snapshot.allSubjects)
                                MainTab.HOMEWORK -> HomeworkScreen(
                                    session = activeSession,
                                    homework = homework,
                                    onToggleCompleted = { hwId ->
                                        val updated = homework.map {
                                            if (it.id == hwId) {
                                                val next = !it.isCompleted
                                                if (!activeSession.isDemo) {
                                                    ru.dnevnikplus.app.data.DiaryCache.setHomeworkCompleted(context, hwId, next)
                                                }
                                                it.copy(isCompleted = next)
                                            } else {
                                                it
                                            }
                                        }
                                        homework = updated
                                        snapshot = snapshot.copy(homework = updated)
                                        if (!activeSession.isDemo) {
                                            ru.dnevnikplus.app.data.DiaryCache.save(context, snapshot)
                                        }
                                    },
                                )
                                MainTab.PROFILE -> ProfileScreen(
                                    session = activeSession,
                                    onLogout = {
                                        SessionStorage.clear(context)
                                        GradeSyncWorker.cancel(context)
                                        ru.dnevnikplus.app.data.DiaryCache.clearAll(context)
                                        DiaryWidgetProvider.clearAndRefresh(context)
                                        ru.dnevnikplus.app.worker.TomorrowScheduleNotification.cancel(context)
                                        session = null
                                        snapshot = DiarySnapshot(emptyList(), emptyList(), emptyList())
                                        homework = emptyList()
                                        loadError = null
                                        showLivePortal = false
                                        activeTab = MainTab.SCHEDULE
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun notifyNewGradesAndroid(context: Context, grades: List<Grade>) {
    if (grades.isEmpty()) return
    val prefs = context.getSharedPreferences("dnevnik_grades_prefs", Context.MODE_PRIVATE)
    val known = prefs.getStringSet("known_ids", null)
    val currentIds = grades.map { it.id }.toSet()
    if (known == null) {
        prefs.edit().putStringSet("known_ids", currentIds).apply()
        return
    }
    val newGrades = grades.filter { it.id !in known }
    if (newGrades.isEmpty()) return
    prefs.edit().putStringSet("known_ids", known + currentIds).apply()

    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val ch = NotificationChannel("grades_channel", "Новые оценки", NotificationManager.IMPORTANCE_DEFAULT)
        manager.createNotificationChannel(ch)
    }
    newGrades.take(5).forEachIndexed { idx, g ->
        val notif = NotificationCompat.Builder(context, "grades_channel")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Новая оценка: ${g.value} по «${g.subject}»")
            .setContentText("${g.reason} • Важность ×${g.weight}")
            .setAutoCancel(true)
            .build()
        manager.notify(2000 + idx, notif)
    }
}

internal fun syncWidgetAndroid(context: Context, snapshot: DiarySnapshot) {
    val today = LocalDate.now().toString()
    val nowHHMM = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))

    val todayDay = snapshot.schedule.firstOrNull { it.date == today && it.lessons.isNotEmpty() }
    val targetDay = if (todayDay != null) {
        val lastEnd = todayDay.lessons.lastOrNull()?.endTime?.ifBlank { todayDay.lessons.lastOrNull()?.startTime ?: "23:59" } ?: "23:59"
        if (nowHHMM < lastEnd) todayDay else snapshot.schedule.firstOrNull { it.date > today && it.lessons.isNotEmpty() } ?: todayDay
    } else {
        snapshot.schedule.firstOrNull { it.date > today && it.lessons.isNotEmpty() } ?: snapshot.schedule.lastOrNull()
    }

    val upcomingLessons = if (targetDay?.date == today) {
        targetDay.lessons.filter { (it.endTime.ifBlank { it.startTime }) > nowHHMM }
            .ifEmpty { targetDay.lessons }
    } else {
        targetDay?.lessons.orEmpty()
    }

    val firstLesson = upcomingLessons.firstOrNull()
    val extraLines = upcomingLessons.drop(1).take(2).joinToString("\n") { l ->
        val t = l.startTime.ifBlank { "${l.number} ур." }
        "$t • ${l.subject}"
    }

    val isNextDay = (targetDay?.date ?: today) > today
    val dayTitle = (if (isNextDay) "След. • " else "") + (targetDay?.dayOfWeek ?: "Дневник+")
    val avg = GradeUtils.calculateWeightedAverage(snapshot.grades)
    val avgStr = if (avg > 0) String.format(Locale.US, "%.2f", avg) else "—"
    val firstTime = listOfNotNull(firstLesson?.startTime, firstLesson?.endTime).filter { it.isNotBlank() }.joinToString(" – ")
    val detailsText = listOf(firstTime, extraLines).filter { it.isNotBlank() }.joinToString("\n")

    val upcomingDays = snapshot.schedule.filter { it.date >= today && it.lessons.isNotEmpty() }.take(14)
    val daysJson = org.json.JSONArray()
    for (day in upcomingDays) {
        val lessonsJson = org.json.JSONArray()
        for (l in day.lessons) {
            lessonsJson.put(
                org.json.JSONObject().apply {
                    put("number", l.number)
                    put("subject", l.subject)
                    put("startTime", l.startTime)
                    put("endTime", l.endTime)
                    put("room", l.room)
                },
            )
        }
        daysJson.put(
            org.json.JSONObject().apply {
                put("date", day.date)
                put("dayTitle", day.dayOfWeek)
                put("lessons", lessonsJson)
            },
        )
    }
    val payloadJson = org.json.JSONObject().apply {
        put("avg", avgStr)
        put("days", daysJson)
    }.toString()

    context.getSharedPreferences("dnevnik_widget", Context.MODE_PRIVATE).edit()
        .putString("dayTitle", dayTitle)
        .putString("nextSubject", firstLesson?.subject ?: "Нет уроков")
        .putString("nextTime", detailsText)
        .putString("avg", avgStr)
        .putString("payload_json", payloadJson)
        .apply()

    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, DiaryWidgetProvider::class.java))
    if (ids.isNotEmpty()) {
        DiaryWidgetProvider().onUpdate(context, manager, ids)
        val intent = Intent(context, DiaryWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        }
        context.sendBroadcast(intent)
    }
}
