package ru.dnevnikplus.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONObject
import ru.dnevnikplus.app.MainActivity
import ru.dnevnikplus.app.R
import ru.dnevnikplus.app.worker.GradeSyncWorker
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class DiaryWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_REFRESH -> {
                refreshAllWidgets(context)
                val req = OneTimeWorkRequestBuilder<GradeSyncWorker>()
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                    )
                    .build()
                WorkManager.getInstance(context)
                    .enqueueUniqueWork("dnevnik_widget_manual_sync", ExistingWorkPolicy.REPLACE, req)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_CONFIGURATION_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> {
                refreshAllWidgets(context)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val payloadRaw = prefs.getString("payload_json", null)
        val computed = computeDisplayState(payloadRaw, prefs)

        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            val effectiveHeightDp = when {
                maxOf(minH, maxH) > 0 -> maxOf(minH, maxH)
                else -> 165
            }
            val compact = effectiveHeightDp < 150
            val maxRows = if (effectiveHeightDp < 145) {
                0
            } else {
                ((effectiveHeightDp - 125) / 20).coerceIn(0, 8)
            }

            val views = RemoteViews(context.packageName, R.layout.widget_diary)
            views.setTextViewTextSize(R.id.widget_subject, TypedValue.COMPLEX_UNIT_DIP, if (compact) 13.5f else 15f)
            views.setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_DIP, if (compact) 10.5f else 11.5f)
            views.setTextViewText(R.id.widget_status_badge, computed.statusBadge)
            views.setTextViewText(R.id.widget_day, computed.dayTitle)
            views.setTextViewText(R.id.widget_avg, "★ ${computed.avg}")
            views.setTextViewText(R.id.widget_hero_meta, computed.heroMeta)
            views.setTextViewText(R.id.widget_subject, computed.nextSubject)

            if (computed.heroRoom.isBlank()) {
                views.setViewVisibility(R.id.widget_hero_room, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_hero_room, View.VISIBLE)
                views.setTextViewText(R.id.widget_hero_room, "каб. ${computed.heroRoom}")
            }

            if (computed.nextTime.isBlank()) {
                views.setViewVisibility(R.id.widget_time, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_time, View.VISIBLE)
                views.setTextViewText(R.id.widget_time, computed.nextTime)
            }

            views.removeAllViews(R.id.widget_schedule_list)
            val upcoming = computed.upcomingLessons
            if (maxRows == 0 || upcoming.isEmpty()) {
                views.setViewVisibility(R.id.widget_schedule_list, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_schedule_list, View.VISIBLE)
                val rowsToRender: List<WidgetRowDisplay> = when {
                    upcoming.size <= maxRows -> upcoming.map { l ->
                        WidgetRowDisplay(
                            time = parseClockTime(l.startTime)?.let { it.format(CLOCK_FMT) }
                                ?: "${l.number} ур.",
                            subject = l.subject,
                            room = cleanRoom(l.room),
                        )
                    }
                    maxRows == 1 -> listOf(
                        WidgetRowDisplay(
                            time = "•••",
                            subject = "+ ещё ${upcoming.size} ур.",
                            room = "",
                        ),
                    )
                    else -> {
                        val visibleCount = maxRows - 1
                        val head = upcoming.take(visibleCount).map { l ->
                            WidgetRowDisplay(
                                time = parseClockTime(l.startTime)?.let { it.format(CLOCK_FMT) }
                                    ?: "${l.number} ур.",
                                subject = l.subject,
                                room = cleanRoom(l.room),
                            )
                        }
                        val tailCount = upcoming.size - visibleCount
                        head + WidgetRowDisplay(
                            time = "•••",
                            subject = "+ ещё $tailCount ур.",
                            room = "",
                        )
                    }
                }
                for (item in rowsToRender) {
                    val row = RemoteViews(context.packageName, R.layout.widget_schedule_row)
                    row.setTextViewText(R.id.widget_row_time, item.time)
                    row.setTextViewText(R.id.widget_row_subject, item.subject)
                    row.setTextViewTextSize(R.id.widget_row_time, TypedValue.COMPLEX_UNIT_DIP, 10.5f)
                    row.setTextViewTextSize(R.id.widget_row_subject, TypedValue.COMPLEX_UNIT_DIP, 11.5f)
                    if (item.room.isBlank()) {
                        row.setViewVisibility(R.id.widget_row_room, View.GONE)
                    } else {
                        row.setViewVisibility(R.id.widget_row_room, View.VISIBLE)
                        row.setTextViewText(R.id.widget_row_room, item.room)
                        row.setTextViewTextSize(R.id.widget_row_room, TypedValue.COMPLEX_UNIT_DIP, 9.5f)
                    }
                    views.addView(R.id.widget_schedule_list, row)
                }
            }

            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            val refreshIntent = Intent(context, DiaryWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(
                context,
                1002,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_refresh, refreshPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        computed.nextRefreshMillis?.let { triggerAt ->
            scheduleNextUpdate(context, triggerAt, appWidgetIds)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private data class WidgetLesson(
        val number: Int,
        val subject: String,
        val startTime: String,
        val endTime: String,
        val room: String,
    )

    private data class WidgetDay(
        val date: String,
        val dayTitle: String,
        val lessons: List<WidgetLesson>,
    )

    private data class WidgetRowDisplay(
        val time: String,
        val subject: String,
        val room: String,
    )

    private data class ComputedState(
        val statusBadge: String,
        val dayTitle: String,
        val avg: String,
        val heroMeta: String,
        val nextSubject: String,
        val nextTime: String,
        val heroRoom: String,
        val upcomingLessons: List<WidgetLesson>,
        val nextRefreshMillis: Long?,
    )

    private fun computeDisplayState(
        payloadRaw: String?,
        prefs: android.content.SharedPreferences,
    ): ComputedState {
        if (payloadRaw.isNullOrBlank()) {
            return ComputedState(
                statusBadge = "ДНЕВНИК+",
                dayTitle = prefs.getString("dayTitle", "Дневник+") ?: "Дневник+",
                avg = prefs.getString("avg", "—") ?: "—",
                heroMeta = "НЕТ ДАННЫХ",
                nextSubject = prefs.getString("nextSubject", "Войдите в аккаунт") ?: "Войдите в аккаунт",
                nextTime = prefs.getString("nextTime", "") ?: "",
                heroRoom = "",
                upcomingLessons = emptyList(),
                nextRefreshMillis = null,
            )
        }

        val root = runCatching { JSONObject(payloadRaw) }.getOrNull() ?: return ComputedState(
            statusBadge = "ДНЕВНИК+",
            dayTitle = "Дневник+",
            avg = "—",
            heroMeta = "ОШИБКА КЭША",
            nextSubject = "Откройте приложение",
            nextTime = "",
            heroRoom = "",
            upcomingLessons = emptyList(),
            nextRefreshMillis = null,
        )

        val avg = root.optString("avg", "—").ifBlank { "—" }
        val daysArr = root.optJSONArray("days")
        val days = mutableListOf<WidgetDay>()
        if (daysArr != null) {
            for (i in 0 until daysArr.length()) {
                val d = daysArr.optJSONObject(i) ?: continue
                val lArr = d.optJSONArray("lessons") ?: continue
                val lessons = mutableListOf<WidgetLesson>()
                for (j in 0 until lArr.length()) {
                    val l = lArr.optJSONObject(j) ?: continue
                    lessons.add(
                        WidgetLesson(
                            number = l.optInt("number", j + 1),
                            subject = l.optString("subject", ""),
                            startTime = l.optString("startTime", ""),
                            endTime = l.optString("endTime", ""),
                            room = l.optString("room", ""),
                        ),
                    )
                }
                if (lessons.isNotEmpty()) {
                    days.add(WidgetDay(d.optString("date", ""), d.optString("dayTitle", ""), lessons))
                }
            }
        }

        if (days.isEmpty()) {
            return ComputedState("ДНЕВНИК+", "Расписание", avg, "НЕТ УРОКОВ", "Уроки не найдены", "", "", emptyList(), null)
        }

        val todayDate = LocalDate.now()
        val today = todayDate.toString()
        val nowTime = LocalTime.now()
        val todayDay = days.firstOrNull { it.date == today }
        val nextSchoolDay = days.firstOrNull { it.date > today }

        val todayRemaining = todayDay?.lessons?.filter { l ->
            val endClock = parseClockTime(l.endTime) ?: parseClockTime(l.startTime)
            if (endClock != null) {
                endClock.isAfter(nowTime)
            } else {
                nowTime.isBefore(LocalTime.of(16, 0))
            }
        }.orEmpty()

        val useToday = todayDay != null && todayRemaining.isNotEmpty()
        val targetDay = if (useToday) todayDay!! else (nextSchoolDay ?: days.last())
        val displayLessons = if (useToday) todayRemaining else targetDay.lessons
        val targetDate = runCatching { LocalDate.parse(targetDay.date) }.getOrNull()

        val statusBadge = when {
            useToday -> "СЕГОДНЯ"
            targetDate == todayDate.plusDays(1) -> "ЗАВТРА"
            else -> "ДАЛЕЕ"
        }

        val formattedDay = targetDate?.format(
            DateTimeFormatter.ofPattern("EE, d MMM", Locale.forLanguageTag("ru")),
        )?.replace(".", "") ?: targetDay.dayTitle
        val dayTitle = "$formattedDay · ${targetDay.lessons.size} ур."

        val first = displayLessons.firstOrNull()
        val firstStartClock = first?.let { parseClockTime(it.startTime) }
        val firstEndClock = first?.let { parseClockTime(it.endTime) }
        val isCurrentLesson = useToday &&
            firstStartClock != null &&
            firstEndClock != null &&
            !nowTime.isBefore(firstStartClock) &&
            nowTime.isBefore(firstEndClock)

        val heroMeta = if (first != null) {
            val stateWord = when {
                isCurrentLesson -> "СЕЙЧАС"
                useToday -> "ДАЛЕЕ"
                else -> "ПЕРВЫЙ"
            }
            "${first.number} УР. · $stateWord"
        } else {
            "РАСПИСАНИЕ"
        }

        val nextSubject = first?.subject ?: "Нет уроков"
        val timeRange = listOf(
            firstStartClock?.format(CLOCK_FMT) ?: first?.startTime?.takeIf { parseClockTime(it) != null }.orEmpty(),
            firstEndClock?.format(CLOCK_FMT) ?: first?.endTime?.takeIf { parseClockTime(it) != null }.orEmpty(),
        ).filter { it.isNotBlank() }.joinToString(" – ")
        val heroRoom = first?.let { cleanRoom(it.room) }.orEmpty()
        val upcomingLessons = displayLessons.drop(1)

        val refreshMillis = if (useToday && first != null) {
            val triggerClock = firstEndClock ?: firstStartClock
            triggerClock?.let { clock ->
                LocalDateTime.of(todayDate, clock)
                    .plusSeconds(5)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }
        } else {
            runCatching {
                todayDate.plusDays(1).atTime(0, 5)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull()
        }

        return ComputedState(
            statusBadge = statusBadge,
            dayTitle = dayTitle,
            avg = avg,
            heroMeta = heroMeta,
            nextSubject = nextSubject,
            nextTime = timeRange,
            heroRoom = heroRoom,
            upcomingLessons = upcomingLessons,
            nextRefreshMillis = refreshMillis,
        )
    }

    private fun scheduleNextUpdate(context: Context, triggerAtMillis: Long, appWidgetIds: IntArray) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, DiaryWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, appWidgetIds)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pi)
        }
    }

    companion object {
        private const val PREFS_NAME = "dnevnik_widget"
        private const val ACTION_WIDGET_REFRESH = "ru.dnevnikplus.app.ACTION_WIDGET_REFRESH"
        private val CLOCK_REGEX = Regex("([01]?[0-9]|2[0-3]):([0-5][0-9])")
        private val CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm")

        fun parseClockTime(raw: String?): LocalTime? {
            if (raw.isNullOrBlank()) return null
            val match = CLOCK_REGEX.find(raw) ?: return null
            val hour = match.groupValues[1].toIntOrNull() ?: return null
            val minute = match.groupValues[2].toIntOrNull() ?: return null
            return runCatching { LocalTime.of(hour, minute) }.getOrNull()
        }

        private fun cleanRoom(raw: String?): String {
            val cleaned = raw?.trim().orEmpty()
            return if (cleaned.isBlank() || cleaned == "—" || cleaned == "-") "" else cleaned
        }

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DiaryWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                DiaryWidgetProvider().onUpdate(context, manager, ids)
            }
        }

        fun clearAndRefresh(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
            refreshAllWidgets(context)
        }
    }
}
