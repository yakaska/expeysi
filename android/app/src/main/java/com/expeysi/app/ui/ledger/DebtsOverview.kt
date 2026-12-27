package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.home.HomeDebtTotal
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.core.ledger.DebtSide
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Итоги открытых долгов по сторонам: одна строка на валюту, без конвертации. */
data class DebtTotals(
    val receivable: List<HomeDebtTotal>,
    val payable: List<HomeDebtTotal>,
)

/** Строка карточки долгов: контрагент + направление + валюта. */
data class DebtGroupRow(
    val partyId: UUID,
    val partyName: String?,
    val initials: String,
    val side: DebtSide,
    val currency: String,
    val amountMinor: Long,
    val oldestDate: LocalDate?,
    val debtIds: List<UUID>,
)

/** Взаимные долги контрагента в одной валюте: обе стороны открыты. */
data class MutualDebtRow(
    val partyId: UUID,
    val partyName: String?,
    val initials: String,
    val currency: String,
    val receivableMinor: Long,
    val payableMinor: Long,
    val oldestReceivableId: UUID,
    val oldestPayableId: UUID,
) {
    val grossMinor: Long get() = receivableMinor + payableMinor
}

data class DebtsOverview(
    val currency: String?,
    val totals: DebtTotals?,
    val rows: List<DebtGroupRow>,
    val mutual: List<MutualDebtRow>,
    val closed: List<DebtSummary>,
    val hasOpenDebts: Boolean,
)

/**
 * Модель экрана «Долги»: все валюты, строки по контрагенту, направлению и валюте.
 * Взаимная карточка — только когда обе стороны есть в одной и той же валюте.
 */
object DebtsOverviewBuilder {

    fun build(
        debts: List<DebtSummary>,
        parties: List<PartySummary>,
        currency: String?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): DebtsOverview {
        val partiesById = parties.associateBy { it.id }
        val open = debts.filter { !it.closed && it.currentSide != null && it.balanceMinor != 0L }

        val single = ArrayList<DebtGroupRow>()
        val mutual = ArrayList<MutualDebtRow>()
        for ((key, groupRows) in open.groupBy { it.partyId to it.currency }) {
            val (partyId, groupCurrency) = key
            val receivable = groupRows.filter { it.currentSide == DebtSide.RECEIVABLE }
            val payable = groupRows.filter { it.currentSide == DebtSide.PAYABLE }
            val name = partiesById[partyId]?.name?.trim()?.takeIf { it.isNotEmpty() }
            when {
                receivable.isNotEmpty() && payable.isNotEmpty() -> {
                    val oldestReceivable = oldestDebt(receivable)
                    val oldestPayable = oldestDebt(payable)
                    mutual += MutualDebtRow(
                        partyId = partyId,
                        partyName = name,
                        initials = HomeDebts.debtInitials(name),
                        currency = groupCurrency,
                        receivableMinor = receivable.sumOf { abs(it.balanceMinor) },
                        payableMinor = payable.sumOf { abs(it.balanceMinor) },
                        oldestReceivableId = oldestReceivable.id,
                        oldestPayableId = oldestPayable.id,
                    )
                }
                receivable.isNotEmpty() -> single += groupRow(
                    partyId = partyId,
                    partyName = name,
                    side = DebtSide.RECEIVABLE,
                    currency = groupCurrency,
                    rows = receivable,
                    zone = zone,
                )
                payable.isNotEmpty() -> single += groupRow(
                    partyId = partyId,
                    partyName = name,
                    side = DebtSide.PAYABLE,
                    currency = groupCurrency,
                    rows = payable,
                    zone = zone,
                )
            }
        }

        single.sortWith(
            compareBy<DebtGroupRow> { if (it.currency == currency) 0 else 1 }
                .thenByDescending { it.amountMinor }
                .thenBy { it.partyName?.lowercase(Locale.ROOT).orEmpty() }
                .thenBy { it.side.sign }
                .thenBy { it.currency }
                .thenBy { it.partyId.toString() },
        )
        mutual.sortWith(
            compareBy<MutualDebtRow> { if (it.currency == currency) 0 else 1 }
                .thenByDescending { it.grossMinor }
                .thenBy { it.partyName?.lowercase(Locale.ROOT).orEmpty() }
                .thenBy { it.currency }
                .thenBy { it.partyId.toString() },
        )
        val (receivableTotals, payableTotals) = HomeDebts.totals(open, currency)
        val closed = debts.filter { it.closed }
            .sortedWith(
                compareBy<DebtSummary> { if (it.currency == currency) 0 else 1 }
                    .thenBy { it.openingDate ?: Long.MAX_VALUE }
                    .thenBy { it.id },
            )

        return DebtsOverview(
            currency = currency,
            totals = if (open.isEmpty()) null else DebtTotals(receivableTotals, payableTotals),
            rows = single,
            mutual = mutual,
            closed = closed,
            hasOpenDebts = open.isNotEmpty(),
        )
    }

    /** Открытые долги одного контрагента в обеих направлениях для выбранной валюты (для зачёта). */
    fun openDebtsForParty(
        debts: List<DebtSummary>,
        partyId: UUID,
        currency: String?,
    ): List<DebtSummary> = debts
        .filter {
            it.partyId == partyId &&
                it.currency == currency &&
                !it.closed &&
                it.currentSide != null &&
                it.balanceMinor != 0L
        }
        .sortedWith(
            compareByDescending<DebtSummary> { abs(it.balanceMinor) }
                .thenBy { it.currentSide?.name.orEmpty() }
                .thenBy { it.id.toString() },
        )

    private fun groupRow(
        partyId: UUID,
        partyName: String?,
        side: DebtSide,
        currency: String,
        rows: List<DebtSummary>,
        zone: ZoneId,
    ) = DebtGroupRow(
        partyId = partyId,
        partyName = partyName,
        initials = HomeDebts.debtInitials(partyName),
        side = side,
        currency = currency,
        amountMinor = rows.sumOf { abs(it.balanceMinor) },
        oldestDate = rows.mapNotNull { it.openingDate }.minOrNull()
            ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() },
        debtIds = rows.map { it.id },
    )

    private fun oldestDebt(rows: List<DebtSummary>): DebtSummary = rows.minWith(
        compareBy<DebtSummary> { it.openingDate ?: Long.MAX_VALUE }.thenBy { it.id },
    )
}
