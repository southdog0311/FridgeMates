package tw.fridgemates.app

import org.junit.Assert.*
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneOffset

class HomeLayoutTest {
    @Test fun orderRecoversFromOldPreferences() {
        assertEquals(listOf(HomeBlock.REPORT, HomeBlock.SUMMARY, HomeBlock.TOOLS, HomeBlock.DUE),
            homeOrder("REPORT,invalid,REPORT"))
    }

    @Test fun leapMonthIncludesPartialWeekAndExcludesNextMonth() {
        val month = YearMonth.of(2024, 2)
        fun event(day: Long, kind: String) = FoodEvent("id","uid","name",kind,2,
            month.atDay(1).plusDays(day - 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        val weeks = weekTotals(listOf(event(29,"TAKE"), event(29,"DISCARD"), event(30,"EAT")), month, ZoneOffset.UTC)
        assertEquals(WeekTotals(29,29,2,2), weeks.last())
        assertEquals(2, weeks.sumOf { it.used })
    }
}
