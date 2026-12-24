package com.expeysi.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroCurrencyTest {

    @Test
    fun `button label contains symbol and code`() {
        assertEquals("₽ RUB", currencyButtonLabel("RUB"))
        assertEquals("$ USD", currencyButtonLabel("USD"))
        assertEquals("€ EUR", currencyButtonLabel("EUR"))
        assertEquals("CHF", currencyButtonLabel("CHF"))
    }

    @Test
    fun `menu is used up to six currencies and sheet from seven`() {
        assertFalse(usesCurrencySheet(1))
        assertFalse(usesCurrencySheet(2))
        assertFalse(usesCurrencySheet(6))
        assertTrue(usesCurrencySheet(7))
    }
}
