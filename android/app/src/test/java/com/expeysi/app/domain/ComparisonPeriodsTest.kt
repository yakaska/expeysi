package com.expeysi.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ComparisonPeriodsTest {

    private fun period(first: String, last: String) = ComparisonPeriod(LocalDate.parse(first), LocalDate.parse(last))

    @Test
    fun `год сдвигается на тот же диапазон годом раньше`() {
        assertEquals(
            period("2025-01-01", "2025-12-23"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-12-23"),
                HistoryPeriod.YEAR,
            ),
        )
    }

    @Test
    fun `месяц сдвигается на те же числа прошлого месяца`() {
        assertEquals(
            period("2026-11-01", "2026-11-23"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-12-01"),
                LocalDate.parse("2026-12-23"),
                HistoryPeriod.MONTH,
            ),
        )
    }

    @Test
    fun `конец месяца которого нет в прошлом месяце прижимается к последнему дню`() {
        assertEquals(
            period("2026-02-01", "2026-02-28"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-03-01"),
                LocalDate.parse("2026-03-31"),
                HistoryPeriod.MONTH,
            ),
        )
        assertEquals(
            period("2026-02-01", "2026-02-28"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-03-01"),
                LocalDate.parse("2026-03-30"),
                HistoryPeriod.MONTH,
            ),
        )
    }

    @Test
    fun `високосный февраль и 29 февраля`() {
        assertEquals(
            period("2024-02-01", "2024-02-29"),
            ComparisonPeriods.previous(
                LocalDate.parse("2024-03-01"),
                LocalDate.parse("2024-03-31"),
                HistoryPeriod.MONTH,
            ),
        )
        assertEquals(
            period("2023-01-01", "2023-02-28"),
            ComparisonPeriods.previous(
                LocalDate.parse("2024-01-01"),
                LocalDate.parse("2024-02-29"),
                HistoryPeriod.YEAR,
            ),
        )
    }

    @Test
    fun `полный месяц даёт полный предыдущий месяц`() {
        assertEquals(
            period("2026-01-01", "2026-01-31"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-02-01"),
                LocalDate.parse("2026-02-28"),
                null,
            ),
        )
        assertEquals(
            period("2026-03-01", "2026-03-31"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-04-01"),
                LocalDate.parse("2026-04-30"),
                null,
            ),
        )
    }

    @Test
    fun `полный год даёт полный предыдущий год`() {
        assertEquals(
            period("2025-01-01", "2025-12-31"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-12-31"),
                null,
            ),
        )
        assertEquals(
            period("2023-01-01", "2023-12-31"),
            ComparisonPeriods.previous(
                LocalDate.parse("2024-01-01"),
                LocalDate.parse("2024-12-31"),
                null,
            ),
        )
    }

    @Test
    fun `произвольный диапазон сравнивается с равным отрезком перед ним`() {
        assertEquals(
            period("2026-11-24", "2026-12-04"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-12-05"),
                LocalDate.parse("2026-12-15"),
                null,
            ),
        )
        assertEquals(
            period("2025-12-30", "2026-01-09"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-01-10"),
                LocalDate.parse("2026-01-20"),
                null,
            ),
        )
        assertEquals(
            period("2026-11-30", "2026-11-30"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-12-01"),
                LocalDate.parse("2026-12-01"),
                null,
            ),
        )
    }

    @Test
    fun `день неделя квартал и полугодие сдвигаются на свою единицу`() {
        assertEquals(
            period("2026-02-28", "2026-02-28"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-03-01"),
                LocalDate.parse("2026-03-01"),
                HistoryPeriod.DAY,
            ),
        )
        assertEquals(
            period("2026-12-14", "2026-12-16"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-12-21"),
                LocalDate.parse("2026-12-23"),
                HistoryPeriod.WEEK,
            ),
        )
        assertEquals(
            period("2026-07-01", "2026-09-23"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-10-01"),
                LocalDate.parse("2026-12-23"),
                HistoryPeriod.QUARTER,
            ),
        )
        assertEquals(
            period("2025-07-01", "2025-12-23"),
            ComparisonPeriods.previous(
                LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-06-23"),
                HistoryPeriod.HALF_YEAR,
            ),
        )
    }

    @Test
    fun `всё время не имеет прошлого периода`() {
        assertNull(ComparisonPeriods.previous(null, null, HistoryPeriod.ALL))
    }

    @Test
    fun `год назад сохраняет даты и прижимает 29 февраля`() {
        assertEquals(
            period("2025-12-01", "2025-12-23"),
            ComparisonPeriods.yearAgo(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-23")),
        )
        assertEquals(
            period("2023-01-01", "2023-02-28"),
            ComparisonPeriods.yearAgo(LocalDate.parse("2024-01-01"), LocalDate.parse("2024-02-29")),
        )
    }

    @Test
    fun `незавершенный месяц идет с первого числа по сегодня а завершенный целиком`() {
        val today = LocalDate.parse("2026-12-23")
        assertEquals(
            period("2026-12-01", "2026-12-23"),
            ComparisonPeriods.periodFor(HistoryPeriod.MONTH, LocalDate.parse("2026-12-01"), today),
        )
        assertEquals(
            period("2026-11-01", "2026-11-30"),
            ComparisonPeriods.periodFor(HistoryPeriod.MONTH, LocalDate.parse("2026-11-15"), today),
        )
        assertEquals(
            period("2024-02-01", "2024-02-29"),
            ComparisonPeriods.periodFor(HistoryPeriod.MONTH, LocalDate.parse("2024-02-01"), LocalDate.parse("2024-03-01")),
        )
        assertEquals(
            period("2025-01-01", "2025-12-31"),
            ComparisonPeriods.periodFor(HistoryPeriod.YEAR, LocalDate.parse("2025-06-01"), today),
        )
    }

    @Test
    fun `стрелки сдвигают месяц и год и не пускают в будущее`() {
        val today = LocalDate.parse("2026-12-23")
        assertEquals(
            period("2026-11-01", "2026-11-30"),
            ComparisonPeriods.shiftPeriod(HistoryPeriod.MONTH, LocalDate.parse("2026-12-01"), -1, today),
        )
        assertEquals(
            period("2026-12-01", "2026-12-23"),
            ComparisonPeriods.shiftPeriod(HistoryPeriod.MONTH, LocalDate.parse("2026-11-01"), 1, today),
        )
        assertNull(ComparisonPeriods.shiftPeriod(HistoryPeriod.MONTH, LocalDate.parse("2026-12-01"), 1, today))
        assertEquals(
            period("2025-01-01", "2025-12-31"),
            ComparisonPeriods.shiftPeriod(HistoryPeriod.YEAR, LocalDate.parse("2026-01-01"), -1, today),
        )
    }
}
