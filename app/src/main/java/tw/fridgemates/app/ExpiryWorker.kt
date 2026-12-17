package tw.fridgemates.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.Source
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import java.time.LocalDateTime

class ExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FridgeMatesApplication
        val prefs = reminderPrefs(applicationContext)
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val notificationsEnabled = prefs.getBoolean("enabled", true) && manager.areNotificationsEnabled()
        if (!notificationsEnabled) listOf(7, 8, 9).forEach { manager.cancel(it) }
        if (!notificationsEnabled && !PantryWidget.isInstalled(applicationContext)) return Result.success()
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val horizon = today.toEpochDay() + prefs.getInt("days", 3)
        if (widgetPreview(applicationContext)) {
            val demo = FoodDatabase.get(applicationContext).foods().observe(DEMO_SCOPE).first()
            val demoDay = today.toEpochDay()
            storeWidgetSnapshot(applicationContext, WidgetSnapshot.fromFoods(demo, demoDay,
                demoDay + prefs.getInt("days", 3)), demo = true)
        }
        val uid = app.auth?.currentUser?.uid
        val upcoming = mutableListOf<Pair<Long, String>>()
        var lines = emptyList<String>()
        var due = 0
        var expired = 0
        var clean = 0
        var mentions = 0
        var latestMention = 0L
        val mentionKey = "last-mention-" + (uid ?: "local")
        try {
            val remote = app.firestore
            if (remote == null || uid == null) {
                val foods = FoodDatabase.get(applicationContext).foods().observe("local").first()
                val snapshot = WidgetSnapshot.fromFoods(foods, today.toEpochDay(), horizon)
                lines = snapshot.lines
                due = snapshot.soon
                expired = snapshot.expired
            } else {
                val groups = remote.collection("groups").whereArrayContains("members", uid).get(Source.SERVER).await()
                for (group in groups.documents) {
                    val schedule = if (notificationsEnabled) group.reference.collection("board").document("schedule").get(Source.SERVER).await() else null
                    val scheduledDay = "一二三四五六日"[today.dayOfWeek.value - 1].toString()
                    val checkClean = schedule?.getString("text") == scheduledDay &&
                        now.hour >= (schedule?.getString("value")?.toIntOrNull() ?: 24)
                    val noticeRows = if (notificationsEnabled) group.reference.collection("board")
                        .whereGreaterThan("at", maxOf(prefs.getLong(mentionKey, 0), System.currentTimeMillis() - 86400000L))
                        .get(Source.SERVER).await().documents
                        .filter { it.getString("kind") in listOf("notice", "ask") }
                        .groupBy { it.getString("text") } else emptyMap()
                    for (food in group.reference.collection("foods").whereEqualTo("ownerId", uid).get(Source.SERVER).await()) {
                        if (food.getBoolean("trashed") == true || (food.getString("state") ?: "active") != "active") continue
                        val day = food.getLong("expiryDay") ?: continue
                        if (day in today.toEpochDay()..horizon) {
                            due++
                            upcoming.add(day to food.getString("name").orEmpty())
                        }
                        if (day < today.toEpochDay()) expired++
                        val foodMentions = noticeRows[food.id].orEmpty()
                        mentions += foodMentions.size
                        latestMention = maxOf(latestMention, foodMentions.maxOfOrNull { it.getLong("at") ?: 0 } ?: 0)
                        val changed = maxOf(food.getLong("editedAt") ?: 0, food.getLong("createdAt") ?: 0,
                            ((food.get("history") as? List<*>)?.lastOrNull() as? Map<*, *>)?.get("atMillis") as? Long ?: 0)
                        if (checkClean && (day < today.toEpochDay() || changed in 1 until System.currentTimeMillis() - 2592000000L)) clean++
                    }
                }
                if (app.auth?.currentUser?.uid != uid) return Result.success()
            }
        } catch (_: com.google.firebase.firestore.FirebaseFirestoreException) {
            return Result.retry()
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if (app.auth?.currentUser?.uid != uid) return Result.success()
        storeWidgetSnapshot(applicationContext, WidgetSnapshot(due, expired,
            if (uid == null) lines else widgetLines(upcoming, today.toEpochDay(), horizon)), owner = uid)
        if (!notificationsEnabled) return Result.success()
        val start = prefs.getInt("from", 22)
        val end = prefs.getInt("until", 8)
        val quiet = isQuietHour(now.hour, start, end)
        val muted = prefs.getBoolean("quiet", false) && quiet
        manager.createNotificationChannel(NotificationChannel("expiry", "到期與清櫃提醒", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = PendingIntent.getActivity(applicationContext, 0, Intent(applicationContext, MainActivity::class.java)
            .putExtra("shortcut", "alerts").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun show(id: Int, count: Int, title: String, summary: String, onceDaily: Boolean = true) {
            val key = "last-" + (uid ?: "local") + "-" + id
            if (count == 0) { manager.cancel(id); return }
            val sent = onceDaily && prefs.getString(key, null) == today.toString()
            val visible = manager.activeNotifications.any { it.id == id }
            if ((sent || muted) && !visible) return
            if (muted && !onceDaily) return
            if (sent && prefs.getInt("$key-count", -1) == count) return
            manager.notify(id, Notification.Builder(applicationContext, "expiry").setSmallIcon(R.drawable.ic_fridge)
                .setOnlyAlertOnce(onceDaily && (sent || muted)).setContentTitle(title).setContentText(summary).setContentIntent(intent).setAutoCancel(true).build())
            if (onceDaily && !muted) prefs.edit().putString(key, today.toString()).putInt("$key-count", count).apply()
        }
        if (now.hour >= prefs.getInt("hour", 9)) show(7, due, "食物即將到期", "有 " + due + " 筆食物需要留意。")
        else manager.cancel(7)
        if (mentions > 0 && !muted) {
            show(9, mentions, "共用空間有新訊息", "請到「動態」查看清櫃提醒或取用詢問。", onceDaily = false)
            prefs.edit().putLong(mentionKey, latestMention).apply()
        }
        show(8, clean, "今天是清櫃日", "有 " + clean + " 筆自己的食物待確認。")
        return Result.success()
    }
}


internal fun isQuietHour(hour: Int, start: Int, end: Int): Boolean =
    if (start <= end) hour in start until end else hour >= start || hour < end
