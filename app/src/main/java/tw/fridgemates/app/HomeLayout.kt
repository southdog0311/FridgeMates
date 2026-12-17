package tw.fridgemates.app

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

internal enum class HomeBlock(val label: String) {
    SUMMARY("空間摘要"), TOOLS("常用操作"), DUE("今日提醒"), REPORT("本月概況")
}

internal fun homeOrder(raw: String?): List<HomeBlock> {
    val saved = raw.orEmpty().split(',').mapNotNull { key -> HomeBlock.entries.find { it.name == key } }
    return (saved + HomeBlock.entries).distinct()
}

internal fun SpaceBoard.blocks() = homeOrder(prefs.getString("homeOrder", null)).filter {
    prefs.getBoolean("show_" + it.name, it == HomeBlock.SUMMARY || it == HomeBlock.TOOLS)
}

@Composable
internal fun LayoutSettings(board: SpaceBoard) {
    val prefs = board.prefs
    var order by remember(board) { mutableStateOf(homeOrder(prefs.getString("homeOrder", null))) }
    var visible by remember(board) { mutableStateOf(board.blocks()) }
    Pane {
        SimpleSwitch()
        HorizontalDivider()
        Text("完整版首頁", style = MaterialTheme.typography.titleMedium)
        Text("選擇清單上方的內容，設定只套用到本機的這個空間。", color = Muted)
        order.forEachIndexed { index, block ->
            key(block) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(block.label, Modifier.weight(1f))
                    TextButton(enabled = index > 0, onClick = {
                        order = order.toMutableList().apply { add(index - 1, removeAt(index)) }
                        prefs.edit().putString("homeOrder", order.joinToString(",") { it.name }).apply()
                    }) { Text("上移") }
                    Switch(block in visible, { show ->
                        visible = if (show) visible + block else visible - block
                        prefs.edit().putBoolean("show_" + block.name, show).apply()
                    })
                }
            }
        }
        TextButton(onClick = {
            val edit = prefs.edit().remove("homeOrder")
            HomeBlock.entries.forEach { edit.remove("show_" + it.name) }
            edit.apply()
            order = homeOrder(null)
            visible = board.blocks()
        }) { Text("恢復預設") }
    }
}

internal data class WeekTotals(val start: Int, val end: Int, val used: Int, val wasted: Int)

internal fun weekTotals(events: List<FoodEvent>, month: YearMonth, zone: ZoneId): List<WeekTotals> {
    val days = events.groupBy { Instant.ofEpochMilli(it.atMillis).atZone(zone).toLocalDate() }
    return (1..month.lengthOfMonth() step 7).map { start ->
        val end = minOf(start + 6, month.lengthOfMonth())
        val rows = (start..end).flatMap { days[month.atDay(it)].orEmpty() }
        WeekTotals(start, end, rows.filter { it.kind in listOf("EAT", "TAKE") }.sumOf { it.quantity },
            rows.filter { it.kind == "DISCARD" }.sumOf { it.quantity })
    }
}

@Composable
internal fun MonthChart(events: List<FoodEvent>, month: YearMonth) {
    val weeks = weekTotals(events, month, ZoneId.systemDefault())
    var revealed by remember(month) { mutableStateOf(false) }
    LaunchedEffect(month) { revealed = true }
    val peak = weeks.maxOf { it.used + it.wasted }.coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("每七日用量", style = MaterialTheme.typography.titleMedium)
        weeks.forEach { week ->
            Text("${week.start}–${week.end} 日   ·   享用 ${week.used}   丟棄 ${week.wasted}",
                style = MaterialTheme.typography.bodySmall)
            val used by animateFloatAsState(if (revealed) week.used.toFloat() / peak else 0f, label = "used")
            val total by animateFloatAsState(if (revealed) (week.used + week.wasted).toFloat() / peak else 0f, label = "total")
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
                Box(Modifier.fillMaxWidth().height(12.dp)) {
                    Surface(Modifier.fillMaxHeight().fillMaxWidth(total), color = MaterialTheme.colorScheme.error) {}
                    Surface(Modifier.fillMaxHeight().fillMaxWidth(used), color = Forest) {}
                }
            }
        }
    }
}
