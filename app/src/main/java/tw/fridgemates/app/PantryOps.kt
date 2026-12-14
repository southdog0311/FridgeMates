package tw.fridgemates.app

import androidx.room.withTransaction
import kotlinx.coroutines.tasks.await
import java.util.UUID

internal suspend fun FoodStore.addBatch(rows: List<Food>) {
    require(rows.size in 1..30 && rows.map { it.id }.distinct().size == rows.size)
    val cloud = firestore
    if (cloud == null) {
        database.withTransaction { dao.upsert(rows.map { mergedFood(it, dao.get(scope, it.id), false) }) }
    } else cloud.runTransaction { tx ->
        val pairs = rows.map {
            val ref = requireNotNull(collection).document(it.id)
            ref to mergedFood(it, readFood(tx.get(ref)), false)
        }
        pairs.forEach { (ref, row) -> tx.set(ref, row.cloudFields()) }
    }.await()
}

internal fun undoLast(row: Food, actor: String, operation: String, now: Long): Food {
    val events = row.events()
    val last = events.last()
    check(!row.trashed && last.actorId == actor && last.operationId == operation &&
        last.kind in listOf("TAKE", "EAT", "DISCARD") && now - last.atMillis in 0..300000 &&
        last.quantity in 1..(999 - row.quantity)) { "只能復原自己五分鐘內的最後一筆操作。" }
    val reversal = last.copy(operationId = UUID.randomUUID().toString(), atMillis = now, kind = "UNDO")
    return row.copy(quantity = row.quantity + last.quantity, state = "active",
        historyJson = historyGson.toJson(events + reversal))
}

internal fun Food.effectiveEvents(): List<FoodEvent> = events().fold(mutableListOf()) { result, event ->
    if (event.kind != "UNDO") result.add(event)
    else if (result.isNotEmpty()) result.removeAt(result.lastIndex)
    result
}

private suspend fun FoodStore.revise(food: Food, change: (Food) -> Food) {
    val cloud = firestore
    if (cloud == null) database.withTransaction {
        dao.upsert(listOf(change(requireNotNull(dao.get(scope, food.id)))))
    } else cloud.runTransaction { tx ->
        val ref = requireNotNull(collection).document(food.id)
        val old = requireNotNull(readFood(tx.get(ref)))
        val next = change(old)
        if (next.trashed != old.trashed) tx.update(ref, "trashed", next.trashed)
        else tx.update(ref, mapOf("state" to next.state, "quantity" to next.quantity,
            "history" to next.events().map(FoodEvent::asMap)))
    }.await()
}

internal suspend fun FoodStore.trash(food: Food, remove: Boolean) = revise(food) {
    check(it.trashed != remove && (it.ownerId == ownerId ||
        (isAdmin && it.expiryDay < taipeiToday().toEpochDay())))
    it.copy(trashed = remove)
}

internal suspend fun FoodStore.undo(food: Food, operation: String) = revise(food) {
    undoLast(it, ownerId, operation, System.currentTimeMillis())
}
