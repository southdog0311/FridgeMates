package tw.fridgemates.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.ZonedDateTime

internal fun nextRefresh(now: ZonedDateTime, hour: Int, quietEnd: Int?): ZonedDateTime =
    listOfNotNull(0, hour, quietEnd).minOf { target ->
        fun at(offset: Long) = now.toLocalDate().plusDays(offset).atTime(target, 0).atZone(now.zone)
        at(0).takeIf { it > now } ?: at(1)
    }

internal fun armReminder(context: Context) {
    val prefs = reminderPrefs(context)
    val alarm = context.getSystemService(AlarmManager::class.java)
    val intent = PendingIntent.getBroadcast(context, 12, Intent(context, ReminderAlarm::class.java).setAction(REFRESH),
        PendingIntent.FLAG_IMMUTABLE)
    if (!prefs.getBoolean("enabled", true) && !PantryWidget.isInstalled(context)) {
        alarm.cancel(intent)
        return
    }
    val end = if (prefs.getBoolean("quiet", false)) prefs.getInt("until", 8) else null
    val next = nextRefresh(ZonedDateTime.now(), prefs.getInt("hour", 9), end)
    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), intent)
}

private const val REFRESH = "tw.fridgemates.app.SCHEDULED_REFRESH"

class ReminderAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(REFRESH, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) return
        scheduleReminders(context)
        requestWidgetUpdate(context)
    }
}
