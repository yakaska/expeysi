package com.expeysi.app.ui.home

import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.core.ledger.DebtSide
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Итог одного направления по валюте; 0 — пустая сторона, показывается вторичным цветом. */
data class HomeDebtTotal(
    val currency: String,
    val amountMinor: Long,
)

/** Строка верхних долгов: один контрагент + направление + валюта. */
data class HomeDebtRow(
    val partyId: UUID,
    val partyName: String?,
    val initials: String,
    val side: DebtSide,
    val currency: String,
    val amountMinor: Long,
    val debtIds: List<UUID>,
)

data class HomeDebtsModel(
    val receivable: List<HomeDebtTotal>,
    val payable: List<HomeDebtTotal>,
    val rows: List<HomeDebtRow>,
    val hasOpenDebts: Boolean,
    val hasHistory: Boolean,
)

/**
 * Чистая проекция карточки долгов. Главная показывает все долги книги независимо
 * от выбранной валюты, поэтому внутри одного контрагента и направления разные
 * валюты не складываются: строка идёт на пару «контрагент + направление + валюта».
 * Стороны не неттируются, закрытые и полностью прощённые долги скрыты.
 */
object HomeDebts {

    const val MAX_ROWS = 3

    private data class Group(
        val partyId: UUID,
        val partyName: String?,
        val side: DebtSide,
        val currency: String,
        val amountMinor: Long,
        val debtIds: List<UUID>,
    )

    fun build(
        debts: List<DebtSummary>,
        parties: List<PartySummary>,
        selectedCurrency: String?,
    ): HomeDebtsModel {
        val partiesById = parties.associateBy { it.id }
        val open = debts.filter { !it.closed && it.currentSide != null && it.balanceMinor != 0L }
        val groups = open.groupBy { Triple(it.partyId, it.currentSide, it.currency) }
            .map { (key, rows) ->
                val name = partiesById[key.first]?.name?.trim()?.takeIf { it.isNotEmpty() }
                Group(
                    partyId = key.first,
                    partyName = name,
                    side = requireNotNull(key.second),
                    currency = key.third,
                    amountMinor = rows.sumOf { abs(it.balanceMinor) },
                    debtIds = rows.map { it.id },
                )
            }
            .sortedWith(
                compareBy<Group> { if (it.currency == selectedCurrency) 0 else 1 }
                    .thenByDescending { it.amountMinor }
                    .thenBy { it.partyName?.lowercase(Locale.ROOT).orEmpty() }
                    .thenBy { it.side.sign }
                    .thenBy { it.currency }
                    .thenBy { it.partyId.toString() },
            )

        val hasOpen = open.isNotEmpty()
        val withZero = totals(open, selectedCurrency)

        return HomeDebtsModel(
            receivable = withZero.first,
            payable = withZero.second,
            rows = groups.take(MAX_ROWS).map { group ->
                HomeDebtRow(
                    partyId = group.partyId,
                    partyName = group.partyName,
                    initials = debtInitials(group.partyName),
                    side = group.side,
                    currency = group.currency,
                    amountMinor = group.amountMinor,
                    debtIds = group.debtIds,
                )
            },
            hasOpenDebts = hasOpen,
            hasHistory = debts.isNotEmpty(),
        )
    }

    /** Итоги по сторонам: по строке на валюту, выбранная валюта первой; пустая сторона — 0 в выбранной. */
    internal fun totals(
        open: List<DebtSummary>,
        selectedCurrency: String?,
    ): Pair<List<HomeDebtTotal>, List<HomeDebtTotal>> {
        if (open.isEmpty()) return emptyList<HomeDebtTotal>() to emptyList()
        val receivable = totalsFor(open, DebtSide.RECEIVABLE, selectedCurrency)
        val payable = totalsFor(open, DebtSide.PAYABLE, selectedCurrency)
        return receivable.withEmptyZero(payable, selectedCurrency) to
            payable.withEmptyZero(receivable, selectedCurrency)
    }

    private fun totalsFor(
        open: List<DebtSummary>,
        side: DebtSide,
        selectedCurrency: String?,
    ): List<HomeDebtTotal> = open
        .filter { it.currentSide == side }
        .groupBy { it.currency }
        .map { (currency, rows) ->
            HomeDebtTotal(currency = currency, amountMinor = rows.sumOf { abs(it.balanceMinor) })
        }
        .sortedWith(
            compareBy<HomeDebtTotal> { if (it.currency == selectedCurrency) 0 else 1 }
                .thenBy { it.currency },
        )

    private fun List<HomeDebtTotal>.withEmptyZero(
        other: List<HomeDebtTotal>,
        selectedCurrency: String?,
    ): List<HomeDebtTotal> {
        if (isNotEmpty()) return this
        val currency = selectedCurrency?.takeIf { it.isNotBlank() }
            ?: other.firstOrNull()?.currency
            ?: return emptyList()
        return listOf(HomeDebtTotal(currency = currency, amountMinor = 0L))
    }

    /** До двух первых букв: инициалы слов для имени, первые две буквы для одного слова. */
    internal fun debtInitials(name: String?): String {
        val words = name?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
        if (words.isEmpty()) return "?"
        val raw = if (words.size >= 2) "${words[0].first()}${words[1].first()}" else words[0].take(2)
        return raw.uppercase(Locale.getDefault())
    }
}
