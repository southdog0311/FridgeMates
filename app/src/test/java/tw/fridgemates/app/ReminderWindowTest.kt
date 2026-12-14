package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test

class ReminderWindowTest {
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
