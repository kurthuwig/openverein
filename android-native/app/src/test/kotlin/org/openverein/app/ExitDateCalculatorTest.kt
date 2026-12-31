package org.openverein.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.openverein.app.core.ExitDateCalculator

class ExitDateCalculatorTest {
    @Test
    fun calculatesQuarterEndWithNoticeWeeks() {
        // 2026-02-01 + 6 weeks = 2026-03-15 -> quarter end = 2026-03-31
        assertEquals("2026-03-31", ExitDateCalculator.proposeExitDate("2026-02-01", 6, "quarter_end"))
        // 2026-03-01 + 6 weeks = 2026-04-12 -> quarter end = 2026-06-30
        assertEquals("2026-06-30", ExitDateCalculator.proposeExitDate("2026-03-01", 6, "quarter_end"))
    }

    @Test
    fun calculatesYearEndAndGoodwill() {
        // 2026-12-01 + 6 weeks = 2027-01-12 -> statutory 2027-12-31, goodwill 2026-12-31
        assertEquals("2027-12-31", ExitDateCalculator.proposeExitDate("2026-12-01", 6, "year_end"))
        assertEquals("2026-12-31", ExitDateCalculator.goodwillExitDate("2026-12-01", 6, "year_end"))
        // 2026-01-15 + 4 weeks = 2026-02-12 -> statutory == goodwill (2026-12-31) -> null goodwill
        assertNull(ExitDateCalculator.goodwillExitDate("2026-01-15", 4, "year_end"))
    }

    @Test
    fun calculatesFiscalYearEnd() {
        // Fiscal year starts July 1 (month 7) -> ends June 30
        assertEquals("2027-06-30", ExitDateCalculator.proposeExitDate("2026-08-10", 4, "fiscal_year_end", 7))
        assertEquals("2026-06-30", ExitDateCalculator.proposeExitDate("2026-03-10", 4, "fiscal_year_end", 7))
    }

    @Test
    fun formatsGermanDates() {
        assertEquals("31.12.2026", ExitDateCalculator.formatGerman("2026-12-31"))
    }
}
