package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test

class CooperationTest {
    private val toast = demoFoods(21000).first { it.id == "toast" }
    private val ask = Entry("ask_test", "ask", toast.id, "", "other", 100)
    @Test fun oneServingPerRequestAndOnlyOwner() {
        val next = toast.approve(ask, toast.ownerId, 101)
        assertEquals(toast.quantity - 1, next.quantity)
        assertEquals(next, next.approve(ask, toast.ownerId, 102))
        assertThrows(IllegalStateException::class.java) { toast.approve(ask, ask.author, 101) }
        val answer = Entry(ask.answerId(), "plan", toast.id, "no", toast.ownerId, 101)
        assertTrue(pendingRequests(toast, listOf(ask, answer)).isEmpty())
        assertEquals(1, pendingRequests(toast, listOf(ask.copy(at = 102), answer)).size)
    }
    @Test fun reservationRestoresPriorMode() {
        val held = toast.reserve(null, 99)
        assertFalse(held.shared)
        val note = Entry("plan_hold_" + toast.id, "plan", toast.id, "hold:ASK", toast.ownerId, 99)
        assertEquals("ASK", held.reserve(held.hold(listOf(note)), 100).tag)
        assertNull(held.copy(editedAt = 100).hold(listOf(note)))
    }
}
