package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.core.ledger.EventType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Вид долгового события для заголовка и фильтра. */
enum class DebtHistoryEventKind { CREATION, REPAYMENT, OFFSET, WRITE_OFF, OTHER }

/** Чистая классификация типа события: открытие/выдача/получение — CREATION. */
fun debtHistoryEventKind(type: EventType): DebtHistoryEventKind = when (type) {
    EventType.DEBT_OPENING, EventType.DEBT_LEND, EventType.DEBT_BORROW -> DebtHistoryEventKind.CREATION
    EventType.DEBT_REPAYMENT -> DebtHistoryEventKind.REPAYMENT
    EventType.DEBT_OFFSET -> DebtHistoryEventKind.OFFSET
    EventType.DEBT_WRITE_OFF -> DebtHistoryEventKind.WRITE_OFF
    else -> DebtHistoryEventKind.OTHER
}

/**
 * Категория фильтра истории. ALL включает всё, в том числе создание и
 * прочие события; остальные значения оставляют только свой вид. Создание
 * обязательства отдельной категорией не выбирается и видно только в ALL.
 */
enum class DebtHistoryCategory { ALL, REPAYMENT, OFFSET, WRITE_OFF }

/**
 * Фильтр истории. [startMillis] включительно, [endMillisExclusive]
 * исключительно; null — без границы. [partyId] оставляет событие, если
 * хотя бы одно его долговое движение относится к долгу этого контрагента;
 * само событие при этом сохраняет все движения (например, обе стороны зачёта).
 */
data class DebtHistoryFilter(
    val category: DebtHistoryCategory = DebtHistoryCategory.ALL,
    val partyId: UUID? = null,
    val startMillis: Long? = null,
    val endMillisExclusive: Long? = null,
)

/** Сумма модулей движений события в одной валюте. Суммы разных валют не складываются. */
data class DebtHistoryCurrencyAmount(
    val currency: String,
    val amountMinor: Long,
)

/**
 * Одно долговое движение внутри события. [amountMinor] — знак изменения
 * требования семьи, как в исходном DebtMovementSummary; модуль — [absAmountMinor].
 * [partyId], [partyName], [debtTitle] берутся из известного DebtSummary и
 * справочника; если долг не найден — null. [partyName] обрезан, пустое имя — null.
 */
data class DebtHistoryMovement(
    val debtId: UUID,
    val debtTitle: String?,
    val partyId: UUID?,
    val partyName: String?,
    val amountMinor: Long,
    val currency: String,
) {
    val absAmountMinor: Long get() = abs(amountMinor)
}

/**
 * Событие долговой истории. Строится только из реального DebtEventSummary,
 * без синтетических записей. [movements] сохраняют порядок исходного события.
 * [partyIds] и [partyNames] — уникальные известные участники в порядке движений.
 * [totalAmountsByCurrency] отсортирован по коду валюты.
 */
data class DebtHistoryItem(
    val eventId: UUID,
    val type: EventType,
    val kind: DebtHistoryEventKind,
    val dateMillis: Long,
    val date: LocalDate,
    val time: LocalTime,
    val note: String,
    val movements: List<DebtHistoryMovement>,
    val totalAmountsByCurrency: List<DebtHistoryCurrencyAmount>,
    val partyIds: List<UUID>,
    val partyNames: List<String>,
)

data class DebtHistoryDayGroup(
    val date: LocalDate,
    val items: List<DebtHistoryItem>,
)

/**
 * История долговых событий. Входные события с пустыми debtMovements
 * пропускаются: это не долговые события. Сортировка — дата по убыванию,
 * затем eventId по убыванию строкового представления. События без
 * известного долга не отбрасываются: движение показывается с null в
 * метаданных, суммы и валюта сохраняются.
 */
fun buildDebtHistory(
    events: List<DebtEventSummary>,
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    filter: DebtHistoryFilter = DebtHistoryFilter(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<DebtHistoryItem> {
    val debtsById = debts.associateBy { it.id }
    val partiesById = parties.associateBy { it.id }
    return events.mapNotNull { event ->
        if (event.debtMovements.isEmpty()) return@mapNotNull null
        val kind = debtHistoryEventKind(event.type)
        if (!matchesCategory(kind, filter.category)) return@mapNotNull null
        if (filter.startMillis != null && event.date < filter.startMillis) return@mapNotNull null
        if (filter.endMillisExclusive != null && event.date >= filter.endMillisExclusive) {
            return@mapNotNull null
        }
        if (filter.partyId != null) {
            val belongs = event.debtMovements.any { debtsById[it.debtId]?.partyId == filter.partyId }
            if (!belongs) return@mapNotNull null
        }
        val movements = event.debtMovements.map { movement ->
            val debt = debtsById[movement.debtId]
            DebtHistoryMovement(
                debtId = movement.debtId,
                debtTitle = debt?.title,
                partyId = debt?.partyId,
                partyName = resolvedPartyName(debt?.let { partiesById[it.partyId] }),
                amountMinor = movement.amountMinor,
                currency = movement.currency,
            )
        }
        val dateTime = Instant.ofEpochMilli(event.date).atZone(zone)
        DebtHistoryItem(
            eventId = event.id,
            type = event.type,
            kind = kind,
            dateMillis = event.date,
            date = dateTime.toLocalDate(),
            time = dateTime.toLocalTime(),
            note = event.note,
            movements = movements,
            totalAmountsByCurrency = totalAmountsByCurrency(movements),
            partyIds = movements.mapNotNull { it.partyId }.distinct(),
            partyNames = movements.mapNotNull { it.partyName }.distinct(),
        )
    }.sortedWith(historyOrder())
}

/** Группы по локальным дням: дни по убыванию, внутри дня — тот же порядок, что в истории. */
fun groupDebtHistoryByDate(
    items: List<DebtHistoryItem>,
    zone: ZoneId = ZoneId.systemDefault(),
): List<DebtHistoryDayGroup> = items
    .groupBy { Instant.ofEpochMilli(it.dateMillis).atZone(zone).toLocalDate() }
    .map { (date, dayItems) ->
        DebtHistoryDayGroup(date = date, items = dayItems.sortedWith(historyOrder()))
    }
    .sortedByDescending { it.date }

/**
 * История одного контрагента: события, где хотя бы одно движение относится
 * к его долгу; все движения события сохраняются. [filter.partyId] заменяется
 * на явный [partyId]. [limit] — сколько последних событий оставить; null — все.
 */
fun buildDebtHistoryForParty(
    partyId: UUID,
    events: List<DebtEventSummary>,
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    filter: DebtHistoryFilter = DebtHistoryFilter(),
    limit: Int? = null,
    zone: ZoneId = ZoneId.systemDefault(),
): List<DebtHistoryItem> {
    val items = buildDebtHistory(events, debts, parties, filter.copy(partyId = partyId), zone)
    return if (limit == null) items else items.take(limit.coerceAtLeast(0))
}

/**
 * Фильтр списка закрытых обязательств. [partyId] и [currency] — точное
 * совпадение; [query] обрезается и без учёта регистра ищется в имени
 * контрагента, названии и комментарии долга. Пустой query — без поиска.
 */
data class ClosedDebtHistoryFilter(
    val currency: String? = null,
    val partyId: UUID? = null,
    val query: String = "",
)

/**
 * Закрытое обязательство для истории. [lastActivityMillis] и
 * [lastActivityDate] — дата самого позднего реального события, которое
 * трогало долг; это не обязательно событие закрытия (долг мог закрыться
 * погашением, зачётом или списанием). Если событий нет — null.
 * [originalAmountMinor] — модуль движения первого события открытия
 * (DEBT_OPENING, DEBT_LEND, DEBT_BORROW); если его нет — null, не ноль.
 * [openedAtMillis] — дата события открытия, иначе DebtSummary.openingDate.
 */
data class ClosedDebtHistoryItem(
    val debt: DebtSummary,
    val partyId: UUID,
    val partyName: String?,
    val partyType: String?,
    val currency: String,
    val originalAmountMinor: Long?,
    val openedAtMillis: Long?,
    val openingDate: LocalDate?,
    val lastActivityMillis: Long?,
    val lastActivityDate: LocalDate?,
    val lastActivityEventId: UUID?,
    val lastActivityType: EventType?,
)

/**
 * Закрытые долги с исходной суммой и последней реальной активностью.
 * Сортировка: последняя активность по убыванию, записи без событий в конце;
 * затем имя контрагента и id долга. Ничего не синтезируется: нет событий —
 * нет даты последней активности.
 */
fun buildClosedDebtHistory(
    debts: List<DebtSummary>,
    events: List<DebtEventSummary>,
    parties: List<PartySummary>,
    filter: ClosedDebtHistoryFilter = ClosedDebtHistoryFilter(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<ClosedDebtHistoryItem> {
    val partiesById = parties.associateBy { it.id }
    val eventsByDebt = HashMap<UUID, MutableList<DebtEventSummary>>()
    for (event in events) {
        val debtIds = event.debtMovements.mapTo(HashSet()) { it.debtId }
        for (debtId in debtIds) {
            eventsByDebt.getOrPut(debtId) { mutableListOf() }.add(event)
        }
    }
    val queryText = filter.query.trim()
    return debts.asSequence()
        .filter { it.closed }
        .filter { filter.currency == null || it.currency == filter.currency }
        .filter { filter.partyId == null || it.partyId == filter.partyId }
        .filter { debt ->
            val partyName = resolvedPartyName(partiesById[debt.partyId]).orEmpty()
            queryText.isEmpty() ||
                partyName.contains(queryText, ignoreCase = true) ||
                debt.title.contains(queryText, ignoreCase = true) ||
                debt.note.contains(queryText, ignoreCase = true)
        }
        .map { debt ->
            val party = partiesById[debt.partyId]
            val touching = eventsByDebt[debt.id].orEmpty()
            val opening = touching
                .filter { it.type in OPENING_DEBT_TYPES }
                .minWithOrNull(compareBy<DebtEventSummary> { it.date }.thenBy { it.id.toString() })
            val openingMovement = opening?.debtMovements?.firstOrNull { it.debtId == debt.id }
            val openedAtMillis = opening?.date ?: debt.openingDate
            val latest = touching.maxWithOrNull(
                compareBy<DebtEventSummary> { it.date }.thenBy { it.id.toString() },
            )
            ClosedDebtHistoryItem(
                debt = debt,
                partyId = debt.partyId,
                partyName = resolvedPartyName(party),
                partyType = party?.type,
                currency = debt.currency,
                originalAmountMinor = openingMovement?.let { abs(it.amountMinor) },
                openedAtMillis = openedAtMillis,
                openingDate = openedAtMillis?.let {
                    Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
                },
                lastActivityMillis = latest?.date,
                lastActivityDate = latest?.date?.let {
                    Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
                },
                lastActivityEventId = latest?.id,
                lastActivityType = latest?.type,
            )
        }
        .sortedWith(
            compareByDescending<ClosedDebtHistoryItem> { it.lastActivityMillis ?: Long.MIN_VALUE }
                .thenBy { it.partyName?.lowercase(Locale.ROOT).orEmpty() }
                .thenBy { it.debt.id.toString() },
        )
        .toList()
}

private val OPENING_DEBT_TYPES = setOf(
    EventType.DEBT_OPENING,
    EventType.DEBT_LEND,
    EventType.DEBT_BORROW,
)

private fun matchesCategory(kind: DebtHistoryEventKind, category: DebtHistoryCategory): Boolean =
    when (category) {
        DebtHistoryCategory.ALL -> true
        DebtHistoryCategory.REPAYMENT -> kind == DebtHistoryEventKind.REPAYMENT
        DebtHistoryCategory.OFFSET -> kind == DebtHistoryEventKind.OFFSET
        DebtHistoryCategory.WRITE_OFF -> kind == DebtHistoryEventKind.WRITE_OFF
    }

private fun historyOrder(): Comparator<DebtHistoryItem> =
    compareByDescending<DebtHistoryItem> { it.dateMillis }.thenByDescending { it.eventId.toString() }

private fun totalAmountsByCurrency(movements: List<DebtHistoryMovement>): List<DebtHistoryCurrencyAmount> {
    val totals = LinkedHashMap<String, Long>()
    for (movement in movements) {
        totals.merge(movement.currency, abs(movement.amountMinor), Long::plus)
    }
    return totals.entries
        .sortedBy { it.key }
        .map { (currency, amount) -> DebtHistoryCurrencyAmount(currency, amount) }
}
