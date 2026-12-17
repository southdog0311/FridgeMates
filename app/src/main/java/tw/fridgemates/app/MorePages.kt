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


internal fun Food.accessLabel() = when (tag) {
    "ASK" -> "取用前詢問"
    "FUND" -> "公費採購"
    else -> if (shared) "自由取用" else "個人專用"
}
internal fun Food.lastChanged() = maxOf(createdAt, editedAt, events().lastOrNull()?.atMillis ?: 0)
internal fun Food.needsReview(today: LocalDate) = expiryDay < today.toEpochDay() ||
    (lastChanged() > 0 && lastChanged() < System.currentTimeMillis() - 30L * 86400000)

@Composable
internal fun MorePages(page: Page, board: SpaceBoard, vm: FridgeViewModel, group: FridgeGroup?,
    go: (Page) -> Unit, invite: () -> Unit, openDemo: (() -> Unit)?) {
    val active = vm.active
    val mine = active.filter { it.ownerId == board.uid }
    val store = board.store
    val notes = board.rows
    fun log(kind:String, text:String, value:String, id:String = kind + "_" + randomCode()) =
        vm.manage("更新") { board.put(kind,text,value,id) }
    fun remove(e:Entry) = vm.manage("移除") { board.remove(e) }
    val prefs = board.prefs
    val sections = (board.zones + active.map { it.location }).distinct().sorted()
    val mineOnly = { vm.resetFilters(); vm.mineOnly = true; go(Page.HOME) }

    LazyColumn(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
        when (page) {
            Page.ALERTS -> item { AlertCenter(board, vm, go) }
            Page.TEAM -> if (group != null) item { TeamPanel(board,vm,group,invite) }
            Page.SHELVES -> {
                item {
                    OrchardPanel(group?.name ?: "我的食物櫃","${sections.size} 個位置  ·  ${active.sumOf { it.quantity }} 份食物", true)
                }
                items(sections,key = { "shelf:$it" }) { zone ->
                    val foods = active.filter { it.location == zone }
                    Surface(onClick = { vm.resetFilters(); vm.location = zone; go(Page.HOME) },
                        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Glyph(if (zone.contains("冷")) R.drawable.ic_fridge else R.drawable.ic_shelf, tint = Forest)
                                Spacer(Modifier.width(8.dp))
                                Text(zone,Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
                                Text("${foods.size} 筆",color = Muted)
                                Glyph(R.drawable.ic_next)
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (foods.isEmpty()) Text("空層架",color=Muted)
                                foods.take(10).forEach { food ->
                                    Column(Modifier.width(74.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                        FoodTile(food, board)
                                        Text(food.name, maxLines=1, style=MaterialTheme.typography.bodySmall,
                                            overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Surface(color = Sage, shape=MaterialTheme.shapes.small,modifier=Modifier.fillMaxWidth().height(8.dp)) {}
                            val n = foods.count { freshness(it.expiryDay, vm.today) != Freshness.NORMAL }
                            if (n > 0) Text("$n 筆即期或過期", color = MaterialTheme.colorScheme.tertiary, style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (board.admin) item {
                    var name by rememberSaveable { mutableStateOf("") }
                    Pane {
                        Text("自訂分區與層架", style=MaterialTheme.typography.titleMedium)
                        OutlinedTextField(name,{name=it.take(80)},label={Text("例如：冷藏 · 第二層")},singleLine=true)
                        Button(onClick = { log("zone",name.trim(),""); name="" },
                            enabled = !vm.busy && name.isNotBlank() && name.trim() !in board.zones) { Text("新增分區") }
                        notes.filter { it.kind=="zone" }.forEach { zone ->
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(zone.text,Modifier.weight(1f))
                                ConfirmChoice("移除","只移除預設位置，已有食物的位置仍會顯示。") { remove(zone) }
                            }
                        }
                    }
                }
                if (sections.isEmpty()) item { Text("新增食物並填寫位置，這裡就會自動建立層架。") }
            }
            Page.ME -> {
                item {
                    var alias by rememberSaveable(board.nickname) { mutableStateOf(board.nickname) }
                    var avatar by rememberSaveable(board.profile(board.uid)?.value) {
                        mutableStateOf(board.profile(board.uid)?.value ?: "🍐")
                    }
                    Pane {
                        Text("個人名片",style=MaterialTheme.typography.titleMedium)
                        OutlinedTextField(alias,{alias=it.take(60)}, label={Text("暱稱")},singleLine=true)
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            listOf("🍐","🍓","🥑","🍋","🍞","🥕","🍇","🍑").forEach { icon ->
                                FilterChip(avatar==icon,{avatar=icon},label={Text(icon)})
                            }
                        }
                        Button(enabled=!vm.busy && alias.isNotBlank(), onClick={
                            val label=alias.trim()
                            vm.manage("儲存名片") {
                                board.put("profile",label,avatar,"profile_"+board.uid)
                                prefs.edit().putString("alias",label).apply()
                            }
                        }) { Text("儲存並帶入新增表單") }
                    }
                }
                item { Pane {
                    Shortcut(R.drawable.ic_person,"我的食物 · ${mine.size} 筆","${mine.count { it.expiryDay <= vm.today.toEpochDay()+3 }} 筆即期或過期",mineOnly)
                    listOf(Page.SETTINGS,Page.ALERTS,Page.STATS,Page.COOK,Page.BIN).forEach { dest ->
                        Shortcut(dest.icon,dest.label) { go(dest) }
                    }
                } }
                item { Pane {
                    Text("空間封面",style=MaterialTheme.typography.titleMedium)
                    if (board.admin) {
                        Scene.entries.forEach { scene ->
                            Surface(onClick={ log("cover",scene.name,"","cover") }, shape=MaterialTheme.shapes.medium) {
                                Box(Modifier.fillMaxWidth().background(scene.gradient)) {
                                    Image(androidx.compose.ui.res.painterResource(scene.art),null,
                                        Modifier.align(Alignment.CenterEnd).width(84.dp))
                                    Text(scene.title + if (notes.any { it.kind=="cover" && it.text==scene.name }) "  ✓" else "",
                                        Modifier.padding(20.dp),color=Color.White)
                                }
                            }
                        }
                        notes.find { it.kind=="cover" }?.let { TextButton(onClick={ remove(it) }) { Text("跟隨個人場景") } }
                    } else Text("管理員可設定團體封面。")
                    ScenePicker()
                } }
            }
            Page.SHOP -> {
                item {
                    var text by rememberSaveable { mutableStateOf("") }
                    Pane {
                        OutlinedTextField(text,{text=it.take(100)},label={Text("缺少什麼？例如：牛奶兩瓶")},singleLine=true)
                        Button(enabled=text.isNotBlank()&&!vm.busy,onClick={log("buy",text.trim(),"open");text=""}) { Text("加入採購清單") }
                    }
                }
                val purchases = notes.filter { it.kind=="buy" }.sortedBy { it.value=="done" }
                if (purchases.isEmpty()) item { Text("清單是空的。缺貨時登記，夥伴就能認領採買。") }
                items(purchases,key={it.id}) { e ->
                    Pane {
                        Text(e.text,style=MaterialTheme.typography.titleMedium)
                        val state=when(e.value) { "claimed" -> "採買中"; "done" -> "已補貨"; else -> "待認領" }
                        Text("$state  ·  ${board.name(e.author)}  ·  ${stamp(e.at)}",color=Muted)
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            if(e.value=="open") TextButton(onClick={log("buy",e.text,"claimed",e.id)}) { Text("我來買") }
                            if(e.value=="claimed" && (e.author==board.uid || board.admin)) {
                                TextButton(onClick={log("buy",e.text,"done",e.id)}) { Text("完成補貨") }
                                TextButton(onClick={log("buy",e.text,"open",e.id)}) { Text("取消認領") }
                            }
                            if(e.value=="done") TextButton(onClick={vm.duplicate(blankFood(board,e.text.take(80)))}) { Text("登記入庫") }
                            if(e.author==board.uid || board.admin) ConfirmChoice("刪除","移除此採購紀錄？") { remove(e) }
                        }
                    }
                }
            }
            Page.CLEAN -> {
                val candidates=active.filter { it.needsReview(vm.today) }
                val schedule=notes.find { it.kind=="schedule" }
                item { Pane {
                    Text("每週清櫃",style=MaterialTheme.typography.titleMedium)
                    Text(schedule?.let { "每週${it.text}  ${it.value}:00" } ?: "尚未設定")
                    if(board.admin) {
                        var week by rememberSaveable { mutableStateOf(schedule?.text ?: "五") }
                        var hour by rememberSaveable { mutableIntStateOf(schedule?.value?.toIntOrNull() ?: 16) }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            "一二三四五六日".forEach { d -> FilterChip(week==d.toString(),{week=d.toString()},label={Text("週$d")}) }
                        }
                        HourControl("提醒時間",hour) {hour=it}
                        Row {
                            TextButton(onClick={log("schedule",week,"$hour","schedule")}) { Text("儲存排程") }
                            if(schedule!=null) TextButton(onClick={remove(schedule)}) { Text("關閉") }
                        }
                    }
                    Text("列出已過期或 30 天未變動的食物。回覆只代表處理計畫，不會自動扣庫存。",style=MaterialTheme.typography.bodySmall)
                } }
                if(candidates.isEmpty()) item { Text("目前沒有待清理的食物。") }
                items(candidates,key={it.id}) { food ->
                    val plan=notes.find { it.kind=="plan" && !it.id.startsWith("plan_reply_") && !it.id.startsWith("plan_hold_") && it.text==food.id && it.at>=food.lastChanged() }
                    Pane {
                        Text(food.name,style=MaterialTheme.typography.titleMedium)
                        Text("${food.ownerName}  ·  ${food.location}  ·  ${plan?.value ?: "待回覆"}")
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            if(food.ownerId==board.uid) {
                                listOf("保留","帶走","自行丟棄").forEach { answer ->
                                    TextButton(onClick={log("plan",food.id,answer,"plan_"+food.id)}) { Text(answer) }
                                }
                            }
                            if(board.admin && group!=null) TextButton(onClick={log("notice",food.id,"請確認是否保留","notice_"+food.id)}) { Text("提醒持有人") }
                            if(vm.canManage(food)) TextButton(onClick={vm.requestAction(food,"DISCARD")}) { Text("記錄丟棄") }
                        }
                    }
                }
            }
            Page.FEED -> {
                val feed=buildList<Triple<Long,String,Food?>> {
                    vm.all.forEach { food ->
                        if(food.createdAt>0) add(Triple(food.createdAt,"${food.ownerName} 新增了 ${food.name}",null))
                        if(food.editedAt>0) add(Triple(food.editedAt,"${food.ownerName} 更新了 ${food.name}",null))
                        food.events().forEach { e ->
                            val verb=when(e.kind) { "TAKE"->"取用";"EAT"->"吃完";"UNDO"->"復原";else->"丟棄" }
                            add(Triple(e.atMillis,"${e.actorName} $verb ${food.name} · ${e.quantity} 份",food))
                        }
                    }
                    notes.forEach { e ->
                        val name=board.name(e.author)
                        val row=active.find {it.id==e.text}
                        val label=when(e.kind) {
                            "profile" -> "$name 更新了名片"
                            "notice" -> if(row?.ownerId==board.uid) "清櫃提醒 · ${row.name}" else null
                            "ask" -> if(row?.ownerId==board.uid && e in pendingRequests(row,notes)) "$name 想取用 ${row.name}，請與對方確認" else null
                            "plan" -> if(e.id.startsWith("plan_reply_") || e.id.startsWith("plan_hold_")) null else if(row!=null) "$name 預計${e.value} · ${row.name}" else null
                            "buy" -> "$name 更新採購 · ${e.text}"
                            else -> null
                        }
                        if(label!=null) add(Triple(e.at,label,null))
                    }
                }.sortedByDescending { it.first }
                item {
                    Shortcut(R.drawable.ic_calendar,"清櫃與提醒","我的即期食物 · ${mine.count { freshness(it.expiryDay, vm.today)==Freshness.SOON }} 筆") { go(Page.CLEAN) }
                    Shortcut(R.drawable.ic_history,"取用歷史") {go(Page.HISTORY)}
                }
                if(feed.isEmpty()) item { Text("新增、取用或補貨後，這裡會顯示最新動態。") }
                items(feed) { (time,label,food) ->
                    Pane {
                        Text(label,style=MaterialTheme.typography.titleSmall)
                        Text(stamp(time),style=MaterialTheme.typography.bodySmall,color=Muted)
                        val last=food?.events()?.lastOrNull()
                        if(food!=null && last!=null && last.atMillis==time && last.actorId==board.uid &&
                            last.kind!="UNDO" && System.currentTimeMillis()-time in 0..300000) {
                            TextButton(onClick={vm.manage("復原") {store.undo(food,last.operationId)}}) {Text("復原這次操作")}
                        }
                    }
                }
            }
            Page.BIN -> {
                val trash = vm.trash.filter { vm.canManage(it) }
                item {Text("可還原誤刪的食物與紀錄。永久刪除後無法復原。")}
                if(trash.isEmpty()) item {FridgeEmptyState("回收桶是空的","沒有可還原的紀錄。")}
                items(trash,key={it.id}) { food -> Pane {
                    Text(food.name,style=MaterialTheme.typography.titleMedium)
                    Row {
                        TextButton(onClick={vm.manage("還原"){store.trash(food,false)}}) {Text("還原")}
                        ConfirmChoice("永久刪除","永久刪除「${food.name}」及取用紀錄？") {
                            vm.manage("永久刪除"){store.delete(food)}
                        }
                    }
                } }
            }
            Page.STATS -> item {
                var offset by rememberSaveable { mutableIntStateOf(0) }
                val month=YearMonth.now().plusMonths(offset.toLong())
                val events=vm.all.flatMap { it.effectiveEvents() }.filter {
                    YearMonth.from(Instant.ofEpochMilli(it.atMillis).atZone(ZoneId.systemDefault()))==month
                }
                val waste=events.filter {it.kind=="DISCARD"}.sumOf {it.quantity}
                val total=events.sumOf {it.quantity}
                Pane {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={offset--}) {Text("上月")}
                        Text(month.toString(),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                        TextButton(onClick={offset++},enabled=offset<0) {Text("下月")}
                    }
                    if(total>0) {
                        val used=(total-waste).toFloat()/total
                        Text("利用率 ${(used*100).toInt()}%",style=MaterialTheme.typography.headlineLarge)
                        LinearProgressIndicator(progress={used},modifier=Modifier.fillMaxWidth())
                        MonthChart(events, month)
                    } else Text("本月尚無取用或丟棄紀錄")
                    Text("已取用或吃完 ${total-waste} 份   ·   丟棄 $waste 份")
                    Text("利用率以取用與吃完份數除以當月處理總份數，不含回收桶。",style=MaterialTheme.typography.bodySmall,color=Muted)
                }
            }
            Page.BULK -> item { BulkPanel(board,vm,go) }
            Page.COOK -> item { RecipePanel(usableRecipeFoods(active, board.uid, vm.today)) }
            Page.SETTINGS -> {
                item { LayoutSettings(board) }
                item { ReminderSettings() }
                item {
                    var about by rememberSaveable { mutableStateOf(false) }
                    Pane {
                        Shortcut(R.drawable.ic_fridge, "關於 FridgeMates") { about = true }
                    }
                    if (about) AlertDialog(
                        onDismissRequest = { about = false },
                        title = { Wordmark() },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("一櫃子的日常", style = MaterialTheme.typography.titleMedium)
                                if (openDemo != null) {
                                    HorizontalDivider()
                                    Text("用範例食物試試多人管理。體驗資料只存在這台裝置，和你的清單分開。",
                                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                                    Shortcut(R.drawable.ic_fridge, "體驗空間") {
                                        about = false
                                        openDemo()
                                    }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { about = false }) { Text("關閉") } }
                    )
                }
            }
            else -> Unit
        }
    }
}

internal fun stamp(time:Long):String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    .format(java.time.format.DateTimeFormatter.ofPattern("MM/dd HH:mm"))

internal fun blankFood(board:SpaceBoard, title:String) = Food("",randomCode(),board.uid,title,
    board.nickname,board.prefs.getString("place","").orEmpty(),NO_DATE,false)

@Composable
private fun BulkPanel(board: SpaceBoard, vm: FridgeViewModel, go: (Page)->Unit) {
    var names by rememberSaveable { mutableStateOf("") }
    var alias by rememberSaveable { mutableStateOf(board.nickname) }
    var place by rememberSaveable { mutableStateOf(board.prefs.getString("place","").orEmpty()) }
    var date by rememberSaveable { mutableStateOf("") }
    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
    val entries=names.lines().map {it.trim()}.filter {it.isNotBlank()}
    val prefix=rememberSaveable {randomCode()}
    Pane {
        Text("每行一項，每項一份，預設為個人專用。最多 30 項。")
        OutlinedTextField(names,{names=it},minLines=4,label={Text("食物名稱")})
        OutlinedTextField(alias,{alias=it.take(60)},label={Text("你的名字")})
        OutlinedTextField(place,{place=it.take(80)},label={Text("存放位置")})
        OutlinedTextField(date,{date=it},label={Text("YYYY-MM-DD，留白不設期限")})
        Button(enabled=!vm.busy && entries.size in 1..30 && entries.all {it.length<=80} &&
            alias.isNotBlank() && place.isNotBlank() && (date.isBlank() || parsed?.year in 1..9999),
            onClick={
                val rows=entries.mapIndexed { i,text -> blankFood(board,text).copy(id="$prefix-$i",
                    ownerName=alias.trim(),location=place.trim(),expiryDay=parsed?.toEpochDay() ?: NO_DATE) }
                vm.manage("批次新增") {
                    board.store.addBatch(rows)
                    board.prefs.edit().putString("place",place.trim()).apply()
                    vm.resetFilters()
                    go(Page.HOME)
                }
            }) { Text("新增 ${entries.size} 項") }
    }
}

