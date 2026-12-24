package com.expeysi.app.ui.ledger

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.NumberFormat
import java.util.Locale

class HistoryCategoriesTest {

    @Test
    fun `share rounds to whole percent and marks values below one percent`() {
        val format = NumberFormat.getPercentInstance(Locale.getDefault()).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
        val quarter = format.format(0.24)

        assertEquals(quarter, historyShareText(2400, 10_000, "<1%"))
        assertEquals("<1%", historyShareText(49, 10_000, "<1%"))
        assertEquals(format.format(0.01), historyShareText(50, 10_000, "<1%"))
        assertEquals(format.format(1.0), historyShareText(10_000, 10_000, "<1%"))
    }
}
