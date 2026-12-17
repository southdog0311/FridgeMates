package tw.fridgemates.app

import androidx.room.withTransaction
import java.util.UUID
import kotlinx.coroutines.tasks.await

internal fun Entry.answerId() = "plan_reply_" + UUID.nameUUIDFromBytes("$id:$author:$at".toByteArray())
internal fun Entry.answer(food: Food, rows: List<Entry>) = rows.find {
    it.id == answerId() && it.kind == "plan" && it.author == food.ownerId && it.text == food.id
}?.value

internal fun Food.hold(rows: List<Entry>) = rows.find {
    !shared && tag.isEmpty() && it.id == "plan_hold_$id" && it.author == ownerId &&
        it.text == id && it.at == editedAt && it.value.startsWith("hold:")
}

internal fun Food.reserve(previous: Entry?, now: Long): Food {
    val mode = previous?.value?.substringAfter(':')
    return copy(shared = mode == "shared" || mode == "FUND",
        tag = mode?.takeIf { it == "ASK" || it == "FUND" }.orEmpty(), editedAt = now)
}

internal fun Food.approve(ask: Entry, uid: String, now: Long): Food {
    check(ownerId == uid && tag == "ASK" && ask.text == id && ask.kind == "ask" && ask.author != uid)
    return applyFoodAction(this, FoodAction.TAKE, uid, "$ownerName（代扣）",
        false, ask.answerId().removePrefix("plan_reply_"), now, taipeiToday())
}

// The owner's plan and stock update commit together on Firestore. No permission is granted to the requester.
internal suspend fun SpaceBoard.decide(food: Food, ask: Entry? = null, approve: Boolean = false) {
    val now = System.currentTimeMillis()
    val previous = food.hold(rows)
    val mode = food.tag.ifEmpty { if (food.shared) "shared" else "private" }
    val key = ask?.answerId() ?: "plan_hold_" + food.id
    val result = when {
        ask != null -> if (approve) "已同意並代扣一份" else "未同意"
        previous != null -> "released"
        else -> "hold:$mode"
    }
    fun change(current: Food): Food {
        check(current.ownerId == uid && !current.trashed && current.state == "active")
        check(current.editedAt == food.editedAt && current.shared == food.shared && current.tag == food.tag)
        return when {
            ask == null -> current.reserve(previous, now)
            approve -> current.approve(ask, uid, now)
            else -> current
        }
    }
    val doc = store.collection?.document(food.id)
    if (doc == null) {
        store.database.withTransaction {
            if (ask != null) check(ask in pendingRequests(food, rows))
            val current = checkNotNull(store.dao.get(store.scope, food.id))
            store.dao.upsert(listOf(change(current)))
        }
        put("plan", food.id, result, key, now)
        return
    }
    val notes = checkNotNull(doc.parent.parent).collection("board")
    val decision = notes.document(key)
    checkNotNull(store.firestore).runTransaction { tx ->
        val current = checkNotNull(store.readFood(tx.get(doc)))
        if (ask != null) {
            val request = tx.get(notes.document(ask.id))
            check(request.getString("author") == ask.author && request.getString("kind") == "ask" &&
                request.getLong("at") == ask.at && request.getString("text") == food.id)
            check(!tx.get(decision).exists()) { "這筆詢問已回覆。" }
            check(ask.author in (tx.get(checkNotNull(notes.parent)).get("members") as List<*>))
        } else if (previous != null) {
            val stored = tx.get(decision)
            check(stored.getLong("at") == previous.at && stored.getString("value") == previous.value)
        }
        val next = change(current)
        if (ask == null) tx.update(doc, mapOf("shared" to next.shared, "tag" to next.tag, "editedAt" to now))
        else if (approve) tx.update(doc, mapOf("quantity" to next.quantity, "state" to next.state,
            "history" to next.events().map(FoodEvent::asMap)))
        tx.set(decision, mapOf("kind" to "plan", "author" to uid, "text" to food.id, "value" to result, "at" to now))
        Unit
    }.await()
}
