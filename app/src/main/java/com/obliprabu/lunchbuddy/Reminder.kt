package com.obliprabu.lunchbuddy

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

/** The school day [daysAhead] from now, or null at the weekend. */
fun schoolDay(daysAhead: Int): String? {
    val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, daysAhead) }.get(Calendar.DAY_OF_WEEK)
    return LunchPicker.DAYS.getOrNull(day - Calendar.MONDAY)
}

/** A notification around 6 pm with tomorrow's planned lunch. */
object Reminder {
    private const val CHANNEL = "lunch"

    private fun alarm(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context, on: Boolean) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (!on) return alarms.cancel(alarm(context))
        val at = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 18)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        alarms.setInexactRepeating(AlarmManager.RTC_WAKEUP, at.timeInMillis, AlarmManager.INTERVAL_DAY, alarm(context))
    }

    fun show(context: Context) {
        val day = schoolDay(1) ?: return
        val lunches = Store(context).lunches(day)
        if (lunches.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "Lunch reminders", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val note = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_meals)
            .setContentTitle("Tomorrow's lunch")
            .setContentText(lunches.joinToString(", ") + ". Do you have everything?")
            .setStyle(NotificationCompat.BigTextStyle())
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(1, note)
        } catch (e: SecurityException) {
            // Notifications were switched off for the app.
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Alarms are forgotten when the phone restarts, so set it again.
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Reminder.schedule(context, Store(context).remind)
        else Reminder.show(context)
    }
}
