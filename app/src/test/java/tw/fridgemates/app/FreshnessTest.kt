package tw.fridgemates.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FreshnessTest {
    private val today = LocalDate.of(2026, 12, 31)

    @Test
    fun classifiesExpiryAcrossYearBoundary() {
        val expectations = mapOf(
            -1L to Freshness.EXPIRED,
            0L to Freshness.SOON,
            1L to Freshness.SOON,
            3L to Freshness.SOON,
            4L to Freshness.NORMAL,
        )
        for ((offset, expected) in expectations) {
            assertEquals("expiry offset $offset", expected, freshness(today.toEpochDay() + offset, today))
        }
    }
}
