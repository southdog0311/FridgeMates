package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PantryRecipesTest {
    @Test fun seededPantryHasSuggestionsForEveryDemoMember() {
        val today = LocalDate.of(2026, 12, 14)
        val stock = demoFoods(today.toEpochDay())
        listOf("demo-person", "demo-lin", "demo-chen").forEach { owner ->
            val ingredients = usableRecipeFoods(stock, owner, today).map { it.name }
            assertFalse(ingredients.contains("藍莓"))
            assertFalse(ingredients.contains("草莓果醬"))
            val suggestions = pantryRecipes(ingredients)
            assertTrue(suggestions.isNotEmpty())
            assertTrue(suggestions.flatMap { it.available }.all { it in ingredients })
        }
    }

    @Test fun breakfastAndDumplingTemplatesWorkWithoutFreshVegetables() {
        val recipes = pantryRecipes(listOf("蜂蜜希臘優格", "燕麥奶", "蔬菜水餃", "烘焙杏仁"))
        assertEquals(listOf("優格早餐碗", "果香奶飲", "一碗暖湯餃"), recipes.map { it.title })
    }
}

