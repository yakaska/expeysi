package com.expeysi.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Границы периода сравнения, обе даты включительно. */
data class ComparisonPeriod(val first: LocalDate, val last: LocalDate)

/**
 * Расчёт прошлого периода по умолчанию для экрана сравнения категорий.
 *
 * Для года и месяца сдвигаем даты на единицу назад с сохранением чисел
 * (29 февраля → 28 февраля, 31-е число → последний день прошлого месяца).
 * Полный календарный месяц или год даёт полный предыдущий период.
 * Произвольный диапазон сравнивается с равным по длине отрезком, который
 * заканчивается за день до его начала.
 */
object ComparisonPeriods {

    fun previous(first: LocalDate?, last: LocalDate?, preset: HistoryPeriod?): ComparisonPeriod? {
        if (preset == HistoryPeriod.ALL) return null
        if (first == null || last == null) {
            require(first == null && last == null) { "Обе границы периода должны быть заданы или отсутствовать" }
            return null
        }
        require(!last.isBefore(first)) { "Конец периода не может быть раньше начала" }
        return when (preset) {
            HistoryPeriod.DAY -> ComparisonPeriod(first.minusDays(1), last.minusDays(1))
            HistoryPeriod.WEEK -> ComparisonPeriod(first.minusWeeks(1), last.minusWeeks(1))
            HistoryPeriod.MONTH -> previousMonth(first, last)
            HistoryPeriod.QUARTER -> previousQuarter(first, last)
            HistoryPeriod.HALF_YEAR -> previousHalfYear(first, last)
            HistoryPeriod.YEAR -> previousYear(first, last)
            HistoryPeriod.ALL -> null
            null -> previousCustom(first, last)
        }
    }

    /** Прошлый период «Год назад»: те же даты годом раньше, 29 февраля → 28 февраля. */
    fun yearAgo(first: LocalDate?, last: LocalDate?): ComparisonPeriod? {
        if (first == null || last == null) {
            require(first == null && last == null) { "Обе границы периода должны быть заданы или отсутствовать" }
            return null
        }
        require(!last.isBefore(first)) { "Конец периода не может быть раньше начала" }
        return previousYear(first, last)
    }

    /**
     * Текущий (незавершённый) или завершённый период пресета, содержащий anchor.
     * Для периода, в который входит today, конец — today; для прошедшего — последний день.
     */
    fun periodFor(preset: HistoryPeriod, anchor: LocalDate, today: LocalDate): ComparisonPeriod? {
        val full = when (preset) {
            HistoryPeriod.DAY -> ComparisonPeriod(anchor, anchor)
            HistoryPeriod.WEEK -> {
                val start = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                ComparisonPeriod(start, start.plusDays(6))
            }
            HistoryPeriod.MONTH -> {
                val month = YearMonth.from(anchor)
                ComparisonPeriod(month.atDay(1), month.atEndOfMonth())
            }
            HistoryPeriod.QUARTER -> {
                val start = startOfQuarter(anchor)
                ComparisonPeriod(start, start.plusMonths(3).minusDays(1))
            }
            HistoryPeriod.HALF_YEAR -> {
                val start = startOfHalfYear(anchor)
                ComparisonPeriod(start, start.plusMonths(6).minusDays(1))
            }
            HistoryPeriod.YEAR -> ComparisonPeriod(LocalDate.of(anchor.year, 1, 1), LocalDate.of(anchor.year, 12, 31))
            HistoryPeriod.ALL -> null
        } ?: return null
        val unfinished = !today.isBefore(full.first) && !today.isAfter(full.last)
        return if (unfinished) ComparisonPeriod(full.first, today) else full
    }

    /**
     * Сдвиг периода пресета на шаг назад или вперёд. В будущее не пускает:
     * для будущего периода возвращается null.
     */
    fun shiftPeriod(preset: HistoryPeriod, currentFirst: LocalDate, step: Int, today: LocalDate): ComparisonPeriod? {
        if (preset == HistoryPeriod.ALL) return null
        val anchor = when (preset) {
            HistoryPeriod.DAY -> currentFirst.plusDays(step.toLong())
            HistoryPeriod.WEEK -> currentFirst.plusWeeks(step.toLong())
            HistoryPeriod.MONTH -> currentFirst.plusMonths(step.toLong())
            HistoryPeriod.QUARTER -> currentFirst.plusMonths(step * 3L)
            HistoryPeriod.HALF_YEAR -> currentFirst.plusMonths(step * 6L)
            HistoryPeriod.YEAR -> currentFirst.plusYears(step.toLong())
            HistoryPeriod.ALL -> return null
        }
        if (anchor.isAfter(today)) return null
        return periodFor(preset, anchor, today)
    }

    private fun previousCustom(first: LocalDate, last: LocalDate): ComparisonPeriod {
        if (isFullYear(first, last)) return previousYear(first, last)
        if (isFullMonth(first, last)) return previousMonth(first, last)
        val days = ChronoUnit.DAYS.between(first, last) + 1L
        val previousLast = first.minusDays(1)
        val previousFirst = previousLast.minusDays(days - 1L)
        return ComparisonPeriod(previousFirst, previousLast)
    }

    private fun previousMonth(first: LocalDate, last: LocalDate): ComparisonPeriod {
        if (isFullMonth(first, last)) {
            val previous = YearMonth.from(first).minusMonths(1)
            return ComparisonPeriod(previous.atDay(1), previous.atEndOfMonth())
        }
        return ComparisonPeriod(first.minusMonths(1), last.minusMonths(1))
    }

    private fun previousYear(first: LocalDate, last: LocalDate): ComparisonPeriod {
        if (isFullYear(first, last)) {
            val year = first.year - 1
            return ComparisonPeriod(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
        }
        return ComparisonPeriod(first.minusYears(1), last.minusYears(1))
    }

    private fun previousQuarter(first: LocalDate, last: LocalDate): ComparisonPeriod {
        val start = startOfQuarter(first)
        val end = start.plusMonths(3).minusDays(1)
        if (first == start && last == end) {
            val previousStart = start.minusMonths(3)
            return ComparisonPeriod(previousStart, start.minusDays(1))
        }
        return ComparisonPeriod(first.minusMonths(3), last.minusMonths(3))
    }

    private fun previousHalfYear(first: LocalDate, last: LocalDate): ComparisonPeriod {
        val start = startOfHalfYear(first)
        val end = start.plusMonths(6).minusDays(1)
        if (first == start && last == end) {
            val previousStart = start.minusMonths(6)
            return ComparisonPeriod(previousStart, start.minusDays(1))
        }
        return ComparisonPeriod(first.minusMonths(6), last.minusMonths(6))
    }

    private fun isFullYear(first: LocalDate, last: LocalDate): Boolean =
        first.year == last.year &&
            first.monthValue == 1 && first.dayOfMonth == 1 &&
            last.monthValue == 12 && last.dayOfMonth == 31

    private fun isFullMonth(first: LocalDate, last: LocalDate): Boolean =
        first.year == last.year &&
            first.month == last.month &&
            first.dayOfMonth == 1 &&
            last.dayOfMonth == YearMonth.from(first).lengthOfMonth()

    private fun startOfQuarter(date: LocalDate): LocalDate {
        val month = ((date.monthValue - 1) / 3) * 3 + 1
        return LocalDate.of(date.year, month, 1)
    }

    private fun startOfHalfYear(date: LocalDate): LocalDate {
        val month = if (date.monthValue <= 6) 1 else 7
        return LocalDate.of(date.year, month, 1)
    }
}
