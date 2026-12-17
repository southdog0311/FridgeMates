package tw.fridgemates.app

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

internal fun frequentFoods(rows: List<Food>, owner: String) = rows
    .filter { it.ownerId == owner && !it.trashed }
    .groupBy { it.name.trim().lowercase() }
    .values.sortedWith(compareByDescending<List<Food>> { it.size }.thenByDescending { group -> group.maxOf { it.createdAt } })
    .take(5).map { group -> group.maxBy { it.createdAt } }

internal fun pendingRequests(food: Food, rows: List<Entry>) = rows.filter {
    food.tag == "ASK" && it.kind == "ask" && it.text == food.id && it.author != food.ownerId && it.answer(food, rows) == null
}.distinctBy { it.author }

// The open space already has its own food and board listeners.
@Composable
internal fun WatchOtherSpaces(uid: String, ids: Set<String>) {
    val app = LocalContext.current.applicationContext as FridgeMatesApplication
    val db = app.firestore ?: return
    var changes by remember(uid) { mutableIntStateOf(0) }
    DisposableEffect(uid, ids) {
        val listeners = ids.flatMap { id ->
            val group = db.collection("groups").document(id)
            listOf(group.collection("foods").whereEqualTo("ownerId", uid),
                group.collection("board").whereIn("kind", listOf("ask", "notice", "schedule"))).map { query ->
                query.addSnapshotListener { snap, error ->
                    if (error == null && snap != null && !snap.metadata.isFromCache) changes++
                }
            }
        }
        onDispose { listeners.forEach { it.remove() } }
    }
    LaunchedEffect(changes, ids) {
        delay(450)
        requestWidgetUpdate(app)
    }
}
