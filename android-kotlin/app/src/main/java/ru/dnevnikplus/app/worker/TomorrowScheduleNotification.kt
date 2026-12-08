package ru.dnevnikplus.app.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ru.dnevnikplus.app.MainActivity
import ru.dnevnikplus.app.model.DaySchedule
import java.time.LocalDateTime
import java.time.LocalTime

internal object TomorrowScheduleNotification {
    private const val CHANNEL_ID = "tomorrow_schedule"
    private const val NOTIFICATION_ID = 2100

    private fun preferences(context: Context) =
        context.getSharedPreferences("dnevnik_schedule_notifications", Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = preferences(context).getBoolean("enabled", true)

    fun setEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean("enabled", enabled).apply()
        if (!enabled) cancel(context)
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    fun showIfDue(context: Context, schedule: List<DaySchedule>) {
        val now = LocalDateTime.now()
        if (now.toLocalTime() < LocalTime.of(20, 0) || !isEnabled(context)) return

        val tomorrow = now.toLocalDate().plusDays(1).toString()
        val prefs = preferences(context)
        if (prefs.getString("last_notified_date", null) == tomorrow) return
        val lessons = schedule.firstOrNull { it.date == tomorrow }?.lessons.orEmpty()
        if (lessons.isEmpty() || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Расписание на завтра", NotificationManager.IMPORTANCE_DEFAULT),
        )
        if (manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return

        val lines = lessons.joinToString("\n") { lesson ->
            val start = lesson.startTime.takeIf { it.matches(Regex("[0-9]{1,2}:[0-9]{2}")) }
            listOfNotNull(start, lesson.subject, lesson.room.takeUnless { it.isBlank() || it == "—" })
                .joinToString(" · ")
        }
        val openDiary = PendingIntent.getActivity(
            context, NOTIFICATION_ID, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_today)
            .setContentTitle("Расписание на завтра")
            .setContentText(lines.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines))
            .setContentIntent(openDiary)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .build()

        try {
            manager.notify(NOTIFICATION_ID, notification)
            prefs.edit().putString("last_notified_date", tomorrow).apply()
        } catch (_: SecurityException) {
            // Notification permission can be revoked while the background sync runs.
        }
    }
}
