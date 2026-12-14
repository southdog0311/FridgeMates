package tw.fridgemates.app

import android.content.Context

internal data class WidgetSnapshot(val soon: Int, val expired: Int) {
    companion object {
        fun fromFoods(foods: List<Food>, day: Long, horizon: Long): WidgetSnapshot {
            val live = foods.filter { !it.trashed && it.state == "active" && it.quantity > 0 && it.expiryDay != NO_DATE }
            return WidgetSnapshot(live.count { it.expiryDay in day..horizon }, live.count { it.expiryDay < day })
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
    if (!demo) edit.putString("owner", owner)
    edit.apply()
    PantryWidget.refresh(context)
}

