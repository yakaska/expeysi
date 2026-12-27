package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtMovementSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.OperationMovement
import com.expeysi.app.ui.home.HomeDebtTotal
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

class CounterpartyDebtsOverviewTest {

    private val anna = UUID.randomUUID()
    private val ivan = UUID.randomUUID()
    private val card = AccountSummary(
        id = UUID.randomUUID(),
        name = "Card",
        currency = "RUB",
        iconKey = "credit_card",
        colorKey = "blue",
        archived = false,
        balanceMinor = 0L,
        used = true,
    )
    private val cash = card.copy(id = UUID.randomUUID(), name = "Cash", iconKey = "payments", colorKey = "amber")

    private fun millis(day: Int): Long = LocalDate.of(2026, 12, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun debt(
        partyId: UUID = anna,
        side: DebtSide = DebtSide.RECEIVABLE,
        amountMinor: Long = 100_0000L,
        currency: String = "RUB",
        openedDay: Int = 12,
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
        openingDate = millis(openedDay),
    )

    private fun opening(
        debt: DebtSummary,
        originalAmountMinor: Long,
        accountId: UUID?,
        openedDay: Int = 12,
        id: UUID = UUID.randomUUID(),
    ): DebtEventSummary {
        val signed = if (debt.originalSide == DebtSide.RECEIVABLE) originalAmountMinor else -originalAmountMinor
        return DebtEventSummary(
            id = id,
            type = EventType.DEBT_OPENING,
            date = millis(openedDay),
            note = "",
            accountMovements = accountId?.let { listOf(OperationMovement(it, -signed, debt.currency)) }.orEmpty(),
            categoryAllocations = emptyList(),
            debtMovements = listOf(DebtMovementSummary(debt.id, signed, debt.currency)),
            updatedAt = 0L,
        )
    }

    private fun build(
        debts: List<DebtSummary>,
        events: List<DebtEventSummary> = emptyList(),
        currency: String? = "RUB",
    ) = CounterpartyDebtsBuilder.build(
        partyId = anna,
        debts = debts,
        events = events,
        accounts = listOf(card, cash),
        currency = currency,
        zone = ZoneOffset.UTC,
    )

    @Test
    fun `all currencies are shown and rows group by currency then direction, selected currency first`() {
        val rubOld = debt(openedDay = 3, amountMinor = 100_0000L)
        val rubNewest = debt(openedDay = 20, amountMinor = 50_0000L)
        val rubPayable = debt(side = DebtSide.PAYABLE, openedDay = 7, amountMinor = 30_0000L)
        val usdReceivable = debt(currency = "USD", openedDay = 27, amountMinor = 70_0000L)
        val usdPayable = debt(side = DebtSide.PAYABLE, currency = "USD", openedDay = 9, amountMinor = 20_0000L)
        val otherParty = debt(partyId = ivan, openedDay = 25, amountMinor = 900_0000L)
        val model = build(listOf(rubOld, rubNewest, rubPayable, usdReceivable, usdPayable, otherParty))

        assertEquals(
            listOf(
                rubNewest.id,
                rubOld.id,
                rubPayable.id,
                usdReceivable.id,
                usdPayable.id,
            ),
            model.open.map { it.debt.id },
        )
        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("RUB", 150_0000L), HomeDebtTotal("USD", 70_0000L)),
                payable = listOf(HomeDebtTotal("RUB", 30_0000L), HomeDebtTotal("USD", 20_0000L)),
            ),
            model.totals,
        )
        assertEquals(
            listOf("RUB" to (rubOld.id to rubPayable.id), "USD" to (usdReceivable.id to usdPayable.id)),
            model.offsets.map { it.currency to (it.receivableId to it.payableId) },
        )
        assertTrue(model.closed.isEmpty())
    }

    @Test
    fun `row shows opening date, account and original amount for partial debts`() {
        val partial = debt(amountMinor = 300_0000L, openedDay = 12, partial = true)
        val full = debt(amountMinor = 500_0000L, openedDay = 5)
        val closed = debt(amountMinor = 200_0000L, openedDay = 2, closed = true)
        val events = listOf(
            opening(partial, originalAmountMinor = 500_0000L, accountId = card.id, openedDay = 12),
            opening(full, originalAmountMinor = 500_0000L, accountId = cash.id, openedDay = 5),
            opening(closed, originalAmountMinor = 200_0000L, accountId = card.id, openedDay = 2),
        )
        val model = build(listOf(partial, full, closed), events)

        val partialItem = model.open.single { it.debt.id == partial.id }
        assertEquals(LocalDate.of(2026, 12, 12), partialItem.date)
        assertEquals("Card", partialItem.accountName)
        assertEquals(500_0000L, partialItem.originalAmountMinor)
        assertTrue(partialItem.showOriginal)

        val fullItem = model.open.single { it.debt.id == full.id }
        assertEquals("Cash", fullItem.accountName)
        assertFalse(fullItem.showOriginal)

        val closedItem = model.closed.single()
        assertEquals("Card", closedItem.accountName)
        assertEquals(200_0000L, closedItem.originalAmountMinor)
        assertFalse(closedItem.showOriginal)
    }

    @Test
    fun `offset pairs are built only inside a currency with both directions`() {
        val rubReceivable = debt(side = DebtSide.RECEIVABLE, amountMinor = 100_0000L, openedDay = 3)
        val rubPayable = debt(side = DebtSide.PAYABLE, amountMinor = 80_0000L, openedDay = 7)
        val usdReceivable = debt(side = DebtSide.RECEIVABLE, amountMinor = 30_0000L, currency = "USD", openedDay = 2)
        val usdPayable = debt(side = DebtSide.PAYABLE, amountMinor = 20_0000L, currency = "USD", openedDay = 9)
        val eurReceivable = debt(side = DebtSide.RECEIVABLE, amountMinor = 50_0000L, currency = "EUR", openedDay = 4)

        val model = build(listOf(rubReceivable, rubPayable, usdReceivable, usdPayable, eurReceivable))
        assertEquals(
            listOf(
                CounterpartyOffsetOption("RUB", rubReceivable.id, rubPayable.id),
                CounterpartyOffsetOption("USD", usdReceivable.id, usdPayable.id),
            ),
            model.offsets,
        )
        assertTrue(model.offsets.none { it.currency == "EUR" })
        assertEquals(
            DebtTotals(
                receivable = listOf(
                    HomeDebtTotal("RUB", 100_0000L),
                    HomeDebtTotal("EUR", 50_0000L),
                    HomeDebtTotal("USD", 30_0000L),
                ),
                payable = listOf(HomeDebtTotal("RUB", 80_0000L), HomeDebtTotal("USD", 20_0000L)),
            ),
            model.totals,
        )
    }

    @Test
    fun `opposite directions in different currencies prepare no offset`() {
        val rubReceivable = debt(side = DebtSide.RECEIVABLE, amountMinor = 100_0000L)
        val usdPayable = debt(side = DebtSide.PAYABLE, amountMinor = 80_0000L, currency = "USD")
        val model = build(listOf(rubReceivable, usdPayable))

        assertTrue(model.offsets.isEmpty())
        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("RUB", 100_0000L)),
                payable = listOf(HomeDebtTotal("USD", 80_0000L)),
            ),
            model.totals,
        )
    }

    @Test
    fun `oldest debts for offset are chosen within the same currency`() {
        val oldReceivable = debt(side = DebtSide.RECEIVABLE, amountMinor = 100_0000L, openedDay = 3)
        val newReceivable = debt(side = DebtSide.RECEIVABLE, amountMinor = 200_0000L, openedDay = 15)
        val oldPayable = debt(side = DebtSide.PAYABLE, amountMinor = 80_0000L, openedDay = 7)
        val newPayable = debt(side = DebtSide.PAYABLE, amountMinor = 20_0000L, openedDay = 20)
        val model = build(listOf(oldReceivable, newReceivable, oldPayable, newPayable))

        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("RUB", 300_0000L)),
                payable = listOf(HomeDebtTotal("RUB", 100_0000L)),
            ),
            model.totals,
        )
        val offset = model.offsets.single()
        assertEquals(oldReceivable.id, offset.receivableId)
        assertEquals(oldPayable.id, offset.payableId)
    }

    @Test
    fun `closed debts from every currency are newest first, selected currency first`() {
        val oldClosedRub = debt(closed = true, openedDay = 2)
        val newClosedRub = debt(side = DebtSide.PAYABLE, closed = true, openedDay = 9)
        val closedUsd = debt(currency = "USD", closed = true, openedDay = 20)
        val open = debt(openedDay = 10)
        val model = build(listOf(oldClosedRub, newClosedRub, closedUsd, open))

        assertEquals(listOf(newClosedRub.id, oldClosedRub.id, closedUsd.id), model.closed.map { it.debt.id })
        assertEquals(open.id, model.open.single().debt.id)
        assertEquals(
            DebtTotals(
                receivable = listOf(HomeDebtTotal("RUB", 100_0000L)),
                payable = listOf(HomeDebtTotal("RUB", 0L)),
            ),
            model.totals,
        )
    }

    @Test
    fun `debts only in USD with RUB selected stay visible and the empty side is zero in RUB`() {
        val usd = debt(currency = "USD", amountMinor = 100_0000L)
        val model = build(listOf(usd))

        assertTrue(model.open.any { it.debt.id == usd.id })
        assertTrue(model.offsets.isEmpty())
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
    fun `closed only history keeps all currencies and has no summary or open rows`() {
        val closedRub = debt(closed = true, openedDay = 2)
        val closedUsd = debt(currency = "USD", closed = true, openedDay = 20)
        val model = build(listOf(closedRub, closedUsd))

        assertTrue(model.open.isEmpty())
        assertTrue(model.offsets.isEmpty())
        assertNull(model.totals)
        assertEquals(setOf("RUB", "USD"), model.closed.map { it.debt.currency }.toSet())
    }
}
