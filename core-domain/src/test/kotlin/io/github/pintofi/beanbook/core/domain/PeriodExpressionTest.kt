package io.github.pintofi.beanbook.core.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodExpressionTest {
    private fun d(text: String) = LocalDate.parse(text)

    @Test fun `a day, a month and a year are written as Fava reads them`() {
        assertEquals("2026-12-10", PeriodExpression.day(d("2026-12-10")))
        assertEquals("2026-03", PeriodExpression.month(2026, 3))
        assertEquals("2026", PeriodExpression.year(2026))
    }

    @Test fun `a range is written earliest first and a one-day range is the day`() {
        assertEquals("2026-12-01 to 2026-12-20", PeriodExpression.range(d("2026-12-20"), d("2026-12-01")))
        assertEquals("2026-12-01", PeriodExpression.range(d("2026-12-01"), d("2026-12-01")))
    }

    @Test fun `a week uses the ISO week and the year that week belongs to`() {
        assertEquals("2026-W05", PeriodExpression.week(d("2026-01-28")))
        // 1 January 2027 is a Friday in the last ISO week of 2026.
        assertEquals("2026-W53", PeriodExpression.week(d("2027-01-01")))
        assertEquals("2026-W01", PeriodExpression.week(d("2025-12-29")))
    }
}
