package tw.fridgemates.app

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun GroupsScreen(account: Account, repository: GroupRepository,
    foodStore: (FridgeGroup) -> FoodRepository, onSignOut: () -> Unit, openDemo: () -> Unit = {}) {
    val vm = screenModel<GroupsViewModel>("groups:${account.uid}") { GroupsViewModel(repository, account) }
    var panel by androidx.compose.runtime.saveable.rememberSaveable(account.uid) { mutableStateOf("") }
    var qrVisible by remember { mutableStateOf(false) }
    val scanner = androidx.activity.compose.rememberLauncherForActivityResult(
        com.journeyapps.barcodescanner.ScanContract()
    ) { result ->
        result.contents?.let { contents ->
            vm.scan(contents)
        }
    }
    val group = vm.groups.firstOrNull { it.id == vm.selected }
    WatchOtherSpaces(account.uid, vm.groups.map { it.id }.filter { it != group?.id }.toSet())
    if (group != null) {
        if (qrVisible) GroupQrDialog(group.code, group.name, { qrVisible = false })
        key(group.id) {
            val store = remember(group.id, group.adminId, account.uid) { foodStore(group) }
            FridgeScreen(store, account.email, onSignOut, group = group,
                onGroups = { vm.selected = null }, onInvite = { qrVisible = true }, openDemo = openDemo)
        }
        return
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        var confirmExit by remember { mutableStateOf(false) }
        BrandHeader {
            ScenePicker(compact = true)
            IconButton(onClick = { confirmExit = true }, enabled = !vm.busy) { Glyph(R.drawable.ic_exit, "登出", Forest) }
        }
        if (confirmExit) AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("要登出嗎？") },
            text = { Text("重新登入後，就能再使用共用空間。") },
            confirmButton = { TextButton(onClick = { confirmExit = false; onSignOut() }) { Text("登出") } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("取消") } },
        )
        OrchardPanel("共用空間", "從早晨的鮮奶，到午後的餅乾。")
        TextButton(onClick = openDemo) { Text("打開展示冰箱") }
        Text("我的空間", style = MaterialTheme.typography.titleMedium)
        if (vm.groups.isEmpty()) {
            OutlinedCard(colors = CardDefaults.cardColors(containerColor = Sage), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("建立第一個共用空間", style = MaterialTheme.typography.titleMedium)
                    Text("和室友、家人或同事一起管理食物。", style = MaterialTheme.typography.bodyMedium, color = Forest)
                }
            }
        }
        vm.groups.forEach { item ->
            OutlinedCard(onClick = { vm.selected = item.id }, modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(46.dp).background(Sage, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                        Glyph(R.drawable.ic_group, tint = Forest, size = 26)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text(if (item.adminId == account.uid) "管理員" else "成員",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Glyph(R.drawable.ic_next, tint = Forest)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("create" to "建立空間", "join" to "加入空間").forEach { (key, title) ->
                FilterChip(selected = panel == key, enabled = !vm.busy,
                    onClick = { panel = if (panel == key) "" else key },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    leadingIcon = { Glyph(if (key == "create") R.drawable.ic_plus else R.drawable.ic_group, size = 18) },
                    label = { Text(title) })
            }
        }
        if (panel == "create") {
            Text("替共用空間取個名字", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(vm.name, { vm.name = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                shape = MaterialTheme.shapes.medium, leadingIcon = { Glyph(R.drawable.ic_group) }, placeholder = { Text("例如：宿舍廚房、辦公室") }, label = { Text("空間名稱") })
            Button(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium,
                enabled = !vm.busy && vm.name.trim().length in 1..60, onClick = {
                vm.create()
            }) { Text("建立空間") }
        } else if (panel == "join") {
            Text("掃描 QR Code 或貼上邀請碼", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium,
                enabled = !vm.busy, onClick = {
                scanner.launch(com.journeyapps.barcodescanner.ScanOptions()
                    .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
                    .setPrompt("掃描 FridgeMates 空間邀請碼")
                    .setBeepEnabled(false).setOrientationLocked(false))
            }) { Glyph(R.drawable.ic_qr); Spacer(Modifier.width(8.dp)); Text("掃描加入") }
            OutlinedTextField(vm.code, { vm.code = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                shape = MaterialTheme.shapes.medium, leadingIcon = { Glyph(R.drawable.ic_qr) }, label = { Text("輸入邀請碼") })
            Button(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium,
                enabled = !vm.busy && vm.code.trim().matches(Regex("[a-f0-9]{32}([a-f0-9]{32})?")), onClick = {
                vm.join()
            }) { Text("加入空間") }
        }
        vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

    }
}


