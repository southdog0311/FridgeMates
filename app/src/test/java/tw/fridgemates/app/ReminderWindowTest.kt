package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test

class ReminderWindowTest {
    @Test fun automaticRefreshFollowsLocalDayAndQuietEnd() {
        val now = java.time.ZonedDateTime.parse("2026-12-17T07:30+08:00[Asia/Taipei]")
        val end = nextRefresh(now, 9, 8)
        assertEquals(now.withHour(8).withMinute(0), end)
        assertEquals(end.plusHours(1), nextRefresh(end, 9, 8))
        assertEquals(end.plusHours(16), nextRefresh(end.plusHours(1), 9, null))
    }

    @Test fun overnightQuietHoursIncludeMidnightAndExcludeEnd() {
        assertTrue(isQuietHour(22, 22, 8))
        assertTrue(isQuietHour(0, 22, 8))
        assertTrue(isQuietHour(7, 22, 8))
        assertFalse(isQuietHour(8, 22, 8))
    }

    @Test fun daytimeQuietHoursAndEmptyWindow() {
        assertFalse(isQuietHour(11, 12, 14))
        assertTrue(isQuietHour(12, 12, 14))
        assertFalse(isQuietHour(14, 12, 14))
        assertFalse(isQuietHour(12, 12, 12))
    }
}
