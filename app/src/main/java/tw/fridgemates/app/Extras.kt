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

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions

@Composable
internal fun FoodTile(food: Food) {
    Box(Modifier.size(38.dp).background(Sage, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
        val glyph = when {
            listOf("奶", "豆漿", "茶", "果汁").any { it in food.name } -> "🥛"
            listOf("麵包", "吐司", "餅").any { it in food.name } -> "🍞"
            listOf("橘", "柑", "果", "葡萄").any { it in food.name } -> "🍊"
            listOf("菜", "蔥", "椒", "番茄").any { it in food.name } -> "🥬"
            "蛋" in food.name -> "🥚"
            else -> ""
        }
        if (glyph.isEmpty()) Glyph(R.drawable.ic_bowl, tint = Forest) else Text(glyph)
    }
}

@Composable
internal fun RecognitionTools(photo: String, enabled: Boolean, owner: String, demo: Boolean,
    onBarcode: (String?) -> Unit, use: (String) -> Unit) {
    val context = LocalContext.current
    val catalog = remember(context, owner) { BarcodeCatalog(context, owner) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var suggestion by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var barcode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var manual by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var retry by remember { mutableStateOf(false) }
    var samples by remember { mutableStateOf(false) }

    fun lookup(raw: String, format: String? = null) {
        val candidate = if (format == "UPC_E") expandUpce(raw) ?: raw else raw
        val code = productCode(candidate)
        if (code == null) {
            message = "這個號碼的格式或校驗碼不正確，請重新掃描或輸入。"
            return
        }
        barcode = code
        onBarcode(code)
        suggestion = ""
        retry = false
        val savedName = catalog.find(code)
        if (savedName != null) {
            suggestion = savedName
            message = "已找到先前在這台裝置儲存的品名。"
            return
        }
        scope.launch {
            busy = true
            message = "已讀取條碼，正在查詢品名…"
            try {
                val bundled = catalog.findBundled(code)
                if (bundled != null) {
                    suggestion = bundled
                    message = "品名來自台灣離線商品庫 · Open Food Facts"
                    return@launch
                }
                when (val result = findProduct(code)) {
                    is ProductLookup.Found -> {
                        suggestion = result.name
                        message = "品名來自 Open Food Facts，採用前請確認包裝。"
                    }
                    ProductLookup.Missing -> message = "商品庫未收錄品名。填好食物名稱並儲存，下次就能叫出這筆資料。"
                    ProductLookup.Offline, ProductLookup.Busy -> {
                        retry = true
                        message = "暫時無法查詢。可以重試，或填寫品名後儲存。"
                    }
                }
            } finally { busy = false }
        }
    }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { lookup(it, result.formatName) }
    }
    if (samples) AlertDialog(
        onDismissRequest = { samples = false },
        title = { Text("測試商品條碼") },
        text = {
            Column {
                TextButton(onClick = { samples = false; lookup("4710098142549") }) { Text("77 新貴派 · 台灣資料") }
                TextButton(onClick = { samples = false; lookup("3017620422003") }) { Text("Nutella · 全球資料") }
            }
        },
        confirmButton = { TextButton(onClick = { samples = false }) { Text("關閉") } },
    )
    if (manual) AlertDialog(
        onDismissRequest = { manual = false },
        title = { Text("輸入包裝上的條碼") },
        text = { OutlinedTextField(input, { input = it.take(18) }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            label = { Text("8、12、13 或 14 碼") }) },
        confirmButton = { TextButton(enabled = productCode(input) != null, onClick = {
            manual = false
            lookup(input)
        }) { Text("查詢") } },
        dismissButton = { TextButton(onClick = { manual = false }) { Text("取消") } },
    )
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow {
        TextButton(enabled = enabled && !busy, onClick = {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.PRODUCT_CODE_TYPES).setBeepEnabled(false))
        }) { Text("掃描商品條碼") }
        TextButton(enabled = enabled && !busy, onClick = { input = barcode; manual = true }) { Text("輸入條碼") }
        if (demo) TextButton(enabled = enabled && !busy, onClick = { samples = true }) { Text("試用測試條碼") }
        if (photo.isNotBlank()) TextButton(enabled = enabled && !busy, onClick = {
            scope.launch {
                busy = true
                val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
                try {
                    val data = Base64.decode(photo, Base64.DEFAULT)
                    val bitmap = requireNotNull(BitmapFactory.decodeByteArray(data, 0, data.size))
                    suggestion = labeler.process(InputImage.fromBitmap(bitmap, 0)).await().firstOrNull()?.text.orEmpty()
                    message = if (suggestion.isBlank()) "未辨識到物品，請手動輸入。" else "照片辨識建議，請確認名稱。"
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    message = "照片辨識暫時無法使用。"
                } finally { labeler.close(); busy = false }
            }
        }) { Text("辨識照片") }
    }
    if (barcode.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("已讀取條碼 · " + barcode, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Muted)
        TextButton(enabled = enabled && !busy, onClick = {
            barcode = ""
            suggestion = ""
            message = ""
            retry = false
            onBarcode(null)
        }) { Text("解除") }
    }
    if (retry) TextButton(enabled = enabled && !busy, onClick = { lookup(barcode) }) { Text("重試查詢") }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall, color = Muted)
    if (suggestion.isNotBlank()) TextButton(onClick = { use(suggestion); suggestion = "" }) { Text("採用 " + suggestion) }
}

@Composable
internal fun RecipePanel(foods: List<Food>) {
    val pantry = foods.map { it.name }.distinct().take(18)
    Pane {
        Text("可用食材", style = MaterialTheme.typography.titleMedium)
        Text(pantry.joinToString("、").ifBlank { "目前沒有可用食材。" })
    }
    if (pantry.isNotEmpty()) {
        val produce = pantry.filter { name -> listOf("菜", "蔥", "椒", "菇", "番茄", "瓜", "蘿蔔").any { it in name } }
        val starch = pantry.firstOrNull { name -> listOf("飯", "麵", "吐司", "麵包").any { it in name } }
        val protein = pantry.firstOrNull { name -> listOf("肉", "雞", "蛋", "豆腐", "魚").any { it in name } }
        Pane {
            Text("優先使用", style = MaterialTheme.typography.titleMedium)
            Text(pantry.take(3).joinToString("、") + "。清單依到期日排列。")
        }
        if (produce.isNotEmpty()) Pane {
            Text("蔬菜湯", style = MaterialTheme.typography.titleMedium)
            Text("推薦食材：" + produce.take(3).joinToString("、"))
            Text("把蔬菜洗淨切好，較硬的先入鍋，煮軟後再加葉菜，最後調味。")
        }
        if (starch != null && (protein != null || produce.isNotEmpty())) Pane {
            Text("主食配菜", style = MaterialTheme.typography.titleMedium)
            Text(listOfNotNull(starch, protein, produce.firstOrNull()).joinToString("、"))
            Text("將配料分開處理並充分煮熟，再搭配主食。")
        }
    }
}
