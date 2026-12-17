package tw.fridgemates.app

import android.content.Context

internal fun widgetLines(items: List<Pair<Long, String>>, day: Long, horizon: Long) =
    items.filter { it.first in day..horizon }.sortedBy { it.first }.take(3).map { (date, name) ->
        val whenDue = when (val days = date - day) {
            0L -> "今天"
            1L -> "明天"
            else -> "${days} 天後"
        }
        "$whenDue   ·   " + name.replace('\n', ' ').take(14)
    }

internal data class WidgetSnapshot(val soon: Int, val expired: Int, val lines: List<String> = emptyList()) {
    companion object {
        fun fromFoods(foods: List<Food>, day: Long, horizon: Long): WidgetSnapshot {
            val live = foods.filter { !it.trashed && it.state == "active" && it.quantity > 0 && it.expiryDay != NO_DATE }
            return WidgetSnapshot(live.count { it.expiryDay in day..horizon }, live.count { it.expiryDay < day },
                widgetLines(live.map { it.expiryDay to it.name }, day, horizon))
        }
    }
}

internal fun widgetPreview(context: Context) = widgetPrefs(context).getBoolean("demo", false)
internal fun setWidgetPreview(context: Context, demo: Boolean) {
    widgetPrefs(context).edit().putBoolean("demo", demo).apply()
    PantryWidget.refresh(context)
    requestWidgetUpdate(context)
}
internal fun accountMatchesWidget(context: Context, expected: String?): Boolean =
    (context.applicationContext as FridgeMatesApplication).auth?.currentUser?.uid == expected

internal fun storeWidgetSnapshot(context: Context, snapshot: WidgetSnapshot, demo: Boolean = false, owner: String? = null) {
    if (!demo && !accountMatchesWidget(context, owner)) return
    val prefix = if (demo) "demo_" else ""
    val edit = widgetPrefs(context).edit().putInt(prefix + "count", snapshot.soon)
        .putInt(prefix + "expired", snapshot.expired)
    edit.putLong(prefix + "updated", System.currentTimeMillis())
    if (widgetPrefs(context).getBoolean("showNames", false))
        edit.putString(prefix + "lines", snapshot.lines.joinToString("\n"))
    else edit.remove(prefix + "lines")
    if (!demo) edit.putString("owner", owner)
    edit.apply()
    PantryWidget.refresh(context)
}

