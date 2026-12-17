package tw.fridgemates.app
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

internal fun reminderPrefs(context: Context) = context.getSharedPreferences("reminders", 0)

internal fun scheduleReminders(context: Context) {
    WorkManager.getInstance(context).enqueueUniquePeriodicWork("expiry", ExistingPeriodicWorkPolicy.UPDATE,
        PeriodicWorkRequestBuilder<ExpiryWorker>(15, TimeUnit.MINUTES).build())
    armReminder(context)
}

@Composable
internal fun HourControl(label: String, hour: Int, update: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        IconButton(onClick={ update((hour+23)%24) }) { Glyph(R.drawable.ic_minus, "提早一小時") }
        Text("%02d:00".format(hour))
        IconButton(onClick={ update((hour+1)%24) }) { Glyph(R.drawable.ic_plus, "延後一小時") }
    }
}

@Composable
internal fun ReminderSettings() {
    val context = LocalContext.current
    val prefs = reminderPrefs(context)
    var days by remember { mutableIntStateOf(prefs.getInt("days", 3)) }
    var hour by remember { mutableIntStateOf(prefs.getInt("hour", 9)) }
    var quiet by remember { mutableStateOf(prefs.getBoolean("quiet", false)) }
    var from by remember { mutableIntStateOf(prefs.getInt("from", 22)) }
    var until by remember { mutableIntStateOf(prefs.getInt("until", 8)) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", true)) }
    LaunchedEffect(enabled, hour, quiet, from, until) {
        armReminder(context)
        requestWidgetUpdate(context)
    }
    Pane {
        Text("我的到期與清櫃提醒", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("啟用通知", Modifier.weight(1f))
            Switch(enabled, { enabled = it; prefs.edit().putBoolean("enabled",it).apply() })
        }
        Text("提前幾天提醒")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1,3,7).forEach { choice -> FilterChip(days == choice, {
                days=choice; prefs.edit().putInt("days",choice).apply(); requestWidgetUpdate(context)
            }, label = { Text(choice.toString()+" 天") }) }
        }
        HourControl("每日提醒",hour) { hour=it; prefs.edit().putInt("hour",it).apply() }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("勿擾時段", Modifier.weight(1f))
            Switch(quiet,{quiet=it; prefs.edit().putBoolean("quiet",it).apply()})
        }
        if(quiet) {
            HourControl("開始",from) {from=it; prefs.edit().putInt("from",it).apply()}
            HourControl("結束",until) {until=it; prefs.edit().putInt("until",it).apply()}
        }
        Text("Android 會依省電與網路狀況調整通知時間。",style=MaterialTheme.typography.bodySmall,color=Muted)
        TextButton(onClick = { requestWidgetUpdate(context) }) { Text("立即更新到期狀態") }
        var showNames by remember { mutableStateOf(widgetPrefs(context).getBoolean("showNames", false)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("大型桌面小工具顯示即期品名", Modifier.weight(1f))
            Switch(showNames, {
                showNames = it
                widgetPrefs(context).edit().putBoolean("showNames", it).remove("lines").remove("demo_lines").apply()
                PantryWidget.refresh(context)
                requestWidgetUpdate(context)
            })
        }
        ScenePicker()
        AppearanceToggle()
    }
}
