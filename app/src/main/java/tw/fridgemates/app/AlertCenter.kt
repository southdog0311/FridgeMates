package tw.fridgemates.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal fun widgetRows(height: Int) = ((height - 170) / 24).coerceIn(0, 3)

internal fun alertsFor(rows: List<Food>, uid: String, horizon: Long) = rows.filter {
    it.ownerId == uid && it.state == "active" && !it.trashed && it.expiryDay != NO_DATE && it.expiryDay <= horizon
}.sortedBy { it.expiryDay }

@Composable
internal fun AlertCenter(board: SpaceBoard, vm: FridgeViewModel, go: (Page) -> Unit) {
    val days = reminderPrefs(LocalContext.current).getInt("days", 3)
    val due = alertsFor(vm.active, board.uid, vm.today.toEpochDay() + days)
    val notices = board.rows.filter { it.kind in listOf("ask", "notice") }.mapNotNull { note ->
        vm.active.find { it.id == note.text && it.ownerId == board.uid &&
            (note.kind != "ask" || note in pendingRequests(it, board.rows)) }?.let { note to it }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Pane {
            Text("空間訊息 · ${notices.size}", style = MaterialTheme.typography.titleMedium)
            notices.forEach { (note, food) ->
                Text(board.name(note.author) + (if (note.kind == "ask") " 想取用 " else " 提醒你確認 ") + food.name)
                if (note.kind == "ask") key(note.id, note.at) {
                    Row {
                        ConfirmChoice("同意", "同意 ${board.name(note.author)} 取用 ${food.name}，現在代扣一份？") {
                            vm.manage("核准") { board.decide(food, note, true) }
                        }
                        TextButton(enabled = !vm.busy, onClick = {
                            vm.manage("拒絕") { board.decide(food, note) }
                        }) { Text("拒絕") }
                    }
                }
            }
            board.rows.filter { it.kind == "ask" && it.author == board.uid }.forEach { ask ->
                vm.all.find { it.id == ask.text }?.let { food ->
                    val result = ask.answer(food, board.rows) ?: if (food.tag == "ASK" && food.state == "active") "等待回覆" else "已結束"
                    Text("我詢問的 ${food.name} · $result")
                }
            }
            Shortcut(R.drawable.ic_calendar, "清櫃日") { go(Page.CLEAN) }
            Shortcut(R.drawable.ic_clock, "提醒設定") { go(Page.SETTINGS) }
        }
        Pane {
            Text("我的到期提醒 · ${due.size}", style = MaterialTheme.typography.titleMedium)
            if (due.isEmpty()) Text("目前沒有已過期或 $days 天內到期的食物。")
            due.forEach { food ->
                HorizontalDivider()
                Text(food.name + " · " + expirySummary(food.expiryDay, vm.today))
                Row {
                    TextButton(enabled = !vm.busy, onClick = { vm.edit(food) }) { Text("調整期限") }
                    TextButton(enabled = !vm.busy, onClick = { vm.requestAction(food, "TAKE") }) { Text("取用一份") }
                }
            }
        }
    }
}
