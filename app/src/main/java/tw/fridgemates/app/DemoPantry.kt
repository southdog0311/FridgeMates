package tw.fridgemates.app

import androidx.activity.compose.BackHandler
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.room.withTransaction
import java.time.LocalDate
import java.util.concurrent.TimeUnit

internal const val DEMO_SCOPE = "demo"
private const val DEMO_OWNER = "demo-person"
private const val DEMO_LIN = "demo-lin"
private const val DEMO_CHEN = "demo-chen"
private const val DEMO_VERSION = 2
private val members = linkedMapOf(DEMO_OWNER to "小安", DEMO_LIN to "小林", DEMO_CHEN to "阿晨")
private val demoGroup = FridgeGroup(DEMO_SCOPE, "三樓茶水間", DEMO_OWNER, members.keys.toList())

internal fun demoFoods(day: Long, now: Long = System.currentTimeMillis()): List<Food> {
    val yesterday = now - TimeUnit.DAYS.toMillis(1)
    val recent = now - TimeUnit.HOURS.toMillis(3)
    fun entry(id: String, owner: String, name: String, place: String, expiry: Long,
        quantity: Int, shared: Boolean, tag: String = "", state: String = "active",
        trashed: Boolean = false, events: List<FoodEvent> = emptyList(), created: Long = yesterday) =
        Food(DEMO_SCOPE, id, owner, name, members.getValue(owner), place, expiry, shared,
            quantity = quantity, state = state, tag = tag, trashed = trashed,
            historyJson = historyGson.toJson(events), createdAt = created)
    return listOf(
        entry("yogurt", DEMO_OWNER, "蜂蜜希臘優格", "冷藏上層", day, 2, false),
        entry("milk", DEMO_LIN, "燕麥奶", "冰箱門", day + 2, 3, true, tag = "FUND"),
        entry("berries", DEMO_OWNER, "藍莓", "蔬果室", day - 1, 1, true),
        entry("toast", DEMO_CHEN, "酸種吐司", "食物櫃", day + 7, 4, false, tag = "ASK"),
        entry("nuts", DEMO_OWNER, "烘焙杏仁", "零食架", NO_DATE, 6, true),
        entry("dumplings", DEMO_CHEN, "蔬菜水餃", "冷凍櫃", day + 21, 3, true),
        entry("tea", DEMO_LIN, "午后紅茶", "冰箱門", day + 10, 2, false),
        entry("soup", DEMO_OWNER, "番茄蔬菜湯", "冷凍櫃", day + 10, 2, false,
            created = now - TimeUnit.DAYS.toMillis(35)),
        entry("coffee", DEMO_OWNER, "冷萃咖啡", "冰箱門", day + 6, 0, true, state = "eaten",
            events = listOf(FoodEvent("demo-coffee", DEMO_LIN, "小林", "TAKE", 1, recent))),
        entry("lettuce", DEMO_CHEN, "綜合生菜", "蔬果室", day - 3, 0, false, state = "discarded",
            events = listOf(FoodEvent("demo-lettuce", DEMO_CHEN, "阿晨", "DISCARD", 1, recent))),
        entry("jam", DEMO_OWNER, "草莓果醬", "食物櫃", day + 15, 1, false, trashed = true)
    )
}

private fun demoBoard(now: Long): List<Entry> {
    fun row(id: String, kind: String, text: String, value: String, author: String = DEMO_OWNER) =
        Entry(id, kind, text, value, author, now)
    return listOf(
        row("profile_$DEMO_OWNER", "profile", "小安", "🍐"),
        row("profile_$DEMO_LIN", "profile", "小林", "🍊", DEMO_LIN),
        row("profile_$DEMO_CHEN", "profile", "阿晨", "🍇", DEMO_CHEN),
        row("zone_snacks", "zone", "零食架", ""),
        row("zone_freezer", "zone", "冷凍櫃", ""),
        row("zone_spare", "zone", "備品層架", ""),
        row("buy_coffee", "buy", "咖啡濾紙", "open"),
        row("buy_eggs", "buy", "雞蛋一盒", "claimed", DEMO_LIN),
        row("buy_milk", "buy", "燕麥奶兩瓶", "done", DEMO_CHEN),
        row("schedule", "schedule", "五", "16"),
        row("notice_demo", "notice", "berries", "藍莓已過期，請確認。", DEMO_LIN),
        row("plan_demo", "plan", "soup", "帶走"),
        row("ask_demo", "ask", "toast", "請問可以取用一片嗎？", DEMO_LIN)
    )
}

@Composable
internal fun DemoPantry(database: FoodDatabase, exit: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("demo_pantry", 0) }
    var ready by remember { mutableStateOf(false) }
    var revision by rememberSaveable { mutableIntStateOf(0) }
    var committed by rememberSaveable { mutableIntStateOf(0) }
    var actor by rememberSaveable { mutableStateOf(DEMO_OWNER) }
    val store = remember(database, actor) {
        FoodStore(database, null, actor, DEMO_SCOPE, isAdmin = actor == DEMO_OWNER, localScope = DEMO_SCOPE)
    }
    BackHandler(onBack = exit)
    LaunchedEffect(revision) {
        if (prefs.getInt("version", 0) < DEMO_VERSION || revision != committed) {
            val now = System.currentTimeMillis()
            database.withTransaction {
                database.foods().clear(DEMO_SCOPE)
                database.foods().upsert(demoFoods(LocalDate.now().toEpochDay(), now))
            }
            SpaceBoard(context, store).prefs.edit().putString("rows", historyGson.toJson(demoBoard(now))).apply()
            prefs.edit().putInt("version", DEMO_VERSION).apply()
            committed = revision
        }
        ready = true
        database.foods().observe(DEMO_SCOPE).collect { foods ->
            val day = LocalDate.now().toEpochDay()
            val horizon = day + reminderPrefs(context).getInt("days", 3)
            storeWidgetSnapshot(context, WidgetSnapshot.fromFoods(foods, day, horizon), demo = true)
        }
    }
    if (ready) key(committed, actor) {
        FridgeScreen(store, null, null, demoActions = DemoActions(
            exit, { revision++ }, actor, members, { actor = it }, demoGroup,
        ))
    } else CircularProgressIndicator()
}

data class DemoActions(
    val exit: () -> Unit,
    val reset: () -> Unit,
    val actor: String,
    val members: Map<String, String>,
    val selectActor: (String) -> Unit,
    val group: FridgeGroup,
)

