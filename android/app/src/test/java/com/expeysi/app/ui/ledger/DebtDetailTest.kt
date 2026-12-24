package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtMovementSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.OperationMovement
import com.expeysi.app.ui.common.RuDates
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID

class DebtDetailTest {

    private val debtId = UUID.randomUUID()
    private val cardId = UUID.randomUUID()
    private val cashId = UUID.randomUUID()
    private val card = AccountSummary(
        id = cardId,
        name = "Card",
        currency = "RUB",
        iconKey = "credit_card",
        colorKey = "blue",
        archived = false,
        balanceMinor = 0L,
        used = true,
    )
    private val cash = card.copy(id = cashId, name = "Cash", iconKey = "payments", colorKey = "green")

    private fun stamp(day: Int, hour: Int = 0, minute: Int = 0, year: Int = 2026): Long =
        LocalDateTime.of(year, 12, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun event(
        type: EventType,
        amountMinor: Long,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        year: Int = 2026,
        accountId: UUID? = cardId,
        currency: String = "RUB",
    ) = DebtEventSummary(
        id = UUID.randomUUID(),
        type = type,
        date = stamp(day, hour, minute, year),
        note = "",
        accountMovements = accountId?.let { listOf(OperationMovement(it, -amountMinor, currency)) }.orEmpty(),
        categoryAllocations = emptyList(),
        debtMovements = listOf(DebtMovementSummary(debtId, amountMinor, currency)),
        updatedAt = 0L,
    )

    private fun debt(
        balanceMinor: Long,
        originalSide: DebtSide = DebtSide.RECEIVABLE,
        currentSide: DebtSide? = originalSide,
        closed: Boolean = false,
        overdue: Boolean = false,
        openingDay: Int = 23,
        currency: String = "RUB",
    ) = DebtSummary(
        id = debtId,
        partyId = UUID.randomUUID(),
        currency = currency,
        originalSide = originalSide,
        title = "Поездка",
        dueDate = null,
        note = "",
        balanceMinor = balanceMinor,
        partial = false,
        overdue = overdue,
        closed = closed,
        currentSide = currentSide,
        openingDate = stamp(openingDay),
    )

    private fun build(
        debt: DebtSummary,
        events: List<DebtEventSummary>,
        accounts: List<AccountSummary> = listOf(card, cash),
    ) = DebtDetailBuilder.build(debt, events, accounts, ZoneOffset.UTC)

    @Test
    fun `new debt has no progress and one primary history row`() {
        val initial = event(EventType.DEBT_LEND, 500_0000L, day = 23, hour = 10, minute = 5)
        val model = build(debt(500_0000L), listOf(initial))

        assertNull(model.progress)
        assertEquals(500_0000L, model.remainingMinor)
        assertEquals(LocalDate.of(2026, 12, 23), model.openingDate)
        assertEquals("Card", model.openingAccountName)
        assertEquals(1, model.history.size)
        assertTrue(model.history.single().primary)
        assertEquals(DebtHistoryKind.Issue, model.history.single().kind)
        assertEquals(500_0000L, model.history.single().amountMinor)
        assertFalse(model.originalDirectionDiffers)
        assertFalse(model.showOverdue)
    }

    @Test
    fun `partial repayment shows paid progress and newest history first`() {
        val initial = event(EventType.DEBT_LEND, 500_0000L, day = 23)
        val repayment = event(EventType.DEBT_REPAYMENT, -400_0000L, day = 24, hour = 10, minute = 5, accountId = cashId)
        val model = build(debt(100_0000L), listOf(initial, repayment))

        val progress = requireNotNull(model.progress)
        assertEquals(400_0000L, progress.settledMinor)
        assertEquals(500_0000L, progress.originalMinor)
        assertEquals(0.8f, progress.fraction, 0.0001f)
        assertEquals(DebtProgressKind.Paid, progress.kind)
        assertEquals(listOf(repayment.id, initial.id), model.history.map { it.event.id })
        assertFalse(model.history[0].primary)
        assertEquals(DebtHistoryKind.Repayment, model.history[0].kind)
        assertEquals("Cash", model.history[0].accountName)
        assertTrue(model.history[1].primary)
    }

    @Test
    fun `write-off and offset mark progress as closed`() {
        val initial = event(EventType.DEBT_LEND, 500_0000L, day = 23)
        val writeOff = event(EventType.DEBT_WRITE_OFF, -400_0000L, day = 24, accountId = null)
        val writeOffModel = build(debt(100_0000L), listOf(initial, writeOff))
        assertEquals(DebtProgressKind.Closed, requireNotNull(writeOffModel.progress).kind)
        assertEquals(400_0000L, requireNotNull(writeOffModel.progress).settledMinor)
        assertEquals(DebtHistoryKind.WriteOff, writeOffModel.history.first().kind)
        assertNull(writeOffModel.history.first().accountName)

        val offset = event(EventType.DEBT_OFFSET, -400_0000L, day = 24, accountId = null)
        val offsetModel = build(debt(100_0000L), listOf(initial, offset))
        assertEquals(DebtProgressKind.Closed, requireNotNull(offsetModel.progress).kind)
        assertEquals(DebtHistoryKind.Offset, offsetModel.history.first().kind)
    }

    @Test
    fun `closed debt keeps full progress, zero remaining and no overdue or direction diff`() {
        val initial = event(EventType.DEBT_LEND, 500_0000L, day = 23)
        val repayment = event(EventType.DEBT_REPAYMENT, -500_0000L, day = 24)
        val model = build(
            debt(balanceMinor = 0L, currentSide = null, closed = true, overdue = true),
            listOf(initial, repayment),
        )

        assertEquals(0L, model.remainingMinor)
        assertTrue(model.closed)
        assertNull(model.currentSide)
        val progress = requireNotNull(model.progress)
        assertEquals(500_0000L, progress.settledMinor)
        assertEquals(1f, progress.fraction, 0.0001f)
        assertEquals(DebtProgressKind.Paid, progress.kind)
        assertFalse(model.showOverdue)
        assertFalse(model.originalDirectionDiffers)
        assertEquals(DebtSide.RECEIVABLE, model.repaymentSide)
        assertEquals(2, model.history.size)
    }

    @Test
    fun `closed by write-off uses original direction for history and closed progress`() {
        val initial = event(EventType.DEBT_BORROW, -500_0000L, day = 23)
        val writeOff = event(EventType.DEBT_WRITE_OFF, 500_0000L, day = 24, accountId = null)
        val model = build(
            debt(
                balanceMinor = 0L,
                originalSide = DebtSide.PAYABLE,
                currentSide = null,
                closed = true,
            ),
            listOf(initial, writeOff),
        )

        assertEquals(DebtProgressKind.Closed, requireNotNull(model.progress).kind)
        assertEquals(DebtSide.PAYABLE, model.repaymentSide)
        assertEquals(500_0000L, model.history.first().amountMinor)
    }

    @Test
    fun `direction flip keeps full paid progress and reports original direction difference`() {
        val initial = event(EventType.DEBT_LEND, 500_0000L, day = 23)
        val repayment = event(EventType.DEBT_REPAYMENT, -600_0000L, day = 24)
        val model = build(
            debt(balanceMinor = -100_0000L, currentSide = DebtSide.PAYABLE),
            listOf(initial, repayment),
        )

        assertEquals(DebtSide.PAYABLE, model.currentSide)
        assertTrue(model.originalDirectionDiffers)
        val progress = requireNotNull(model.progress)
        assertEquals(500_0000L, progress.settledMinor)
        assertEquals(1f, progress.fraction, 0.0001f)
        assertEquals(DebtSide.PAYABLE, model.repaymentSide)
    }

    @Test
    fun `history is newest first with all rows and own operation currency`() {
        val events = buildList {
            add(event(EventType.DEBT_LEND, 500_0000L, day = 1))
            repeat(22) { index ->
                add(
                    event(
                        EventType.DEBT_REPAYMENT,
                        -10_0000L,
                        day = index + 2,
                        hour = 12,
                        accountId = if (index % 2 == 0) cashId else cardId,
                    ),
                )
            }
            add(event(EventType.DEBT_REPAYMENT, -10_0000L, day = 24, currency = "USD"))
        }
        val model = build(debt(100_0000L), events)

        assertEquals(24, model.history.size)
        assertEquals(events.last().id, model.history.first().event.id)
        assertEquals(events.first().id, model.history.last().event.id)
        assertTrue(model.history.last().primary)
        assertEquals("USD", model.history.first().currency)
        assertTrue(model.history.dropLast(1).none { it.primary })
    }

    @Test
    fun `operation stamp omits midnight and current year and adds previous year`() {
        val ru = Locale.forLanguageTag("ru-RU")
        assertEquals("24 дек, 10:05", RuDates.operationStamp(stamp(24, 10, 5), 2026, ZoneOffset.UTC, ru))
        assertEquals("23 дек", RuDates.operationStamp(stamp(23), 2026, ZoneOffset.UTC, ru))
        assertEquals("23 дек 2025", RuDates.operationStamp(stamp(23, year = 2025), 2026, ZoneOffset.UTC, ru))
        assertEquals(
            "23 дек 2025, 10:05",
            RuDates.operationStamp(stamp(23, 10, 5, year = 2025), 2026, ZoneOffset.UTC, ru),
        )
    }
}
