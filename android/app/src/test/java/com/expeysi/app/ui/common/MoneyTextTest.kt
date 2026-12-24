package com.expeysi.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.Locale

class MoneyTextTest {

    private val nbsp = "\u00A0"
    private val us = Locale.US
    private val ru = Locale.forLanguageTag("ru-RU")

    @Test
    fun `zero fraction is omitted`() {
        assertEquals("0${nbsp}₽", MoneyText.money(0L, "RUB", us))
        assertEquals("420${nbsp}₽", MoneyText.money(4_200_000L, "RUB", us))
        assertEquals("420${nbsp}₽", MoneyText.money(4_200_000L, "RUB", ru))
    }

    @Test
    fun `non-zero fraction keeps currency precision`() {
        assertEquals("420.50${nbsp}₽", MoneyText.money(4_205_000L, "RUB", us))
        assertEquals("420,50${nbsp}₽", MoneyText.money(4_205_000L, "RUB", ru))
        assertEquals("−420.50${nbsp}₽", MoneyText.money(-4_205_000L, "RUB", us))
    }

    @Test
    fun `thousands are grouped by device locale`() {
        assertEquals("12,345,678${nbsp}₽", MoneyText.money(123_456_780_000L, "RUB", us))
        assertEquals("12${nbsp}345${nbsp}678,50${nbsp}₽", MoneyText.money(123_456_785_000L, "RUB", ru))
    }

    @Test
    fun `negative and large balances`() {
        assertEquals("−12,345,678${nbsp}₽", MoneyText.money(-123_456_780_000L, "RUB", us))
        assertEquals("12,345,678.50${nbsp}₽", MoneyText.money(123_456_785_000L, "RUB", us))
    }

    @Test
    fun `zero decimal currency and symbol fallback`() {
        assertEquals("420${nbsp}¥", MoneyText.money(4_200_000L, "JPY", us))
        assertEquals("420${nbsp}CHF", MoneyText.money(4_200_000L, "CHF", us))
        assertEquals("420${nbsp}$", MoneyText.money(4_200_000L, "USD", us))
    }

    @Test
    fun `number has no symbol and follows the same rules`() {
        assertEquals("0", MoneyText.number(0L, "RUB", us))
        assertEquals("420", MoneyText.number(4_200_000L, "RUB", us))
        assertEquals("420.50", MoneyText.number(4_205_000L, "RUB", us))
        assertEquals("12,345,678.50", MoneyText.number(123_456_785_000L, "RUB", us))
        assertEquals("−420.50", MoneyText.number(-4_205_000L, "RUB", us))
        assertEquals("420", MoneyText.number(4_200_000L, "JPY", us))
    }

    @Test
    fun `minus is the unicode minus sign and positive amounts have no plus`() {
        val negative = MoneyText.money(-4_205_000L, "RUB", us)
        assertEquals('\u2212', negative.first())
        assertEquals("−420.50${nbsp}₽", negative)
        assertFalse(negative.startsWith("-"))

        val positive = MoneyText.money(4_205_000L, "RUB", us)
        assertEquals("420.50${nbsp}₽", positive)
        assertFalse(positive.startsWith("+"))
        assertFalse(positive.contains("+"))
    }
}
