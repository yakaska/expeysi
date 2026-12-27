package com.expeysi.app.ui.home

import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.core.ledger.DebtSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class HomeDebtsTest {

    private fun party(name: String, id: UUID = UUID.randomUUID()) = PartySummary(
        id = id,
        name = name,
        type = "PERSON",
        note = "",
        archived = false,
    )

    private fun debt(
        partyId: UUID,
        amountMinor: Long,
        side: DebtSide = if (amountMinor >= 0) DebtSide.RECEIVABLE else DebtSide.PAYABLE,
        currency: String = "RUB",
        closed: Boolean = false,
    ) = DebtSummary(
        id = UUID.randomUUID(),
        partyId = partyId,
        currency = currency,
        originalSide = side,
        title = "",
        dueDate = null,
        note = "",
        balanceMinor = if (side == DebtSide.RECEIVABLE) kotlin.math.abs(amountMinor) else -kotlin.math.abs(amountMinor),
        partial = false,
        overdue = false,
        closed = closed,
        currentSide = if (closed) null else side,
        openingDate = 1L,
    )

    @Test
    fun `groups same counterparty and direction and never nets opposite sides`() {
        val ivan = party("Иван Петров")
        val anna = party("Анна")
        val debts = listOf(
            debt(ivan.id, 100_0000L),
            debt(ivan.id, 50_0000L),
            debt(ivan.id, 30_0000L, DebtSide.PAYABLE),
            debt(anna.id, 20_0000L),
            debt(anna.id, 200_0000L, DebtSide.PAYABLE),
        )

        val model = HomeDebts.build(debts, listOf(ivan, anna), selectedCurrency = "RUB")

        assertEquals(3, model.rows.size)
        assertEquals(200_0000L, model.rows[0].amountMinor) // Анна, мы должны
        assertEquals(DebtSide.PAYABLE, model.rows[0].side)
        assertEquals(150_0000L, model.rows[1].amountMinor) // Иван, нам должны: 100 + 50
        assertEquals(2, model.rows[1].debtIds.size)
        assertEquals(30_0000L, model.rows[2].amountMinor) // Иван, мы должны — отдельно, не нетто
        assertEquals("ИП", model.rows[1].initials)
        assertEquals(listOf(HomeDebtTotal("RUB", 170_0000L)), model.receivable)
        assertEquals(listOf(HomeDebtTotal("RUB", 230_0000L)), model.payable)
    }

    @Test
    fun `ten open debts leave only the three largest groups`() {
        val parties = (1..10).map { party("Должник $it") }
        val debts = parties.mapIndexed { index, person -> debt(person.id, (index + 1) * 10_0000L) }
        val model = HomeDebts.build(debts, parties, selectedCurrency = "RUB")

        assertEquals(3, model.rows.size)
        assertEquals(listOf(100_0000L, 90_0000L, 80_0000L), model.rows.map { it.amountMinor })
        assertEquals(listOf("Должник 10", "Должник 9", "Должник 8"), model.rows.map { it.partyName })
        assertEquals(550_0000L, model.receivable.sumOf { it.amountMinor })
        assertTrue(model.hasOpenDebts)
        assertTrue(model.hasHistory)
    }

    @Test
    fun `all currencies are shown and totals are kept per currency`() {
        val ivan = party("Иван")
        val anna = party("Анна")
        val debts = listOf(
            debt(ivan.id, 100_0000L, currency = "RUB"),
            debt(ivan.id, 50_0000L, currency = "USD"),
            debt(anna.id, 200_0000L, DebtSide.PAYABLE, currency = "EUR"),
        )
        val model = HomeDebts.build(debts, listOf(ivan, anna), selectedCurrency = "RUB")

        assertEquals(3, model.rows.size)
        assertEquals(setOf("RUB", "USD", "EUR"), model.rows.map { it.currency }.toSet())
        assertEquals(listOf(HomeDebtTotal("RUB", 100_0000L), HomeDebtTotal("USD", 50_0000L)), model.receivable)
        assertEquals(listOf(HomeDebtTotal("EUR", 200_0000L)), model.payable)
    }

    @Test
    fun `closed debts are hidden but still count as history`() {
        val ivan = party("Иван")
        val open = debt(ivan.id, 100_0000L)
        val closed = debt(ivan.id, 500_0000L, closed = true)

        val withHistory = HomeDebts.build(listOf(open, closed), listOf(ivan), "RUB")
        assertEquals(1, withHistory.rows.size)
        assertEquals(100_0000L, withHistory.receivable.single().amountMinor)
        assertTrue(withHistory.hasHistory)

        val historyOnly = HomeDebts.build(listOf(closed), listOf(ivan), "RUB")
        assertFalse(historyOnly.hasOpenDebts)
        assertTrue(historyOnly.hasHistory)
        assertTrue(historyOnly.rows.isEmpty())
        assertTrue(historyOnly.receivable.isEmpty())
        assertTrue(historyOnly.payable.isEmpty())

        val empty = HomeDebts.build(emptyList(), emptyList(), "RUB")
        assertFalse(empty.hasOpenDebts)
        assertFalse(empty.hasHistory)
    }

    @Test
    fun `empty side gets zero in the selected currency`() {
        val ivan = party("Иван")
        val onlyReceivable = HomeDebts.build(
            listOf(debt(ivan.id, 100_0000L, currency = "USD")),
            listOf(ivan),
            selectedCurrency = "RUB",
        )
        assertEquals(listOf(HomeDebtTotal("RUB", 0L)), onlyReceivable.payable)
        assertEquals(0L, onlyReceivable.payable.single().amountMinor)

        val onlyPayable = HomeDebts.build(
            listOf(debt(ivan.id, 100_0000L, DebtSide.PAYABLE, currency = "RUB")),
            listOf(ivan),
            selectedCurrency = "RUB",
        )
        assertEquals(listOf(HomeDebtTotal("RUB", 0L)), onlyPayable.receivable)
        assertEquals(listOf(HomeDebtTotal("RUB", 100_0000L)), onlyPayable.payable)
    }

    @Test
    fun `selected currency rows come first, then other currencies by amount`() {
        val rubBig = party("Рубль большой")
        val rubSmall = party("Рубль маленький")
        val usd = party("Доллар")
        val eur = party("Евро")
        val debts = listOf(
            debt(rubBig.id, 200_0000L, currency = "RUB"),
            debt(rubSmall.id, 50_0000L, currency = "RUB"),
            debt(usd.id, 999_0000L, currency = "USD"),
            debt(eur.id, 500_0000L, currency = "EUR"),
        )
        val model = HomeDebts.build(debts, listOf(rubBig, rubSmall, usd, eur), selectedCurrency = "RUB")

        assertEquals(3, model.rows.size)
        assertEquals(
            listOf("Рубль большой" to "RUB", "Рубль маленький" to "RUB", "Доллар" to "USD"),
            model.rows.map { it.partyName to it.currency },
        )
        assertEquals(listOf(200_0000L, 50_0000L, 999_0000L), model.rows.map { it.amountMinor })
    }

    @Test
    fun `debts only in another currency stay visible with zero in the selected currency`() {
        val ivan = party("Иван")
        val model = HomeDebts.build(
            listOf(debt(ivan.id, 100_0000L, currency = "USD")),
            listOf(ivan),
            selectedCurrency = "RUB",
        )

        assertEquals(1, model.rows.size)
        assertEquals("USD", model.rows.single().currency)
        assertEquals(listOf(HomeDebtTotal("USD", 100_0000L)), model.receivable)
        assertEquals(listOf(HomeDebtTotal("RUB", 0L)), model.payable)
    }

    @Test
    fun `initials handle names organizations and empty names`() {
        assertEquals("ИП", HomeDebts.debtInitials("Иван Петров"))
        assertEquals("ИВ", HomeDebts.debtInitials("иван"))
        assertEquals("ОР", HomeDebts.debtInitials("ООО Ромашка"))
        assertEquals("?", HomeDebts.debtInitials("   "))
        assertEquals("?", HomeDebts.debtInitials(null))
    }

    @Test
    fun `missing party name is kept null`() {
        val missing = UUID.randomUUID()
        val model = HomeDebts.build(listOf(debt(missing, 100_0000L)), emptyList(), "RUB")
        assertEquals(1, model.rows.size)
        assertNull(model.rows.single().partyName)
        assertEquals("?", model.rows.single().initials)
    }
}
