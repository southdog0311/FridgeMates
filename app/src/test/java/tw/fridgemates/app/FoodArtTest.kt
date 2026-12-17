package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test

class FoodArtTest {
    @Test fun categoryAndPreparedFoodTakePriority() {
        mapOf("藍莓" to "berry", "蜂蜜希臘優格" to "dairy", "蘋果汁" to "drink",
            "冷凍水餃" to "dumpling", "牛奶巧克力" to "choc", "雞蛋糕" to "cake",
            "番茄醬" to "sauce", "Steak" to "beef", "冷凍蝦仁" to "shrimp", "Ice Cream" to "ice", "未知品項" to "box"
        ).forEach { (name, expected) -> assertEquals(name, expected, findIcon(name).key) }
    }

    @Test fun choicesAreStableAndDistinct() {
        assertEquals(64, foodIcons.map { it.art }.distinct().size)
        assertEquals(64, foodIcons.map { it.key }.distinct().size)
        assertEquals(iconPref(" Yogurt "), iconPref("yogurt"))
        assertEquals("rice", findIcon("藍莓", "rice").key)
        assertEquals("berry", findIcon("藍莓", "removed").key)
        foodIcons.forEach { assertEquals(it.label, it.key, findIcon(it.label).key) }
    }
}
