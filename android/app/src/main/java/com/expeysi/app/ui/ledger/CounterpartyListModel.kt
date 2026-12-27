package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.core.ledger.DebtSide
import java.util.Locale
import java.util.UUID

/**
 * Статус контрагента по открытым долгам. MUTUAL означает, что есть обе
 * стороны (возможно, в разных валютах); это не неттинг и не утверждение,
 * что валюты можно складывать. Нулевой net при обеих сторонах — всё ещё MUTUAL.
 */
enum class CounterpartyDebtStatus { RECEIVABLE, PAYABLE, MUTUAL, NONE }

/**
 * Фильтр списка контрагентов. ALL — неархивные (с долгами и без), ARCHIVED —
 * только архивные, WITH_DEBTS — неархивные с хотя бы одним открытым долгом.
 * Поиск по имени и комментарию применяется после этого фильтра.
 */
enum class CounterpartyListFilter { ALL, WITH_DEBTS, ARCHIVED }

/**
 * Строка списка контрагентов. [balances] — все валюты с открытыми долгами,
 * основная валюта первой; UI сам ограничивает показ. [openDebtCount] —
 * число открытых обязательств, [name] и [note] обрезаны по краям.
 */
data class CounterpartyListItem(
    val partyId: UUID,
    val name: String,
    val type: String,
    val archived: Boolean,
    val note: String,
    val hasActiveDebts: Boolean,
    val status: CounterpartyDebtStatus,
    val balances: List<DebtCurrencyBalance>,
    val openDebtCount: Int,
    val initials: String,
)

/**
 * Балансовая карточка одного контрагента: все валюты отдельно, без неттинга
 * между валютами. [openDebts] — его открытые обязательства (выбранная валюта
 * первой, затем старые раньше новых). Для истории и полного списка долгов
 * контрагента остаётся [CounterpartyDebtsBuilder].
 */
data class DebtPartySummary(
    val partyId: UUID,
    val balances: List<DebtCurrencyBalance>,
    val openDebts: List<DebtSummary>,
    val hasActiveDebts: Boolean,
    val hasReceivable: Boolean,
    val hasPayable: Boolean,
) {
    val status: CounterpartyDebtStatus get() = statusOf(hasReceivable, hasPayable)
    val openDebtCount: Int get() = openDebts.size
}

/**
 * Доступность действий на экране контрагента. canAddDebt — контрагент
 * существует и не архивный; canRepay — есть хотя бы один открытый долг;
 * canOffset — есть открытые долги обоих направлений (в любых валютах,
 * как допускает форма зачёта).
 */
data class DebtPartyActionAvailability(
    val canAddDebt: Boolean,
    val canRepay: Boolean,
    val canOffset: Boolean,
)

/**
 * Список контрагентов с фильтром и поиском. Сортировка: сначала с открытыми
 * долгами, затем по имени без учёта регистра, при равенстве — по id.
 * Archived-статус берётся только из [PartySummary.archived]; ничего не
 * синтезируется из наличия долгов.
 */
fun buildCounterpartyList(
    parties: List<PartySummary>,
    debts: List<DebtSummary>,
    filter: CounterpartyListFilter = CounterpartyListFilter.ALL,
    query: String = "",
    preferredCurrency: String? = null,
): List<CounterpartyListItem> {
    val openByParty = debts.filter { it.isActiveDebt() }.groupBy { it.partyId }
    val queryText = query.trim()
    return parties.asSequence()
        .filter { party ->
            when (filter) {
                CounterpartyListFilter.ALL -> !party.archived
                CounterpartyListFilter.WITH_DEBTS ->
                    !party.archived &&
                        openByParty[party.id].orEmpty().isNotEmpty()
                CounterpartyListFilter.ARCHIVED -> party.archived
            }
        }
        .filter { party ->
            queryText.isEmpty() ||
                party.name.contains(queryText, ignoreCase = true) ||
                party.note.contains(queryText, ignoreCase = true)
        }
        .map { party ->
            val partyDebts = openByParty[party.id].orEmpty()
            val hasReceivable = partyDebts.any { it.currentSide == DebtSide.RECEIVABLE }
            val hasPayable = partyDebts.any { it.currentSide == DebtSide.PAYABLE }
            val name = party.name.trim()
            CounterpartyListItem(
                partyId = party.id,
                name = name,
                type = party.type,
                archived = party.archived,
                note = party.note.trim(),
                hasActiveDebts = partyDebts.isNotEmpty(),
                status = statusOf(hasReceivable, hasPayable),
                balances = debtBalancesByCurrency(partyDebts, preferredCurrency),
                openDebtCount = partyDebts.size,
                initials = HomeDebts.debtInitials(name),
            )
        }
        .sortedWith(
            compareBy<CounterpartyListItem> { if (it.hasActiveDebts) 0 else 1 }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.partyId.toString() },
        )
        .toList()
}

/** Балансы и доступность действий одного контрагента по его открытым долгам. */
fun buildDebtPartySummary(
    partyId: UUID,
    debts: List<DebtSummary>,
    preferredCurrency: String? = null,
): DebtPartySummary {
    val open = debts.filter { it.partyId == partyId && it.isActiveDebt() }
    val currencyOrder = orderedCurrencies(open.map { it.currency }, preferredCurrency)
        .withIndex()
        .associate { (index, currency) -> currency to index }
    val sortedOpen = open.sortedWith(
        compareBy<DebtSummary> { currencyOrder.getValue(it.currency) }
            .thenBy { it.openingDate ?: Long.MAX_VALUE }
            .thenBy { it.id.toString() },
    )
    return DebtPartySummary(
        partyId = partyId,
        balances = debtBalancesByCurrency(open, preferredCurrency),
        openDebts = sortedOpen,
        hasActiveDebts = open.isNotEmpty(),
        hasReceivable = open.any { it.currentSide == DebtSide.RECEIVABLE },
        hasPayable = open.any { it.currentSide == DebtSide.PAYABLE },
    )
}

/**
 * Действия экрана контрагента. Для отсутствующего контрагента всё недоступно.
 * canOffset здесь шире быстрого зачёта «та же валюта»: форма допускает пару
 * из разных валют, поэтому достаточно любых открытых сторон обоих направлений.
 */
fun debtPartyActionAvailability(
    party: PartySummary?,
    debts: List<DebtSummary>,
): DebtPartyActionAvailability {
    if (party == null) {
        return DebtPartyActionAvailability(canAddDebt = false, canRepay = false, canOffset = false)
    }
    val open = debts.filter { it.partyId == party.id && it.isActiveDebt() }
    val hasReceivable = open.any { it.currentSide == DebtSide.RECEIVABLE }
    val hasPayable = open.any { it.currentSide == DebtSide.PAYABLE }
    return DebtPartyActionAvailability(
        canAddDebt = !party.archived,
        canRepay = open.isNotEmpty(),
        canOffset = hasReceivable && hasPayable,
    )
}

private fun statusOf(hasReceivable: Boolean, hasPayable: Boolean): CounterpartyDebtStatus = when {
    hasReceivable && hasPayable -> CounterpartyDebtStatus.MUTUAL
    hasReceivable -> CounterpartyDebtStatus.RECEIVABLE
    hasPayable -> CounterpartyDebtStatus.PAYABLE
    else -> CounterpartyDebtStatus.NONE
}
