package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class FoodActionsTest {
    private val today = LocalDate.of(2026, 11, 11)
    private val food = Food("local", "food", "owner", "牛奶", "小明", "門邊",
        today.toEpochDay(), true, quantity = 2)

    private fun act(record: Food, action: FoodAction, actor: String = "member", admin: Boolean = false, id: String = "op") =
        applyFoodAction(record, action, actor, actor, admin, id, 1L, today)

    @Test fun sharedTakeKeepsStockAndActorHistory() {
        val result = act(food, FoodAction.TAKE)
        assertEquals(1, result.quantity)
        assertEquals("active", result.state)
        assertEquals("member", result.events().single().actorId)
        assertEquals(1, result.events().single().quantity)
    }

    @Test fun duplicateOperationDoesNotConsumeAgain() {
        val result = act(food, FoodAction.TAKE)
        assertEquals(result, act(result, FoodAction.TAKE))
    }

    @Test fun finalPortionArchivesAndFurtherTakeFails() {
        val result = act(food.copy(quantity = 1), FoodAction.TAKE)
        assertEquals("eaten", result.state)
        assertEquals(0, result.quantity)
        assertThrows(IllegalStateException::class.java) { act(result, FoodAction.TAKE, id = "another") }
    }

    @Test fun privateFoodAndBulkActionsRequireOwner() {
        assertThrows(IllegalStateException::class.java) { act(food.copy(shared = false), FoodAction.TAKE) }
        assertThrows(IllegalStateException::class.java) { act(food, FoodAction.EAT) }
        assertThrows(IllegalStateException::class.java) { act(food, FoodAction.DISCARD) }
    }

    @Test fun adminCanDiscardOnlyExpiredFood() {
        assertThrows(IllegalStateException::class.java) { act(food, FoodAction.DISCARD, admin = true) }
        val result = act(food.copy(expiryDay = today.minusDays(1).toEpochDay()), FoodAction.DISCARD, admin = true)
        assertEquals("discarded", result.state)
        assertEquals(2, result.events().single().quantity)
    }

    @Test fun ownerCanFinishRemainingFoodAfterPartialTake() {
        val partial = act(food, FoodAction.TAKE)
        val result = act(partial, FoodAction.EAT, actor = "owner", id = "finish")
        assertEquals("eaten", result.state)
        assertEquals(2, result.events().size)
        assertEquals(2, result.events().sumOf { it.quantity })
    }

    @Test fun searchCombinesLocationOwnershipAndFreshness() {
        val data = listOf(food, food.copy(id = "archive", state = "eaten", quantity = 0))
        assertEquals(listOf(food), filterFoods(data, "牛奶", FoodFilter.SOON, "門邊", true, "owner", today))
        assertTrue(filterFoods(data, "", FoodFilter.ALL, "", true, "other", today).isEmpty())
        assertTrue(filterFoods(data, "", FoodFilter.EXPIRED, "", false, "owner", today).isEmpty())
    }

    @Test fun displayedQrDecodesToTheSameInvitation() {
        val code = "0123456789abcdef".repeat(2)
        val matrix = groupQrMatrix(code)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix[index % matrix.width, index / matrix.width]) 0xff000000.toInt() else 0xffffffff.toInt()
        }
        val source = com.google.zxing.RGBLuminanceSource(matrix.width, matrix.height, pixels)
        val decoded = com.google.zxing.MultiFormatReader().decode(
            com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))
        )
        assertEquals(code, parseGroupInvite(decoded.text))
    }
    @Test fun invitationParserRejectsUnrelatedUrls() {
        val code = "a".repeat(32)
        assertEquals(code, parseGroupInvite("fridgemates://join/$code"))
        assertEquals(code, parseGroupInvite(code))
        assertNull(parseGroupInvite("https://example.com/$code"))
        assertNull(parseGroupInvite("fridgemates://join/$code/extra"))
    }
}

