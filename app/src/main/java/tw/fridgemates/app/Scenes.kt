package tw.fridgemates.app

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

internal enum class Scene(val title: String, val art: Int, val light: Color, val dark: Color,
    val paper: Color, val wash: Color) {
    Orchard("柑橘庭院", R.drawable.ic_orchard, Color(0xFF214F41), Color(0xFF0D3029), Color(0xFFFAF8F2), Color(0xFFE6EDE4)),
    Coast("晴日海岸", R.drawable.ic_coast, Color(0xFF22677A), Color(0xFF10384F), Color(0xFFF4F9FA), Color(0xFFD9EEF1)),
    Alpine("暮色山屋", R.drawable.ic_alpine, Color(0xFF585479), Color(0xFF292943), Color(0xFFF8F6FB), Color(0xFFEAE5F4)),
    Cafe("暖木咖啡館", R.drawable.ic_cafe, Color(0xFF834E39), Color(0xFF46291F), Color(0xFFFFF8EF), Color(0xFFF7E7D6));

    val gradient get() = Brush.linearGradient(listOf(light, dark))
}

internal val LocalScene = compositionLocalOf { Scene.Orchard }
internal val LocalSimple = compositionLocalOf { false }
private val LocalSimpleAction = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
internal fun SimpleSwitch() {
    val simple = LocalSimple.current
    val update = LocalSimpleAction.current
    Row(Modifier.fillMaxWidth().toggleable(simple, role = androidx.compose.ui.semantics.Role.Switch,
        onValueChange = update).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("精簡模式", style = MaterialTheme.typography.titleSmall)
            Text(if (simple) "點食物展開操作，關閉即可恢復完整版" else "簡化首頁、食物卡和新增表單",
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Switch(simple, null)
    }
}

internal val LocalNight = compositionLocalOf { false }
private val LocalNightAction = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
internal fun AppearanceToggle() {
    val update = LocalNightAction.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("深色模式", Modifier.weight(1f))
        Switch(LocalNight.current, update)
    }
}

private val LocalSelectScene = staticCompositionLocalOf<(Scene) -> Unit> { {} }

@Composable
internal fun SceneProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("appearance", 0) }
    var current by remember(prefs) {
        mutableStateOf(Scene.entries.find { it.name == prefs.getString("scene", null) } ?: Scene.Orchard)
    }
    val select = remember(prefs) {
        { scene: Scene ->
            current = scene
            prefs.edit().putString("scene", scene.name).apply()
        }
    }
    var simple by remember(prefs) { mutableStateOf(prefs.getBoolean("simple", false)) }
    var night by remember(prefs) { mutableStateOf(prefs.getBoolean("night", false)) }
    CompositionLocalProvider(LocalScene provides current, LocalSelectScene provides select,
        LocalSimple provides simple, LocalSimpleAction provides { simple = it; prefs.edit().putBoolean("simple", it).apply() },
        LocalNight provides night, LocalNightAction provides { night = it; prefs.edit().putBoolean("night", it).apply() },
        content = content)
}

@Composable
internal fun ScenePicker(compact: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    val current = LocalScene.current
    val select = LocalSelectScene.current
    if (compact) {
        IconButton(onClick = { open = true }) { Glyph(R.drawable.ic_scene, "場景布置", Forest) }
    } else {
        NavigationDrawerItem(icon = { Glyph(R.drawable.ic_scene) }, label = { Text("場景布置") },
            badge = { Text(current.title, color = Muted) }, selected = false, onClick = { open = true })
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        containerColor = Cream,
        title = { Text("場景布置") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("點選即可套用，只會更改這台裝置的外觀。")
                Scene.entries.forEach { scene ->
                    Surface(onClick = { select(scene); open = false }, shape = MaterialTheme.shapes.medium) {
                        Box(Modifier.fillMaxWidth().background(scene.gradient)) {
                            Image(painterResource(scene.art), null, Modifier.width(94.dp).align(Alignment.CenterEnd))
                            Row(Modifier.padding(start = 14.dp, end = 92.dp).heightIn(min = 76.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                if (current == scene) Glyph(R.drawable.ic_check, "目前使用", Champagne, 18)
                                Text(scene.title, Modifier.padding(start = 6.dp), color = Color.White)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("關閉") } },
    )
}
