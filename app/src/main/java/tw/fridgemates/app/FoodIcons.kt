package tw.fridgemates.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import android.content.SharedPreferences

internal data class FoodIcon(val key: String, val art: Int, val terms: String) {
    val label = terms.substringBefore('|')
    val words = terms.split('|')
}

// Match prepared foods before ingredients, and storage categories last.
internal val foodIcons = listOf(
    FoodIcon("cake", R.drawable.food_cake, "蛋糕|提拉米蘇|cake"),
    FoodIcon("cookie", R.drawable.food_cookie, "餅乾|曲奇|蘇打餅|cookie"),
    FoodIcon("chips", R.drawable.food_chips, "洋芋片|薯片|零食|脆片|chips"),
    FoodIcon("choc", R.drawable.food_choc, "巧克力|可可磚|chocolate"),
    FoodIcon("ice", R.drawable.food_ice, "冰淇淋|雪糕|冰棒|冰品|icecream"),
    FoodIcon("dumpling", R.drawable.food_dumpling, "水餃|餃子|鍋貼|餛飩|餃|dumpling"),
    FoodIcon("bun", R.drawable.food_bun, "包子|饅頭|肉包|小籠包|銀絲卷"),
    FoodIcon("pizza", R.drawable.food_pizza, "披薩|比薩|pizza"),
    FoodIcon("sandwich", R.drawable.food_sandwich, "三明治|漢堡|burger|sandwich"),
    FoodIcon("pudding", R.drawable.food_pudding, "布丁|果凍|仙草凍"),
    FoodIcon("soup", R.drawable.food_soup, "湯|羹|火鍋湯底|鍋物|soup"),
    FoodIcon("noodle", R.drawable.food_noodle, "麵條|義大利麵|泡麵|拉麵|烏龍麵|米粉|冬粉|麵食|noodle|pasta"),
    FoodIcon("rice", R.drawable.food_rice, "白飯|飯|白米|糙米|五穀|米食|rice"),
    FoodIcon("sushi", R.drawable.food_sushi, "壽司|生魚片|sushi"),
    FoodIcon("jam", R.drawable.food_jam, "果醬|抹醬|jam"),
    FoodIcon("tea", R.drawable.food_tea, "茶飲|紅茶|烏龍茶|綠茶|青茶|普洱|抹茶|茶葉|tea"),
    FoodIcon("boba", R.drawable.food_boba, "珍奶|珍珠奶茶|奶茶|波霸"),
    FoodIcon("drink", R.drawable.food_drink, "果汁|豆漿|飲料|飲品|豆奶|燕麥奶|杏仁奶|果茶|奶昔|juice"),
    FoodIcon("coffee", R.drawable.food_coffee, "咖啡|拿鐵|美式|coffee|latte"),
    FoodIcon("beer", R.drawable.food_beer, "啤酒|beer"),
    FoodIcon("wine", R.drawable.food_wine, "紅酒|白酒|葡萄酒|酒類|wine"),
    FoodIcon("soda", R.drawable.food_soda, "汽水|可樂|雪碧|碳酸飲料|cola|soda"),
    FoodIcon("water", R.drawable.food_water, "礦泉水|氣泡水|純水|開水|飲用水|water"),
    FoodIcon("canned", R.drawable.food_canned, "罐頭|罐裝|canned"),
    FoodIcon("butter", R.drawable.food_butter, "奶油|牛油|butter"),
    FoodIcon("cheese", R.drawable.food_cheese, "起司|芝士|乾酪|cheese"),
    FoodIcon("dairy", R.drawable.food_dairy, "優格|乳酪|yogurt"),
    FoodIcon("yog", R.drawable.food_yog, "優酪乳|鮮乳|牛奶|鮮奶|牛乳|milk"),
    FoodIcon("bread", R.drawable.food_bread, "麵包|吐司|可頌|麵包類|bread|toast"),
    FoodIcon("tofu", R.drawable.food_tofu, "豆腐|豆干|豆乾|豆皮|tofu"),
    FoodIcon("sausage", R.drawable.food_sausage, "香腸|熱狗|臘腸|sausage"),
    FoodIcon("pork", R.drawable.food_pork, "豬肉|五花肉|培根|豬排|排骨|pork|bacon"),
    FoodIcon("chicken", R.drawable.food_chicken, "雞腿|雞胸|雞翅|雞肉|鴨肉|禽肉|chicken"),
    FoodIcon("beef", R.drawable.food_beef, "牛肉|牛排|牛腱|牛腩|肉類|肉片|絞肉|火鍋肉|beef|steak"),
    FoodIcon("shrimp", R.drawable.food_shrimp, "蝦|shrimp|prawn"),
    FoodIcon("crab", R.drawable.food_crab, "螃蟹|蟹肉|蟹腳|crab"),
    FoodIcon("fish", R.drawable.food_fish, "魚|海鮮|水產|fish|salmon"),
    FoodIcon("sauce", R.drawable.food_sauce, "醬油|調味料|醋|調味醬|醬料|番茄醬|花生醬|sauce"),
    FoodIcon("nut", R.drawable.food_nut, "堅果|杏仁|核桃|花生|腰果|開心果|nut"),
    FoodIcon("apple", R.drawable.food_apple, "蘋果|apple"),
    FoodIcon("banana", R.drawable.food_banana, "香蕉|banana"),
    FoodIcon("lemon", R.drawable.food_lemon, "檸檬|萊姆|lemon"),
    FoodIcon("melon", R.drawable.food_melon, "西瓜|watermelon"),
    FoodIcon("peach", R.drawable.food_peach, "水蜜桃|桃子|蜜桃|peach"),
    FoodIcon("avo", R.drawable.food_avo, "酪梨|牛油果|avocado"),
    FoodIcon("tomato", R.drawable.food_tomato, "番茄|蕃茄|tomato"),
    FoodIcon("carrot", R.drawable.food_carrot, "紅蘿蔔|胡蘿蔔|carrot"),
    FoodIcon("mush", R.drawable.food_mush, "菇|蘑菇|木耳|菌類|mushroom"),
    FoodIcon("corn", R.drawable.food_corn, "玉米|corn"),
    FoodIcon("onion", R.drawable.food_onion, "洋蔥|蒜頭|大蒜|onion|garlic"),
    FoodIcon("potato", R.drawable.food_potato, "馬鈴薯|洋芋|地瓜|番薯|薯仔|potato"),
    FoodIcon("cucumber", R.drawable.food_cucumber, "小黃瓜|青瓜|大黃瓜|cucumber"),
    FoodIcon("broccoli", R.drawable.food_broccoli, "花椰菜|西蘭花|broccoli"),
    FoodIcon("pumpkin", R.drawable.food_pumpkin, "南瓜|pumpkin"),
    FoodIcon("pepper", R.drawable.food_pepper, "辣椒|甜椒|青椒|pepper"),
    FoodIcon("oil", R.drawable.food_oil, "食用油|橄欖油|香油|麻油|沙拉油|油品|oil"),

    FoodIcon("salt", R.drawable.food_salt, "食鹽|鹽巴|砂糖|白糖|麵粉|澱粉|salt|sugar"),
    FoodIcon("beans", R.drawable.food_beans, "毛豆|豌豆|黃豆|紅豆|豆類|beans"),
    FoodIcon("berry", R.drawable.food_berry, "莓果|莓|葡萄|berry"),
    FoodIcon("fruit", R.drawable.food_fruit, "橘|柑|柳丁|水果|芭樂|芒果|鳳梨|橙|orange"),
    FoodIcon("leaf", R.drawable.food_leaf, "生菜|高麗菜|蔬菜|青菜|蔥|蔬果|菜"),
    FoodIcon("egg", R.drawable.food_egg, "雞蛋|皮蛋|鴨蛋|蛋類|蛋|egg"),
    FoodIcon("frozen", R.drawable.food_frozen, "冷凍食品|冷凍|冰塊|frozen"),
    FoodIcon("box", R.drawable.food_box, "食物盒"),
)

private val englishSeparator = Regex("[^a-z]+")
internal fun iconName(name: String) = name.filterNot { it.isWhitespace() }.lowercase()
internal fun iconPref(name: String) = "food-icon-" + iconName(name)

internal fun findIcon(name: String, choice: String? = null): FoodIcon {
    if (!choice.isNullOrEmpty()) foodIcons.firstOrNull { it.key == choice }?.let { return it }
    val normalized = iconName(name)
    val english = name.lowercase().split(englishSeparator)
    return foodIcons.firstOrNull { icon ->
        icon.words.any { word ->
            if (word.first() in 'a'..'z') word == normalized || word in english else normalized.contains(word)
        }
    } ?: foodIcons.last()
}

@Composable
internal fun FoodTile(food: Food, board: SpaceBoard) {
    val prefs = board.prefs
    val key = iconPref(food.name)
    var choice by remember(prefs, key) { mutableStateOf(prefs.getString(key, null)) }
    DisposableEffect(prefs, key) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == key) choice = prefs.getString(key, null)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    Surface(color = Sage, shape = MaterialTheme.shapes.small) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            val icon = remember(food.name, choice) { findIcon(food.name, choice) }
            Image(painterResource(icon.art), null)
        }
    }
}

@Composable
internal fun FoodIconPicker(name: String, choice: String?, enabled: Boolean, select: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = remember(name, choice) { findIcon(name, choice) }
    TextButton(enabled = enabled, onClick = { open = true }) {
        Image(painterResource(current.art), null)
        Spacer(Modifier.width(8.dp))
        Text((if (choice == null) "自動辨識" else "自訂圖示") + " · " + current.label)
        Glyph(R.drawable.ic_next, size = 16)
    }
    if (open) AlertDialog(onDismissRequest = { open = false },
        title = { Text("選擇食物圖示") },
        text = {
            Column {
                Text("儲存後，這台裝置會記住此空間的同名食物圖示。", style = MaterialTheme.typography.bodySmall)
                LazyVerticalGrid(GridCells.Adaptive(64.dp), Modifier.heightIn(max = 340.dp)) {
                    items(foodIcons, key = { it.key }) { icon ->
                        Surface(onClick = { select(icon.key); open = false },
                            modifier = Modifier.padding(2.dp), shape = MaterialTheme.shapes.small,
                            color = if (current == icon) Sage else androidx.compose.ui.graphics.Color.Transparent) {
                            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(painterResource(icon.art), null)
                                Text(icon.label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { select(null); open = false }) { Text("自動辨識") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text("取消") } })
}
