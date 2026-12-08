package ru.dnevnikplus.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import ru.dnevnikplus.app.MainActivity
import ru.dnevnikplus.app.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class DiaryWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intent.action == Intent.ACTION_BOOT_COMPLETED
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                android.content.ComponentName(context, DiaryWidgetProvider::class.java),
            )
            if (ids.isNotEmpty()) {
                onUpdate(context, manager, ids)
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val prefs = context.getSharedPreferences("dnevnik_widget", Context.MODE_PRIVATE)
        val payloadRaw = prefs.getString("payload_json", null)
        val computed = computeDisplayState(payloadRaw, prefs)

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_diary)
            val height = appWidgetManager.getAppWidgetOptions(appWidgetId)
                .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val tall = height >= 160
            val headerHeight = if (tall) 82 else 62
            val rowHeight = if (tall) 21 else 16
            val rowCount = ((height - headerHeight) / rowHeight).coerceIn(0, 6)
            views.setTextViewTextSize(R.id.widget_subject, TypedValue.COMPLEX_UNIT_SP, if (tall) 17f else 14f)
            views.setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_SP, if (tall) 13f else 11f)
            views.setTextViewTextSize(R.id.widget_schedule_list, TypedValue.COMPLEX_UNIT_SP, if (tall) 14f else 11f)
            views.setTextViewText(R.id.widget_day, computed.dayTitle)
            views.setTextViewText(R.id.widget_avg, "Ср. ${computed.avg}")
            views.setTextViewText(R.id.widget_subject, computed.nextSubject)
            views.setTextViewText(R.id.widget_time, computed.nextTime)
            val schedule = computed.scheduleLines.lineSequence().take(rowCount).joinToString("\n")
            if (schedule.isBlank()) {
                views.setViewVisibility(R.id.widget_schedule_list, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_schedule_list, View.VISIBLE)
                views.setTextViewText(R.id.widget_schedule_list, schedule)
            }

            val intent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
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
        newOptions: android.os.Bundle?,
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

    private data class ComputedState(
        val dayTitle: String,
        val avg: String,
        val nextSubject: String,
        val nextTime: String,
        val scheduleLines: String,
        val nextRefreshMillis: Long?,
    )

    private fun computeDisplayState(
        payloadRaw: String?,
        prefs: android.content.SharedPreferences,
    ): ComputedState {
        if (payloadRaw.isNullOrBlank()) {
            return ComputedState(
                dayTitle = prefs.getString("dayTitle", "Дневник+") ?: "Дневник+",
                avg = prefs.getString("avg", "—") ?: "—",
                nextSubject = prefs.getString("nextSubject", "Откройте приложение") ?: "Откройте приложение",
                nextTime = prefs.getString("nextTime", "") ?: "",
                scheduleLines = "",
                nextRefreshMillis = null,
            )
        }

        val root = runCatching { JSONObject(payloadRaw) }.getOrNull() ?: return ComputedState(
            dayTitle = "Дневник+",
            avg = "—",
            nextSubject = "Откройте приложение",
            nextTime = "",
            scheduleLines = "",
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
            return ComputedState("Дневник+", avg, "Нет уроков", "", "", null)
        }

        val today = LocalDate.now().toString()
        val nowTime = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
        val todayDay = days.firstOrNull { it.date == today }
        val nextSchoolDay = days.firstOrNull { it.date > today }

        val todayRemaining = todayDay?.lessons?.filter {
            val end = it.endTime.ifBlank { it.startTime.ifBlank { "23:59" } }
            end > nowTime
        }.orEmpty()

        val useToday = todayDay != null && todayRemaining.isNotEmpty()
        val targetDay = if (useToday) todayDay!! else (nextSchoolDay ?: days.last())
        val displayLessons = if (useToday) todayRemaining else targetDay.lessons
        val headerDay = runCatching {
            LocalDate.parse(targetDay.date).format(
                DateTimeFormatter.ofPattern("EE dd.MM", java.util.Locale.forLanguageTag("ru")),
            )
        }.getOrDefault(targetDay.dayTitle)

        val first = displayLessons.firstOrNull()
        val nextSubject = first?.subject ?: "Нет уроков"
        val timeRange = listOf(first?.startTime.orEmpty(), first?.endTime.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" – ")
        val roomSuffix = first?.room?.takeIf { it.isNotBlank() && it != "—" }?.let { " • $it" }.orEmpty()
        val nextTime = "$timeRange$roomSuffix"

        val scheduleLines = displayLessons.drop(1).take(6).joinToString("\n") { l ->
            val t = l.startTime.ifBlank { "${l.number} ур." }
            val rm = if (l.room.isNotBlank() && l.room != "—") " (${l.room})" else ""
            "$t  ${l.subject}$rm"
        }

        val refreshMillis = if (useToday && first != null) {
            val endStr = first.endTime.ifBlank { first.startTime }
            runCatching {
                val endTime = LocalTime.parse(endStr, DateTimeFormatter.ofPattern("HH:mm"))
                LocalDateTime.of(LocalDate.now(), endTime)
                    .plusSeconds(5)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull()
        } else {
            runCatching {
                LocalDate.now().plusDays(1).atTime(0, 5)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull()
        }

        return ComputedState(headerDay, avg, nextSubject, nextTime, scheduleLines, refreshMillis)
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
}
