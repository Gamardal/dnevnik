package ru.dnevnikplus.app

import android.os.Bundle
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DnevnikPlusTheme {
                DnevnikPlusRoot()
            }
        }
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
    var session by remember { mutableStateOf<AuthSession?>(null) }
    var gosuslugiTarget by remember { mutableStateOf<Pair<RegionConfig, String>?>(null) }
    var activeTab by remember { mutableStateOf(MainTab.SCHEDULE) }

    var snapshot by remember { mutableStateOf(DiarySnapshot(emptyList(), emptyList(), emptyList())) }
    var homework by remember { mutableStateOf(snapshot.homework) }
    var isLoadingData by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showLivePortal by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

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
                snapshot = res.snapshot
                homework = res.snapshot.homework
                loadError = res.errorMessage
                if (!res.studentName.isNullOrBlank()) {
                    session = activeSession.copy(
                        studentName = res.studentName,
                        schoolName = res.schoolName ?: activeSession.schoolName,
                        className = res.className ?: activeSession.className,
                    )
                }
            }
            isLoadingData = false
        }
    }

    LaunchedEffect(session?.systemId, session?.isDemo, session?.cookies, session?.accessToken) {
        val active = session ?: return@LaunchedEffect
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
                                TextButton(onClick = { showLivePortal = false }) {
                                    Text("Назад")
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
                                        homework = homework.map {
                                            if (it.id == hwId) it.copy(isCompleted = !it.isCompleted) else it
                                        }
                                    },
                                )
                                MainTab.PROFILE -> ProfileScreen(
                                    session = activeSession,
                                    onLogout = {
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
