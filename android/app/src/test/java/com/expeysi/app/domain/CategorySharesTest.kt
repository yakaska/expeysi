package com.expeysi.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CategorySharesTest {

    @Test
    fun `доли в сумме дают единицу`() {
        val shares = CategoryShares.of(listOf(3_000L, 2_000L, 1_000L))
        assertEquals(1f, shares.sum(), 1e-6f)
        assertEquals(0.5f, shares[0], 1e-6f)
        assertEquals(1f / 6, shares[2], 1e-6f)
    }

    @Test
    fun `одна категория занимает весь период`() {
        assertEquals(listOf(1f), CategoryShares.of(listOf(500L)))
    }

    @Test
    fun `ноль расходов даёт нулевые доли`() {
        assertEquals(emptyList<Float>(), CategoryShares.of(emptyList()))
        assertEquals(listOf(0f, 0f), CategoryShares.of(listOf(0L, 0L)))
    }

    @Test
    fun `проценты с десятыми и сотыми в сумме дают сто`() {
        val shares = CategoryShares.percentHundredths(listOf(2_375L, 2_375L, 2_375L, 2_375L, 500L))
        assertEquals(listOf(2_375, 2_375, 2_375, 2_375, 500), shares)
        assertEquals(10_000, shares.sum())
    }

    @Test
    fun `трети дают ровно сто процентов с сотыми`() {
        val shares = CategoryShares.percentHundredths(listOf(1L, 1L, 1L))
        assertEquals(10_000, shares.sum())
        assertEquals(listOf(3_334, 3_333, 3_333), shares)
    }

    @Test
    fun `доли меньше процента показываются с десятыми`() {
        val shares = CategoryShares.percentHundredths(listOf(994L, 6L))
        assertEquals(listOf(9_940, 60), shares)
        assertEquals(10_000, shares.sum())
    }

    @Test
    fun `нулевые доли не получают процентов`() {
        assertEquals(listOf(10_000, 0, 0), CategoryShares.percentHundredths(listOf(420L, 0L, 0L)))
        assertEquals(listOf(0, 0), CategoryShares.percentHundredths(listOf(0L, 0L)))
    }
}
