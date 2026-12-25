package com.expeysi.app.ui.ledger

import com.expeysi.app.domain.CategoryShares
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class HistoryJournalMathTest {
    @Test
    fun diverging_zeroValuesStayEmpty() {
        val fractions = historyDivergingFractions(listOf(0L, 0L, 0L))
        assertTrue(fractions.all { it.negative == 0f && it.positive == 0f })
        assertTrue(historyDivergingFractions(emptyList()).isEmpty())
    }

    @Test
    fun diverging_mixedSignsShareOneScale() {
        val fractions = historyDivergingFractions(listOf(100L, -50L, 25L, -100L, 0L))
        assertEquals(1f, fractions[0].positive, 0.0001f)
        assertEquals(0.5f, fractions[1].negative, 0.0001f)
        assertEquals(0.25f, fractions[2].positive, 0.0001f)
        assertEquals(1f, fractions[3].negative, 0.0001f)
        assertEquals(0f, fractions[4].positive, 0.0001f)
        assertEquals(0f, fractions[4].negative, 0.0001f)
    }

    @Test
    fun diverging_singleElementFillsOnlyItsSide() {
        val positive = historyDivergingFractions(listOf(42L)).single()
        assertEquals(1f, positive.positive, 0.0001f)
        assertEquals(0f, positive.negative, 0.0001f)
        val negative = historyDivergingFractions(listOf(-42L)).single()
        assertEquals(0f, negative.positive, 0.0001f)
        assertEquals(1f, negative.negative, 0.0001f)
    }

    @Test
    fun diverging_extremeRatiosKeepSmallValuesVisible() {
        val fractions = historyDivergingFractions(listOf(Long.MAX_VALUE, 1L, -1L, Long.MIN_VALUE))
        assertTrue(fractions[0].positive > 0.999f)
        assertTrue(fractions[1].positive > 0f && fractions[1].positive < 0.000000000001f)
        assertTrue(fractions[2].negative > 0f && fractions[2].negative < 0.000000000001f)
        assertEquals(1f, fractions[3].negative, 0.0001f)
    }

    @Test
    fun stackedSharesUseRawProportionsAndHandleZeroAndSingle() {
        val shares = CategoryShares.of(listOf(100L, 100L, 100L, 100L, 20L))
        val expected = 100f / 420f
        shares.take(4).forEach { assertEquals(expected, it, 0.00001f) }
        assertEquals(20f / 420f, shares.last(), 0.00001f)
        assertEquals(1f, shares.sum(), 0.00001f)
        assertEquals(listOf(1f), CategoryShares.of(listOf(7L)))
        assertEquals(listOf(0f, 0f), CategoryShares.of(listOf(0L, 0L)))
    }

    @Test
    fun stackedSharesKeepExtremeSmallPartProportional() {
        val shares = CategoryShares.of(listOf(Long.MAX_VALUE, 1L))
        assertTrue(shares[0] > 0.999999f)
        assertTrue(shares[1] > 0f && shares[1] < 0.000000000001f)
        assertEquals(1f, shares.sum(), 0.00001f)
        val many = CategoryShares.of(List(120) { if (it == 0) 1000L else 1L })
        assertTrue(many.first() > 0.89f)
        assertTrue(many.drop(1).all { it > 0f })
        assertEquals(1f, many.sum(), 0.0001f)
    }

    @Test
    fun percentHundredthsHandleExtremeSumWithoutOverflow() {
        val shares = CategoryShares.percentHundredths(listOf(Long.MAX_VALUE, 1L))
        assertEquals(10_000, shares.sum())
        assertEquals(listOf(10_000, 0), shares)
    }

    @Test
    fun shareTextUsesAtMostOneDecimalAndTrimsZeros() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals("23.8%", historyShareText(100L, 420L, "<1%"))
            assertEquals("4.8%", historyShareText(20L, 420L, "<1%"))
            assertEquals("50%", historyShareText(100L, 200L, "<1%"))
            assertEquals("100%", historyShareText(100L, 100L, "<1%"))
            assertEquals("<1%", historyShareText(1L, 100_000L, "<1%"))
            assertEquals("0%", historyShareText(50L, 0L, "<1%"))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
