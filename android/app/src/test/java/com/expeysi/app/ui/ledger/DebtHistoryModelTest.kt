package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtMovementSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class DebtHistoryModelTest {

    private fun uuid(number: Int): UUID =
        UUID.fromString("00000000-0000-0000-0000-${number.toString().padStart(12, '0')}")

    private val utc: ZoneId = ZoneOffset.UTC

    private fun party(
        name: String,
        type: String = "PERSON",
        note: String = "",
        archived: Boolean = false,
        id: UUID = UUID.randomUUID(),
    ) = PartySummary(id = id, name = name, type = type, note = note, archived = archived)

    private fun millis(day: Int, month: Int = 12, hour: Int = 12, minute: Int = 0): Long =
        LocalDate.of(2026, month, day)
            .atTime(hour, minute)
            .atZone(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()

    private fun debt(
        partyId: UUID,
        currency: String = "RUB",
        id: UUID = UUID.randomUUID(),
        closed: Boolean = false,
        title: String = "",
        note: String = "",
        side: DebtSide = DebtSide.RECEIVABLE,
        balanceMinor: Long = if (closed) 0L else 100_0000L,
        openingMillis: Long? = null,
    ) = DebtSummary(
        id = id,
        partyId = partyId,
        currency = currency,
        originalSide = side,
        title = title,
        dueDate = null,
        note = note,
        balanceMinor = balanceMinor,
        partial = false,
        overdue = false,
        closed = closed,
        currentSide = if (closed) null else side,
        openingDate = openingMillis,
    )

    private fun movement(debt: DebtSummary, amountMinor: Long) =
        DebtMovementSummary(debtId = debt.id, amountMinor = amountMinor, currency = debt.currency)

    private fun event(
        type: EventType,
        date: Long,
        vararg movements: DebtMovementSummary,
        id: UUID = UUID.randomUUID(),
        note: String = "",
    ) = DebtEventSummary(
        id = id,
        type = type,
        date = date,
        note = note,
        accountMovements = emptyList(),
        categoryAllocations = emptyList(),
        debtMovements = movements.toList(),
        updatedAt = date,
    )

    @Test
    fun `real debt events keep movement signs currencies and unknown metadata is honest`() {
        val anna = party("  Анна  ", id = uuid(1))
        val boris = party("Борис", id = uuid(2))
        val rub = debt(anna.id, "RUB", id = uuid(10), title = "Аренда")
        val usd = debt(anna.id, "USD", id = uuid(11), title = "Поездка")
        val otherRub = debt(boris.id, "RUB", id = uuid(12), title = "Заём")
        val unknownDebtId = uuid(99)
        val opening = event(EventType.DEBT_OPENING, millis(1), movement(rub, 100_0000L), id = uuid(20), note = "открытие")
        val repayment = event(EventType.DEBT_REPAYMENT, millis(2), movement(rub, -30_0000L), id = uuid(21))
        val offset = event(
            EventType.DEBT_OFFSET,
            millis(3),
            movement(rub, -20_0000L),
            movement(otherRub, 20_0000L),
            id = uuid(22),
        )
        val crossCurrency = event(
            EventType.DEBT_OFFSET,
            millis(4),
            movement(usd, 50_0000L),
            movement(rub, -40_0000L),
            id = uuid(23),
        )
        val unknown = event(
            EventType.DEBT_WRITE_OFF,
            millis(5),
            DebtMovementSummary(unknownDebtId, 7_0000L, "GBP"),
            id = uuid(24),
        )
        val notDebt = event(EventType.INCOME, millis(6), id = uuid(25))
        val events = listOf(opening, repayment, offset, crossCurrency, unknown, notDebt)

        val items = buildDebtHistory(events, listOf(rub, usd, otherRub), listOf(anna, boris), zone = utc)

        assertEquals(
            listOf(unknown.id, crossCurrency.id, offset.id, repayment.id, opening.id),
            items.map { it.eventId },
        )
        assertTrue(items.none { it.eventId == notDebt.id })

        val openingItem = items.single { it.eventId == opening.id }
        assertEquals(DebtHistoryEventKind.CREATION, openingItem.kind)
        assertEquals(EventType.DEBT_OPENING, openingItem.type)
        assertEquals("открытие", openingItem.note)
        assertEquals(LocalDate.of(2026, 12, 1), openingItem.date)
        assertEquals(LocalTime.of(12, 0), openingItem.time)
        val openingMovement = openingItem.movements.single()
        assertEquals(rub.id, openingMovement.debtId)
        assertEquals("Аренда", openingMovement.debtTitle)
        assertEquals(anna.id, openingMovement.partyId)
        assertEquals("Анна", openingMovement.partyName)
        assertEquals(100_0000L, openingMovement.amountMinor)
        assertEquals(100_0000L, openingMovement.absAmountMinor)
        assertEquals("RUB", openingMovement.currency)
        assertEquals(listOf(anna.id), openingItem.partyIds)
        assertEquals(listOf("Анна"), openingItem.partyNames)

        val repaymentItem = items.single { it.eventId == repayment.id }
        assertEquals(DebtHistoryEventKind.REPAYMENT, repaymentItem.kind)
        assertEquals(-30_0000L, repaymentItem.movements.single().amountMinor)
        assertEquals(30_0000L, repaymentItem.movements.single().absAmountMinor)

        val offsetItem = items.single { it.eventId == offset.id }
        assertEquals(DebtHistoryEventKind.OFFSET, offsetItem.kind)
        assertEquals(listOf(-20_0000L, 20_0000L), offsetItem.movements.map { it.amountMinor })
        assertEquals(listOf("Анна", "Борис"), offsetItem.partyNames)
        assertEquals(listOf(anna.id, boris.id), offsetItem.partyIds)
        assertEquals(listOf(DebtHistoryCurrencyAmount("RUB", 40_0000L)), offsetItem.totalAmountsByCurrency)

        val crossItem = items.single { it.eventId == crossCurrency.id }
        assertEquals(listOf(-40_0000L, 50_0000L), crossItem.movements.map { it.amountMinor }.sorted())
        assertEquals(listOf("Поездка", "Аренда"), crossItem.movements.map { it.debtTitle })
        assertEquals(
            listOf(DebtHistoryCurrencyAmount("RUB", 40_0000L), DebtHistoryCurrencyAmount("USD", 50_0000L)),
            crossItem.totalAmountsByCurrency,
        )
        assertEquals(listOf("Анна"), crossItem.partyNames)

        val unknownItem = items.single { it.eventId == unknown.id }
        assertEquals(DebtHistoryEventKind.WRITE_OFF, unknownItem.kind)
        val unknownMovement = unknownItem.movements.single()
        assertEquals(unknownDebtId, unknownMovement.debtId)
        assertNull(unknownMovement.debtTitle)
        assertNull(unknownMovement.partyId)
        assertNull(unknownMovement.partyName)
        assertEquals(7_0000L, unknownMovement.amountMinor)
        assertEquals("GBP", unknownMovement.currency)
        assertTrue(unknownItem.partyIds.isEmpty())
        assertTrue(unknownItem.partyNames.isEmpty())
        assertEquals(listOf(DebtHistoryCurrencyAmount("GBP", 7_0000L)), unknownItem.totalAmountsByCurrency)
    }

    @Test
    fun `history without real events is empty and never synthesized`() {
        val anna = party("Анна", id = uuid(1))
        val debts = listOf(debt(anna.id, id = uuid(10)), debt(anna.id, id = uuid(11), closed = true))
        assertTrue(buildDebtHistory(emptyList(), debts, listOf(anna), zone = utc).isEmpty())
        val onlyNonDebtEvents = listOf(event(EventType.INCOME, millis(1), id = uuid(20)))
        assertTrue(buildDebtHistory(onlyNonDebtEvents, debts, listOf(anna), zone = utc).isEmpty())
        assertTrue(buildClosedDebtHistory(debts, emptyList(), listOf(anna), zone = utc).none { it.lastActivityMillis != null })
    }

    @Test
    fun `history is sorted date desc then id desc and grouped by local date desc`() {
        val anna = party("Анна", id = uuid(1))
        val d = debt(anna.id, id = uuid(10))
        val early = event(EventType.DEBT_OPENING, millis(1), movement(d, 100), id = uuid(30))
        val sameDayLow = event(EventType.DEBT_REPAYMENT, millis(2, hour = 9), movement(d, -10), id = uuid(31))
        val sameDayHigh = event(EventType.DEBT_REPAYMENT, millis(2, hour = 18), movement(d, -10), id = uuid(32))
        val sameMomentHighId = event(EventType.DEBT_OFFSET, millis(2, hour = 18), movement(d, -10), id = uuid(33))
        val late = event(EventType.DEBT_WRITE_OFF, millis(3), movement(d, -10), id = uuid(34))
        val items = buildDebtHistory(
            listOf(early, sameDayLow, sameDayHigh, sameMomentHighId, late),
            listOf(d),
            listOf(anna),
            zone = utc,
        )

        assertEquals(
            listOf(late.id, sameMomentHighId.id, sameDayHigh.id, sameDayLow.id, early.id),
            items.map { it.eventId },
        )

        val days = groupDebtHistoryByDate(items, utc)
        assertEquals(
            listOf(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)),
            days.map { it.date },
        )
        assertEquals(listOf(late.id), days[0].items.map { it.eventId })
        assertEquals(
            listOf(sameMomentHighId.id, sameDayHigh.id, sameDayLow.id),
            days[1].items.map { it.eventId },
        )
        assertEquals(listOf(early.id), days[2].items.map { it.eventId })
        assertEquals(5, days.sumOf { it.items.size })
        assertEquals(days, groupDebtHistoryByDate(items.reversed(), utc))

        val nearMidnight = event(EventType.DEBT_REPAYMENT, millis(2, hour = 23, minute = 30), movement(d, -10), id = uuid(35))
        val utcItem = buildDebtHistory(listOf(nearMidnight), listOf(d), listOf(anna), zone = utc).single()
        assertEquals(LocalDate.of(2026, 12, 2), utcItem.date)
        assertEquals(LocalTime.of(23, 30), utcItem.time)
        val moscow = ZoneId.of("Europe/Moscow")
        val moscowItem = buildDebtHistory(listOf(nearMidnight), listOf(d), listOf(anna), zone = moscow).single()
        assertEquals(LocalDate.of(2026, 12, 3), moscowItem.date)
        assertEquals(LocalTime.of(2, 30), moscowItem.time)
        assertEquals(LocalDate.of(2026, 12, 3), groupDebtHistoryByDate(listOf(utcItem), moscow).single().date)
    }

    @Test
    fun `event kinds and history category filters distinguish creation offset repayment write off and other`() {
        assertEquals(DebtHistoryEventKind.CREATION, debtHistoryEventKind(EventType.DEBT_OPENING))
        assertEquals(DebtHistoryEventKind.CREATION, debtHistoryEventKind(EventType.DEBT_LEND))
        assertEquals(DebtHistoryEventKind.CREATION, debtHistoryEventKind(EventType.DEBT_BORROW))
        assertEquals(DebtHistoryEventKind.REPAYMENT, debtHistoryEventKind(EventType.DEBT_REPAYMENT))
        assertEquals(DebtHistoryEventKind.OFFSET, debtHistoryEventKind(EventType.DEBT_OFFSET))
        assertEquals(DebtHistoryEventKind.WRITE_OFF, debtHistoryEventKind(EventType.DEBT_WRITE_OFF))
        assertEquals(DebtHistoryEventKind.OTHER, debtHistoryEventKind(EventType.INCOME))

        val anna = party("Анна", id = uuid(1))
        val d = debt(anna.id, id = uuid(10))
        val opening = event(EventType.DEBT_OPENING, millis(1), movement(d, 100), id = uuid(40))
        val lend = event(EventType.DEBT_LEND, millis(2), movement(d, 100), id = uuid(41))
        val borrow = event(EventType.DEBT_BORROW, millis(3), movement(d, -100), id = uuid(42))
        val repayment = event(EventType.DEBT_REPAYMENT, millis(4), movement(d, -10), id = uuid(43))
        val offset = event(EventType.DEBT_OFFSET, millis(5), movement(d, -10), id = uuid(44))
        val writeOff = event(EventType.DEBT_WRITE_OFF, millis(6), movement(d, -10), id = uuid(45))
        val other = event(EventType.INCOME, millis(7), movement(d, 5), id = uuid(46))
        val events = listOf(opening, lend, borrow, repayment, offset, writeOff, other)

        fun category(value: DebtHistoryCategory) = buildDebtHistory(
            events,
            listOf(d),
            listOf(anna),
            DebtHistoryFilter(category = value),
            utc,
        )

        assertEquals(
            setOf(opening.id, lend.id, borrow.id, repayment.id, offset.id, writeOff.id, other.id),
            category(DebtHistoryCategory.ALL).map { it.eventId }.toSet(),
        )
        assertEquals(listOf(repayment.id), category(DebtHistoryCategory.REPAYMENT).map { it.eventId })
        assertEquals(listOf(offset.id), category(DebtHistoryCategory.OFFSET).map { it.eventId })
        assertEquals(listOf(writeOff.id), category(DebtHistoryCategory.WRITE_OFF).map { it.eventId })
        assertTrue(category(DebtHistoryCategory.REPAYMENT).all { it.kind == DebtHistoryEventKind.REPAYMENT })
        assertTrue(category(DebtHistoryCategory.ALL).any { it.kind == DebtHistoryEventKind.CREATION })
        assertEquals(
            DebtHistoryEventKind.OTHER,
            category(DebtHistoryCategory.ALL).single { it.eventId == other.id }.kind,
        )
    }

    @Test
    fun `period and party filters keep the whole event and party history respects limit`() {
        val anna = party("Анна", id = uuid(1))
        val boris = party("Борис", id = uuid(2))
        val rubAnna = debt(anna.id, "RUB", id = uuid(10))
        val usdAnna = debt(anna.id, "USD", id = uuid(11))
        val rubBoris = debt(boris.id, "RUB", id = uuid(12))
        val day5 = event(EventType.DEBT_OPENING, millis(5), movement(rubAnna, 100), id = uuid(50))
        val day10 = event(
            EventType.DEBT_OFFSET,
            millis(10),
            movement(rubAnna, -20),
            movement(rubBoris, 20),
            id = uuid(51),
        )
        val day15 = event(EventType.DEBT_REPAYMENT, millis(15), movement(usdAnna, -30), id = uuid(52))
        val events = listOf(day15, day5, day10)
        val parties = listOf(anna, boris)
        val debts = listOf(rubAnna, usdAnna, rubBoris)

        val range = buildDebtHistory(
            events,
            debts,
            parties,
            DebtHistoryFilter(startMillis = millis(5), endMillisExclusive = millis(15)),
            utc,
        )
        assertEquals(listOf(day10.id, day5.id), range.map { it.eventId })
        assertEquals(
            listOf(day15.id, day10.id),
            buildDebtHistory(events, debts, parties, DebtHistoryFilter(startMillis = millis(10)), utc)
                .map { it.eventId },
        )
        assertEquals(
            listOf(day5.id),
            buildDebtHistory(events, debts, parties, DebtHistoryFilter(endMillisExclusive = millis(10)), utc)
                .map { it.eventId },
        )
        assertTrue(
            buildDebtHistory(
                events,
                debts,
                parties,
                DebtHistoryFilter(startMillis = millis(10), endMillisExclusive = millis(10)),
                utc,
            ).isEmpty(),
        )

        val annaHistory = buildDebtHistory(events, debts, parties, DebtHistoryFilter(partyId = anna.id), utc)
        assertEquals(listOf(day15.id, day10.id, day5.id), annaHistory.map { it.eventId })
        val borisHistory = buildDebtHistory(events, debts, parties, DebtHistoryFilter(partyId = boris.id), utc)
        assertEquals(listOf(day10.id), borisHistory.map { it.eventId })
        val offsetForBoris = borisHistory.single()
        assertEquals(listOf(rubAnna.id, rubBoris.id), offsetForBoris.movements.map { it.debtId })
        assertEquals(listOf(-20L, 20L), offsetForBoris.movements.map { it.amountMinor })
        assertEquals(listOf("Анна", "Борис"), offsetForBoris.partyNames)
        assertEquals(listOf(anna.id, boris.id), offsetForBoris.partyIds)

        assertEquals(
            listOf(day15.id),
            buildDebtHistory(
                events,
                debts,
                parties,
                DebtHistoryFilter(category = DebtHistoryCategory.REPAYMENT, partyId = anna.id),
                utc,
            ).map { it.eventId },
        )
        assertEquals(
            listOf(day10.id),
            buildDebtHistory(
                events,
                debts,
                parties,
                DebtHistoryFilter(category = DebtHistoryCategory.OFFSET, partyId = boris.id),
                utc,
            ).map { it.eventId },
        )

        assertEquals(
            listOf(day15.id, day10.id),
            buildDebtHistoryForParty(anna.id, events, debts, parties, limit = 2, zone = utc).map { it.eventId },
        )
        assertEquals(3, buildDebtHistoryForParty(anna.id, events, debts, parties, zone = utc).size)
        assertTrue(buildDebtHistoryForParty(anna.id, events, debts, parties, limit = 0, zone = utc).isEmpty())
        assertEquals(
            listOf(day15.id),
            buildDebtHistoryForParty(
                anna.id,
                events,
                debts,
                parties,
                DebtHistoryFilter(category = DebtHistoryCategory.REPAYMENT),
                zone = utc,
            ).map { it.eventId },
        )
        // Явный partyId сильнее partyId из переданного фильтра.
        assertEquals(
            listOf(day10.id),
            buildDebtHistoryForParty(
                boris.id,
                events,
                debts,
                parties,
                DebtHistoryFilter(partyId = anna.id),
                zone = utc,
            ).map { it.eventId },
        )
    }

    @Test
    fun `closed debt history uses original opening amount and real last activity`() {
        val anna = party("  Анна ", id = uuid(1), type = "ORGANIZATION")
        val boris = party("Борис", id = uuid(2))
        val d1 = debt(anna.id, "RUB", closed = true, title = "Ремонт", id = uuid(10), openingMillis = millis(1))
        val d2 = debt(anna.id, "USD", closed = true, title = "Без событий", id = uuid(11))
        val d3 = debt(boris.id, "RUB", closed = true, title = "Поездка", id = uuid(12), openingMillis = millis(2))
        val open = debt(anna.id, "RUB", closed = false, id = uuid(13), title = "Открытый")
        val openEvent = event(EventType.DEBT_OPENING, millis(1), movement(open, 100), id = uuid(60))
        val d1Opening = event(EventType.DEBT_LEND, millis(1, hour = 10), movement(d1, 110_0000L), id = uuid(61))
        val d1EarlierRepayment = event(EventType.DEBT_REPAYMENT, millis(4), movement(d1, -10_0000L), id = uuid(63))
        val d1Repayment = event(EventType.DEBT_REPAYMENT, millis(5, hour = 12), movement(d1, -100_0000L), id = uuid(62))
        val d3Opening = event(EventType.DEBT_BORROW, millis(2), movement(d3, 50_0000L), id = uuid(64))
        val d3WriteOff = event(EventType.DEBT_WRITE_OFF, millis(8), movement(d3, -50_0000L), id = uuid(65))
        val events = listOf(d1Opening, d1EarlierRepayment, d1Repayment, d3Opening, d3WriteOff, openEvent)
        val debts = listOf(d1, d2, d3, open)
        val parties = listOf(anna, boris)

        val items = buildClosedDebtHistory(debts, events, parties, zone = utc)

        assertEquals(listOf(d3.id, d1.id, d2.id), items.map { it.debt.id })
        val first = items.single { it.debt.id == d1.id }
        assertEquals(anna.id, first.partyId)
        assertEquals("Анна", first.partyName)
        assertEquals("ORGANIZATION", first.partyType)
        assertEquals("RUB", first.currency)
        assertEquals(110_0000L, first.originalAmountMinor)
        assertEquals(d1Opening.date, first.openedAtMillis)
        assertEquals(LocalDate.of(2026, 12, 1), first.openingDate)
        assertEquals(d1Repayment.date, first.lastActivityMillis)
        assertEquals(LocalDate.of(2026, 12, 5), first.lastActivityDate)
        assertEquals(d1Repayment.id, first.lastActivityEventId)
        assertEquals(EventType.DEBT_REPAYMENT, first.lastActivityType)
        assertEquals(0L, first.debt.balanceMinor)

        val noEvents = items.single { it.debt.id == d2.id }
        assertNull(noEvents.originalAmountMinor)
        assertNull(noEvents.openedAtMillis)
        assertNull(noEvents.openingDate)
        assertNull(noEvents.lastActivityMillis)
        assertNull(noEvents.lastActivityDate)
        assertNull(noEvents.lastActivityEventId)
        assertNull(noEvents.lastActivityType)

        val borisItem = items.single { it.debt.id == d3.id }
        assertEquals(50_0000L, borisItem.originalAmountMinor)
        assertEquals("Борис", borisItem.partyName)
        assertEquals(EventType.DEBT_BORROW, d3Opening.type)
        assertEquals(d3WriteOff.date, borisItem.lastActivityMillis)
        assertEquals(d3WriteOff.id, borisItem.lastActivityEventId)
        assertEquals(EventType.DEBT_WRITE_OFF, borisItem.lastActivityType)
        assertEquals(LocalDate.of(2026, 12, 8), borisItem.lastActivityDate)

        assertTrue(items.none { it.debt.id == open.id })
        assertEquals(
            listOf(d2.id),
            buildClosedDebtHistory(debts, events, parties, ClosedDebtHistoryFilter(currency = "USD"), utc)
                .map { it.debt.id },
        )
        assertEquals(
            listOf(d1.id, d2.id),
            buildClosedDebtHistory(debts, events, parties, ClosedDebtHistoryFilter(partyId = anna.id), utc)
                .map { it.debt.id },
        )
        assertEquals(
            listOf(d3.id),
            buildClosedDebtHistory(debts, events, parties, ClosedDebtHistoryFilter(query = "поездка"), utc)
                .map { it.debt.id },
        )
        assertEquals(
            listOf(d3.id),
            buildClosedDebtHistory(debts, events, parties, ClosedDebtHistoryFilter(query = "  БОРИС "), utc)
                .map { it.debt.id },
        )
        assertEquals(
            listOf(d2.id),
            buildClosedDebtHistory(debts, events, parties, ClosedDebtHistoryFilter(query = "событий"), utc)
                .map { it.debt.id },
        )
        assertTrue(
            buildClosedDebtHistory(debts, events, parties, ClosedDebtHistoryFilter(query = "нет такого"), utc)
                .isEmpty(),
        )
    }

    @Test
    fun `closed debt last activity uses only events touching the debt and the local zone`() {
        val anna = party("Анна", id = uuid(1))
        val target = debt(anna.id, closed = true, id = uuid(10), title = "Целевой")
        val other = debt(anna.id, id = uuid(11), title = "Другой")
        val opening = event(EventType.DEBT_OPENING, millis(1), movement(target, 100), id = uuid(70))
        val closing = event(
            EventType.DEBT_REPAYMENT,
            millis(2, hour = 23, minute = 30),
            movement(target, -100),
            id = uuid(71),
        )
        val laterForOther = event(EventType.DEBT_REPAYMENT, millis(9), movement(other, -10), id = uuid(72))
        val events = listOf(opening, closing, laterForOther)

        val utcItems = buildClosedDebtHistory(listOf(target), events, listOf(anna), zone = utc)
        val utcItem = utcItems.single()
        assertEquals(closing.date, utcItem.lastActivityMillis)
        assertEquals(closing.id, utcItem.lastActivityEventId)
        assertEquals(LocalDate.of(2026, 12, 2), utcItem.lastActivityDate)
        assertEquals(100L, utcItem.originalAmountMinor)
        assertEquals(opening.date, utcItem.openedAtMillis)

        val moscow = ZoneId.of("Europe/Moscow")
        val moscowItem = buildClosedDebtHistory(listOf(target), events, listOf(anna), zone = moscow).single()
        assertEquals(closing.date, moscowItem.lastActivityMillis)
        assertEquals(LocalDate.of(2026, 12, 3), moscowItem.lastActivityDate)
        assertEquals(opening.date, moscowItem.openedAtMillis)
        assertEquals(LocalDate.of(2026, 12, 1), moscowItem.openingDate)
    }
}
