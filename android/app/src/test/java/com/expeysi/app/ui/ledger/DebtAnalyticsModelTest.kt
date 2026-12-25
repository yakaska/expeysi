package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtMovementSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class DebtAnalyticsModelTest {

    private fun uuid(number: Int): UUID =
        UUID.fromString("00000000-0000-0000-0000-${number.toString().padStart(12, '0')}")

    private val utc: ZoneId = ZoneOffset.UTC

    private fun party(
        name: String,
        type: String = "PERSON",
        id: UUID = UUID.randomUUID(),
    ) = PartySummary(id = id, name = name, type = type, note = "", archived = false)

    private fun millis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
    ): Long = LocalDate.of(year, month, day)
        .atTime(hour, minute)
        .atZone(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()

    private fun debt(
        partyId: UUID,
        currency: String = "RUB",
        id: UUID = UUID.randomUUID(),
        closed: Boolean = false,
        balanceMinor: Long = 0L,
        side: DebtSide = when {
            balanceMinor > 0L -> DebtSide.RECEIVABLE
            balanceMinor < 0L -> DebtSide.PAYABLE
            else -> DebtSide.RECEIVABLE
        },
    ) = DebtSummary(
        id = id,
        partyId = partyId,
        currency = currency,
        originalSide = side,
        title = "",
        dueDate = null,
        note = "",
        balanceMinor = balanceMinor,
        partial = false,
        overdue = false,
        closed = closed,
        currentSide = if (balanceMinor != 0L) side else null,
        openingDate = null,
    )

    private fun movement(
        debt: DebtSummary,
        amountMinor: Long,
        currency: String = debt.currency,
    ) = DebtMovementSummary(debtId = debt.id, amountMinor = amountMinor, currency = currency)

    private fun event(
        type: EventType,
        date: Long,
        vararg movements: DebtMovementSummary,
        id: UUID = UUID.randomUUID(),
    ) = DebtEventSummary(
        id = id,
        type = type,
        date = date,
        note = "",
        accountMovements = emptyList(),
        categoryAllocations = emptyList(),
        debtMovements = movements.toList(),
        updatedAt = date,
    )

    private inner class SnapshotFixture {
        val anna = party("Анна", id = uuid(1))
        val boris = party("Борис", id = uuid(2))
        val missingParty = uuid(3)
        val d1 = debt(anna.id, "RUB", id = uuid(10), closed = true, balanceMinor = 600)
        val d2 = debt(anna.id, "RUB", id = uuid(11), balanceMinor = -100)
        val d3 = debt(boris.id, "RUB", id = uuid(12), balanceMinor = -300)
        val d4 = debt(anna.id, "USD", id = uuid(13), balanceMinor = 700)
        val dZero = debt(anna.id, "RUB", id = uuid(14), closed = true, balanceMinor = 0)
        val dMissingParty = debt(missingParty, "RUB", id = uuid(15), balanceMinor = 50)
        val debts = listOf(d1, d2, d3, d4, dZero, dMissingParty)
        val parties = listOf(anna, boris)
        val events = listOf(
            event(
                EventType.DEBT_OPENING,
                millis(2026, 12, 1),
                movement(d1, 1000),
                movement(d2, 500),
                movement(d3, -400),
                movement(d4, 900),
                movement(dZero, 500),
                movement(dMissingParty, 50),
            ),
            event(EventType.DEBT_REPAYMENT, millis(2026, 12, 5), movement(d1, -300)),
            event(EventType.DEBT_REPAYMENT, millis(2026, 12, 6), movement(d2, -600)),
            event(EventType.DEBT_OFFSET, millis(2026, 12, 7), movement(d1, -100), movement(d3, 100)),
            event(EventType.DEBT_REPAYMENT, millis(2026, 12, 8), movement(dZero, -500)),
            event(EventType.DEBT_REPAYMENT, millis(2026, 12, 9), movement(d4, -200)),
        )
    }

    @Test
    fun `snapshot replays signed movements and isolates currencies`() {
        val f = SnapshotFixture()

        val rub = buildDebtAnalyticsSnapshot(f.events, f.debts, f.parties, "RUB")

        assertEquals("RUB", rub.currency)
        assertNull(rub.asOfExclusiveMillis)
        assertEquals(650L, rub.receivableMinor)
        assertEquals(400L, rub.payableMinor)
        assertEquals(250L, rub.netMinor)
        assertEquals(1050L, rub.grossMinor)
        assertEquals(2, rub.receivableDebtCount)
        assertEquals(2, rub.payableDebtCount)
        assertEquals(
            listOf(
                DebtCounterpartyShare(f.anna.id, "Анна", "PERSON", 600L, 1),
                DebtCounterpartyShare(f.missingParty, null, null, 50L, 1),
            ),
            rub.receivableShares,
        )
        assertEquals(
            listOf(
                DebtCounterpartyShare(f.boris.id, "Борис", "PERSON", 300L, 1),
                DebtCounterpartyShare(f.anna.id, "Анна", "PERSON", 100L, 1),
            ),
            rub.payableShares,
        )
        assertEquals(rub.receivableShares, rub.shares(DebtSide.RECEIVABLE))
        assertEquals(rub.payableShares, rub.shares(DebtSide.PAYABLE))

        val usd = buildDebtAnalyticsSnapshot(f.events, f.debts, f.parties, "USD")
        assertEquals(700L, usd.receivableMinor)
        assertEquals(0L, usd.payableMinor)
        assertEquals(1, usd.receivableDebtCount)
        assertEquals(0, usd.payableDebtCount)
        assertEquals(listOf(DebtCounterpartyShare(f.anna.id, "Анна", "PERSON", 700L, 1)), usd.receivableShares)
        assertTrue(usd.payableShares.isEmpty())

        // Полная история совпадает с текущими остатками DebtSummary этой валюты.
        val rubDebts = listOf(f.d1, f.d2, f.d3, f.dZero, f.dMissingParty)
        assertEquals(
            rubDebts.filter { it.balanceMinor > 0L }.sumOf { it.balanceMinor },
            rub.receivableMinor,
        )
        assertEquals(
            rubDebts.filter { it.balanceMinor < 0L }.sumOf { -it.balanceMinor },
            rub.payableMinor,
        )

        // Движение без метаданных долга и движение с валютой, отличной от валюты
        // долга, не попадают ни в одну валюту.
        val noisy = f.events + listOf(
            event(EventType.DEBT_OPENING, millis(2026, 12, 10), DebtMovementSummary(uuid(999), 5000, "RUB")),
            event(EventType.DEBT_REPAYMENT, millis(2026, 12, 11), movement(f.d1, 777, currency = "USD")),
            event(EventType.DEBT_REPAYMENT, millis(2026, 12, 12), movement(f.d4, -1, currency = "RUB")),
        )
        assertEquals(rub, buildDebtAnalyticsSnapshot(noisy, f.debts, f.parties, "RUB"))
        assertEquals(usd, buildDebtAnalyticsSnapshot(noisy, f.debts, f.parties, "USD"))
    }

    @Test
    fun `snapshot as of excludes later events and historical closed debts still count`() {
        val f = SnapshotFixture()

        val atDec5 = buildDebtAnalyticsSnapshot(
            f.events,
            f.debts,
            f.parties,
            "RUB",
            asOfExclusiveMillis = millis(2026, 12, 5),
        )
        assertEquals(2050L, atDec5.receivableMinor)
        assertEquals(400L, atDec5.payableMinor)
        assertEquals(1650L, atDec5.netMinor)
        assertEquals(4, atDec5.receivableDebtCount)
        assertEquals(1, atDec5.payableDebtCount)
        assertEquals(
            listOf(
                DebtCounterpartyShare(f.anna.id, "Анна", "PERSON", 2000L, 3),
                DebtCounterpartyShare(f.missingParty, null, null, 50L, 1),
            ),
            atDec5.receivableShares,
        )
        // d1 уже закрыт в текущих данных, но на прошлую дату его остаток реален.
        assertTrue(f.d1.closed)
        assertTrue(atDec5.receivableShares.any { it.partyId == f.anna.id && it.debtCount == 3 })

        val atDec6 = buildDebtAnalyticsSnapshot(
            f.events,
            f.debts,
            f.parties,
            "RUB",
            asOfExclusiveMillis = millis(2026, 12, 6),
        )
        assertEquals(1750L, atDec6.receivableMinor)
        assertEquals(400L, atDec6.payableMinor)
        assertEquals(
            listOf(
                DebtCounterpartyShare(f.anna.id, "Анна", "PERSON", 1700L, 3),
                DebtCounterpartyShare(f.missingParty, null, null, 50L, 1),
            ),
            atDec6.receivableShares,
        )

        val atDec7 = buildDebtAnalyticsSnapshot(
            f.events,
            f.debts,
            f.parties,
            "RUB",
            asOfExclusiveMillis = millis(2026, 12, 7),
        )
        assertEquals(1250L, atDec7.receivableMinor)
        assertEquals(500L, atDec7.payableMinor)
        assertEquals(2, atDec7.payableDebtCount)
        assertEquals(3, atDec7.receivableDebtCount)
        assertEquals(
            listOf(
                DebtCounterpartyShare(f.anna.id, "Анна", "PERSON", 1200L, 2),
                DebtCounterpartyShare(f.missingParty, null, null, 50L, 1),
            ),
            atDec7.receivableShares,
        )
        // Переплата развернула знак d2: он стал долгом Анны, а не receivable.
        assertEquals(
            listOf(
                DebtCounterpartyShare(f.boris.id, "Борис", "PERSON", 400L, 1),
                DebtCounterpartyShare(f.anna.id, "Анна", "PERSON", 100L, 1),
            ),
            atDec7.payableShares,
        )

        val atDec8 = buildDebtAnalyticsSnapshot(
            f.events,
            f.debts,
            f.parties,
            "RUB",
            asOfExclusiveMillis = millis(2026, 12, 8),
        )
        assertEquals(1150L, atDec8.receivableMinor)
        assertEquals(400L, atDec8.payableMinor)
        val atDec9 = buildDebtAnalyticsSnapshot(
            f.events,
            f.debts,
            f.parties,
            "RUB",
            asOfExclusiveMillis = millis(2026, 12, 9),
        )
        assertEquals(650L, atDec9.receivableMinor)
        assertEquals(400L, atDec9.payableMinor)

        val current = buildDebtAnalyticsSnapshot(f.events, f.debts, f.parties, "RUB")
        val max = buildDebtAnalyticsSnapshot(f.events, f.debts, f.parties, "RUB", Long.MAX_VALUE)
        assertEquals(current.copy(asOfExclusiveMillis = Long.MAX_VALUE), max)

        val beforeAll = buildDebtAnalyticsSnapshot(
            f.events,
            f.debts,
            f.parties,
            "RUB",
            asOfExclusiveMillis = millis(2026, 11, 30),
        )
        assertEquals(0L, beforeAll.receivableMinor)
        assertEquals(0L, beforeAll.payableMinor)
        assertEquals(0, beforeAll.receivableDebtCount)
        assertEquals(0, beforeAll.payableDebtCount)
        assertTrue(beforeAll.receivableShares.isEmpty())
        assertTrue(beforeAll.payableShares.isEmpty())
    }

    @Test
    fun `snapshot distribution aggregates per party counts nonzero debts and sorts`() {
        val anna = party("Анна", id = uuid(1))
        val boris = party("Борис", id = uuid(2))
        val viktor = party("Виктор", id = uuid(3))
        val tieLow = party("Иван", id = uuid(4))
        val tieHigh = party("Иван", id = uuid(5))
        val a1 = debt(anna.id, id = uuid(10))
        val a2 = debt(anna.id, id = uuid(11))
        val b1 = debt(boris.id, id = uuid(12))
        val b2 = debt(boris.id, id = uuid(13))
        val v1 = debt(viktor.id, id = uuid(14))
        val zero = debt(anna.id, id = uuid(15))
        val pAnna = debt(anna.id, id = uuid(16))
        val pBoris = debt(boris.id, id = uuid(17))
        val pTieLow = debt(tieLow.id, id = uuid(18))
        val pTieHigh = debt(tieHigh.id, id = uuid(19))
        val debts = listOf(
            a1, a2, b1, b2, v1, zero, pAnna, pBoris, pTieLow, pTieHigh,
        )
        val events = listOf(
            event(
                EventType.DEBT_OPENING,
                millis(2026, 1, 1),
                movement(a1, 100),
                movement(a2, 50),
                movement(b1, 200),
                movement(b2, 10),
                movement(v1, 77),
            ),
            event(EventType.DEBT_REPAYMENT, millis(2026, 1, 2), movement(b2, -10)),
            event(EventType.DEBT_REPAYMENT, millis(2026, 1, 3), movement(a1, -60)),
            event(EventType.DEBT_OPENING, millis(2026, 1, 1), movement(zero, 300)),
            event(EventType.DEBT_REPAYMENT, millis(2026, 1, 4), movement(zero, -300)),
            event(
                EventType.DEBT_BORROW,
                millis(2026, 1, 1),
                movement(pAnna, -30),
                movement(pBoris, -150),
                movement(pTieLow, -80),
                movement(pTieHigh, -80),
            ),
        )
        val parties = listOf(tieHigh, tieLow, viktor, boris, anna)

        val snapshot = buildDebtAnalyticsSnapshot(events, debts, parties, "RUB")

        assertEquals(367L, snapshot.receivableMinor)
        assertEquals(340L, snapshot.payableMinor)
        assertEquals(4, snapshot.receivableDebtCount)
        assertEquals(4, snapshot.payableDebtCount)
        assertEquals(
            listOf(
                DebtCounterpartyShare(boris.id, "Борис", "PERSON", 200L, 1),
                DebtCounterpartyShare(anna.id, "Анна", "PERSON", 90L, 2),
                DebtCounterpartyShare(viktor.id, "Виктор", "PERSON", 77L, 1),
            ),
            snapshot.receivableShares,
        )
        assertEquals(
            listOf(
                DebtCounterpartyShare(boris.id, "Борис", "PERSON", 150L, 1),
                DebtCounterpartyShare(tieLow.id, "Иван", "PERSON", 80L, 1),
                DebtCounterpartyShare(tieHigh.id, "Иван", "PERSON", 80L, 1),
                DebtCounterpartyShare(anna.id, "Анна", "PERSON", 30L, 1),
            ),
            snapshot.payableShares,
        )
        assertEquals(90L, snapshot.receivableShares.first { it.partyId == anna.id }.amountMinor)
        assertEquals(2, snapshot.receivableShares.first { it.partyId == anna.id }.debtCount)
        assertEquals(1, snapshot.receivableShares.first { it.partyId == boris.id }.debtCount)
    }

    @Test
    fun `dynamics daily points at bucket ends include earlier events and exclude events at the boundary`() {
        val anna = party("Анна", id = uuid(1))
        val d1 = debt(anna.id, id = uuid(10))
        val d2 = debt(anna.id, id = uuid(11))
        val d3 = debt(anna.id, id = uuid(12))
        val d4 = debt(anna.id, id = uuid(13))
        val d5 = debt(anna.id, id = uuid(14))
        val usd = debt(anna.id, currency = "USD", id = uuid(15))
        val debts = listOf(d1, d2, d3, d4, d5, usd)
        val events = listOf(
            event(EventType.DEBT_OPENING, millis(2025, 11, 20), movement(d3, 200)),
            event(EventType.DEBT_OPENING, millis(2026, 12, 1, hour = 10), movement(d1, 1000)),
            event(EventType.DEBT_REPAYMENT, millis(2026, 12, 3), movement(d1, -400)),
            event(EventType.DEBT_OPENING, millis(2026, 12, 4, hour = 12), movement(d2, -300)),
            event(EventType.DEBT_OPENING, millis(2026, 12, 10), movement(d4, 700)),
            event(EventType.DEBT_OPENING, millis(2026, 12, 2), movement(usd, 5000)),
            event(EventType.DEBT_OPENING, millis(2026, 12, 5), movement(d5, 0)),
        )

        val series = buildDebtDynamics(
            events,
            debts,
            "RUB",
            millis(2026, 12, 1),
            millis(2026, 12, 5),
            utc,
        )

        assertEquals(4, series.points.size)
        assertEquals(
            listOf(
                millis(2026, 12, 2),
                millis(2026, 12, 3),
                millis(2026, 12, 4),
                millis(2026, 12, 5),
            ),
            series.points.map { it.atMillis },
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 2),
                LocalDate.of(2026, 12, 3),
                LocalDate.of(2026, 12, 4),
                LocalDate.of(2026, 12, 5),
            ),
            series.points.map { it.date },
        )
        // d3 открыт до начала и входит в базовый остаток; d1 открыт 1 декабря в 10:00.
        assertEquals(listOf(1200L, 1200L, 800L, 800L), series.points.map { it.receivableMinor })
        // Событие ровно в полночь 3 декабря не входит в точку 3 декабря, но входит в 4 декабря.
        assertEquals(listOf(0L, 0L, 0L, 300L), series.points.map { it.payableMinor })
        assertEquals(listOf(1200L, 1200L, 800L, 500L), series.points.map { it.netMinor })
        assertTrue(series.hasData)
    }

    @Test
    fun `dynamics empty periods and all zero points have no data`() {
        val anna = party("Анна", id = uuid(1))
        val d = debt(anna.id, id = uuid(10))
        val usd = debt(anna.id, "USD", id = uuid(11))
        val debts = listOf(d, usd)
        val start = millis(2026, 12, 1)
        val end = millis(2026, 12, 3)

        val reversed = buildDebtDynamics(emptyList(), debts, "RUB", end, start, utc)
        assertTrue(reversed.points.isEmpty())
        assertFalse(reversed.hasData)
        val same = buildDebtDynamics(emptyList(), debts, "RUB", start, start, utc)
        assertTrue(same.points.isEmpty())
        assertFalse(same.hasData)

        val noEvents = buildDebtDynamics(emptyList(), debts, "RUB", start, end, utc)
        assertEquals(listOf(millis(2026, 12, 2), millis(2026, 12, 3)), noEvents.points.map { it.atMillis })
        assertTrue(noEvents.points.all { it.receivableMinor == 0L && it.payableMinor == 0L })
        assertFalse(noEvents.hasData)

        val zeroed = listOf(
            event(EventType.DEBT_OPENING, millis(2026, 11, 20), movement(d, 100)),
            event(EventType.DEBT_REPAYMENT, millis(2026, 11, 21), movement(d, -100)),
        )
        val zeroSeries = buildDebtDynamics(zeroed, debts, "RUB", start, end, utc)
        assertTrue(zeroSeries.points.all { it.receivableMinor == 0L && it.payableMinor == 0L })
        assertFalse(zeroSeries.hasData)

        val usdOnly = listOf(event(EventType.DEBT_OPENING, millis(2026, 12, 1), movement(usd, 500)))
        val rubSeries = buildDebtDynamics(usdOnly, debts, "RUB", start, end, utc)
        assertTrue(rubSeries.points.all { it.receivableMinor == 0L && it.payableMinor == 0L })
        assertFalse(rubSeries.hasData)
        val usdSeries = buildDebtDynamics(usdOnly, debts, "USD", start, end, utc)
        assertTrue(usdSeries.hasData)
        assertEquals(500L, usdSeries.points.last().receivableMinor)
        assertEquals(0L, usdSeries.points.last().payableMinor)
    }

    @Test
    fun `dynamics weekly and monthly buckets stay bounded and end exactly at period end`() {
        val anna = party("Анна", id = uuid(1))
        val d = debt(anna.id, id = uuid(10))

        val weeklyStart = LocalDate.of(2026, 1, 5) // понедельник
        val weeklyEnd = LocalDate.of(2026, 4, 15)
        val weekly = buildDebtDynamics(
            listOf(event(EventType.DEBT_OPENING, millis(2026, 1, 1), movement(d, 100))),
            listOf(d),
            "RUB",
            weeklyStart.atStartOfDay(utc).toInstant().toEpochMilli(),
            weeklyEnd.atStartOfDay(utc).toInstant().toEpochMilli(),
            utc,
        )
        assertEquals(15, weekly.points.size)
        assertTrue(weekly.points.size <= 62)
        assertEquals(millis(2026, 1, 12), weekly.points.first().atMillis)
        assertEquals(LocalDate.of(2026, 1, 12), weekly.points.first().date)
        assertTrue(
            weekly.points.dropLast(1).all {
                Instant.ofEpochMilli(it.atMillis).atZone(utc).dayOfWeek == DayOfWeek.MONDAY
            },
        )
        for (index in 1 until weekly.points.lastIndex) {
            assertEquals(
                7L,
                (weekly.points[index].atMillis - weekly.points[index - 1].atMillis) / (24L * 60 * 60 * 1000),
            )
        }
        assertEquals(weeklyEnd.atStartOfDay(utc).toInstant().toEpochMilli(), weekly.points.last().atMillis)
        assertEquals(weeklyEnd, weekly.points.last().date)
        assertTrue(weekly.points.all { it.receivableMinor == 100L })

        val monthlyStart = LocalDate.of(2024, 1, 15)
        val monthlyEnd = LocalDate.of(2025, 4, 1)
        val monthly = buildDebtDynamics(
            listOf(event(EventType.DEBT_OPENING, millis(2024, 1, 10), movement(d, 100))),
            listOf(d),
            "RUB",
            monthlyStart.atStartOfDay(utc).toInstant().toEpochMilli(),
            monthlyEnd.atStartOfDay(utc).toInstant().toEpochMilli(),
            utc,
        )
        assertEquals(15, monthly.points.size)
        assertEquals(LocalDate.of(2024, 2, 1), monthly.points.first().date)
        assertEquals(LocalDate.of(2025, 4, 1), monthly.points.last().date)
        assertTrue(monthly.points.all { it.date.dayOfMonth == 1 })
        assertTrue(monthly.points.all { it.receivableMinor == 100L })

        val longStart = LocalDate.of(2020, 1, 1)
        val longEnd = LocalDate.of(2030, 1, 1)
        val long = buildDebtDynamics(
            emptyList(),
            listOf(d),
            "RUB",
            longStart.atStartOfDay(utc).toInstant().toEpochMilli(),
            longEnd.atStartOfDay(utc).toInstant().toEpochMilli(),
            utc,
        )
        assertEquals(60, long.points.size)
        assertTrue(long.points.size <= 62)
        assertEquals(
            longStart.plusMonths(2).atStartOfDay(utc).toInstant().toEpochMilli(),
            long.points.first().atMillis,
        )
        assertEquals(longEnd, long.points.last().date)
        assertFalse(long.hasData)
    }

    @Test
    fun `analytics period bounds wrap calendar periods and all starts at earliest event`() {
        val anchor = LocalDate.of(2026, 3, 15).toEpochDay()

        val month = debtAnalyticsPeriodBounds(HistoryPeriod.MONTH, anchor, utc, nowMillis = millis(2026, 3, 20))
        assertEquals(millis(2026, 3, 1), month.startMillis)
        assertEquals(millis(2026, 4, 1), month.endMillisExclusive)
        val week = debtAnalyticsPeriodBounds(HistoryPeriod.WEEK, anchor, utc)
        assertEquals(millis(2026, 3, 9), week.startMillis)
        assertEquals(millis(2026, 3, 16), week.endMillisExclusive)
        val day = debtAnalyticsPeriodBounds(HistoryPeriod.DAY, anchor, utc)
        assertEquals(millis(2026, 3, 15), day.startMillis)
        assertEquals(millis(2026, 3, 16), day.endMillisExclusive)
        val quarter = debtAnalyticsPeriodBounds(HistoryPeriod.QUARTER, anchor, utc)
        assertEquals(millis(2026, 1, 1), quarter.startMillis)
        assertEquals(millis(2026, 4, 1), quarter.endMillisExclusive)
        val halfYear = debtAnalyticsPeriodBounds(HistoryPeriod.HALF_YEAR, anchor, utc)
        assertEquals(millis(2026, 1, 1), halfYear.startMillis)
        assertEquals(millis(2026, 7, 1), halfYear.endMillisExclusive)
        val year = debtAnalyticsPeriodBounds(HistoryPeriod.YEAR, anchor, utc)
        assertEquals(millis(2026, 1, 1), year.startMillis)
        assertEquals(millis(2027, 1, 1), year.endMillisExclusive)

        val now = millis(2026, 3, 20, hour = 12)
        val earliest = millis(2025, 11, 20, hour = 10)
        val all = debtAnalyticsPeriodBounds(
            HistoryPeriod.ALL,
            anchor,
            utc,
            nowMillis = now,
            earliestEventMillis = earliest,
        )
        assertEquals(millis(2025, 11, 20), all.startMillis)
        assertEquals(now, all.endMillisExclusive)
        val noEvents = debtAnalyticsPeriodBounds(
            HistoryPeriod.ALL,
            anchor,
            utc,
            nowMillis = now,
            earliestEventMillis = null,
        )
        assertEquals(millis(2026, 3, 20), noEvents.startMillis)
        assertEquals(now, noEvents.endMillisExclusive)
    }

    @Test
    fun `all period is never inverted by future dated debt events`() {
        val now = millis(2026, 3, 20, hour = 12)
        val future = millis(2026, 4, 2, hour = 10)
        val all = debtAnalyticsPeriodBounds(
            HistoryPeriod.ALL,
            LocalDate.of(2026, 3, 20).toEpochDay(),
            utc,
            nowMillis = now,
            earliestEventMillis = future,
            latestEventMillis = future,
        )
        assertEquals(millis(2026, 3, 20), all.startMillis)
        assertEquals(future + 1L, all.endMillisExclusive)
        assertTrue(all.endMillisExclusive > all.startMillis)

        // Даже если вызывающий не передал latest, будущее событие не теряется.
        val fallback = debtAnalyticsPeriodBounds(
            HistoryPeriod.ALL,
            LocalDate.of(2026, 3, 20).toEpochDay(),
            utc,
            nowMillis = now,
            earliestEventMillis = future,
        )
        assertEquals(future + 1L, fallback.endMillisExclusive)
    }

    @Test
    fun `analytics anchor shift moves calendar units and keeps all unchanged`() {
        val jan31 = LocalDate.of(2026, 1, 31).toEpochDay()
        assertEquals(LocalDate.of(2026, 2, 28).toEpochDay(), shiftDebtAnalyticsAnchor(HistoryPeriod.MONTH, jan31, 1))
        assertEquals(LocalDate.of(2025, 12, 31).toEpochDay(), shiftDebtAnalyticsAnchor(HistoryPeriod.MONTH, jan31, -1))
        assertEquals(LocalDate.of(2026, 4, 30).toEpochDay(), shiftDebtAnalyticsAnchor(HistoryPeriod.QUARTER, jan31, 1))
        assertEquals(LocalDate.of(2026, 7, 31).toEpochDay(), shiftDebtAnalyticsAnchor(HistoryPeriod.HALF_YEAR, jan31, 1))
        assertEquals(LocalDate.of(2027, 1, 31).toEpochDay(), shiftDebtAnalyticsAnchor(HistoryPeriod.YEAR, jan31, 1))
        assertEquals(LocalDate.of(2026, 2, 2).toEpochDay(), shiftDebtAnalyticsAnchor(HistoryPeriod.DAY, jan31, 2))
        assertEquals(LocalDate.of(2026, 2, 7).toEpochDay(), shiftDebtAnalyticsAnchor(HistoryPeriod.WEEK, jan31, 1))
        assertEquals(jan31, shiftDebtAnalyticsAnchor(HistoryPeriod.ALL, jan31, 5))
    }
}
