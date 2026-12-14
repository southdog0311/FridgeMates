package tw.fridgemates.app

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Form state survives rotation; validation belongs to the presentation model. */
class FoodFormViewModel(private val id: String, food: Food?, private val ownerId: String) : ViewModel() {
    var name by mutableStateOf(food?.name.orEmpty())
    var ownerName by mutableStateOf(food?.ownerName.orEmpty())
    var location by mutableStateOf(food?.location.orEmpty())
    var expiry by mutableStateOf(food?.let { LocalDate.ofEpochDay(it.expiryDay) }?.toString().orEmpty())
    var quantity by mutableStateOf((food?.quantity ?: 1).toString())
    var photo by mutableStateOf(food?.photo.orEmpty())
    var processing by mutableStateOf(false)
    var tag by mutableStateOf(food?.tag.orEmpty())
    var shared by mutableStateOf(food?.shared ?: false)
    var invalidField by mutableStateOf<String?>(null)
    var validation by mutableStateOf<String?>(null)

    fun validatedFood(): Food? {
        val dateInput = expiry.trim()
        val date = if (dateInput.isEmpty()) LocalDate.ofEpochDay(NO_DATE) else try {
            dateInput.takeIf(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")::matches)?.let(LocalDate::parse)?.takeIf { it.year >= 1 }
        } catch (_: DateTimeParseException) { null }
        val count = quantity.toIntOrNull()
        val issue = when {
            name.trim().length !in 1..80 -> "name" to "請填寫食物名稱，最多 80 字。"
            ownerName.trim().length !in 1..60 -> "owner" to "請填寫你的名字，最多 60 字。"
            location.trim().length !in 1..80 -> "place" to "請選擇或輸入位置，最多 80 字。"
            date == null -> "expiry" to "請選日期或輸入 YYYY-MM-DD。"
            count == null || count !in 1..999 -> "quantity" to "請輸入 1 至 999 份。"
            else -> null
        }
        invalidField = issue?.first
        validation = issue?.second
        if (validation == null && date != null && count != null) {
            return Food("", id, ownerId, name.trim(), ownerName.trim(), location.trim(),
                date.toEpochDay(), shared, count, photo, tag = tag)
        }
        return null
    }
}
