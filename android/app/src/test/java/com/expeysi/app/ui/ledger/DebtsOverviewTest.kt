package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.home.HomeDebtTotal
import com.expeysi.core.ledger.DebtSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

class DebtsOverviewTest {

    private fun party(name: String, id: UUID = UUID.randomUUID()) = PartySummary(
        id = id,
        name = name,
        type = "PERSON",
        note = "",
        archived = false,
    )

    private fun millis(day: Int, month: Int = 12) = LocalDate.of(2026, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun debt(
        partyId: UUID,
        side: DebtSide,
        amountMinor: Long,
        currency: String = "RUB",
        openedDay: Int? = 12,
        closed: Boolean = false,
        partial: Boolean = false,
        id: UUID = UUID.randomUUID(),
    ) = DebtSummary(
        id = id,
        partyId = partyId,
        currency = currency,
        originalSide = side,
        title = "",
        dueDate = null,
        note = "",
        balanceMinor = if (closed) {
            0L
        } else if (side == DebtSide.RECEIVABLE) {
            amountMinor
        } else {
            -amountMinor
        },
        partial = partial,
        overdue = false,
        closed = closed,
        currentSide = if (closed) null else side,
        openingDate = openedDay?.let { millis(it) },
    )

    private fun build(
        debts: List<DebtSummary>,
        parties: List<PartySummary>,
        currency: String? = "RUB",
    ) = DebtsOverviewBuilder.build(debts, parties, currency, ZoneOffset.UTC)

    @Test
    fun `all currencies are shown with per-currency sums selected currency first`() {
        val anna = party("Анна")
        val ivan = party("Иван")
        val maria = party("Мария")
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, openedDay = 12),
            debt(ivan.id, DebtSide.PAYABLE, 50_0000L, openedDay = 3),
            debt(maria.id, DebtSide.RECEIVABLE, 300_0000L, openedDay = 5),
            debt(maria.id, DebtSide.PAYABLE, 80_0000L, openedDay = 7),
            debt(anna.id, DebtSide.RECEIVABLE, 999_0000L, currency = "USD"),
        )
        val model = build(debts, listOf(anna, ivan, maria))

        assertEquals("RUB", model.currency)
        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("RUB", 400_0000L), HomeDebtTotal("USD", 999_0000L)),
                payable = listOf(HomeDebtTotal("RUB", 130_0000L)),
            ),
            model.totals,
        )
        assertEquals(
            listOf("Анна" to "RUB", "Иван" to "RUB", "Анна" to "USD"),
            model.rows.map { it.partyName to it.currency },
        )
        assertEquals(listOf(100_0000L, 50_0000L, 999_0000L), model.rows.map { it.amountMinor })
        assertEquals(listOf("Мария" to "RUB"), model.mutual.map { it.partyName to it.currency })
        assertEquals(300_0000L, model.mutual.single().receivableMinor)
        assertEquals(80_0000L, model.mutual.single().payableMinor)
        assertTrue(model.hasOpenDebts)
    }

    @Test
    fun `opposite directions in different currencies do not make a mutual card`() {
        val anna = party("Анна")
        val model = build(
            listOf(
                debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, currency = "RUB"),
                debt(anna.id, DebtSide.PAYABLE, 80_0000L, currency = "USD"),
            ),
            listOf(anna),
        )

        assertTrue(model.mutual.isEmpty())
        assertEquals(
            listOf(Triple("Анна", DebtSide.RECEIVABLE, "RUB"), Triple("Анна", DebtSide.PAYABLE, "USD")),
            model.rows.map { Triple(it.partyName, it.side, it.currency) },
        )
        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("RUB", 100_0000L)),
                payable = listOf(HomeDebtTotal("USD", 80_0000L)),
            ),
            model.totals,
        )
    }

    @Test
    fun `same party can have a mutual card only for the currency with both directions`() {
        val anna = party("Анна")
        val model = build(
            listOf(
                debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, currency = "RUB", openedDay = 12),
                debt(anna.id, DebtSide.RECEIVABLE, 30_0000L, currency = "USD", openedDay = 3),
                debt(anna.id, DebtSide.PAYABLE, 80_0000L, currency = "USD", openedDay = 7),
            ),
            listOf(anna),
        )

        assertEquals(listOf("RUB" to DebtSide.RECEIVABLE), model.rows.map { it.currency to it.side })
        val mutual = model.mutual.single()
        assertEquals("USD", mutual.currency)
        assertEquals(30_0000L, mutual.receivableMinor)
        assertEquals(80_0000L, mutual.payableMinor)
        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("RUB", 100_0000L), HomeDebtTotal("USD", 30_0000L)),
                payable = listOf(HomeDebtTotal("USD", 80_0000L)),
            ),
            model.totals,
        )
    }

    @Test
    fun `mutual cards are made only inside one currency and keep that currency's oldest ids`() {
        val anna = party("Анна")
        val rubOldReceivable = UUID.randomUUID()
        val rubOldPayable = UUID.randomUUID()
        val usdOldReceivable = UUID.randomUUID()
        val usdOldPayable = UUID.randomUUID()
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, "RUB", openedDay = 3, id = rubOldReceivable),
            debt(anna.id, DebtSide.RECEIVABLE, 50_0000L, "RUB", openedDay = 15),
            debt(anna.id, DebtSide.PAYABLE, 40_0000L, "RUB", openedDay = 5, id = rubOldPayable),
            debt(anna.id, DebtSide.RECEIVABLE, 70_0000L, "USD", openedDay = 4, id = usdOldReceivable),
            debt(anna.id, DebtSide.PAYABLE, 60_0000L, "USD", openedDay = 9, id = usdOldPayable),
        )
        val model = build(debts, listOf(anna))

        assertTrue(model.rows.isEmpty())
        assertEquals(listOf("RUB", "USD"), model.mutual.map { it.currency })
        val rub = model.mutual.first { it.currency == "RUB" }
        val usd = model.mutual.first { it.currency == "USD" }
        assertEquals(rubOldReceivable, rub.oldestReceivableId)
        assertEquals(rubOldPayable, rub.oldestPayableId)
        assertEquals(usdOldReceivable, usd.oldestReceivableId)
        assertEquals(usdOldPayable, usd.oldestPayableId)
        assertEquals(150_0000L, rub.receivableMinor)
        assertEquals(40_0000L, rub.payableMinor)
        assertEquals(70_0000L, usd.receivableMinor)
        assertEquals(60_0000L, usd.payableMinor)
    }

    @Test
    fun `single rows put selected currency first, then largest amounts`() {
        val rubBig = party("Рубль большой")
        val rubSmall = party("Рубль маленький")
        val usd = party("Доллар")
        val eur = party("Евро")
        val debts = listOf(
            debt(rubBig.id, DebtSide.RECEIVABLE, 200_0000L, "RUB"),
            debt(rubSmall.id, DebtSide.RECEIVABLE, 50_0000L, "RUB"),
            debt(usd.id, DebtSide.RECEIVABLE, 999_0000L, "USD"),
            debt(eur.id, DebtSide.RECEIVABLE, 500_0000L, "EUR"),
        )
        val model = build(debts, listOf(rubBig, rubSmall, usd, eur))

        assertEquals(
            listOf("Рубль большой" to "RUB", "Рубль маленький" to "RUB", "Доллар" to "USD", "Евро" to "EUR"),
            model.rows.map { it.partyName to it.currency },
        )
    }

    @Test
    fun `debts only in another currency stay visible and the empty side is zero in the selected one`() {
        val anna = party("Анна")
        val usd = debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, "USD")
        val model = build(listOf(usd), listOf(anna), currency = "RUB")

        assertTrue(model.hasOpenDebts)
        assertEquals(listOf("Анна" to "USD"), model.rows.map { it.partyName to it.currency })
        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("USD", 100_0000L)),
                payable = listOf(HomeDebtTotal("RUB", 0L)),
            ),
            model.totals,
        )
        assertTrue(model.closed.isEmpty())
    }

    @Test
    fun `closed debts from every currency are included`() {
        val anna = party("Анна")
        val ivan = party("Иван")
        val closedRubOld = debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, "RUB", closed = true, openedDay = 2)
        val closedUsdNew = debt(anna.id, DebtSide.RECEIVABLE, 300_0000L, "USD", closed = true, openedDay = 20)
        val closedRubNew = debt(ivan.id, DebtSide.PAYABLE, 50_0000L, "RUB", closed = true, openedDay = 9)
        val open = debt(ivan.id, DebtSide.PAYABLE, 40_0000L, partial = true)

        val model = build(
            listOf(closedRubOld, closedUsdNew, closedRubNew, open),
            listOf(anna, ivan),
        )
        assertEquals(setOf(closedRubOld.id, closedUsdNew.id, closedRubNew.id), model.closed.map { it.id }.toSet())
        assertEquals("RUB", model.closed.first().currency)
        assertEquals(listOf("Иван" to "RUB"), model.rows.map { it.partyName to it.currency })
        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("RUB", 0L)),
                payable = listOf(HomeDebtTotal("RUB", 40_0000L)),
            ),
            model.totals,
        )

        val historyOnly = build(listOf(closedRubOld, closedUsdNew), listOf(anna))
        assertFalse(historyOnly.hasOpenDebts)
        assertNull(historyOnly.totals)
        assertTrue(historyOnly.rows.isEmpty())
        assertTrue(historyOnly.mutual.isEmpty())
        assertEquals(2, historyOnly.closed.size)
    }

    @Test
    fun `oldest date is taken inside one counterparty, direction and currency`() {
        val anna = party("Анна")
        val single = build(
            listOf(
                debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, "RUB", openedDay = 12),
                debt(anna.id, DebtSide.RECEIVABLE, 50_0000L, "RUB", openedDay = 3),
                debt(anna.id, DebtSide.RECEIVABLE, 70_0000L, "USD", openedDay = 20),
            ),
            listOf(anna),
        )
        assertEquals(
            listOf("RUB" to LocalDate.of(2026, 12, 3), "USD" to LocalDate.of(2026, 12, 20)),
            single.rows.map { it.currency to it.oldestDate },
        )
        assertEquals(listOf(150_0000L, 70_0000L), single.rows.map { it.amountMinor })
    }

    @Test
    fun `twenty plus counterparties remain one row each, largest first within selected currency`() {
        val parties = (1..24).map { party("Контрагент $it") }
        val debts = parties.mapIndexed { index, _ ->
            debt(parties[index].id, DebtSide.RECEIVABLE, (index + 1) * 10_0000L)
        } + debt(parties.first().id, DebtSide.RECEIVABLE, 2000_0000L, "USD")
        val model = build(debts, parties)

        assertEquals(25, model.rows.size)
        assertEquals("Контрагент 24", model.rows.first().partyName)
        assertEquals(240_0000L, model.rows.first().amountMinor)
        assertEquals("Контрагент 1", model.rows[23].partyName)
        assertEquals("USD", model.rows.last().currency)
    }

    @Test
    fun `open debts for counterparty are both directions in selected currency and exclude closed`() {
        val anna = party("Анна")
        val ivan = party("Иван")
        val openReceivable = debt(anna.id, DebtSide.RECEIVABLE, 100_0000L)
        val openPayable = debt(anna.id, DebtSide.PAYABLE, 50_0000L)
        val closed = debt(anna.id, DebtSide.RECEIVABLE, 70_0000L, closed = true)
        val otherCurrency = debt(anna.id, DebtSide.RECEIVABLE, 30_0000L, currency = "USD")
        val otherParty = debt(ivan.id, DebtSide.RECEIVABLE, 20_0000L)

        val rows = DebtsOverviewBuilder.openDebtsForParty(
            listOf(openReceivable, openPayable, closed, otherCurrency, otherParty),
            anna.id,
            "RUB",
        )
        assertEquals(setOf(openReceivable.id, openPayable.id), rows.map { it.id }.toSet())
        assertEquals(2, rows.size)
        assertEquals(100_0000L, rows.first().balanceMinor)
        assertEquals(DebtSide.RECEIVABLE, rows.first().currentSide)
    }
}
