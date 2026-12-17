package tw.fridgemates.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class ReminderAlarmTest {
    @Test fun backgroundRefreshUpdatesVisibleCountAndClearsEmptyReminder() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<FridgeMatesApplication>()
        val dao = FoodDatabase.get(app).foods()
        val manager = app.getSystemService(NotificationManager::class.java)
        val prefs = reminderPrefs(app)
        assumeTrue(app.auth?.currentUser == null && dao.observe("local").first().isEmpty())
        assumeTrue(manager.areNotificationsEnabled() && !widgetPreview(app))
        assumeTrue(prefs.all.all { it.key.startsWith("last-local-") && (it.value is String || it.value is Int) })
        val prior = prefs.all
        val rows = List(2) { Food("local", UUID.randomUUID().toString(), "device", "QA", "QA",
            "QA", LocalDate.now().toEpochDay(), false) }
        suspend fun checkCount(n: Int) {
            ReminderAlarm().onReceive(app, Intent(Intent.ACTION_TIME_CHANGED))
            withTimeout(20000) {
                while (true) {
                    val notice = manager.activeNotifications.firstOrNull { it.id == 7 }
                    val body = notice?.notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)
                    if (widgetPrefs(app).getInt("count", -1) == n &&
                        (if (n == 0) notice == null else body?.contains(" $n ") == true)) break
                    delay(100)
                }
            }
        }
        try {
            prefs.edit().clear().putInt("hour", 0).apply()
            dao.upsert(rows.take(1))
            checkCount(1)
            dao.upsert(rows)
            checkCount(2)
            rows.forEach { dao.delete("local", it.id) }
            checkCount(0)
        } finally {
            rows.forEach { dao.delete("local", it.id) }
            val edit = prefs.edit().clear()
            prior.forEach { (key, value) ->
                when (value) {
                    is String -> edit.putString(key, value)
                    is Int -> edit.putInt(key, value)
                    else -> error("Unexpected reminder preference")
                }
            }
            assertTrue(edit.commit())
            armReminder(app)
            requestWidgetUpdate(app)
        }
        assertTrue(dao.observe("local").first().isEmpty())
    }
}
