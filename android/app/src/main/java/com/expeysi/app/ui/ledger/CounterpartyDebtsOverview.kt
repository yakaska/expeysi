package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.math.abs

/** Строка долга на экране контрагента: остаток, исходная сумма, дата и счёт открытия. */
data class CounterpartyDebtItem(
    val debt: DebtSummary,
    val side: DebtSide,
    val originalAmountMinor: Long?,
    val date: LocalDate?,
    val accountName: String?,
    val showOriginal: Boolean,
)

/** Зачёт возможен только для двух противоположных долгов в одной валюте. */
data class CounterpartyOffsetOption(
    val currency: String,
    val receivableId: UUID,
    val payableId: UUID,
)

data class CounterpartyDebtsOverview(
    val currency: String?,
    val totals: DebtTotals?,
    val open: List<CounterpartyDebtItem>,
    val closed: List<CounterpartyDebtItem>,
    val offsets: List<CounterpartyOffsetOption>,
)

/** Модель экрана контрагента: все валюты, итоги по валютам, зачёт только внутри одной валюты. */
object CounterpartyDebtsBuilder {

    private val INITIAL_TYPES = setOf(
        EventType.DEBT_OPENING,
        EventType.DEBT_LEND,
        EventType.DEBT_BORROW,
    )

    fun build(
        partyId: UUID,
        debts: List<DebtSummary>,
        events: List<DebtEventSummary>,
        accounts: List<AccountSummary>,
        currency: String?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): CounterpartyDebtsOverview {
        val partyDebts = debts.filter { it.partyId == partyId }
        val openDebts = partyDebts
            .filter { !it.closed && it.currentSide != null && it.balanceMinor != 0L }
            .sortedWith(
                compareBy<DebtSummary> { if (it.currency == currency) 0 else 1 }
                    .thenBy { it.currency }
                    .thenBy { if (it.currentSide == DebtSide.RECEIVABLE) 0 else 1 }
                    .thenByDescending { it.openingDate ?: Long.MIN_VALUE }
                    .thenBy { it.id.toString() },
            )
        val closedDebts = partyDebts
            .filter { it.closed }
            .sortedWith(
                compareBy<DebtSummary> { if (it.currency == currency) 0 else 1 }
                    .thenBy { it.currency }
                    .thenByDescending { it.openingDate ?: Long.MIN_VALUE }
                    .thenBy { it.id.toString() },
            )

        fun item(debt: DebtSummary): CounterpartyDebtItem {
            val opening = events
                .filter { event ->
                    event.type in INITIAL_TYPES && event.debtMovements.any { it.debtId == debt.id }
                }
                .minWithOrNull(compareBy<DebtEventSummary> { it.date }.thenBy { it.id.toString() })
            val original = opening?.debtMovements
                ?.firstOrNull { it.debtId == debt.id }
                ?.let { abs(it.amountMinor) }
            val openedAt = debt.openingDate ?: opening?.date
            val accountName = opening?.accountMovements
                ?.firstOrNull()
                ?.accountId
                ?.let { accountId -> accounts.firstOrNull { it.id == accountId }?.name }
            val remaining = abs(debt.balanceMinor)
            return CounterpartyDebtItem(
                debt = debt,
                side = debt.currentSide ?: debt.originalSide,
                originalAmountMinor = original,
                date = openedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() },
                accountName = accountName,
                showOriginal = !debt.closed && debt.partial && original != null && original > remaining,
            )
        }

        val open = openDebts.map(::item)
        val closed = closedDebts.map(::item)
        val offsets = openDebts
            .groupBy { it.currency }
            .mapNotNull { (debtCurrency, rows) ->
                val receivable = rows.filter { it.currentSide == DebtSide.RECEIVABLE }
                val payable = rows.filter { it.currentSide == DebtSide.PAYABLE }
                if (receivable.isEmpty() || payable.isEmpty()) {
                    null
                } else {
                    CounterpartyOffsetOption(
                        currency = debtCurrency,
                        receivableId = oldestDebt(receivable).id,
                        payableId = oldestDebt(payable).id,
                    )
                }
            }
            .sortedWith(
                compareBy<CounterpartyOffsetOption> { if (it.currency == currency) 0 else 1 }
                    .thenBy { it.currency },
            )
        val (receivableTotals, payableTotals) = HomeDebts.totals(openDebts, currency)

        return CounterpartyDebtsOverview(
            currency = currency,
            totals = if (openDebts.isEmpty()) null else DebtTotals(receivableTotals, payableTotals),
            open = open,
            closed = closed,
            offsets = offsets,
        )
    }

    private fun oldestDebt(rows: List<DebtSummary>): DebtSummary = rows.minWith(
        compareBy<DebtSummary> { it.openingDate ?: Long.MAX_VALUE }.thenBy { it.id },
    )
}
