package com.expeysi.app.ui.common

import com.expeysi.app.domain.DateRangeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

class LocalizedDatesTest {

    private val ru = Locale.forLanguageTag("ru")
    private val us = Locale.US
    private val zone = ZoneId.of("Europe/Moscow")

    /** Пробел между годом и «г.»/«PM» зависит от версии CLDR: NBSP или узкий NBSP. */
    private fun normalize(value: String): String = value
        .replace("\u202F", " ")
        .replace("\u00A0", " ")

    /** 17 декабря 2026, 17:05 в Москве. */
    private val millis: Long = LocalDateTime.of(2026, 12, 17, 17, 5).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `месяц текущего года без года`() {
        assertEquals("Апрель", LocalizedDates.monthLabel(YearMonth.of(2026, 4), currentYear = 2026, ru))
    }

    @Test
    fun `месяц другого года с годом`() {
        assertEquals("Апрель 2025", LocalizedDates.monthLabel(YearMonth.of(2025, 4), currentYear = 2026, ru))
    }

    @Test
    fun `название месяца в нижнем регистре`() {
        assertEquals("апрель", LocalizedDates.monthName(YearMonth.of(2026, 4), ru))
        assertEquals("май", LocalizedDates.monthName(YearMonth.of(2026, 5), ru))
    }

    @Test
    fun `короткая дата значения формы`() {
        assertEquals("17.12.2026", LocalizedDates.inputDate(LocalDate.of(2026, 12, 17), ru))
        assertEquals("12/17/26", LocalizedDates.inputDate(LocalDate.of(2026, 12, 17), us))
    }

    @Test
    fun `средняя дата шапок списков`() {
        val date = LocalDate.of(2026, 4, 3)
        assertEquals("3 апр. 2026 г.", normalize(LocalizedDates.mediumDate(date, ru)))
        assertEquals("Apr 3, 2026", normalize(LocalizedDates.mediumDate(date, us)))
    }

    @Test
    fun `короткая дата со временем в строке списка`() {
        assertEquals("17.12.2026, 17:05", normalize(LocalizedDates.dateTime(millis, zone, ru)))
        val usDateTime = normalize(LocalizedDates.dateTime(millis, zone, us))
        // 12-часовой формат en: короткая дата и маркер PM.
        assertTrue(usDateTime.startsWith("12/17/26"))
        assertTrue(usDateTime.endsWith("PM"))
    }

    @Test
    fun `время без секунд по локали`() {
        val time = LocalTime.of(17, 5)
        assertEquals("17:05", LocalizedDates.time(time, ru))
        assertEquals("17:05", LocalizedDates.time(millis, zone, ru))
        // 12-часовой формат en: часы и маркер PM.
        val usTime = LocalizedDates.time(time, us)
        assertTrue(usTime.startsWith("5:05"))
        assertTrue(usTime.endsWith("PM"))
    }

    @Test
    fun `компактный день-месяц без года`() {
        val date = LocalDate.of(2026, 12, 17)
        assertEquals("17 дек.", LocalizedDates.compact(date, ru))
        assertEquals("17 Dec", LocalizedDates.compact(date, us))
    }

    @Test
    fun `компактный диапазон для центра графика`() {
        val range = DateRangeFilter.ofDays(LocalDate.of(2026, 4, 12), LocalDate.of(2026, 4, 18), zone)
        assertEquals("12 апр.–18 апр.", LocalizedDates.compactRange(range, zone, ru))
        assertEquals("12 Apr–18 Apr", LocalizedDates.compactRange(range, zone, us))
    }

    @Test
    fun `короткий диапазон по локали`() {
        val range = DateRangeFilter.ofDays(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 5), zone)
        assertEquals("01.01.2026–05.02.2026", LocalizedDates.dateRange(range, zone, ru))
        assertEquals("1/1/26–2/5/26", LocalizedDates.dateRange(range, zone, us))
        assertEquals("01.01.2026–05.02.2026", LocalizedDates.dateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 5), ru))
    }
}
