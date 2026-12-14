package tw.fridgemates.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

internal const val WIDGET_DEMO_ACTION = "tw.fridgemates.app.DEMO_WIDGET"
internal fun widgetPrefs(context: Context) = context.getSharedPreferences("pantry_widget", 0)

class PantryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ExpiryWorker>().build())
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
            AppWidgetManager.getInstance(context).updateAppWidget(ComponentName(context, PantryWidget::class.java), views)
        }
    }
}

