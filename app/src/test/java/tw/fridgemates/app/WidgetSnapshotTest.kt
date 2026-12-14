package tw.fridgemates.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSnapshotTest {
    @Test fun demoCountsMatchPreviewAndIgnoreArchivedFood() {
        val today = 21000L
        val foods = demoFoods(today)
        assertEquals(WidgetSnapshot(2, 1), WidgetSnapshot.fromFoods(foods, today, today + 3))
        val remaining = foods.map { if (it.id == "berries") it.copy(trashed = true) else it }
        assertEquals(WidgetSnapshot(2, 0), WidgetSnapshot.fromFoods(remaining, today, today + 3))
    }
}

