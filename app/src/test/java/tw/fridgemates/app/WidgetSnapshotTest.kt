package tw.fridgemates.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSnapshotTest {
    @Test fun notificationScopeAndWidgetHeight() {
        assertEquals(listOf(0, 1, 3), listOf(125, 200, 300).map(::widgetRows))
        val foods = demoFoods(21000)
        val uid = foods.first { it.id == "berries" }.ownerId
        assertEquals(listOf("berries", "yogurt"), alertsFor(foods, uid, 21003).map { it.id })
    }
    @Test fun templatesAndRequestsStayScoped() {
        val foods = demoFoods(21000)
        val toast = foods.first { it.id == "toast" }
        val rows = frequentFoods(foods + toast, toast.ownerId)
        assertEquals(toast, rows.first())
        assertEquals(true, rows.all { it.ownerId == toast.ownerId && !it.trashed })
        val ask = Entry("1", "ask", toast.id, "", "other", 1)
        assertEquals(listOf(ask), pendingRequests(toast, listOf(ask, ask, ask.copy(text = "milk"))))
    }

    @Test fun demoCountsMatchPreviewAndIgnoreArchivedFood() {
        val today = 21000L
        val foods = demoFoods(today)
        assertEquals(WidgetSnapshot(2, 1, listOf("今天   ·   蜂蜜希臘優格", "2 天後   ·   燕麥奶")), WidgetSnapshot.fromFoods(foods, today, today + 3))
        val remaining = foods.map { if (it.id == "berries") it.copy(trashed = true) else it }
        assertEquals(WidgetSnapshot(2, 0, listOf("今天   ·   蜂蜜希臘優格", "2 天後   ·   燕麥奶")), WidgetSnapshot.fromFoods(remaining, today, today + 3))
    }
}

