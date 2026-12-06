package ru.dnevnikplus.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import ru.dnevnikplus.app.data.DemoData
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

    val snapshot = remember { DemoData.build() }
    var homework by remember { mutableStateOf(snapshot.homework) }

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
                Box(modifier = Modifier.padding(innerPadding)) {
                    when (activeTab) {
                        MainTab.SCHEDULE -> ScheduleScreen(
                            session = activeSession,
                            schedule = snapshot.schedule,
                            onOpenGrades = { activeTab = MainTab.GRADES },
                            onOpenHomework = { activeTab = MainTab.HOMEWORK },
                        )
                        MainTab.GRADES -> GradesScreen(grades = snapshot.grades)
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
                                activeTab = MainTab.SCHEDULE
                            },
                        )
                    }
                }
            }
        }
    }
}
