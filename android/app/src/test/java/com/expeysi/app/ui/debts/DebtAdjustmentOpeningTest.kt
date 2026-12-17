package com.expeysi.app.ui.debts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DebtAdjustmentOpeningTest {

    /* --------------------- Знак начального остатка --------------------- */

    @Test
    fun `сегмент по умолчанию - контрагент должен - плюс`() {
        assertEquals(50_000L, openingBalanceMinor("500", iOwe = false))
    }

    @Test
    fun `я должен - минус`() {
        assertEquals(-50_000L, openingBalanceMinor("500", iOwe = true))
    }

    @Test
    fun `копейки сохраняются`() {
        assertEquals(-1_234L, openingBalanceMinor("12,34", iOwe = true))
        assertEquals(1_234L, openingBalanceMinor("12.34", iOwe = false))
    }

    @Test
    fun `вставленный минус срезается модулем`() {
        // Клавиатура Decimal не даёт минуса, но вставка из буфера может:
        // знак всё равно берётся из сегмента.
        assertEquals(50_000L, openingBalanceMinor("-500", iOwe = false))
        assertEquals(-50_000L, openingBalanceMinor("-500", iOwe = true))
    }

    @Test
    fun `ноль разбирается, но сохранению не подлежит`() {
        assertEquals(0L, openingBalanceMinor("0", iOwe = false))
        assertEquals(0L, openingBalanceMinor("0,00", iOwe = true))
    }

    @Test
    fun `мусор в поле - null`() {
        assertNull(openingBalanceMinor("abc", iOwe = false))
        assertNull(openingBalanceMinor("", iOwe = true))
        assertNull(openingBalanceMinor("1,2,3", iOwe = false))
    }

    @Test
    fun `группировка разрядов не мешает разбору`() {
        assertEquals(1_234_500L, openingBalanceMinor("12 345", iOwe = false))
    }
}
