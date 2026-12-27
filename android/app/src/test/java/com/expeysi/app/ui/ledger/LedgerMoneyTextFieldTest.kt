package com.expeysi.app.ui.ledger

import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerMoneyTextFieldTest {

    @Test
    fun `inserting a digit in the middle keeps the cursor after it`() {
        assertEquals(3, mapMoneyCursorPosition("125 934", "125 934", 3))
        assertEquals(3, mapMoneyCursorPosition("12, 34", "12,34", 4))
    }

    @Test
    fun `regrouping after an insertion keeps the cursor in place`() {
        assertEquals(4, mapMoneyCursorPosition("1 2934", "12 934", 4))
        assertEquals(3, mapMoneyCursorPosition("125 934", "125 934", 3))
    }

    @Test
    fun `deleting a digit in the middle keeps the cursor between its neighbors`() {
        assertEquals(2, mapMoneyCursorPosition("12 34", "1234", 3))
        assertEquals(2, mapMoneyCursorPosition("12934", "12 934", 2))
    }

    @Test
    fun `boundaries map to the start and end of the formatted text`() {
        assertEquals(0, mapMoneyCursorPosition("1 234", "1 234", 0))
        assertEquals(5, mapMoneyCursorPosition("1 234", "1 234", 5))
    }
}
