package tw.fridgemates.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun PantryActions(frequent: List<Food>, refill: (Food) -> Unit, go: (Page) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Page.SHOP, Page.COOK, Page.CLEAN, Page.BULK).forEach { page ->
            val repeat = page == Page.BULK && frequent.isNotEmpty()
            val label = when (page) {
                Page.SHOP -> "採購"
                Page.COOK -> "菜單"
                Page.CLEAN -> "清櫃"
                else -> if (repeat) "再添一份" else "批次新增"
            }
            Box(Modifier.weight(1f)) {
                Surface(onClick = {
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    if (repeat) expanded = true else go(page)
                }, shape = MaterialTheme.shapes.medium,
                    color = if (page == Page.BULK) MaterialTheme.colorScheme.tertiaryContainer else Sage) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val tint = if (page == Page.BULK) MaterialTheme.colorScheme.tertiary else Forest
                        Glyph(page.icon, tint = tint, size = 22)
                        Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (page == Page.BULK) DropdownMenu(expanded, { expanded = false }) {
                    frequent.forEach { food ->
                        DropdownMenuItem(text = { Column(Modifier.widthIn(max = 220.dp)) {
                            Text(food.name, style = MaterialTheme.typography.titleSmall)
                            Text(food.location, color = Muted, style = MaterialTheme.typography.bodySmall)
                        } }, onClick = { expanded = false; refill(food) })
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("批次新增") }, onClick = { expanded = false; go(Page.BULK) })
                }
            }
        }
    }
}
