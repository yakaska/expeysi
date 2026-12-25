package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.core.ledger.DebtSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class DebtDashboardModelTest {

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

    private fun millis(day: Int, month: Int = 12): Long =
        LocalDate.of(2026, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun debt(
        partyId: UUID,
        side: DebtSide = DebtSide.RECEIVABLE,
        balanceMinor: Long = if (side == DebtSide.RECEIVABLE) 100_0000L else -100_0000L,
        currency: String = "RUB",
        openedDay: Int? = 12,
        closed: Boolean = false,
        overdue: Boolean = false,
        title: String = "",
        note: String = "",
        dueEpochDay: Long? = null,
        id: UUID = UUID.randomUUID(),
        currentSide: DebtSide? = if (closed) null else side,
    ) = DebtSummary(
        id = id,
        partyId = partyId,
        currency = currency,
        originalSide = side,
        title = title,
        dueDate = dueEpochDay,
        note = note,
        balanceMinor = if (closed) 0L else balanceMinor,
        partial = false,
        overdue = overdue,
        closed = closed,
        currentSide = currentSide,
        openingDate = openedDay?.let { millis(it) },
    )

    @Test
    fun `summary uses remaining balances per currency and zero safe ratios`() {
        val anna = party("Анна")
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L),
            debt(anna.id, DebtSide.RECEIVABLE, 30_0000L, openedDay = 4),
            debt(anna.id, DebtSide.PAYABLE, -40_0000L, openedDay = 7),
            debt(anna.id, DebtSide.RECEIVABLE, 999_0000L, currency = "USD"),
        )

        val model = buildDebtDashboard(debts, listOf(anna), "RUB", zone = utc)

        assertEquals(listOf("RUB", "USD"), model.balances.map { it.currency })
        val rub = model.balances.first()
        assertEquals(130_0000L, rub.receivableMinor)
        assertEquals(40_0000L, rub.payableMinor)
        assertEquals(90_0000L, rub.netMinor)
        assertEquals(170_0000L, rub.grossMinor)
        assertEquals(130f / 170f, rub.receivableRatio, 0.00001f)
        assertEquals(40f / 170f, rub.payableRatio, 0.00001f)
        assertEquals(1f, rub.receivableRatio + rub.payableRatio, 0.00001f)
        val usd = model.balances[1]
        assertEquals(999_0000L, usd.receivableMinor)
        assertEquals(0L, usd.payableMinor)
        assertEquals(1f, usd.receivableRatio)
        assertEquals(0f, usd.payableRatio)
        assertTrue(model.hasActiveDebts)
        assertEquals("RUB", model.primaryCurrency)
        assertEquals(listOf("RUB", "USD"), model.availableCurrencies)
        assertTrue(model.hasVisibleDebts)
        assertFalse(model.isFilteredEmpty)

        val zero = DebtCurrencyBalance("RUB", 0L, 0L)
        assertEquals(0L, zero.netMinor)
        assertEquals(0f, zero.receivableRatio)
        assertEquals(0f, zero.payableRatio)
        assertFalse(zero.hasReceivable)
        assertFalse(zero.hasPayable)
    }

    @Test
    fun `zero net with active mutual obligations is not empty`() {
        val anna = party("Анна")
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, openedDay = 3),
            debt(anna.id, DebtSide.PAYABLE, -100_0000L, openedDay = 5),
        )

        val model = buildDebtDashboard(debts, listOf(anna), "RUB", zone = utc)

        val balance = model.balances.single()
        assertEquals(0L, balance.netMinor)
        assertEquals(100_0000L, balance.receivableMinor)
        assertEquals(100_0000L, balance.payableMinor)
        assertTrue(model.hasActiveDebts)
        val section = model.groups.single().currencySections.single()
        assertEquals(0L, section.netMinor)
        assertTrue(section.mutual)
        assertEquals(2, section.debtCount)
        assertEquals(DebtActionAvailability(true, true, true), model.actions)
        assertTrue(model.offsetOptions.isNotEmpty())
    }

    @Test
    fun `currencies are kept separate and primary follows preferred then code`() {
        val anna = party("Анна")
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, "RUB"),
            debt(anna.id, DebtSide.PAYABLE, -40_0000L, "RUB"),
            debt(anna.id, DebtSide.RECEIVABLE, 70_0000L, "USD"),
            debt(anna.id, DebtSide.PAYABLE, -900_0000L, "EUR"),
        )

        val rubFirst = buildDebtDashboard(debts, listOf(anna), "RUB", zone = utc)
        assertEquals("RUB", rubFirst.primaryCurrency)
        assertEquals(listOf("RUB", "EUR", "USD"), rubFirst.availableCurrencies)
        assertEquals(listOf("RUB", "EUR", "USD"), rubFirst.balances.map { it.currency })
        assertEquals(listOf(60_0000L, -900_0000L, 70_0000L), rubFirst.balances.map { it.netMinor })
        assertEquals(listOf("RUB", "EUR", "USD"), rubFirst.groups.single().currencySections.map { it.currency })
        val rubSections = rubFirst.groups.single().currencySections
        assertTrue(rubSections.first().mutual)
        assertTrue(rubSections.drop(1).none { it.mutual })

        val usdFirst = buildDebtDashboard(debts, listOf(anna), "USD", zone = utc)
        assertEquals("USD", usdFirst.primaryCurrency)
        assertEquals(listOf("USD", "EUR", "RUB"), usdFirst.availableCurrencies)
        assertEquals(listOf("USD", "EUR", "RUB"), usdFirst.balances.map { it.currency })
        assertEquals(listOf("USD", "EUR", "RUB"), usdFirst.groups.single().currencySections.map { it.currency })

        val unknown = buildDebtDashboard(debts, listOf(anna), "JPY", zone = utc)
        assertEquals("EUR", unknown.primaryCurrency)
        assertEquals(listOf("EUR", "RUB", "USD"), unknown.availableCurrencies)
        assertEquals(listOf("EUR", "RUB", "USD"), unknown.balances.map { it.currency })

        assertEquals("USD", debtPrimaryCurrency(listOf("RUB", "USD"), "USD"))
        assertEquals("RUB", debtPrimaryCurrency(listOf("USD", "RUB"), "JPY"))
        assertNull(debtPrimaryCurrency(emptyList(), "RUB"))
    }

    @Test
    fun `groups are keyed by party id and names are resolved trim blank missing`() {
        val firstId = uuid(1)
        val secondId = uuid(2)
        val blankId = uuid(3)
        val missingId = uuid(4)
        val sameNameFirst = party("  Иван  ", type = "ORGANIZATION", id = firstId)
        val sameNameSecond = party("Иван", id = secondId)
        val blank = party("   ", id = blankId)
        val debts = listOf(
            debt(firstId, DebtSide.RECEIVABLE, 100_0000L),
            debt(secondId, DebtSide.PAYABLE, -20_0000L),
            debt(blankId, DebtSide.RECEIVABLE, 30_0000L),
            debt(missingId, DebtSide.RECEIVABLE, 40_0000L),
        )

        val model = buildDebtDashboard(
            debts,
            listOf(sameNameSecond, sameNameFirst, blank),
            "RUB",
            zone = utc,
        )

        assertEquals(setOf(firstId, secondId, blankId, missingId), model.groups.map { it.partyId }.toSet())
        assertEquals(4, model.groups.size)
        val first = model.groups.single { it.partyId == firstId }
        assertEquals("Иван", first.partyName)
        assertEquals("ORGANIZATION", first.partyType)
        assertEquals("ИВ", first.initials)
        assertEquals(100_0000L, first.currencySections.single().receivableMinor)
        val second = model.groups.single { it.partyId == secondId }
        assertEquals("Иван", second.partyName)
        assertEquals("PERSON", second.partyType)
        assertEquals(20_0000L, second.currencySections.single().payableMinor)
        val blankGroup = model.groups.single { it.partyId == blankId }
        assertNull(blankGroup.partyName)
        assertEquals("?", blankGroup.initials)
        val missingGroup = model.groups.single { it.partyId == missingId }
        assertNull(missingGroup.partyName)
        assertNull(missingGroup.partyType)
        assertEquals("?", missingGroup.initials)
        assertEquals(40_0000L, missingGroup.currencySections.single().receivableMinor)
    }

    @Test
    fun `same currency obligations aggregate and keep oldest ids debts and dates`() {
        val anna = party("Анна")
        val receivableEarly = uuid(11)
        val receivableLate = uuid(12)
        val payableEarly = uuid(13)
        val payableLate = uuid(14)
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 50_0000L, openedDay = 3, id = receivableEarly),
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, openedDay = 10, id = receivableLate),
            debt(anna.id, DebtSide.PAYABLE, -20_0000L, openedDay = 7, id = payableLate),
            debt(anna.id, DebtSide.PAYABLE, -30_0000L, openedDay = 5, id = payableEarly, overdue = true),
        )

        val model = buildDebtDashboard(debts, listOf(anna), "RUB", zone = utc)

        val group = model.groups.single()
        val section = group.currencySections.single()
        assertEquals(150_0000L, section.receivableMinor)
        assertEquals(50_0000L, section.payableMinor)
        assertEquals(100_0000L, section.netMinor)
        assertEquals(4, section.debtCount)
        assertTrue(section.mutual)
        assertTrue(section.overdue)
        assertEquals(listOf(receivableEarly, receivableLate), section.receivableDebtIds)
        assertEquals(listOf(payableEarly, payableLate), section.payableDebtIds)
        assertEquals(receivableEarly, section.oldestReceivableId)
        assertEquals(payableEarly, section.oldestPayableId)
        assertEquals(LocalDate.of(2026, 12, 3), section.oldestDate)
        assertEquals(
            listOf(receivableEarly, payableEarly, payableLate, receivableLate),
            section.debts.map { it.id },
        )
        assertTrue(section.debts.all { it.isActiveDebt() })
        assertTrue(group.hasMutualCurrency)
        assertEquals(4, group.debtCount)
    }

    @Test
    fun `direction filter hides the opposite side before aggregation but summary stays global`() {
        val anna = party("Анна")
        val receivableId = uuid(21)
        val payableId = uuid(22)
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, openedDay = 3, id = receivableId),
            debt(anna.id, DebtSide.PAYABLE, -40_0000L, openedDay = 5, id = payableId),
        )
        val all = buildDebtDashboard(debts, listOf(anna), "RUB", zone = utc)

        val onlyReceivable = buildDebtDashboard(
            debts,
            listOf(anna),
            "RUB",
            DebtListFilter(direction = DebtDirectionFilter.RECEIVABLE),
            utc,
        )
        val receivableSection = onlyReceivable.groups.single().currencySections.single()
        assertEquals(100_0000L, receivableSection.receivableMinor)
        assertEquals(0L, receivableSection.payableMinor)
        assertFalse(receivableSection.mutual)
        assertEquals(listOf(receivableId), receivableSection.receivableDebtIds)
        assertTrue(receivableSection.payableDebtIds.isEmpty())
        assertNull(receivableSection.oldestPayableId)
        assertEquals(1, onlyReceivable.visibleDebtCount)
        assertTrue(onlyReceivable.isFiltered)
        assertEquals(all.balances, onlyReceivable.balances)
        assertEquals(all.availableCurrencies, onlyReceivable.availableCurrencies)
        assertEquals(all.offsetOptions, onlyReceivable.offsetOptions)
        assertEquals(all.actions, onlyReceivable.actions)
        assertEquals(all.hasActiveDebts, onlyReceivable.hasActiveDebts)

        val onlyPayable = buildDebtDashboard(
            debts,
            listOf(anna),
            "RUB",
            DebtListFilter(direction = DebtDirectionFilter.PAYABLE),
            utc,
        )
        val payableSection = onlyPayable.groups.single().currencySections.single()
        assertEquals(0L, payableSection.receivableMinor)
        assertEquals(40_0000L, payableSection.payableMinor)
        assertFalse(payableSection.mutual)
        assertNull(payableSection.oldestReceivableId)
        assertEquals(payableId, payableSection.oldestPayableId)
        assertEquals(listOf(payableId), payableSection.payableDebtIds)
        assertEquals(all.balances, onlyPayable.balances)
    }

    @Test
    fun `mutualOnly keeps only sections with both sides among already filtered debts`() {
        val anna = party("Анна")
        val boris = party("Борис")
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, openedDay = 12, overdue = true, title = "Долг"),
            debt(anna.id, DebtSide.PAYABLE, -40_0000L, openedDay = 13),
            debt(anna.id, DebtSide.RECEIVABLE, 10_0000L, currency = "USD"),
            debt(anna.id, DebtSide.PAYABLE, -7_0000L, currency = "USD", overdue = true),
            debt(boris.id, DebtSide.RECEIVABLE, 50_0000L),
            debt(boris.id, DebtSide.PAYABLE, -30_0000L, currency = "USD"),
        )
        val parties = listOf(anna, boris)

        val mutual = buildDebtDashboard(debts, parties, "RUB", DebtListFilter(mutualOnly = true), utc)
        assertEquals(listOf(anna.id), mutual.groups.map { it.partyId })
        assertEquals(listOf("RUB", "USD"), mutual.groups.single().currencySections.map { it.currency })
        assertTrue(mutual.groups.single().currencySections.all { it.mutual })
        // Глобальные итоги не сузились фильтром.
        assertEquals(setOf("RUB", "USD"), mutual.balances.map { it.currency }.toSet())
        assertEquals(4, mutual.visibleDebtCount)

        val receivableMutual = buildDebtDashboard(
            debts,
            parties,
            "RUB",
            DebtListFilter(direction = DebtDirectionFilter.RECEIVABLE, mutualOnly = true),
            utc,
        )
        assertTrue(receivableMutual.groups.isEmpty())
        assertFalse(receivableMutual.hasVisibleDebts)
        assertTrue(receivableMutual.isFilteredEmpty)
        assertTrue(receivableMutual.hasActiveDebts)
        assertTrue(receivableMutual.balances.isNotEmpty())

        val rubMutual = buildDebtDashboard(
            debts,
            parties,
            "RUB",
            DebtListFilter(currency = "RUB", mutualOnly = true),
            utc,
        )
        assertEquals(listOf(anna.id), rubMutual.groups.map { it.partyId })
        assertEquals(listOf("RUB"), rubMutual.groups.single().currencySections.map { it.currency })

        val overdueUsdMutual = buildDebtDashboard(
            debts,
            parties,
            "RUB",
            DebtListFilter(currency = "USD", overdueOnly = true, mutualOnly = true),
            utc,
        )
        assertTrue(overdueUsdMutual.groups.isEmpty())

        val overdueOnly = buildDebtDashboard(debts, parties, "RUB", DebtListFilter(overdueOnly = true), utc)
        val overdueGroup = overdueOnly.groups.single()
        assertEquals(anna.id, overdueGroup.partyId)
        assertTrue(overdueGroup.currencySections.none { it.mutual })
        assertTrue(overdueGroup.currencySections.all { section -> section.debts.all { it.overdue } })
        assertEquals(2, overdueOnly.visibleDebtCount)
    }

    @Test
    fun `query matches party name all its debts or only matching title and note`() {
        val anna = party("Иван Петров")
        val boris = party("Борис")
        val rent = uuid(31)
        val taxi = uuid(32)
        val other = uuid(33)
        val office = uuid(34)
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, openedDay = 3, id = rent, title = "Аренда квартиры"),
            debt(anna.id, DebtSide.PAYABLE, -20_0000L, openedDay = 4, id = taxi, title = "Такси"),
            debt(anna.id, DebtSide.RECEIVABLE, 50_0000L, openedDay = 5, id = other, title = "Прочее", note = "вернуть до пятницы"),
            debt(boris.id, DebtSide.RECEIVABLE, 70_0000L, title = "Аренда офиса", id = office),
        )
        val parties = listOf(anna, boris)

        fun query(text: String, direction: DebtDirectionFilter = DebtDirectionFilter.ALL) = buildDebtDashboard(
            debts,
            parties,
            "RUB",
            DebtListFilter(query = text, direction = direction),
            utc,
        )

        val byName = query("  иВаН  ")
        val annaGroup = byName.groups.single()
        assertEquals(anna.id, annaGroup.partyId)
        assertEquals(3, annaGroup.currencySections.single().debtCount)
        assertEquals(150_0000L, annaGroup.currencySections.single().receivableMinor)
        assertEquals(20_0000L, annaGroup.currencySections.single().payableMinor)

        val byTitle = query("АРЕНДА")
        assertEquals(setOf(anna.id, boris.id), byTitle.groups.map { it.partyId }.toSet())
        val annaTitleSection = byTitle.groups.single { it.partyId == anna.id }.currencySections.single()
        assertEquals(listOf(rent), annaTitleSection.debts.map { it.id })
        assertEquals(100_0000L, annaTitleSection.receivableMinor)
        assertEquals(0L, annaTitleSection.payableMinor)
        val borisTitleSection = byTitle.groups.single { it.partyId == boris.id }.currencySections.single()
        assertEquals(listOf(office), borisTitleSection.debts.map { it.id })

        val byNote = query("  ПЯТНИЦЫ ")
        val noteSection = byNote.groups.single().currencySections.single()
        assertEquals(listOf(other), noteSection.debts.map { it.id })
        assertEquals(50_0000L, noteSection.receivableMinor)
        assertEquals(0L, noteSection.payableMinor)

        val noMatch = query("нет такого")
        assertTrue(noMatch.groups.isEmpty())
        assertFalse(noMatch.hasVisibleDebts)
        assertTrue(noMatch.isFilteredEmpty)
        assertTrue(noMatch.hasActiveDebts)

        val wrongDirection = query("такси", DebtDirectionFilter.RECEIVABLE)
        assertTrue(wrongDirection.groups.isEmpty())

        val whitespace = query("   ")
        assertEquals(2, whitespace.groups.size)
        assertEquals(4, whitespace.visibleDebtCount)
        assertFalse(whitespace.isFiltered)
    }

    @Test
    fun `currency counterparty overdue filters and empty data`() {
        val anna = party("Анна")
        val sameName = party("Анна")
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, currency = "RUB", openedDay = 3),
            debt(anna.id, DebtSide.RECEIVABLE, 50_0000L, currency = "USD", overdue = true, openedDay = 4),
            debt(anna.id, DebtSide.PAYABLE, -10_0000L, currency = "RUB", overdue = true, openedDay = 5),
            debt(sameName.id, DebtSide.RECEIVABLE, 40_0000L, currency = "RUB", openedDay = 6),
            debt(anna.id, DebtSide.RECEIVABLE, 300_0000L, currency = "EUR", closed = true, openedDay = 2),
            debt(anna.id, DebtSide.RECEIVABLE, 0L, currency = "GBP", openedDay = 7),
            debt(anna.id, DebtSide.RECEIVABLE, 60_0000L, currency = "JPY", openedDay = 8, currentSide = null),
        )
        val parties = listOf(anna, sameName)

        val model = buildDebtDashboard(debts, parties, "RUB", zone = utc)
        assertEquals(listOf("RUB", "USD"), model.availableCurrencies)
        assertEquals(listOf("RUB", "USD"), model.balances.map { it.currency })
        assertFalse(model.balances.any { it.currency == "EUR" || it.currency == "GBP" || it.currency == "JPY" })
        assertEquals(4, model.visibleDebtCount)
        assertEquals(setOf(anna.id, sameName.id), model.groups.map { it.partyId }.toSet())

        val usd = buildDebtDashboard(debts, parties, "RUB", DebtListFilter(currency = "USD"), utc)
        assertEquals(listOf(anna.id), usd.groups.map { it.partyId })
        assertEquals(listOf("USD"), usd.groups.single().currencySections.map { it.currency })
        assertEquals(50_0000L, usd.groups.single().currencySections.single().receivableMinor)
        assertEquals(listOf("RUB", "USD"), usd.balances.map { it.currency })

        val onlyAnna = buildDebtDashboard(debts, parties, "RUB", DebtListFilter(counterpartyId = anna.id), utc)
        assertEquals(listOf(anna.id), onlyAnna.groups.map { it.partyId })
        assertEquals(3, onlyAnna.visibleDebtCount)

        val overdue = buildDebtDashboard(debts, parties, "RUB", DebtListFilter(overdueOnly = true), utc)
        assertEquals(listOf(anna.id), overdue.groups.map { it.partyId })
        assertEquals(listOf("RUB", "USD"), overdue.groups.single().currencySections.map { it.currency })
        assertEquals(2, overdue.visibleDebtCount)
        assertTrue(overdue.groups.single().currencySections.all { it.overdue })
        assertTrue(overdue.groups.single().currencySections.all { section -> section.debts.all { it.overdue } })

        val empty = buildDebtDashboard(emptyList(), emptyList(), "RUB", zone = utc)
        assertTrue(empty.balances.isEmpty())
        assertTrue(empty.groups.isEmpty())
        assertTrue(empty.availableCurrencies.isEmpty())
        assertNull(empty.primaryCurrency)
        assertFalse(empty.hasActiveDebts)
        assertFalse(empty.hasVisibleDebts)
        assertFalse(empty.isFilteredEmpty)
        assertFalse(empty.isFiltered)
        assertTrue(empty.offsetOptions.isEmpty())
        assertEquals(DebtActionAvailability(false, false, false), empty.actions)
    }

    @Test
    fun `groups ordered by selected currency abs net then best currency name and id`() {
        val rubSmall = party("Яблоко", id = uuid(41))
        val rubLargeNegative = party("Виноград", id = uuid(42))
        val rubZeroNet = party("Абрикос", id = uuid(43))
        val usdOnly = party("Банан", id = uuid(44))
        val eurOnly = party("Апельсин", id = uuid(45))
        val eurAndUsd = party("Груша", id = uuid(46))
        val tieA = party("Вишня", id = uuid(47))
        val tieB = party("Вишня", id = uuid(48))
        val debts = listOf(
            debt(rubSmall.id, DebtSide.RECEIVABLE, 100_0000L),
            debt(rubLargeNegative.id, DebtSide.PAYABLE, -200_0000L),
            debt(rubZeroNet.id, DebtSide.RECEIVABLE, 80_0000L),
            debt(rubZeroNet.id, DebtSide.PAYABLE, -80_0000L),
            debt(usdOnly.id, DebtSide.RECEIVABLE, 999_999_0000L, currency = "USD"),
            debt(eurOnly.id, DebtSide.RECEIVABLE, 1L, currency = "EUR"),
            debt(eurAndUsd.id, DebtSide.RECEIVABLE, 50_0000L, currency = "USD"),
            debt(eurAndUsd.id, DebtSide.PAYABLE, -50_0000L, currency = "EUR"),
            debt(tieA.id, DebtSide.RECEIVABLE, 100_0000L),
            debt(tieB.id, DebtSide.RECEIVABLE, 100_0000L),
        )
        val parties = listOf(rubSmall, rubLargeNegative, rubZeroNet, usdOnly, eurOnly, eurAndUsd, tieA, tieB)

        val model = buildDebtDashboard(debts, parties, "RUB", zone = utc)

        assertEquals(
            listOf(
                rubLargeNegative.id,
                tieA.id,
                tieB.id,
                rubSmall.id,
                rubZeroNet.id,
                eurOnly.id,
                eurAndUsd.id,
                usdOnly.id,
            ),
            model.groups.map { it.partyId },
        )
        val eurAndUsdGroup = model.groups.single { it.partyId == eurAndUsd.id }
        assertEquals(listOf("EUR", "USD"), eurAndUsdGroup.currencySections.map { it.currency })

        val multi = party("Мульти", id = uuid(49))
        val multiDebts = listOf(
            debt(multi.id, DebtSide.RECEIVABLE, 10_0000L, currency = "USD"),
            debt(multi.id, DebtSide.RECEIVABLE, 10_0000L, currency = "EUR"),
            debt(multi.id, DebtSide.RECEIVABLE, 10_0000L, currency = "RUB"),
        )
        assertEquals(
            listOf("RUB", "EUR", "USD"),
            buildDebtDashboard(multiDebts, listOf(multi), "RUB", zone = utc)
                .groups.single().currencySections.map { it.currency },
        )
        assertEquals(
            listOf("USD", "EUR", "RUB"),
            buildDebtDashboard(multiDebts, listOf(multi), "USD", zone = utc)
                .groups.single().currencySections.map { it.currency },
        )
    }

    @Test
    fun `offset options exist only for same party and currency with both sides and sort deterministically`() {
        val anna = party("Анна", id = uuid(61))
        val boris = party("Борис", id = uuid(62))
        val vera = party("Вера", id = uuid(63))
        val annaRubReceivableOld = uuid(64)
        val annaRubReceivableNew = uuid(65)
        val annaRubPayableOld = uuid(66)
        val annaRubPayableNew = uuid(67)
        val annaUsdReceivable = uuid(68)
        val annaEurPayable = uuid(73)
        val borisRubReceivable = uuid(69)
        val borisRubPayable = uuid(70)
        val borisUsdReceivable = uuid(71)
        val borisUsdPayable = uuid(72)
        val veraUsdReceivable = uuid(74)
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, openedDay = 10, id = annaRubReceivableOld),
            debt(anna.id, DebtSide.RECEIVABLE, 30_0000L, openedDay = 3, id = annaRubReceivableNew),
            debt(anna.id, DebtSide.PAYABLE, -20_0000L, openedDay = 5, id = annaRubPayableOld),
            debt(anna.id, DebtSide.PAYABLE, -10_0000L, openedDay = 2, id = annaRubPayableNew),
            debt(anna.id, DebtSide.RECEIVABLE, 500_0000L, currency = "USD", id = annaUsdReceivable),
            debt(anna.id, DebtSide.PAYABLE, -90_0000L, currency = "EUR", id = annaEurPayable),
            debt(boris.id, DebtSide.RECEIVABLE, 40_0000L, id = borisRubReceivable),
            debt(boris.id, DebtSide.PAYABLE, -200_0000L, id = borisRubPayable),
            debt(boris.id, DebtSide.RECEIVABLE, 10_0000L, currency = "USD", id = borisUsdReceivable),
            debt(boris.id, DebtSide.PAYABLE, -60_0000L, currency = "USD", id = borisUsdPayable),
            debt(vera.id, DebtSide.RECEIVABLE, 1L, currency = "USD", id = veraUsdReceivable),
            debt(vera.id, DebtSide.RECEIVABLE, 0L, currency = "USD"),
            debt(vera.id, DebtSide.PAYABLE, -50_0000L, currency = "USD", closed = true),
        )
        val parties = listOf(anna, boris, vera)

        val rub = buildDebtOffsetOptions(debts, parties, preferredCurrency = "RUB")
        assertEquals(
            listOf("RUB" to boris.id, "RUB" to anna.id, "USD" to boris.id),
            rub.map { it.currency to it.partyId },
        )
        assertEquals(listOf(40_0000L, 20_0000L, 10_0000L), rub.map { it.maxOffsetMinor })
        val annaOption = rub.single { it.partyId == anna.id }
        assertEquals("Анна", annaOption.partyName)
        assertEquals("PERSON", annaOption.partyType)
        assertEquals("RUB", annaOption.currency)
        assertEquals(130_0000L, annaOption.receivableMinor)
        assertEquals(30_0000L, annaOption.payableMinor)
        // Предел одной операции — остатки выбранной пары, а не суммы всех долгов:
        // иначе ядро отклонит долю больше остатка конкретного обязательства.
        assertEquals(20_0000L, annaOption.maxOffsetMinor)
        assertEquals(100_0000L, annaOption.receivableDebtBalanceMinor)
        assertEquals(20_0000L, annaOption.payableDebtBalanceMinor)
        assertEquals(annaRubReceivableOld, annaOption.receivableDebtId)
        assertEquals(annaRubPayableOld, annaOption.payableDebtId)
        assertFalse(annaOption.allowsAmount(20_0001L))

        val usd = buildDebtOffsetOptions(debts, parties, preferredCurrency = "USD")
        assertEquals(
            listOf("USD" to boris.id, "RUB" to boris.id, "RUB" to anna.id),
            usd.map { it.currency to it.partyId },
        )

        val forAnna = buildDebtOffsetOptions(debts, parties, preferredCurrency = "RUB", partyId = anna.id)
        assertEquals(listOf(annaOption), forAnna)
        assertEquals(
            listOf("RUB", "USD"),
            buildDebtOffsetOptions(debts, parties, preferredCurrency = "RUB", partyId = boris.id)
                .map { it.currency },
        )

        // Быстрая пара не появляется из долгов разных валют или разных контрагентов,
        // хотя общие правила зачёта такие пары разрешают.
        assertTrue(canAnyOffset(debts))
        assertTrue(canPartyOffset(debts, anna.id))
        assertFalse(canPartyOffset(debts, vera.id))
        val annaRubReceivable = debts.single { it.id == annaRubReceivableOld }
        val borisUsdPayableDebt = debts.single { it.id == borisUsdPayable }
        assertTrue(canOffsetPair(annaRubReceivable, borisUsdPayableDebt))
        assertTrue(canOffsetPair(annaRubReceivable, debt(anna.id, DebtSide.PAYABLE, -100_0000L, id = uuid(75))))
    }

    @Test
    fun `action availability and wider offset rules use active debts only`() {
        val anna = party("Анна", id = uuid(81))
        val boris = party("Борис", id = uuid(82))
        val annaRubReceivable = debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, "RUB", id = uuid(83))
        val annaUsdPayable = debt(anna.id, DebtSide.PAYABLE, -50_0000L, "USD", id = uuid(84))
        val borisRubReceivable = debt(boris.id, DebtSide.RECEIVABLE, 70_0000L, "RUB", id = uuid(85))
        val borisRubPayable = debt(boris.id, DebtSide.PAYABLE, -70_0000L, "RUB", id = uuid(86))
        val closedPayable = debt(anna.id, DebtSide.PAYABLE, -40_0000L, "RUB", closed = true, id = uuid(87))
        val zeroReceivable = debt(boris.id, DebtSide.RECEIVABLE, 0L, "RUB", id = uuid(88))

        assertEquals(
            DebtActionAvailability(canReceive = true, canReturn = false, canOffset = false),
            debtActionAvailability(listOf(annaRubReceivable, closedPayable)),
        )
        assertFalse(canAnyOffset(listOf(annaRubReceivable, closedPayable)))
        assertEquals(
            DebtActionAvailability(canReceive = false, canReturn = true, canOffset = false),
            debtActionAvailability(listOf(annaUsdPayable)),
        )
        assertEquals(
            DebtActionAvailability(canReceive = true, canReturn = true, canOffset = true),
            debtActionAvailability(listOf(annaRubReceivable, annaUsdPayable, zeroReceivable)),
        )
        assertTrue(canAnyOffset(listOf(annaRubReceivable, annaUsdPayable)))
        assertFalse(canPartyOffset(listOf(annaRubReceivable, annaUsdPayable), boris.id))
        assertTrue(canPartyOffset(listOf(annaRubReceivable, annaUsdPayable), anna.id))

        assertTrue(canOffsetPair(annaRubReceivable, annaUsdPayable))
        assertTrue(canOffsetPair(annaRubReceivable, borisRubPayable))
        assertTrue(canOffsetPair(annaRubReceivable, borisRubReceivable.copy(currentSide = DebtSide.PAYABLE, balanceMinor = -70_0000L)))
        assertFalse(canOffsetPair(annaRubReceivable, annaRubReceivable))
        assertFalse(canOffsetPair(annaRubReceivable, borisRubReceivable))
        assertFalse(canOffsetPair(annaRubReceivable, annaRubReceivable.copy(id = uuid(89))))
        assertFalse(canOffsetPair(annaRubReceivable, closedPayable))
        assertFalse(canOffsetPair(annaRubReceivable, zeroReceivable))
        assertFalse(canOffsetPair(annaRubReceivable, annaRubReceivable.copy(currentSide = null)))

        // У Анны обе стороны только в разных валютах: форма зачёт разрешает,
        // а быстрой пары «та же валюта» нет.
        val crossCurrencyOnly = listOf(annaRubReceivable, annaUsdPayable)
        assertEquals(
            DebtPartyActionAvailability(canAddDebt = true, canRepay = true, canOffset = true),
            debtPartyActionAvailability(anna, crossCurrencyOnly),
        )
        assertTrue(buildDebtOffsetOptions(crossCurrencyOnly, listOf(anna), "RUB", partyId = anna.id).isEmpty())
    }

    @Test
    fun `offset preview validates amount and keeps the net`() {
        val option = DebtOffsetOption(
            partyId = uuid(91),
            partyName = "Анна",
            partyType = "PERSON",
            currency = "RUB",
            receivableMinor = 100_0000L,
            payableMinor = 40_0000L,
            receivableDebtId = uuid(92),
            payableDebtId = uuid(93),
        )
        assertEquals(40_0000L, option.maxOffsetMinor)
        assertEquals(60_0000L, option.netMinor)
        assertTrue(option.allowsAmount(1L))
        assertTrue(option.allowsAmount(40_0000L))
        assertFalse(option.allowsAmount(0L))
        assertFalse(option.allowsAmount(-1L))
        assertFalse(option.allowsAmount(40_0001L))

        val full = previewDebtOffset(option, 40_0000L)
        assertEquals(60_0000L, full.receivableAfterMinor)
        assertEquals(0L, full.payableAfterMinor)
        assertEquals(60_0000L, full.remainingNetMinor)

        val partial = previewDebtOffset(option, 15_0000L)
        assertEquals(85_0000L, partial.receivableAfterMinor)
        assertEquals(25_0000L, partial.payableAfterMinor)
        assertEquals(60_0000L, partial.remainingNetMinor)

        val minimal = previewDebtOffset(option, 1L)
        assertEquals(99_9999L, minimal.receivableAfterMinor)
        assertEquals(39_9999L, minimal.payableAfterMinor)
        assertEquals(60_0000L, minimal.remainingNetMinor)

        assertThrows(IllegalArgumentException::class.java) { previewDebtOffset(option, 0L) }
        assertThrows(IllegalArgumentException::class.java) { previewDebtOffset(option, -1L) }
        assertThrows(IllegalArgumentException::class.java) { previewDebtOffset(option, 40_0001L) }
    }

    @Test
    fun `counterparty list reports statuses balances filters and search`() {
        val anna = party("Анна", id = uuid(101), note = "друг семьи")
        val boris = party("Борис", id = uuid(102), type = "ORGANIZATION")
        val vera = party("Вера", id = uuid(103), archived = true, note = "архив")
        val greg = party("Григорий", id = uuid(104), note = "коллега")
        val olga = party("Ольга", id = uuid(105))
        val lena = party("Лена", id = uuid(106))
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, openedDay = 3),
            debt(anna.id, DebtSide.PAYABLE, -100_0000L, openedDay = 5),
            debt(boris.id, DebtSide.RECEIVABLE, 20_0000L, currency = "USD"),
            debt(vera.id, DebtSide.RECEIVABLE, 30_0000L),
            debt(greg.id, DebtSide.PAYABLE, -40_0000L),
            debt(olga.id, DebtSide.RECEIVABLE, 50_0000L, currency = "RUB"),
            debt(olga.id, DebtSide.PAYABLE, -60_0000L, currency = "USD"),
            debt(boris.id, DebtSide.RECEIVABLE, 70_0000L, currency = "RUB", closed = true),
        )
        val parties = listOf(anna, boris, vera, greg, olga, lena)

        val all = buildCounterpartyList(parties, debts, preferredCurrency = "RUB")
        assertEquals(listOf(anna.id, boris.id, greg.id, olga.id, lena.id), all.map { it.partyId })

        val annaItem = all.single { it.partyId == anna.id }
        assertEquals(CounterpartyDebtStatus.MUTUAL, annaItem.status)
        assertTrue(annaItem.hasActiveDebts)
        assertEquals(2, annaItem.openDebtCount)
        assertEquals(0L, annaItem.balances.single().netMinor)
        assertEquals(100_0000L, annaItem.balances.single().receivableMinor)
        assertEquals(100_0000L, annaItem.balances.single().payableMinor)
        assertEquals("Анна", annaItem.name)
        assertEquals("PERSON", annaItem.type)
        assertEquals("друг семьи", annaItem.note)
        assertEquals("АН", annaItem.initials)
        assertFalse(annaItem.archived)

        val borisItem = all.single { it.partyId == boris.id }
        assertEquals(CounterpartyDebtStatus.RECEIVABLE, borisItem.status)
        assertEquals("ORGANIZATION", borisItem.type)
        assertEquals(1, borisItem.openDebtCount)
        assertEquals(listOf("USD"), borisItem.balances.map { it.currency })
        assertEquals(20_0000L, borisItem.balances.single().receivableMinor)

        val gregItem = all.single { it.partyId == greg.id }
        assertEquals(CounterpartyDebtStatus.PAYABLE, gregItem.status)
        assertEquals(40_0000L, gregItem.balances.single().payableMinor)
        assertEquals(0L, gregItem.balances.single().receivableMinor)

        val olgaItem = all.single { it.partyId == olga.id }
        assertEquals(CounterpartyDebtStatus.MUTUAL, olgaItem.status)
        assertEquals(listOf("RUB", "USD"), olgaItem.balances.map { it.currency })
        assertEquals(50_0000L, olgaItem.balances[0].receivableMinor)
        assertEquals(0L, olgaItem.balances[0].payableMinor)
        assertEquals(60_0000L, olgaItem.balances[1].payableMinor)
        assertEquals(2, olgaItem.openDebtCount)

        val lenaItem = all.single { it.partyId == lena.id }
        assertEquals(CounterpartyDebtStatus.NONE, lenaItem.status)
        assertFalse(lenaItem.hasActiveDebts)
        assertEquals(0, lenaItem.openDebtCount)
        assertTrue(lenaItem.balances.isEmpty())

        assertFalse(all.any { it.partyId == vera.id })
        val withDebts = buildCounterpartyList(parties, debts, CounterpartyListFilter.WITH_DEBTS)
        assertEquals(listOf(anna.id, boris.id, greg.id, olga.id), withDebts.map { it.partyId })
        val archived = buildCounterpartyList(parties, debts, CounterpartyListFilter.ARCHIVED, preferredCurrency = "RUB")
        assertEquals(listOf(vera.id), archived.map { it.partyId })
        assertTrue(archived.single().archived)
        assertEquals(CounterpartyDebtStatus.RECEIVABLE, archived.single().status)
        assertEquals(30_0000L, archived.single().balances.single().receivableMinor)

        assertEquals(listOf(anna.id), buildCounterpartyList(parties, debts, query = "  АННА ").map { it.partyId })
        assertEquals(listOf(greg.id), buildCounterpartyList(parties, debts, query = "КОЛЛЕГА").map { it.partyId })
        assertEquals(listOf(vera.id), buildCounterpartyList(parties, debts, CounterpartyListFilter.ARCHIVED, query = "архив").map { it.partyId })
        assertTrue(buildCounterpartyList(parties, debts, query = "нет такого").isEmpty())
        assertTrue(buildCounterpartyList(parties, debts, CounterpartyListFilter.ARCHIVED, query = "анна").isEmpty())
        assertEquals(4, buildCounterpartyList(parties, debts, CounterpartyListFilter.WITH_DEBTS, query = "  ").size)
    }

    @Test
    fun `party summary and party actions use active debts and wider offset rule`() {
        val anna = party("Анна", id = uuid(111))
        val archived = party("Архивный", id = uuid(112), archived = true)
        val rubReceivable = uuid(113)
        val usdReceivable = uuid(114)
        val usdPayable = uuid(115)
        val debts = listOf(
            debt(anna.id, DebtSide.RECEIVABLE, 100_0000L, "RUB", openedDay = 5, id = rubReceivable),
            debt(anna.id, DebtSide.RECEIVABLE, 50_0000L, "USD", openedDay = 9, id = usdReceivable),
            debt(anna.id, DebtSide.PAYABLE, -70_0000L, "USD", openedDay = 2, id = usdPayable),
            debt(anna.id, DebtSide.PAYABLE, -30_0000L, "RUB", closed = true, id = uuid(116)),
            debt(archived.id, DebtSide.RECEIVABLE, 10_0000L, "RUB", id = uuid(117)),
        )

        val summary = buildDebtPartySummary(anna.id, debts, preferredCurrency = "USD")
        assertEquals(listOf("USD", "RUB"), summary.balances.map { it.currency })
        assertEquals(50_0000L, summary.balances[0].receivableMinor)
        assertEquals(70_0000L, summary.balances[0].payableMinor)
        assertEquals(100_0000L, summary.balances[1].receivableMinor)
        assertEquals(0L, summary.balances[1].payableMinor)
        assertTrue(summary.hasActiveDebts)
        assertTrue(summary.hasReceivable)
        assertTrue(summary.hasPayable)
        assertEquals(CounterpartyDebtStatus.MUTUAL, summary.status)
        assertEquals(3, summary.openDebtCount)
        assertEquals(listOf(usdPayable, usdReceivable, rubReceivable), summary.openDebts.map { it.id })
        assertEquals(3, summary.openDebts.size)

        val nobody = buildDebtPartySummary(uuid(118), debts, preferredCurrency = "RUB")
        assertFalse(nobody.hasActiveDebts)
        assertTrue(nobody.balances.isEmpty())
        assertTrue(nobody.openDebts.isEmpty())
        assertFalse(nobody.hasReceivable)
        assertFalse(nobody.hasPayable)
        assertEquals(CounterpartyDebtStatus.NONE, nobody.status)

        assertEquals(
            DebtPartyActionAvailability(canAddDebt = true, canRepay = true, canOffset = true),
            debtPartyActionAvailability(anna, debts),
        )
        assertEquals(
            DebtPartyActionAvailability(canAddDebt = false, canRepay = true, canOffset = false),
            debtPartyActionAvailability(archived, debts),
        )
        assertEquals(
            DebtPartyActionAvailability(canAddDebt = true, canRepay = false, canOffset = false),
            debtPartyActionAvailability(anna.copy(id = uuid(119)), debts),
        )
        assertEquals(
            DebtPartyActionAvailability(canAddDebt = false, canRepay = false, canOffset = false),
            debtPartyActionAvailability(null, debts),
        )

        // У Анны быстрая пара есть только в USD: в RUB payable уже закрыт.
        val ownOptions = buildDebtOffsetOptions(debts, listOf(anna), "RUB", partyId = anna.id)
        assertEquals(listOf("USD"), ownOptions.map { it.currency })
        assertEquals(50_0000L, ownOptions.single().maxOffsetMinor)
        assertTrue(ownOptions.single().allowsAmount(50_0000L))
        assertFalse(ownOptions.single().allowsAmount(50_0001L))
    }

    @Test
    fun `debt date helpers convert opening millis and due epoch day`() {
        val opening = LocalDate.of(2026, 1, 15)
            .atTime(22, 30)
            .atZone(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val debt = DebtSummary(
            id = uuid(121),
            partyId = uuid(122),
            currency = "RUB",
            originalSide = DebtSide.RECEIVABLE,
            title = "",
            dueDate = LocalDate.of(2026, 2, 1).toEpochDay(),
            note = "",
            balanceMinor = 100_0000L,
            partial = false,
            overdue = false,
            closed = false,
            currentSide = DebtSide.RECEIVABLE,
            openingDate = opening,
        )

        assertEquals(LocalDate.of(2026, 1, 15), debtOpeningDate(debt, ZoneOffset.UTC))
        assertEquals(LocalDate.of(2026, 1, 16), debtOpeningDate(debt, ZoneId.of("Europe/Moscow")))
        assertEquals(LocalDate.of(2026, 2, 1), debtDueDate(debt))
        assertNull(debtDueDate(debt.copy(dueDate = null)))
        assertNull(debtOpeningDate(debt.copy(openingDate = null), ZoneOffset.UTC))
        assertTrue(debt.isActiveDebt())
        assertFalse(debt.copy(closed = true, balanceMinor = 0L, currentSide = null).isActiveDebt())
        assertFalse(debt.copy(currentSide = null).isActiveDebt())
        assertFalse(debt.copy(balanceMinor = 0L).isActiveDebt())

        val balances = debtCurrencyBalances(
            listOf(
                debt,
                debt(uuid(122), DebtSide.PAYABLE, -300_0000L, "EUR"),
                debt(uuid(122), DebtSide.RECEIVABLE, 200_0000L, "USD"),
                debt(uuid(122), DebtSide.RECEIVABLE, 0L, "GBP"),
            ),
            "RUB",
        )
        assertEquals(listOf("RUB", "EUR", "USD"), balances.map { it.currency })
        assertEquals(300_0000L, balances[1].payableMinor)
    }

    @Test
    fun `overdue summary uses only overdue flags and earliest real due date`() {
        val partyId = uuid(130)
        val dueLater = LocalDate.of(2026, 12, 28).toEpochDay()
        val dueEarlier = LocalDate.of(2026, 12, 24).toEpochDay()
        val debts = listOf(
            debt(partyId, DebtSide.RECEIVABLE, dueEpochDay = dueEarlier, overdue = false),
            debt(partyId, DebtSide.RECEIVABLE, dueEpochDay = dueLater, overdue = true),
            debt(partyId, DebtSide.PAYABLE, dueEpochDay = dueEarlier, overdue = true),
            debt(partyId, DebtSide.PAYABLE, overdue = true),
        )

        val summary = debtOverdueSummary(debts)

        assertEquals(3, summary.count)
        assertEquals(LocalDate.of(2026, 12, 24), summary.earliestDueDate)
        assertEquals(DebtOverdueSummary(0, null), debtOverdueSummary(debts.take(1)))
    }
}
