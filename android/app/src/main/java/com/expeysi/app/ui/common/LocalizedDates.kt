package com.expeysi.app.ui.common

import com.expeysi.app.domain.DateRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Локале-зависимые подписи дат и времени для UI; по умолчанию — системная локаль. */
object LocalizedDates {

    /** Форматтеры одной локали: создаются один раз и переиспользуются из кэша (не в каждом кадре). */
    private class Formatters(locale: Locale) {
        /** Короткая дата для значений форм: «17.12.2024» / «12/17/26». */
        val inputDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)

        /** Средняя дата для шапок списков и подстрок: «17 дек. 2026 г.» / «Dec 17, 2026». */
        val mediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

        /** Короткая дата со временем для строк списка: «17.12.2026, 17:05» / «12/17/26, 5:05 PM». */
        val dateTime: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)

        /** Время без секунд: «17:05» / «5:05 PM». */
        val time: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)

        /** Компактный «день-месяц» без года для подписей графика: «17 дек.» / «17 Dec». */
        val compact: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM").withLocale(locale)
    }

    private val cache: MutableMap<Locale, Formatters> = ConcurrentHashMap()

    private fun formatters(locale: Locale): Formatters = cache.computeIfAbsent(locale) { Formatters(it) }

    /** Дата в строке формы: «17.12.2026» / «12/17/26». */
    fun inputDate(date: LocalDate, locale: Locale = Locale.getDefault()): String = date.format(formatters(locale).inputDate)

    /** Дата в шапках списков и подстроках: «17 дек. 2026 г.» / «Dec 17, 2026». */
    fun mediumDate(date: LocalDate, locale: Locale = Locale.getDefault()): String = date.format(formatters(locale).mediumDate)

    /** Дата и время в строке списка: «17.12.2026, 17:05» / «12/17/26, 5:05 PM». */
    fun dateTime(millis: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime().format(formatters(locale).dateTime)

    /** Время в строке списка: «17:05» / «5:05 PM». */
    fun time(millis: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime().format(formatters(locale).time)

    /** Время без секунд: «17:05» / «5:05 PM». */
    fun time(value: LocalTime, locale: Locale = Locale.getDefault()): String = value.format(formatters(locale).time)

    /** Компактная подпись дня на графике, без года: «17 дек.» / «17 Dec». */
    fun compact(date: LocalDate, locale: Locale = Locale.getDefault()): String = date.format(formatters(locale).compact)

    /** Компактный диапазон для центра графика: «12 апр.–18 апр.» / «12 Apr–18 Apr». */
    fun compactRange(range: DateRangeFilter, zone: ZoneId, locale: Locale = Locale.getDefault()): String {
        val start = compact(localDate(range.startMillis, zone), locale)
        val end = compact(localDate(range.endMillisExclusive - 1, zone), locale)
        return "$start–$end"
    }

    /** Короткий диапазон для меток диапазона дат: «01.01.2026–05.02.2026» / «1/1/26–2/5/26». */
    fun dateRange(range: DateRangeFilter, zone: ZoneId, locale: Locale = Locale.getDefault()): String = dateRange(localDate(range.startMillis, zone), localDate(range.endMillisExclusive - 1, zone), locale)

    /** Локальная дата [millis] в зоне [zone]. */
    private fun localDate(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** Короткий диапазон двух дат по локали: «01.01.2026–05.02.2026» / «1/1/26–2/5/26». */
    fun dateRange(from: LocalDate, to: LocalDate, locale: Locale = Locale.getDefault()): String {
        val formatter = formatters(locale).inputDate
        return from.format(formatter) + "–" + to.format(formatter)
    }

    /** Название месяца в нижнем регистре: «апрель». */
    fun monthName(month: YearMonth, locale: Locale = Locale.getDefault()): String = month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)

    /** Подпись месяца в центре диаграммы: «Апрель» или «Апрель 2025». */
    fun monthLabel(month: YearMonth, currentYear: Int, locale: Locale = Locale.getDefault()): String {
        val name = monthName(month, locale).replaceFirstChar { it.uppercase(locale) }
        return if (month.year == currentYear) name else "$name ${month.year}"
    }
}
