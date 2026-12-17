package tw.fridgemates.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneOffset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val pickerYears = 1900..2100

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FoodForm(
    id: String, food: Food?, cloud: Boolean, ownerId: String, busy: Boolean,
    error: String?, dismiss: () -> Unit, locations: List<String>, board: SpaceBoard, template: Food?, recent: List<Food>, bulk: () -> Unit, demo: Boolean, save: (Food, String?, String?) -> Unit,
) {
    val vm = screenModel<FoodFormViewModel>("form:$ownerId:$id") { FoodFormViewModel(id, food, ownerId).apply {
        if (food == null) {
            name = template?.name.orEmpty()
            ownerName = board.nickname.ifBlank { template?.ownerName.orEmpty() }
            location = template?.location ?: board.prefs.getString("place", "").orEmpty()
        }
    } }
    var scannedCode by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var showDatePicker by rememberSaveable(id) { mutableStateOf(false) }
    val simple = LocalSimple.current
    var options by rememberSaveable(id) { mutableStateOf(false) }
    val locked = busy || vm.processing
    val preferenceKey = iconPref(vm.name)
    var iconChoice by rememberSaveable(preferenceKey) {
        mutableStateOf(board.prefs.getString(preferenceKey, null))
    }

    val scroll = rememberScrollState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun clear(field: String) {
        if (vm.invalidField == field) {
            vm.invalidField = null
            vm.validation = null
        }
    }
    fun message(field: String) = vm.validation?.takeIf { vm.invalidField == field }
    Dialog(onDismissRequest = { if (!locked) dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Cream) {
            Column(Modifier.safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = dismiss, enabled = !locked) { Glyph(R.drawable.ic_close, "取消") }
                    Text(if (food == null) "新增食物" else "編輯食物", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge)
                    Button(onClick = { focus.clearFocus(); vm.validatedFood()?.let { board.prefs.edit().putString("place", it.location).apply(); save(it, scannedCode, iconChoice) } }, enabled = !locked) {
                        Text(if (busy) "儲存中…" else "儲存")
                    }
                }
                (vm.validation ?: error)?.let {
                    Text(it, Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (food == null) {
                        if (!simple) Row { TextButton(onClick = bulk, enabled = !locked) { Text("批次新增") } }
                        RecognitionTools(vm.photo, !locked, ownerId, demo, { scannedCode = it }) { vm.name = it.take(80); clear("name") }
                        if ((!simple || options) && recent.isNotEmpty()) {
                            Text("最近新增", style = MaterialTheme.typography.labelMedium, color = Muted)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                recent.filterNot { it.trashed }.sortedByDescending { it.createdAt }.distinctBy { it.name }.take(6).forEach { candidate ->
                                    SuggestionChip(onClick = {
                                        if (!locked) {
                                            scannedCode = null
                                            vm.name = candidate.name
                                            vm.location = candidate.location
                                            if (vm.ownerName.isBlank()) vm.ownerName = candidate.ownerName
                                            vm.validation = null
                                            vm.invalidField = null
                                        }
                                    }, enabled = !locked, label = { Text(candidate.name, maxLines = 1) })
                                }
                            }
                        }
                    }
                    FoodField("食物名稱", vm.name, { vm.name = it; clear("name") }, locked,
                        R.drawable.ic_bowl, message("name"), "例如：無糖豆漿")
                    if (!simple && vm.name.isNotBlank() && vm.photo.isBlank()) {
                        FoodIconPicker(vm.name, iconChoice, !locked) { iconChoice = it }
                    }
                    FoodField("你的名字", vm.ownerName, { vm.ownerName = it; clear("owner") }, locked,
                        R.drawable.ic_person, message("owner"), "清單上會顯示這個名字")
                    if (cloud) {
                        Text("取用方式", style = MaterialTheme.typography.titleSmall)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("個人專用", "自由取用", "取用前詢問", "公費採購").forEachIndexed { index, label ->
                                val selected = when (vm.tag) { "ASK" -> 2; "FUND" -> 3; else -> if (vm.shared) 1 else 0 }
                                FilterChip(selected == index, {
                                    vm.shared = index == 1 || index == 3
                                    vm.tag = when (index) { 2 -> "ASK"; 3 -> "FUND"; else -> "" }
                                }, enabled = !locked, label = { Text(label) })
                            }
                        }
                        Text(if (vm.shared) "空間成員都能取用。" else "空間成員能查看，由持有人管理取用。",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    FoodField("存放位置", vm.location, { vm.location = it; clear("place") }, locked,
                        R.drawable.ic_pin, message("place"), "選下方位置，或自行輸入")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf("食物櫃", "冷藏", "冷凍", "零食架") + locations.sorted()).distinct().forEach { place ->
                            FilterChip(vm.location == place, { vm.location = place; clear("place"); focus.clearFocus() },
                                enabled = !locked, label = { Text(place, Modifier.widthIn(max = 180.dp), maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) })
                        }
                    }
                    FoodField("保存期限", vm.expiry, { vm.expiry = it; clear("expiry") }, locked,
                        R.drawable.ic_clock, message("expiry"), "YYYY-MM-DD，可留白") {
                        IconButton(onClick = { focus.clearFocus(); showDatePicker = true }, enabled = !locked) {
                            Glyph(R.drawable.ic_calendar, "開啟日曆")
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(vm.expiry.isBlank(), { vm.expiry = ""; clear("expiry") }, enabled = !locked, label = { Text("無期限") })
                        listOf(0L to "今天", 1L to "明天", 3L to "3 天後", 7L to "7 天後").forEach { (days, label) ->
                            val date = LocalDate.now().plusDays(days).toString()
                            FilterChip(vm.expiry == date, { vm.expiry = date; clear("expiry"); focus.clearFocus() },
                                enabled = !locked, label = { Text(label) })
                        }
                    }
                    if (food == null) {
                        val count = vm.quantity.toIntOrNull() ?: 0
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("數量（份）", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            IconButton(enabled = !locked && count > 1,
                                onClick = { vm.quantity = (count - 1).toString(); clear("quantity") }) {
                                Glyph(R.drawable.ic_minus, "減少一份")
                            }
                            OutlinedTextField(vm.quantity, { vm.quantity = it; clear("quantity") },
                                Modifier.width(86.dp).semantics { contentDescription = "份數" },
                                singleLine = true, enabled = !locked, isError = message("quantity") != null,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            IconButton(enabled = !locked && count in 0..998,
                                onClick = { vm.quantity = (count + 1).toString(); clear("quantity") }) {
                                Glyph(R.drawable.ic_plus, "增加一份")
                            }
                        }
                    } else Text("剩餘 ${food.quantity} 份，請在清單上記錄取用。")
                    HorizontalDivider()
                    if (simple) TextButton(enabled = !locked, onClick = { options = !options }) {
                        Text(if (options) "收合更多設定" else "更多設定 · 照片與圖示")
                    }
                    if (!simple || options) {
                        if (simple && food == null) TextButton(onClick = bulk, enabled = !locked) { Text("批次新增") }
                        if (simple && vm.name.isNotBlank() && vm.photo.isBlank()) {
                            FoodIconPicker(vm.name, iconChoice, !locked) { iconChoice = it }
                        }
                        Text("照片（選填）", style = MaterialTheme.typography.titleSmall)
                        PhotoEditor(vm.photo, !locked, { vm.photo = it }, { vm.processing = it })
                        if (vm.processing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
    if (showDatePicker) {
        val initialDate = runCatching { LocalDate.parse(vm.expiry.trim()) }.getOrNull()
            ?.takeIf { it.year in pickerYears } ?: LocalDate.now()
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = pickerYears,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { millis ->
                        vm.expiry = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        clear("expiry")
                    }
                    showDatePicker = false
                }, enabled = picker.selectedDateMillis != null) { Text("確認") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = picker)
        }
    }
}

@Composable
private fun FoodField(label: String, value: String, update: (String) -> Unit, busy: Boolean,
    icon: Int, problem: String?, hint: String, trailing: (@Composable () -> Unit)? = null) {
    OutlinedTextField(value, update, Modifier.fillMaxWidth(), label = { Text(label) },
        leadingIcon = { Glyph(icon) }, trailingIcon = trailing, placeholder = { Text(hint) },
        isError = problem != null, enabled = !busy, singleLine = true,
        shape = MaterialTheme.shapes.small, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
}
