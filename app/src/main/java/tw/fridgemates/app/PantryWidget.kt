package tw.fridgemates.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

private const val WIDGET_REFRESH_ACTION = "tw.fridgemates.app.REFRESH_WIDGET"
internal const val WIDGET_DEMO_ACTION = "tw.fridgemates.app.DEMO_WIDGET"
internal fun widgetPrefs(context: Context) = context.getSharedPreferences("pantry_widget", 0)

class PantryWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WIDGET_REFRESH_ACTION) requestWidgetUpdate(context)
        else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        armReminder(context)
        refresh(context)
        requestWidgetUpdate(context)
    }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        refresh(context)
    }

    companion object {
        fun isInstalled(context: Context): Boolean = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, PantryWidget::class.java)).isNotEmpty()

        fun refresh(context: Context) {
            val prefs = widgetPrefs(context)
            val demo = widgetPreview(context)
            val account = (context.applicationContext as FridgeMatesApplication).auth?.currentUser?.uid
            val accessible = demo || prefs.getString("owner", null) == account
            val prefix = if (demo) "demo_" else ""
            val soon = if (accessible) prefs.getInt(prefix + "count", -1) else -1
            val expired = if (accessible) prefs.getInt(prefix + "expired", -1) else -1
            val views = RemoteViews(context.packageName, R.layout.pantry_widget)
            views.setTextViewText(R.id.widget_count, if (soon < 0) "—" else soon.toString())
            views.setTextViewText(R.id.widget_expired, if (expired < 0) "—" else expired.toString())
            views.setTextViewText(R.id.widget_caption, if (demo) "展示資料" else "我的食物")
            views.setTextViewText(R.id.widget_footer, context.getString(
                if (demo) R.string.widget_open_demo else R.string.widget_open))
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (demo) intent.action = WIDGET_DEMO_ACTION
            views.setOnClickPendingIntent(R.id.widget_main, PendingIntent.getActivity(context, 10,
                intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            listOf(R.id.widget_add to "add", R.id.widget_scan to "scan", R.id.widget_count to "alerts",
                R.id.widget_expired to "alerts").forEachIndexed { index, (view, route) ->
                views.setOnClickPendingIntent(view, PendingIntent.getActivity(context, 30 + index,
                    Intent(intent).putExtra("shortcut", route), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            val refreshIntent = Intent(context, PantryWidget::class.java).setAction(WIDGET_REFRESH_ACTION)
            views.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(context, 11,
                refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            val manager = AppWidgetManager.getInstance(context)
            val updated = prefs.getLong(prefix + "updated", 0)
            if (accessible && updated > 0) views.setTextViewText(R.id.widget_footer,
                android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(updated)) + " 更新")
            val lines = if (accessible && prefs.getBoolean("showNames", false))
                prefs.getString(prefix + "lines", "").orEmpty().lines() else emptyList()
            for (id in manager.getAppWidgetIds(ComponentName(context, PantryWidget::class.java))) {
                val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                val width = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                val compact = width < 245
                views.setViewVisibility(R.id.widget_footer, if (compact) android.view.View.GONE else android.view.View.VISIBLE)
                views.setViewVisibility(R.id.widget_art, if (compact) android.view.View.GONE else android.view.View.VISIBLE)
                val visible = lines.take(widgetRows(height)).joinToString("\n")
                views.setTextViewText(R.id.widget_list, visible)
                views.setViewVisibility(R.id.widget_list, if (visible.isBlank()) android.view.View.GONE else android.view.View.VISIBLE)
                manager.updateAppWidget(id, views)
            }
        }
    }
}


internal fun requestWidgetUpdate(context: Context) {
    WorkManager.getInstance(context).enqueueUniqueWork("refresh-reminders",
        ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ExpiryWorker>()
            .apply {
                if (android.os.Build.VERSION.SDK_INT >= 31)
                    setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
            .build())
}
