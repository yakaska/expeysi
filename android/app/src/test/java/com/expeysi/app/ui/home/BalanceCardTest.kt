package com.expeysi.app.ui.home

import com.expeysi.app.data.ledger.AccountSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class BalanceCardTest {

    private fun account(
        name: String,
        currency: String = "RUB",
        balanceMinor: Long = 0L,
    ) = AccountSummary(
        id = UUID.randomUUID(),
        name = name,
        currency = currency,
        iconKey = "payments",
        colorKey = "blue",
        archived = false,
        balanceMinor = balanceMinor,
        used = false,
    )

    @Test
    fun `card filters accounts by selected currency without conversion`() {
        val accounts = listOf(
            account("Карта", "RUB", 420_0000L),
            account("USD wallet", "USD", 98_0000L),
            account("Наличные", "RUB", -20_0000L),
            account("Евро", "EUR", 50_0000L),
        )
        assertEquals(listOf("Карта", "Наличные"), BalanceCard.accountsForCurrency(accounts, "RUB").map { it.name })
        assertEquals(400_0000L, BalanceCard.totalMinor(accounts, "RUB"))
        assertEquals(98_0000L, BalanceCard.totalMinor(accounts, "USD"))
        assertEquals(0L, BalanceCard.totalMinor(accounts, "GBP"))
        assertEquals(emptyList<AccountSummary>(), BalanceCard.accountsForCurrency(accounts, "GBP"))
    }

    @Test
    fun `seven currencies keep only the selected one in the card`() {
        val currencies = listOf("RUB", "USD", "EUR", "GBP", "JPY", "CNY", "KZT")
        val accounts = currencies.mapIndexed { index, currency ->
            account("Счёт ${index + 1}", currency, (index + 1) * 100_0000L)
        }
        currencies.forEachIndexed { index, currency ->
            val filtered = BalanceCard.accountsForCurrency(accounts, currency)
            assertEquals(1, filtered.size)
            assertEquals(currency, filtered.single().currency)
            assertEquals((index + 1) * 100_0000L, BalanceCard.totalMinor(accounts, currency))
        }
    }

    @Test
    fun `catalog order is preserved for visible accounts`() {
        val accounts = listOf("Я", "А", "В", "Б").map { account(it) }
        assertEquals(listOf("Я", "А", "В"), accounts.take(BalanceCard.visibleCount(accounts.size, expanded = false)).map { it.name })
        assertEquals(listOf("Я", "А", "В", "Б"), accounts.take(BalanceCard.visibleCount(accounts.size, expanded = true)).map { it.name })
    }

    @Test
    fun `zero one and three accounts have no more row and show add last`() {
        for (count in listOf(0, 1, 3)) {
            assertEquals(count, BalanceCard.visibleCount(count, expanded = false))
            assertNull(BalanceCard.moreCount(count, expanded = false))
            assertFalse(BalanceCard.showLess(count, expanded = true))
            assertTrue(BalanceCard.showAdd(count, expanded = false, canAdd = true))
            assertFalse(BalanceCard.showAdd(count, expanded = false, canAdd = false))
        }
    }

    @Test
    fun `four accounts collapse to three and expand to all`() {
        assertEquals(3, BalanceCard.visibleCount(4, expanded = false))
        assertEquals(1, BalanceCard.moreCount(4, expanded = false))
        assertFalse(BalanceCard.showAdd(4, expanded = false, canAdd = true))
        assertFalse(BalanceCard.showLess(4, expanded = false))

        assertEquals(4, BalanceCard.visibleCount(4, expanded = true))
        assertNull(BalanceCard.moreCount(4, expanded = true))
        assertTrue(BalanceCard.showLess(4, expanded = true))
        assertTrue(BalanceCard.showAdd(4, expanded = true, canAdd = true))
        assertFalse(BalanceCard.showAdd(4, expanded = true, canAdd = false))
    }

    @Test
    fun `twenty accounts show seventeen more and expand to all`() {
        assertEquals(3, BalanceCard.visibleCount(20, expanded = false))
        assertEquals(17, BalanceCard.moreCount(20, expanded = false))
        assertFalse(BalanceCard.showAdd(20, expanded = false, canAdd = true))
        assertEquals(20, BalanceCard.visibleCount(20, expanded = true))
        assertNull(BalanceCard.moreCount(20, expanded = true))
        assertTrue(BalanceCard.showLess(20, expanded = true))
        assertTrue(BalanceCard.showAdd(20, expanded = true, canAdd = true))
    }
}
