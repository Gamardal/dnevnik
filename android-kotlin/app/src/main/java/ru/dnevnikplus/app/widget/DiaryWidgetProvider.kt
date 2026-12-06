package ru.dnevnikplus.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import ru.dnevnikplus.app.MainActivity
import ru.dnevnikplus.app.R

class DiaryWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val prefs = context.getSharedPreferences("dnevnik_widget", Context.MODE_PRIVATE)
        val dayTitle = prefs.getString("dayTitle", "Дневник+") ?: "Дневник+"
        val nextSubject = prefs.getString("nextSubject", "Откройте приложение") ?: "Откройте приложение"
        val nextTime = prefs.getString("nextTime", "") ?: ""
        val avg = prefs.getString("avg", "—") ?: "—"

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_diary)
            views.setTextViewText(R.id.widget_day, dayTitle)
            views.setTextViewText(R.id.widget_subject, nextSubject)
            views.setTextViewText(R.id.widget_time, nextTime)
            views.setTextViewText(R.id.widget_avg, "Ср. $avg")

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
    }
}
