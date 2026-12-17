package tw.fridgemates.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.*
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

import android.content.Context
import com.google.firebase.firestore.FieldValue
import com.google.gson.Gson

fun randomCode() = UUID.randomUUID().toString().replace("-", "")

internal data class Entry(val id: String, val kind: String, val text: String, val value: String,
    val author: String, val at: Long)

internal class SpaceBoard(context: Context, val store: FoodStore) {
    val prefs = context.getSharedPreferences("pantry_" + store.scope, 0)
    private val ref = store.firestore?.collection("groups")?.document(store.groupId)
    private val notes = ref?.collection("board")
    val uid = store.ownerId
    val admin = store.isAdmin || (ref == null && store.scope != DEMO_SCOPE)
    var rows by mutableStateOf<List<Entry>>(emptyList())
        private set
    var problem by mutableStateOf("")
    val zones get() = rows.filter { it.kind == "zone" }.map { it.text }
    val nickname get() = profile(uid)?.text ?: prefs.getString("alias", "").orEmpty()
    fun profile(id: String) = rows.firstOrNull { it.id == "profile_$id" }
    fun name(id: String) = profile(id)?.text ?: if (id == uid) "我" else "成員 " + id.takeLast(5)
    fun start(): () -> Unit {
        if (notes == null) {
            rows = Gson().fromJson(prefs.getString("rows", "[]"), Array<Entry>::class.java).toList()
            return {}
        }
        val registration = notes.addSnapshotListener { snap, error ->
            if (error != null) problem = "無法取得共用資料，請確認網路與成員資格。"
            else rows = snap?.documents.orEmpty().mapNotNull {
                Entry(it.id, it.getString("kind") ?: return@mapNotNull null, it.getString("text").orEmpty(),
                    it.getString("value").orEmpty(), it.getString("author").orEmpty(), it.getLong("at") ?: 0)
            }.sortedByDescending { it.at }
        }
        return { registration.remove() }
    }

    private fun local(next: List<Entry>) {
        rows = next
        prefs.edit().putString("rows", Gson().toJson(next)).apply()
    }
    suspend fun put(kind: String, text: String, value: String = "", id: String = kind + "_" + randomCode()) {
        require(text.isNotBlank() && text.length <= 160 && value.length <= 160)
        val now = System.currentTimeMillis()
        if (notes == null) local(listOf(Entry(id, kind, text, value, uid, now)) + rows.filterNot { it.id == id })
        else notes.document(id).set(mapOf("kind" to kind, "text" to text, "value" to value,
            "author" to uid, "at" to now)).await()
    }
    suspend fun remove(item: Entry) {
        if (notes == null) local(rows - item) else notes.document(item.id).delete().await()
    }
    suspend fun rotate(days: Int, remove: String? = null) {
        val changes = mutableMapOf<String,Any>("invite" to randomCode(), "until" to System.currentTimeMillis() + days * 86400000L)
        if (remove != null) changes["members"] = FieldValue.arrayRemove(remove)
        requireNotNull(ref).update(changes).await()
    }
    suspend fun transfer(id: String) { requireNotNull(ref).update("adminId", id).await() }
    suspend fun leave() { requireNotNull(ref).update("members", FieldValue.arrayRemove(uid)).await() }
}

@Composable
internal fun rememberBoard(store: FoodStore): SpaceBoard {
    val context = LocalContext.current
    val board = remember(store) { SpaceBoard(context.applicationContext, store) }
    DisposableEffect(board) { val stop = board.start(); onDispose { stop() } }
    return board
}

internal enum class Page(val label: String, val icon: Int) {
    ALERTS("通知中心", R.drawable.ic_alert),
    HOME("首頁", R.drawable.ic_home), SHELVES("食物櫃", R.drawable.ic_fridge),
    FEED("動態", R.drawable.ic_history), ME("我的", R.drawable.ic_person),
    SHOP("共用採購", R.drawable.ic_bag), TEAM("空間成員", R.drawable.ic_group),
    CLEAN("清櫃日", R.drawable.ic_calendar), STATS("每月報告", R.drawable.ic_chart),
    BIN("回收桶", R.drawable.ic_trash), COOK("智慧菜單", R.drawable.ic_bowl),
    BULK("批次新增", R.drawable.ic_plus), SETTINGS("提醒與外觀", R.drawable.ic_scene),
    HISTORY("歷史紀錄", R.drawable.ic_history)
}

@Composable
internal fun ConfirmChoice(label: String, question: String, action: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    TextButton(onClick = { ask = true }) { Text(label) }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text(label) }, text = { Text(question) },
        confirmButton = { TextButton(onClick = { ask = false; action() }) { Text(label) } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("取消") } })
}

@Composable
internal fun Pane(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun Shortcut(icon: Int, text: String, sub: String = "", action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = action)
        .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).background(Sage, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
            Glyph(icon, tint = Forest)
        }
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleSmall)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Glyph(R.drawable.ic_next, tint = Muted, size = 18)
    }
}

@Composable
internal fun TeamPanel(board: SpaceBoard, vm: FridgeViewModel, group: FridgeGroup, invite: () -> Unit) {
    var days by rememberSaveable { mutableIntStateOf(7) }
    val realGroup = board.store.firestore != null
    if (realGroup) Pane {
        Text("邀請夥伴", style = MaterialTheme.typography.titleMedium)
        Text(if (group.token == null) "舊邀請碼尚未設定期限，建議由管理員更新。"
            else "有效至 " + Instant.ofEpochMilli(group.until).atZone(ZoneId.systemDefault()).toLocalDateTime().withSecond(0).withNano(0).toString().replace("T"," "))
        if (group.token == null || group.until > System.currentTimeMillis()) Button(onClick = invite) { Text("顯示 QR Code 與邀請碼") }
        if (board.admin) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1,7,30).forEach { n -> FilterChip(days == n, { days = n }, label = { Text("$n 天") }) }
            }
            ConfirmChoice("重新產生邀請碼", "舊碼立即失效，新碼有效 $days 天。") {
                vm.manage("更新邀請碼") { board.rotate(days) }
            }
        }
    }
    Pane {
        Text("空間成員 · ${group.members.size}", style = MaterialTheme.typography.titleMedium)
        group.members.forEach { id -> key(id) {
            val profile = board.profile(id)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MemberBadge(board, id)
                Text((profile?.text ?: board.name(id)) + if (id == group.adminId) " · 管理員" else "")
            }
            if (realGroup && id != board.uid && board.admin) Row {
                ConfirmChoice("轉移管理權", "由 ${board.name(id)} 接手，你將變成一般成員。") {
                    vm.manage("轉移") { board.transfer(id) }
                }
                ConfirmChoice("移除成員", "移除 ${board.name(id)} 並更換邀請碼。原食物紀錄保留。") {
                    vm.manage("移除") { board.rotate(7, id) }
                }
            }
            HorizontalDivider()
        } }
        if (!realGroup) Text("展示成員可從首頁切換。", color = Muted)
        else if (!board.admin) ConfirmChoice("退出空間", "離開後將無法管理原有食物。請先處理個人物品。") {
            vm.manage("退出") { board.leave() }
        } else Text("退出前請先轉移管理權。", color = Muted)
    }
}

@Composable
internal fun MemberBadge(board: SpaceBoard, id: String) {
    val palette = listOf(0xFF2B695D,0xFF396889,0xFF78537E,0xFF985D3B,0xFF905164)
    val profile = board.profile(id)
    Box(Modifier.size(32.dp).background(Color(palette[Math.floorMod(id.hashCode(), palette.size)]),
        androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
        Text(profile?.value?.takeIf { it.isNotEmpty() }?.take(2) ?: board.name(id).take(1), color = Color.White)
    }
}

