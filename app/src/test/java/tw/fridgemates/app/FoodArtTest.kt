package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test

class FoodArtTest {
    @Test fun inventoryArtUsesSpecificCategoriesAndFallsBackForUnknownNames() {
        assertEquals(R.drawable.food_berry, foodArt("藍莓"))
        assertEquals(R.drawable.food_dairy, foodArt("蜂蜜希臘優格"))
        assertEquals(R.drawable.food_drink, foodArt("蘋果汁"))
        assertNull(foodArt("冷凍水餃"))
    }
}
