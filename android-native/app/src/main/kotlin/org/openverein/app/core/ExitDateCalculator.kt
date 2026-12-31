package org.openverein.app.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Exact Kotlin port of OpenVerein's `src/shared/dates.ts` (`proposeExitDate`),
 * allowing statutory and goodwill exit dates to be calculated 100% offline.
 */
object ExitDateCalculator {
    private val ISO = DateTimeFormatter.ISO_LOCAL_DATE

    fun proposeExitDate(
        noticeDateIso: String,
        noticeWeeks: Int,
        exitAt: String,
        fiscalStartMonth: Int = 1,
    ): String {
        val base = LocalDate.parse(noticeDateIso, ISO)
        val earliest = base.plusDays(noticeWeeks.toLong() * 7L)
        val resolved = when (exitAt) {
            "any_day" -> earliest
            "month_end" -> periodEnd(earliest, 1)
            "quarter_end" -> periodEnd(earliest, 3)
            "half_year_end" -> periodEnd(earliest, 6)
            "year_end" -> periodEnd(earliest, 12)
            "fiscal_year_end" -> fiscalYearEnd(earliest, fiscalStartMonth)
            else -> periodEnd(earliest, 12)
        }
        return resolved.format(ISO)
    }

    fun goodwillExitDate(
        noticeDateIso: String,
        noticeWeeks: Int,
        exitAt: String,
        fiscalStartMonth: Int = 1,
    ): String? {
        val statutory = proposeExitDate(noticeDateIso, noticeWeeks, exitAt, fiscalStartMonth)
        val goodwill = proposeExitDate(noticeDateIso, 0, exitAt, fiscalStartMonth)
        return if (goodwill < statutory) goodwill else null
    }

    fun describeRule(noticeWeeks: Int, exitAt: String): String {
        val at = when (exitAt) {
            "any_day" -> "zu jedem Tag"
            "month_end" -> "zum Monatsende"
            "quarter_end" -> "zum Quartalsende"
            "half_year_end" -> "zum Halbjahresende"
            "year_end" -> "zum Jahresende"
            "fiscal_year_end" -> "zum Ende des Geschäftsjahres"
            else -> "zum Jahresende"
        }
        return "$noticeWeeks Wochen Frist $at"
    }

    fun formatGerman(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return ""
        val parts = isoDate.split('-')
        if (parts.size != 3) return isoDate
        return "${parts[2]}.${parts[1]}.${parts[0]}"
    }

    fun isValidIsoDate(value: String): Boolean {
        return runCatching { LocalDate.parse(value, ISO) }.isSuccess
    }

    private fun periodEnd(date: LocalDate, periodMonths: Int): LocalDate {
        val zeroMonth = date.monthValue - 1
        val endMonth = (zeroMonth / periodMonths) * periodMonths + periodMonths
        val firstOfPeriod = LocalDate.of(date.year, endMonth, 1)
        return firstOfPeriod.withDayOfMonth(firstOfPeriod.lengthOfMonth())
    }

    private fun fiscalYearEnd(date: LocalDate, startMonth: Int): LocalDate {
        val clampedStart = startMonth.coerceIn(1, 12)
        val zeroMonth = date.monthValue - 1
        val left = 11 - ((zeroMonth - (clampedStart - 1) + 12) % 12)
        val targetMonth = date.withDayOfMonth(1).plusMonths(left.toLong())
        return targetMonth.withDayOfMonth(targetMonth.lengthOfMonth())
    }
}
