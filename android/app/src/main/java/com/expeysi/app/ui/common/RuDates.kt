package com.expeysi.app.ui.common

import com.expeysi.app.domain.DateRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Подписи дат для отчётов; по умолчанию — системная локаль. */
object RuDates {

    /** Заголовок дня группы: «10 апреля, пятница». */
    fun dayHeader(date: LocalDate, locale: Locale = Locale.getDefault()): String = date.format(DateTimeFormatter.ofPattern("d MMMM, EEEE", locale))

    /** Название месяца в нижнем регистре: «апрель». */
    fun monthName(month: YearMonth, locale: Locale = Locale.getDefault()): String = month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)

    /** Подпись периода в центре диаграммы: «Апрель» или «Апрель 2025». */
    fun monthLabel(month: YearMonth, currentYear: Int, locale: Locale = Locale.getDefault()): String {
        val name = monthName(month, locale).replaceFirstChar { it.uppercase(locale) }
        return if (month.year == currentYear) name else "$name ${month.year}"
    }

    /** Метка дня для центра диаграммы: «11 ноября». */
    fun dayLabel(date: LocalDate, locale: Locale = Locale.getDefault()): String = date.format(DateTimeFormatter.ofPattern("d MMMM", locale))

    /** Короткая дата для строки долга: «12 дек» (без точки в конце). */
    fun dayMonthShort(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(DateTimeFormatter.ofPattern("d MMM", locale)).trimEnd('.')

    /** Короткая дата для долга: «12 дек», а для другого года — «12 дек 2025». */
    fun dayMonthYearShort(date: LocalDate, currentYear: Int, locale: Locale = Locale.getDefault()): String =
        dayMonthShort(date, locale) + if (date.year == currentYear) "" else " ${date.year}"

    /** Метка операции истории: «24 дек, 10:05»; полночь и год, совпадающий с текущим, опускаются. */
    fun operationStamp(
        millis: Long,
        currentYear: Int,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String {
        val moment = Instant.ofEpochMilli(millis).atZone(zone)
        val date = dayMonthYearShort(moment.toLocalDate(), currentYear, locale)
        val time = moment.toLocalTime()
        val timePart = if (time.hour == 0 && time.minute == 0) {
            ""
        } else {
            ", " + time.format(DateTimeFormatter.ofPattern("HH:mm", locale))
        }
        return date + timePart
    }

    /** Короткий диапазон для центра диаграммы: «12.04–18.04». */
    fun shortRangeLabel(range: DateRangeFilter, zone: ZoneId, locale: Locale = Locale.getDefault()): String {
        val start = epochTo(range.startMillis, zone, locale)
        val end = epochTo(range.endMillisExclusive - 1, zone, locale)
        return "$start–$end"
    }

    private fun epochTo(millis: Long, zone: ZoneId, locale: Locale): String = Instant.ofEpochMilli(millis).atZone(zone).format(shortFormatter(locale))

    private fun shortFormatter(locale: Locale) = DateTimeFormatter.ofPattern("dd.MM", locale)
}
