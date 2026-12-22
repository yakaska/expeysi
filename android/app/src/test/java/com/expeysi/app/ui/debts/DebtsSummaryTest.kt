package com.expeysi.app.ui.debts

import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.domain.DebtCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtsSummaryTest {

    private fun balance(code: String, minor: Long): DebtCalculator.Balance = DebtCalculator.Balance("cp", code, minor)

    private fun totals(
        owedToMe: Map<String, Long> = emptyMap(),
        owedByMe: Map<String, Long> = emptyMap(),
        latest: Map<String, Long> = emptyMap(),
    ): DebtsTotals = DebtsTotals(owedToMe = owedToMe, owedByMe = owedByMe, latestOperationAt = latest)

    @Test
    fun `валюта по умолчанию идёт первой, остальные - по свежести операции`() {
        val totals = totals(
            owedToMe = mapOf("USD" to 100L, "RUB" to 200L, "EUR" to 300L),
            owedByMe = mapOf("VND" to 400L),
            latest = mapOf("RUB" to 100L, "USD" to 500L, "EUR" to 300L, "VND" to 400L),
        )

        assertEquals(
            listOf("RUB", "USD", "VND", "EUR"),
            summaryCurrencyCodes(totals, DebtsSideFilter.ALL),
        )
    }

    @Test
    fun `без валюты по умолчанию порядок задаёт только дата операции`() {
        val totals = totals(
            owedToMe = mapOf("USD" to 100L, "VND" to 200L, "EUR" to 300L),
            latest = mapOf("USD" to 100L, "VND" to 300L, "EUR" to 200L),
        )

        assertEquals(
            listOf("VND", "EUR", "USD"),
            summaryCurrencyCodes(totals, DebtsSideFilter.OWED_TO_ME),
        )
    }

    @Test
    fun `при равной дате порядок по коду, валюта без операций - в конце`() {
        val totals = totals(
            owedToMe = mapOf("USD" to 100L, "VND" to 200L, "EUR" to 300L, "GBP" to 400L),
            latest = mapOf("USD" to 100L, "VND" to 100L, "EUR" to 50L),
        )

        assertEquals(
            listOf("USD", "VND", "EUR", "GBP"),
            summaryCurrencyCodes(totals, DebtsSideFilter.OWED_TO_ME),
        )
    }

    @Test
    fun `фильтр стороны скрывает валюты, пустые в этой стороне`() {
        val totals = totals(
            owedToMe = mapOf("RUB" to 100L, "EUR" to 200L),
            owedByMe = mapOf("USD" to 300L, "EUR" to 400L),
            latest = mapOf("USD" to 300L, "EUR" to 200L, "RUB" to 100L),
        )

        assertEquals(listOf("RUB", "EUR"), summaryCurrencyCodes(totals, DebtsSideFilter.OWED_TO_ME))
        assertEquals(listOf("USD", "EUR"), summaryCurrencyCodes(totals, DebtsSideFilter.OWED_BY_ME))
        assertEquals(listOf("RUB", "USD", "EUR"), summaryCurrencyCodes(totals, DebtsSideFilter.ALL))
    }

    @Test
    fun `направления строки не смешивают знаки и отбрасывают нули`() {
        val directions = debtsRowDirections(
            listOf(
                balance("RUB", -500L),
                balance("VND", 0L),
                balance("USD", 1_000L),
                balance("EUR", -200L),
            ),
        )

        assertEquals(listOf("RUB", "EUR"), directions.owedByMe.map { it.currencyCode })
        assertEquals(listOf("USD"), directions.owedToMe.map { it.currencyCode })
        assertFalse(directions.isEmpty)
    }

    @Test
    fun `пустые и нулевые остатки не дают направлений`() {
        assertTrue(debtsRowDirections(emptyList()).isEmpty)
        assertTrue(
            debtsRowDirections(
                listOf(balance("RUB", 0L), balance("USD", 0L)),
            ).isEmpty,
        )
    }

    @Test
    fun `состояние экрана передаёт даты последних операций в итоги`() {
        val row = DebtsRow(
            counterparty = CounterpartyEntity(id = "1", name = "Аня", type = "person", updatedAt = 0L),
            balances = listOf(balance("RUB", 100_000L)),
        )

        val state = debtsUiState(
            rows = listOf(row),
            currencySymbols = mapOf("RUB" to "₽"),
            sort = DebtsSort.NAME,
            sideFilter = DebtsSideFilter.ALL,
            latestOperationAt = mapOf("RUB" to 123L),
        )

        assertEquals(mapOf("RUB" to 123L), state.totals.latestOperationAt)
        assertEquals(listOf("RUB"), summaryCurrencyCodes(state.totals, DebtsSideFilter.ALL))
    }

    @Test
    fun `последняя операция по валюте считается только по живым контрагентам`() {
        val events = listOf(
            DebtEvent("live", "RUB", 100L, 10L, DebtEventKind.LEND),
            DebtEvent("live", "RUB", 300L, 20L, DebtEventKind.REPAY_IN),
            DebtEvent("deleted", "RUB", 999L, 30L, DebtEventKind.LEND),
            DebtEvent("live", "USD", 200L, 40L, DebtEventKind.BORROW),
            DebtEvent("live", "", 500L, 50L, DebtEventKind.LEND),
        )

        assertEquals(
            mapOf("RUB" to 300L, "USD" to 200L),
            latestOperationAtByCurrency(events, setOf("live")),
        )
    }
}
