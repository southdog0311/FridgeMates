package tw.fridgemates.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FridgeScreen(store: FoodRepository, email: String?, signOut: (() -> Unit)?,
    exitGuest: (() -> Unit)? = null, group: FridgeGroup? = null,
    onGroups: () -> Unit = {}, onInvite: () -> Unit = {}, openDemo: (() -> Unit)? = null, demoActions: DemoActions? = null) {
    val simple = LocalSimple.current
    var expandedFood by androidx.compose.runtime.saveable.rememberSaveable(simple, store.ownerId, store.groupId) {
        mutableStateOf<String?>(null)
    }
    val cloud = signOut != null
    val collaborative = cloud || demoActions != null
    val board = rememberBoard(store as FoodStore)
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Page.HOME) }
    val vm = screenModel<FridgeViewModel>("fridge:${store.ownerId}:${store.groupId}:$cloud") {
        FridgeViewModel(store, cloud)
    }
    val all = vm.all
    val active = vm.active
    val events = vm.events
    val shown = if (vm.historyTab) emptyList() else vm.shown
    val focus = androidx.compose.ui.platform.LocalFocusManager.current

    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val widgetDay = vm.today.toEpochDay()
    val widgetHorizon = widgetDay + reminderPrefs(context).getInt("days", 3)
    val widgetCounts = vm.foods?.let { rows ->
        WidgetSnapshot.fromFoods(if (cloud) rows.filter { it.ownerId == vm.ownerId } else rows,
            widgetDay, widgetHorizon)
    }
    val boardChange = if (cloud) board.rows.filter { it.kind in listOf("ask", "notice", "schedule") }.maxOfOrNull { it.at } else null
    LaunchedEffect(widgetCounts, vm.foods, boardChange, cloud, demoActions != null, store.groupId) {
        if (widgetCounts != null && demoActions == null) {
            if (!cloud && PantryWidget.isInstalled(context)) storeWidgetSnapshot(context, widgetCounts)
            requestWidgetUpdate(context)
        }
    }
    var searchOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var chooseMember by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(widgetPreview(context)) }
    val title = if (demoActions != null) demoActions.group.name else group?.name ?: if (exitGuest != null) "訪客清單" else "我的食物"
    if (chooseMember && demoActions != null) AlertDialog(
        onDismissRequest = { chooseMember = false },
        title = { Text("切換體驗成員") },
        text = {
            Column {
                demoActions.members.forEach { (id, name) ->
                    TextButton(onClick = { chooseMember = false; demoActions.selectActor(id) }) {
                        Text(name + if (id == demoActions.group.adminId) " · 管理員" else " · 成員")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { chooseMember = false }) { Text("取消") } },
    )
    fun go(target: Page) {
        page = target
        vm.historyTab = target == Page.HISTORY
        focus.clearFocus()
    }
    val route = (androidx.activity.compose.LocalActivity.current as? MainActivity)?.shortcut
    LaunchedEffect(route?.value, vm.busy, vm.formId) {
        if (vm.busy || vm.formId != null || vm.targetId != null) return@LaunchedEffect
        when (route?.value) {
            "alerts" -> { go(Page.ALERTS); route.value = null }
            "add", "scan" -> {
                go(Page.HOME)
                vm.newFood()
                route.value = if (route.value == "scan") "launchScan" else null
            }
        }
    }
    fun invite() {
        if (group?.token != null && group.until <= System.currentTimeMillis()) board.problem = "邀請碼已過期"
        else onInvite()
    }
    LaunchedEffect(vm.notice) {
        if (vm.notice.isNotBlank()) {
            val message = vm.notice
            vm.notice = ""
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            snackbar.showSnackbar(message)
        }
    }
    if (board.problem.isNotBlank() || (vm.error != null && vm.formId == null && vm.targetId == null)) {
        val dismiss = { board.problem = ""; vm.dismissError() }
        AlertDialog(onDismissRequest = dismiss, title = { Text("無法完成操作") },
            text = { Text(board.problem.ifBlank { vm.error.orEmpty() }) },
            confirmButton = { TextButton(onClick = dismiss) { Text("關閉") } })
    }
    fun navigate(action: () -> Unit) {
        scope.launch {
            drawer.close()
            action()
        }
    }
    androidx.activity.compose.BackHandler(page != Page.HOME && drawer.isClosed) { go(Page.HOME) }
    ModalNavigationDrawer(drawerState = drawer, drawerContent = {
        ModalDrawerSheet(drawerState = drawer, drawerContainerColor = Cream) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BrandHeader()
                SimpleSwitch()
                Text(title, style = MaterialTheme.typography.headlineMedium)
                Text(email ?: "本機儲存", color = Muted, style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
                if (demoActions != null) {
                    TextButton(onClick = {
                        preview = !preview
                        setWidgetPreview(context, preview)
                    }) { Text(if (preview) "小工具改回我的食物" else "讓小工具顯示體驗資料") }
                    TextButton(onClick = { navigate { chooseMember = true } }) { Text("切換體驗成員") }
                    ConfirmChoice("重設體驗空間", "還原示範食物、採購、清櫃和動態？") { demoActions.reset() }
                    TextButton(onClick = demoActions.exit) { Text("離開體驗空間") }
                }
                Page.entries.filter { it != Page.TEAM || collaborative }.forEach { target ->
                    NavigationDrawerItem(icon = { Glyph(target.icon) }, label = { Text(target.label) },
                        selected = page == target, onClick = { navigate { go(target) } })
                }
                ScenePicker()

                if (group != null) {
                    NavigationDrawerItem(icon = { Glyph(R.drawable.ic_group) }, label = { Text("切換空間") }, selected = false,
                        onClick = { if (!vm.busy) navigate(onGroups) })
                    NavigationDrawerItem(icon = { Glyph(R.drawable.ic_qr) }, label = { Text("邀請夥伴") }, selected = false,
                        onClick = { navigate(::invite) })
                }
                HorizontalDivider()
                Text("庫存共 ${active.sumOf { it.quantity }} 份，含 ${active.count { it.shared }} 筆共享食物",
                    style = MaterialTheme.typography.bodyMedium)
                Text("已享用 ${events.filter { it.second.kind != "DISCARD" }.sumOf { it.second.quantity }} 份  ·  已丟棄 ${events.filter { it.second.kind == "DISCARD" }.sumOf { it.second.quantity }} 份",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                (signOut ?: exitGuest)?.let { action ->
                    TextButton(enabled = !vm.busy, onClick = { navigate(action) }) {
                        if (cloud) { Glyph(R.drawable.ic_exit); Spacer(Modifier.width(8.dp)) }
                        Text(if (cloud) "登出" else "登入")
                    }
                }
            }
        }
    }) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { drawer.open() } }) {
                    Glyph(R.drawable.ic_menu, "開啟主選單", Forest, 24)
                }
                Box(Modifier.weight(1f)) {
                    if (page != Page.HOME) Text(page.label, style = MaterialTheme.typography.titleLarge)
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandMark(30)
                        Spacer(Modifier.width(5.dp))
                        Wordmark()
                    }
                }
                if (page == Page.HOME) IconButton(onClick = { go(Page.ALERTS) }) {
                    Glyph(R.drawable.ic_alert, "通知中心", Forest)
                }
                if (!simple && group != null && page == Page.HOME) {
                    IconButton(onClick = ::invite) { Glyph(R.drawable.ic_invite, "邀請夥伴", Forest, 24) }
                }
                if (!simple && demoActions != null && page == Page.HOME) IconButton(onClick = { chooseMember = true }) {
                    Glyph(R.drawable.ic_group, "切換體驗成員", Forest)
                }
                if (page == Page.HOME) IconButton(onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) vm.resetFilters()
                    scope.launch { list.animateScrollToItem(0) }
                }) {
                    Glyph(if (searchOpen) R.drawable.ic_close else R.drawable.ic_search,
                        if (searchOpen) "關閉搜尋並重設" else "搜尋與篩選", Forest)
                }
            }
            LaunchedEffect(page) { list.scrollToItem(0) }
            Box(Modifier.weight(1f)) {
            if (page != Page.HOME && page != Page.HISTORY) {
                key(page) {
                    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(Unit) { enter.animateTo(1f, androidx.compose.animation.core.tween(200)) }
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        alpha = enter.value
                        translationY = (1f - enter.value) * 12.dp.toPx()
                    }) {
                        MorePages(page, board, vm, group ?: demoActions?.group, ::go, ::invite, openDemo)
                    }
                }
            } else LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp), state = list,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            ) {
                if (!vm.historyTab && simple) item("simple-header") {
                    OrchardPanel(title, when {
                        demoActions != null -> "體驗空間 · " + demoActions.members[demoActions.actor].orEmpty()
                        cloud -> vm.syncStatus
                        else -> "本機儲存"
                    }, customTitle = group != null, scene = Scene.entries.find { it.name == board.rows.firstOrNull { row -> row.id == "cover" }?.text } ?: LocalScene.current)
                }
                if (!vm.historyTab && !simple) board.blocks().forEach { block ->
                    when (block) {
                        HomeBlock.SUMMARY -> item("home-summary") {
                            OrchardPanel(title, if (demoActions != null) "體驗空間 · " + demoActions.members[demoActions.actor].orEmpty() else if (cloud) "共用空間  ·  " + vm.syncStatus else "本機儲存", customTitle = group != null, scene = Scene.entries.find { it.name == board.rows.firstOrNull { row -> row.id == "cover" }?.text } ?: LocalScene.current) {
                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider(color = Champagne.copy(alpha = .32f))
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    fun choose(target: FoodFilter) {
                                        focus.clearFocus()
                                        vm.selectInventory(target)
                                    }
                                    SummaryMetric(active.size, "全部庫存", R.drawable.ic_fridge, Modifier.weight(1f),
                                        Color(0xFF99EACA), !vm.hasFilters) { choose(FoodFilter.ALL) }
                                    SummaryMetric(active.count { freshness(it.expiryDay, vm.today) == Freshness.SOON },
                                        "即將過期", R.drawable.ic_clock, Modifier.weight(1f),
                                        Color(0xFFFFC681), vm.filter == FoodFilter.SOON) { choose(FoodFilter.SOON) }
                                    SummaryMetric(active.count { freshness(it.expiryDay, vm.today) == Freshness.EXPIRED },
                                        "已過期", R.drawable.ic_alert, Modifier.weight(1f),
                                        Color(0xFFFFB6AF), vm.filter == FoodFilter.EXPIRED) { choose(FoodFilter.EXPIRED) }
                                }
                            }
                        }
                        HomeBlock.TOOLS -> item("home-tools") {
                            PantryActions(remember(vm.foods, board.uid) { frequentFoods(all, board.uid) },
                                { if (!vm.busy) vm.duplicate(it) }, ::go)
                        }
                        HomeBlock.DUE -> item("home-due") {
                            val due = alertsFor(active, board.uid, vm.today.toEpochDay())
                            Pane {
                                Shortcut(R.drawable.ic_clock, "今天要留意 · ${due.size} 項",
                                    due.take(3).joinToString("、") { it.name }.ifBlank { "沒有逾期或今天到期的食物" }) { go(Page.ALERTS) }
                            }
                        }
                        HomeBlock.REPORT -> item("home-report") {
                            val totals = remember(vm.foods, vm.today) {
                                weekTotals(all.flatMap { it.effectiveEvents() }, java.time.YearMonth.from(vm.today), ZoneId.systemDefault())
                            }
                            Pane {
                                Shortcut(R.drawable.ic_chart, "本月概況",
                                    "已享用 ${totals.sumOf { it.used }} 份   ·   丟棄 ${totals.sumOf { it.wasted }} 份") { go(Page.STATS) }
                            }
                        }
                    }
                }
                if (cloud && (vm.historyTab || vm.retryAvailable)) item {
                    if (vm.historyTab) Text(vm.syncStatus, color = Muted)
                    if (vm.retryAvailable) TextButton(onClick = { vm.retrySync() }) { Text("重新同步") }
                }
                if (vm.historyTab || searchOpen || vm.hasFilters) item {
                    OutlinedTextField(
                        vm.query, { vm.query = it }, Modifier.fillMaxWidth(),
                        leadingIcon = { Glyph(R.drawable.ic_search) },
                        placeholder = { Text("搜尋食物、人名或位置", style = MaterialTheme.typography.bodyMedium) },
                        shape = MaterialTheme.shapes.small, singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                        trailingIcon = { if (vm.query.isNotEmpty()) IconButton(onClick = { vm.query = "" }) { Glyph(R.drawable.ic_close, "清除搜尋") } },
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (!vm.historyTab) {
                                if (collaborative) {
                                    FilterChip(selected = vm.sharedOnly, onClick = { vm.sharedOnly = !vm.sharedOnly },
                                        label = { Text("共享") },
                                        leadingIcon = { Glyph(if (vm.sharedOnly) R.drawable.ic_check else R.drawable.ic_group, size = 16) })
                                    Spacer(Modifier.width(6.dp))
                                }
                                val filters = FoodFilter.entries.filter { it != FoodFilter.SHARED }
                                ChoiceMenu(vm.filter.label, filters.map { it.label }, "狀態") { vm.filter = filters[it] }
                                val places = listOf("") + (board.zones + active.map { it.location }).distinct().sorted()
                                ChoiceMenu(vm.location.ifEmpty { "全部位置" }, places.map { it.ifEmpty { "全部位置" } }, "位置") {
                                    vm.location = places[it]
                                }
                            }
                            if (collaborative) ChoiceMenu(if (vm.mineOnly) "我的食物" else "全部食物",
                                listOf("全部食物", "我的食物"), "成員") { vm.mineOnly = it == 1 }
                        }
                        if (vm.hasFilters) {
                            TextButton(onClick = { focus.clearFocus(); vm.resetFilters() }) { Text("重設") }
                        }
                    }
                }
                if (vm.historyTab) {
                    val historyFoods = vm.historyFoods
                    if (historyFoods.isEmpty()) item {
                        if (vm.hasFilters) FridgeEmptyState("找不到符合的紀錄", "試試其他關鍵字或清除篩選。")
                        else FridgeEmptyState("還沒有紀錄", "取用或處理食物後，就能在這裡查看紀錄。")
                    }
                    items(historyFoods, key = { "history-${it.id}" }) { food ->
                        Card(Modifier.fillMaxWidth().animateItem(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.large) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(food.name, style = MaterialTheme.typography.titleMedium)
                                Text("來自 ${food.ownerName} · ${stateLabel(food)}")
                                food.events().takeLast(3).reversed().forEach { EventText(it) }
                                TextButton(onClick = { vm.eventFoodId = food.id }) { Text("查看全部紀錄") }
                                if (food.ownerId == vm.ownerId) {
                                    TextButton(enabled = !vm.busy, onClick = { vm.requestAction(food, "DELETE") }) { Text("移至回收桶", color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                } else {
                    if (shown.isNotEmpty()) item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("櫃中食物", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = MaterialTheme.shapes.large, color = Sage) {
                                Text("${shown.size} 項", Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    color = Forest, style = MaterialTheme.typography.labelMedium)
                            }
                            Spacer(Modifier.weight(1f))
                            Text(if (simple) "點選食物展開" else "依到期日排序", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (vm.foods == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    else if (shown.isEmpty()) item {
                        when {
                            !vm.hasFilters -> {
                                FridgeEmptyState(if (cloud) "空間準備好了" else "清單準備好了", if (cloud) "記下食物和存放位置，再決定是否開放夥伴取用。" else "記下食物和保存期限，到期前三天就能看到提醒。")
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Button(enabled = !vm.busy, onClick = vm::newFood, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Glyph(R.drawable.ic_plus, size = 18)
                                        Spacer(Modifier.width(6.dp))
                                        Text("新增第一份食物")
                                    }
                                }
                            }
                            vm.query.isBlank() && !vm.mineOnly && !vm.sharedOnly && vm.location.isEmpty() &&
                                vm.filter == FoodFilter.EXPIRED -> FridgeEmptyState("沒有過期食物", "目前所有食物都在保存期限內。")
                            vm.query.isBlank() && !vm.mineOnly && !vm.sharedOnly && vm.location.isEmpty() &&
                                vm.filter == FoodFilter.SOON -> FridgeEmptyState("近期沒有食物到期", "今天到未來三天內到期的食物會列在這裡。")
                            vm.sharedOnly && active.none { it.shared } -> FridgeEmptyState("暫時沒有共享食物", "新增食物時開啟「夥伴可取用」，就會在這裡顯示。")
                            else -> FridgeEmptyState("找不到符合的食物", "試試其他關鍵字或清除篩選。")
                        }
                    }
                    items(shown, key = { it.id }) { food ->
                        if (simple && expandedFood != food.id) {
                            SimpleFoodRow(food, board, vm.today) { expandedFood = food.id }
                            return@items
                        }
                        val owns = food.ownerId == vm.ownerId
                        val canManage = vm.canManage(food)
                        OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.large) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (simple) TextButton(onClick = { expandedFood = null }, modifier = Modifier.align(Alignment.End)) {
                                    Text("收合")
                                }
                                if (food.photo.isNotBlank()) FoodPhoto(food.photo, food.name, Modifier.clip(MaterialTheme.shapes.small))
                                val status = freshness(food.expiryDay, vm.today)
                                val scheme = MaterialTheme.colorScheme
                                val (accent, wash) = when (status) {
                                    Freshness.EXPIRED -> scheme.error to scheme.errorContainer
                                    Freshness.SOON -> scheme.tertiary to scheme.tertiaryContainer
                                    Freshness.NORMAL -> Forest to Sage
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (food.photo.isBlank()) FoodTile(food, board)
                                    Text(food.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    Surface(color = wash, shape = MaterialTheme.shapes.medium) {
                                        Text(expirySummary(food.expiryDay, vm.today),
                                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            style = MaterialTheme.typography.labelMedium, color = accent)
                                    }
                                }
                                val held = food.hold(board.rows) != null
                                val access = if (held) "  ·  已預留" else if (!collaborative) "" else "  ·  " + food.accessLabel()
                                Text("${food.location}  ·  ${food.ownerName}$access",
                                    color = Muted, style = MaterialTheme.typography.bodyMedium)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Glyph(R.drawable.ic_calendar, tint = Muted, size = 16)
                                    Spacer(Modifier.width(6.dp))
                                    Text((if (food.expiryDay == NO_DATE) "" else LocalDate.ofEpochDay(food.expiryDay).toString() + " 到期  ·  ") + "剩餘 ${food.quantity} 份",
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                                if (owns && food.tag == "ASK") {
                                    val requests = pendingRequests(food, board.rows)
                                    if (requests.isNotEmpty()) {
                                        Text(requests.joinToString("、") { board.name(it.author) } + " 想取用",
                                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                        TextButton(enabled = !vm.busy, onClick = { go(Page.ALERTS) }) { Text("處理取用申請") }
                                    }
                                }
                                if (owns || food.shared || food.tag == "ASK" || canManage || food.events().isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    if (!owns && food.tag == "ASK") {
                                        val sent = pendingRequests(food, board.rows).firstOrNull { it.author == board.uid }
                                        TextButton(enabled = !vm.busy, onClick = {
                                            if (sent != null) vm.manage("撤回詢問") { board.remove(sent) }
                                            else vm.manage("送出詢問") { board.put("ask", food.id, "請問可以取用嗎？", "ask_" + food.id + "_" + board.uid) }
                                        }) { Text(if (sent == null) "詢問持有人" else "已詢問 · 撤回") }
                                    }
                                    if (owns || food.shared) FilledTonalButton(shape = MaterialTheme.shapes.small,
                                        enabled = !vm.busy, onClick = { vm.requestAction(food, "TAKE") }) { Glyph(R.drawable.ic_bowl, size = 18); Spacer(Modifier.width(6.dp)); Text("取用一份") }
                                    Spacer(Modifier.weight(1f))
                                    if (owns || canManage || food.events().isNotEmpty()) Box {
                                        var open by remember { mutableStateOf(false) }
                                        IconButton(enabled = !vm.busy, onClick = { open = true }) {
                                            Glyph(R.drawable.ic_more, "${food.name}的更多操作")
                                        }
                                        DropdownMenu(open, { open = false }) {
                                            if (owns) DropdownMenuItem(text = {
                                                Text(if (held) "解除預留並恢復取用方式" else "預留全部給自己")
                                            }, enabled = !vm.busy, onClick = {
                                                open = false
                                                vm.manage(if (held) "解除預留" else "預留") { board.decide(food) }
                                            })
                                            if (owns) DropdownMenuItem(text = { Text("複製新增") },
                                                leadingIcon = { Glyph(R.drawable.ic_copy) }, onClick = { open = false; vm.duplicate(food) })
                                            if (owns) DropdownMenuItem(leadingIcon = { Glyph(R.drawable.ic_edit) },
                                                    text = { Text("修改") }, onClick = { open = false; vm.edit(food) })
                                            if (food.events().isNotEmpty()) DropdownMenuItem(leadingIcon = { Glyph(R.drawable.ic_history) },
                                                    text = { Text("取用紀錄") }, onClick = { open = false; vm.eventFoodId = food.id })
                                            if (owns) DropdownMenuItem(leadingIcon = { Glyph(R.drawable.ic_check) },
                                                    text = { Text("全部吃完") }, onClick = { open = false; vm.requestAction(food, "EAT") })
                                            if (canManage) {
                                                HorizontalDivider()
                                                DropdownMenuItem(leadingIcon = { Glyph(R.drawable.ic_trash) },
                                                    text = { Text("丟棄剩餘") }, onClick = { open = false; vm.requestAction(food, "DISCARD") })
                                                DropdownMenuItem(leadingIcon = { Glyph(R.drawable.ic_trash) },
                                                    text = { Text("移至回收桶", color = MaterialTheme.colorScheme.error) }, onClick = { open = false; vm.requestAction(food, "DELETE") })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, windowInsets = WindowInsets(0,0,0,0)) {
                listOf(Page.HOME, Page.SHELVES, null, Page.FEED, Page.ME).forEach { target ->
                    if (target == null) FloatingActionButton(onClick = { if (!vm.busy) vm.newFood() },
                        containerColor = Forest, contentColor = Cream, shape = androidx.compose.foundation.shape.CircleShape,
                        modifier = Modifier.size(54.dp)) {
                        Glyph(R.drawable.ic_plus, "新增食物")
                    } else NavigationBarItem(selected = page == target, onClick = { go(target) },
                        icon = { Glyph(target.icon) }, label = { Text(target.label) })
                }
            }
        }
    }

    vm.formId?.let { id ->
        val existing = all.firstOrNull { it.id == id && it.ownerId == vm.ownerId && it.state == "active" }
        if (!vm.editing || existing != null) {
            FoodForm(id, existing, collaborative, vm.ownerId, vm.busy, vm.error, { vm.formId = null }, (board.zones + active.map { it.location }).distinct(), board, vm.template, all.filter { it.ownerId == board.uid }, { vm.formId = null; go(Page.BULK) }, demoActions != null) { food, barcode, icon ->
                vm.save(food) {
                    board.prefs.edit().putString(iconPref(food.name), icon).apply()
                    if (barcode != null) BarcodeCatalog(context, vm.ownerId).remember(barcode, food.name)
                }
            }
        } else if (vm.foods != null) {
            AlertDialog(onDismissRequest = { vm.formId = null }, title = { Text("食物已刪除或處理完畢") },
                confirmButton = { TextButton(onClick = { vm.formId = null }) { Text("關閉") } })
        }
    }
    vm.targetId?.let { id ->
        val food = all.firstOrNull { it.id == id }
        val action = FoodAction.entries.firstOrNull { it.name == vm.actionName }
        val label = action?.label ?: "移至回收桶"
        AlertDialog(
            onDismissRequest = { if (!vm.busy) vm.targetId = null },
            title = { Text(label) },
            text = {
                Text(vm.error ?: when {
                    food == null -> "這筆食物已不在清單中。"
                    action == null -> "確定移至回收桶「${food.name}」？可從「我的」還原。"
                    action == FoodAction.TAKE -> "取用「${food.name}」一份？會記錄取用帳號與時間。"
                    else -> "將「${food.name}」所有剩餘數量標記為${if (action == FoodAction.EAT) "已吃完" else "已丟棄"}，保留歷史紀錄。"
                })
            },
            confirmButton = {
                TextButton(enabled = !vm.busy && food != null, onClick = {
                    vm.confirmAction(board.nickname.ifBlank { email ?: "我" })
                }) { Text(if (vm.busy) "處理中…" else label, color = if (action == null) MaterialTheme.colorScheme.error else Forest) }
            },
            dismissButton = { TextButton(enabled = !vm.busy, onClick = { vm.targetId = null }) { Text("取消") } },
        )
    }
    vm.eventFoodId?.let { id ->
        val food = all.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { vm.eventFoodId = null },
            title = { Text(food?.name ?: "紀錄已刪除") },
            text = {
                LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(food?.events().orEmpty().reversed()) { EventText(it) }
                }
            },
            confirmButton = { TextButton(onClick = { vm.eventFoodId = null }) { Text("關閉") } },
        )
    }
}

private fun stateLabel(food: Food): String = when (food.state) {
    "eaten" -> "已吃完"
    "discarded" -> "已丟棄"
    else -> "剩餘 ${food.quantity} 份"
}

@Composable
private fun EventText(event: FoodEvent) {
    val time = remember(event.atMillis) {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(event.atMillis))
    }
    Text("${event.actorName} · ${when (event.kind) {
        "UNDO" -> "復原"
        "TAKE" -> "取用"
        "EAT" -> "吃完"
        else -> "丟棄"
    }} ${event.quantity} 份\n$time", style = MaterialTheme.typography.bodySmall)
}


@Composable
private fun ChoiceMenu(label: String, options: List<String>, category: String, select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
            Glyph(when (category) {
                "位置" -> R.drawable.ic_pin
                "成員" -> R.drawable.ic_person
                else -> R.drawable.ic_filter
            }, size = 16)
            Spacer(Modifier.width(4.dp))
            Text(if (label == options.first()) category else label, Modifier.widthIn(max = 130.dp), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Spacer(Modifier.width(5.dp))
            Glyph(R.drawable.ic_down, size = 15)
        }
        DropdownMenu(open, { open = false }) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { open = false; select(index) },
                    trailingIcon = { if (label == option) Glyph(R.drawable.ic_check, tint = Forest) })
            }
        }
    }
}
