package com.obliprabu.lunchbuddy

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Today's planned lunch on the home screen. */
class LunchWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val day = schoolDay(0)
        val lunches = day?.let { Store(context).lunches(it) }.orEmpty()
        val views = RemoteViews(context.packageName, R.layout.widget_lunch)
        views.setTextViewText(R.id.widgetTitle, if (day == null) "Weekend" else "Today's lunch")
        views.setTextViewText(
            R.id.widgetBody,
            when {
                day == null -> "No school lunch today."
                lunches.isEmpty() -> "Nothing planned."
                else -> lunches.joinToString("\n")
            },
        )
        views.setOnClickPendingIntent(
            R.id.widgetRoot,
            PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
        )
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LunchWidget::class.java))
            if (ids.isNotEmpty()) LunchWidget().onUpdate(context, manager, ids)
        }
    }
}
