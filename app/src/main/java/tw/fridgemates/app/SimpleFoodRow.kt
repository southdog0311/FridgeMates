package tw.fridgemates.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate

internal fun simpleFoodDetail(food: Food, held: Boolean) =
    listOf(food.location, food.ownerName, "${food.quantity} 份", if (held) "已預留" else "")
        .filter { it.isNotBlank() }.joinToString(" · ")

@Composable
internal fun SimpleFoodRow(food: Food, board: SpaceBoard, today: LocalDate, expand: () -> Unit) {
    val accent = when (freshness(food.expiryDay, today)) {
        Freshness.EXPIRED -> MaterialTheme.colorScheme.error
        Freshness.SOON -> MaterialTheme.colorScheme.tertiary
        Freshness.NORMAL -> Muted
    }
    Surface(onClick = expand, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FoodTile(food, board)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(food.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(6.dp))
                    Text(expirySummary(food.expiryDay, today), color = accent, style = MaterialTheme.typography.labelMedium)
                }
                Text(simpleFoodDetail(food, food.hold(board.rows) != null),
                    color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Glyph(R.drawable.ic_next, "展開操作", Muted, 16)
        }
    }
}
