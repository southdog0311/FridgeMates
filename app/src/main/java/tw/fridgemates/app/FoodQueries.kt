package tw.fridgemates.app
import java.time.LocalDate
enum class FoodFilter(val label: String) {
    ALL("全部"), SOON("即將過期"), EXPIRED("已過期"), SHARED("共享"),
}

fun filterFoods(
    foods: List<Food>, query: String, filter: FoodFilter, location: String,
    mineOnly: Boolean, ownerId: String, today: LocalDate,
): List<Food> = foods.filter { food ->
    food.state == "active" && !food.trashed &&
        (!mineOnly || food.ownerId == ownerId) &&
        (location.isEmpty() || food.location == location) &&
        listOf(food.name, food.ownerName, food.location).any { it.contains(query.trim(), ignoreCase = true) } &&
        when (filter) {
            FoodFilter.ALL -> true
            FoodFilter.SOON -> freshness(food.expiryDay, today) == Freshness.SOON
            FoodFilter.EXPIRED -> freshness(food.expiryDay, today) == Freshness.EXPIRED
            FoodFilter.SHARED -> food.shared
        }
}



internal fun expirySummary(expiryDay: Long, today: LocalDate): String =
    if (expiryDay == NO_DATE) "未設期限" else when (val days = expiryDay - today.toEpochDay()) {
        0L -> "今天到期"
        1L -> "明天到期"
        in Long.MIN_VALUE..-1L -> "已過期 ${-days} 天"
        else -> "剩 $days 天"
    }
