package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.core.ledger.DebtSide
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Активный долг: не закрыт, имеет текущую сторону и ненулевой остаток. */
fun DebtSummary.isActiveDebt(): Boolean = !closed && currentSide != null && balanceMinor != 0L

/** Дата открытия: [DebtSummary.openingDate] хранится как epoch millis. */
fun debtOpeningDate(debt: DebtSummary, zone: ZoneId = ZoneId.systemDefault()): LocalDate? =
    debt.openingDate?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }

/** Срок возврата: [DebtSummary.dueDate] хранится как epoch day, а не момент времени. */
fun debtDueDate(debt: DebtSummary): LocalDate? = debt.dueDate?.let(LocalDate::ofEpochDay)

/** Сколько обязательств просрочено и самая ранняя дата срока среди них. */
data class DebtOverdueSummary(
    val count: Int,
    val earliestDueDate: LocalDate?,
)

/**
 * Сводка просрочки по реальным флагам долгов. Дата срока не выдумывается:
 * если у просроченного долга её нет, остаётся только количество.
 */
fun debtOverdueSummary(debts: List<DebtSummary>): DebtOverdueSummary {
    var count = 0
    var earliest: LocalDate? = null
    for (debt in debts) {
        if (!debt.overdue) continue
        count++
        val due = debtDueDate(debt) ?: continue
        if (earliest == null || due.isBefore(earliest)) earliest = due
    }
    return DebtOverdueSummary(count = count, earliestDueDate = earliest)
}

/**
 * Итог по одной валюте. Суммы — модули текущих остатков открытых долгов,
 * не исходные суммы. Ratio нужен только для геометрии и не подменяет сумму:
 * пустая сторона получает 0, а не минимальный фиктивный размер.
 */
data class DebtCurrencyBalance(
    val currency: String,
    val receivableMinor: Long,
    val payableMinor: Long,
) {
    val netMinor: Long get() = receivableMinor - payableMinor
    val grossMinor: Long get() = receivableMinor + payableMinor
    val receivableRatio: Float get() = ratio(receivableMinor, grossMinor)
    val payableRatio: Float get() = ratio(payableMinor, grossMinor)
    val hasReceivable: Boolean get() = receivableMinor > 0L
    val hasPayable: Boolean get() = payableMinor > 0L
}

/**
 * Открытые долги одного контрагента в одной валюте. Взаимные долги не
 * сворачиваются в один net: обе стороны остаются видимыми и доступными
 * для быстрого зачёта через [DebtOffsetOption].
 *
 * [debts] — конкретные открытые обязательства секции, от старых к новым
 * (неизвестная дата открытия в конце, затем по id). [receivableDebtIds] и
 * [payableDebtIds] сохраняют тот же порядок.
 */
data class DebtCurrencySection(
    val currency: String,
    val receivableMinor: Long,
    val payableMinor: Long,
    val debts: List<DebtSummary>,
    val receivableDebtIds: List<UUID>,
    val payableDebtIds: List<UUID>,
    val oldestReceivableId: UUID?,
    val oldestPayableId: UUID?,
    val oldestDate: LocalDate?,
    val overdue: Boolean,
) {
    val netMinor: Long get() = receivableMinor - payableMinor
    val grossMinor: Long get() = receivableMinor + payableMinor
    val debtCount: Int get() = debts.size
    val mutual: Boolean get() = receivableMinor > 0L && payableMinor > 0L
    val receivableRatio: Float get() = ratio(receivableMinor, grossMinor)
    val payableRatio: Float get() = ratio(payableMinor, grossMinor)
}

/** Контрагент, сгруппированный по стабильному id; валюты внутри не неттируются между собой. */
data class DebtPartyGroup(
    val partyId: UUID,
    val partyName: String?,
    val partyType: String?,
    val initials: String,
    val currencySections: List<DebtCurrencySection>,
) {
    val debtCount: Int get() = currencySections.sumOf { it.debtCount }
    val hasActiveDebts: Boolean get() = currencySections.isNotEmpty()

    /** Есть валюта, где одновременно открыты обе стороны. */
    val hasMutualCurrency: Boolean get() = currencySections.any { it.mutual }
}

enum class DebtDirectionFilter { ALL, RECEIVABLE, PAYABLE }

/**
 * Фильтр списка долгов. Применяется к отдельным обязательствам до группировки
 * и агрегации; итоги верхней карточки [DebtDashboard.balances] не зависят от него.
 *
 * - direction, currency, counterpartyId и overdueOnly отбрасывают не подходящие долги.
 * - query обрезается; пустая строка — без поиска. Совпадение без учёта регистра
 *   с именем контрагента включает все оставшиеся долги этого контрагента,
 *   совпадение с названием или комментарием — только совпавшие долги.
 * - mutualOnly оставляет секцию только если после всех остальных фильтров
 *   (включая direction) в ней есть обе ненулевые стороны. Поэтому RECEIVABLE
 *   или PAYABLE вместе с mutualOnly дают пустой список.
 */
data class DebtListFilter(
    val direction: DebtDirectionFilter = DebtDirectionFilter.ALL,
    val currency: String? = null,
    val counterpartyId: UUID? = null,
    val mutualOnly: Boolean = false,
    val overdueOnly: Boolean = false,
    val query: String = "",
) {
    val isActive: Boolean get() = direction != DebtDirectionFilter.ALL ||
        currency != null ||
        counterpartyId != null ||
        mutualOnly ||
        overdueOnly ||
        query.isNotBlank()
}

/**
 * Модель главного экрана долгов. [balances], [availableCurrencies],
 * [primaryCurrency], [hasActiveDebts], [offsetOptions] и [actions] построены
 * по всем открытым долгам книги и не сужаются фильтром списка. [groups] —
 * отфильтрованные группы. [filter] хранится, чтобы UI мог отличить пустую
 * книгу от пустого результата фильтра.
 */
data class DebtDashboard(
    val balances: List<DebtCurrencyBalance>,
    val groups: List<DebtPartyGroup>,
    val availableCurrencies: List<String>,
    val primaryCurrency: String?,
    val hasActiveDebts: Boolean,
    val offsetOptions: List<DebtOffsetOption>,
    val actions: DebtActionAvailability,
    val filter: DebtListFilter = DebtListFilter(),
) {
    val hasVisibleDebts: Boolean get() = groups.isNotEmpty()
    val visibleDebtCount: Int get() = groups.sumOf { it.debtCount }
    val isFiltered: Boolean get() = filter.isActive
    val isFilteredEmpty: Boolean get() = isFiltered && groups.isEmpty()
}

/**
 * Доступность быстрых действий главного экрана по открытым долгам.
 * canReceive — есть открытый долг в нашу пользу (можно получить платёж),
 * canReturn — есть открытый долг, который должны мы (можно вернуть),
 * canOffset — есть оба направления. Это не ограничения формы зачёта:
 * сама форма допускает и разных контрагентов, и разные валюты.
 */
data class DebtActionAvailability(
    val canReceive: Boolean,
    val canReturn: Boolean,
    val canOffset: Boolean,
)

/**
 * Быстрый зачёт одной пары «контрагент + валюта»: обе стороны одного
 * контрагента в одной валюте. [receivableMinor] и [payableMinor] — полные
 * остатки сторон, а [receivableDebtId] и [payableDebtId] — конкретная пара
 * для одной операции сохранения. Чтобы она дала максимальную сумму, берутся
 * самые крупные обязательства каждого направления (при равенстве — более
 * ранние по дате, затем по id). Предел операции — минимум остатков именно
 * этой пары, а не минимум итогов: ядро не разрешает долю больше остатка
 * выбранного обязательства. Более широкие правила формы зачёта (другие
 * контрагенты и валюты) описаны отдельно в [canOffsetPair].
 */
data class DebtOffsetOption(
    val partyId: UUID,
    val partyName: String?,
    val partyType: String?,
    val currency: String,
    val receivableMinor: Long,
    val payableMinor: Long,
    val receivableDebtId: UUID,
    val payableDebtId: UUID,
    val receivableDebtBalanceMinor: Long = receivableMinor,
    val payableDebtBalanceMinor: Long = payableMinor,
) {
    val maxOffsetMinor: Long get() = minOf(receivableDebtBalanceMinor, payableDebtBalanceMinor)
    val grossMinor: Long get() = receivableMinor + payableMinor
    val netMinor: Long get() = receivableMinor - payableMinor

    fun allowsAmount(amountMinor: Long): Boolean = amountMinor in 1..maxOffsetMinor
}

/** Предпросмотр обычного зачёта: обе стороны уменьшаются на одну сумму, net не меняется. */
data class DebtOffsetPreview(
    val receivableAfterMinor: Long,
    val payableAfterMinor: Long,
    val remainingNetMinor: Long,
)

/**
 * Считает последствия зачёта для пары из [DebtOffsetOption] без сохранения.
 * Допустимая сумма — от 1 до [DebtOffsetOption.maxOffsetMinor] включительно.
 *
 * @throws IllegalArgumentException если сумма вне допустимого диапазона.
 */
fun previewDebtOffset(option: DebtOffsetOption, amountMinor: Long): DebtOffsetPreview {
    require(amountMinor in 1..option.maxOffsetMinor) {
        "Offset amount must be within 1..${option.maxOffsetMinor}"
    }
    val receivableAfter = option.receivableMinor - amountMinor
    val payableAfter = option.payableMinor - amountMinor
    return DebtOffsetPreview(
        receivableAfterMinor = receivableAfter,
        payableAfterMinor = payableAfter,
        remainingNetMinor = receivableAfter - payableAfter,
    )
}

/** Основная валюта: переданная, если она есть среди открытых долгов, иначе первая по коду. */
fun debtPrimaryCurrency(
    availableCurrencies: Collection<String>,
    preferredCurrency: String?,
): String? {
    val available = availableCurrencies.toSet()
    return preferredCurrency?.takeIf { it in available } ?: available.minOrNull()
}

fun debtCurrencyBalances(
    debts: List<DebtSummary>,
    preferredCurrency: String? = null,
): List<DebtCurrencyBalance> = debtBalancesByCurrency(debts.filter { it.isActiveDebt() }, preferredCurrency)

/**
 * Главная модель долгов. [preferredCurrency] — выбранная пользователем валюта;
 * если её нет среди открытых долгов, используется первая по коду. Секции и
 * группы сортируются относительно этой основной валюты.
 */
fun buildDebtDashboard(
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    preferredCurrency: String? = null,
    filter: DebtListFilter = DebtListFilter(),
    zone: ZoneId = ZoneId.systemDefault(),
): DebtDashboard {
    val open = debts.filter { it.isActiveDebt() }
    val partiesById = parties.associateBy { it.id }
    val availableCurrencies = orderedCurrencies(open.map { it.currency }, preferredCurrency)
    val primaryCurrency = debtPrimaryCurrency(availableCurrencies, preferredCurrency)
    return DebtDashboard(
        balances = debtBalancesByCurrency(open, primaryCurrency),
        groups = debtGroups(
            openDebts = open,
            partiesById = partiesById,
            filter = filter,
            selectedCurrency = primaryCurrency,
            zone = zone,
        ),
        availableCurrencies = availableCurrencies,
        primaryCurrency = primaryCurrency,
        hasActiveDebts = open.isNotEmpty(),
        offsetOptions = buildDebtOffsetOptions(open, parties, primaryCurrency),
        actions = debtActionAvailability(open),
        filter = filter,
    )
}

/** Только отфильтрованные и сгруппированные строки списка, без глобальных итогов. */
fun buildDebtPartyGroups(
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    preferredCurrency: String? = null,
    filter: DebtListFilter = DebtListFilter(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<DebtPartyGroup> {
    val open = debts.filter { it.isActiveDebt() }
    val selectedCurrency = debtPrimaryCurrency(open.map { it.currency }, preferredCurrency)
    return debtGroups(
        openDebts = open,
        partiesById = parties.associateBy { it.id },
        filter = filter,
        selectedCurrency = selectedCurrency,
        zone = zone,
    )
}

/**
 * Варианты быстрого зачёта «тот же контрагент, та же валюта». [partyId]
 * сужает список до одного контрагента (для экрана контрагента). Сортировка:
 * выбранная валюта первой, затем maxOffset по убыванию, имя, код валюты, id.
 */
fun buildDebtOffsetOptions(
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    preferredCurrency: String? = null,
    partyId: UUID? = null,
): List<DebtOffsetOption> {
    val partiesById = parties.associateBy { it.id }
    val open = debts.filter { it.isActiveDebt() && (partyId == null || it.partyId == partyId) }
    return open.groupBy { it.partyId to it.currency }
        .mapNotNull { (key, rows) ->
            val receivable = rows.filter { it.currentSide == DebtSide.RECEIVABLE }
            val payable = rows.filter { it.currentSide == DebtSide.PAYABLE }
            if (receivable.isEmpty() || payable.isEmpty()) return@mapNotNull null
            val party = partiesById[key.first]
            val receivableDebt = largestDebt(receivable)
            val payableDebt = largestDebt(payable)
            DebtOffsetOption(
                partyId = key.first,
                partyName = resolvedPartyName(party),
                partyType = party?.type,
                currency = key.second,
                receivableMinor = receivable.sumOf { abs(it.balanceMinor) },
                payableMinor = payable.sumOf { abs(it.balanceMinor) },
                receivableDebtId = receivableDebt.id,
                payableDebtId = payableDebt.id,
                receivableDebtBalanceMinor = abs(receivableDebt.balanceMinor),
                payableDebtBalanceMinor = abs(payableDebt.balanceMinor),
            )
        }
        .sortedWith(
            compareBy<DebtOffsetOption> { if (it.currency == preferredCurrency) 0 else 1 }
                .thenByDescending { it.maxOffsetMinor }
                .thenBy { it.partyName?.lowercase(Locale.ROOT).orEmpty() }
                .thenBy { it.currency }
                .thenBy { it.partyId.toString() },
        )
}

/** Есть ли в книге хотя бы одна открытая позиция каждого направления (в любых валютах). */
fun canAnyOffset(debts: List<DebtSummary>): Boolean = debtActionAvailability(debts).canOffset

/** Есть ли у контрагента открытые позиции обоих направлений (включая разные валюты). */
fun canPartyOffset(debts: List<DebtSummary>, partyId: UUID): Boolean {
    val open = debts.filter { it.partyId == partyId && it.isActiveDebt() }
    return open.any { it.currentSide == DebtSide.RECEIVABLE } &&
        open.any { it.currentSide == DebtSide.PAYABLE }
}

/**
 * Общие правила зачёта двух разных долгов: оба открыты и направления
 * противоположны. Контрагенты и валюты могут различаться — это разрешает
 * форма зачёта. Для быстрой пары «один контрагент + одна валюта» используйте
 * [DebtOffsetOption].
 */
fun canOffsetPair(first: DebtSummary, second: DebtSummary): Boolean {
    if (first.id == second.id) return false
    if (!first.isActiveDebt() || !second.isActiveDebt()) return false
    val firstSide = first.currentSide ?: return false
    val secondSide = second.currentSide ?: return false
    return firstSide != secondSide
}

/** Доступность действий главного экрана по всем открытым долгам. */
fun debtActionAvailability(debts: List<DebtSummary>): DebtActionAvailability {
    val open = debts.filter { it.isActiveDebt() }
    val hasReceivable = open.any { it.currentSide == DebtSide.RECEIVABLE }
    val hasPayable = open.any { it.currentSide == DebtSide.PAYABLE }
    return DebtActionAvailability(
        canReceive = hasReceivable,
        canReturn = hasPayable,
        canOffset = hasReceivable && hasPayable,
    )
}

/** Имя контрагента для показа: обрезанное; пустое или отсутствующее — null. */
internal fun resolvedPartyName(party: PartySummary?): String? =
    party?.name?.trim()?.takeIf { it.isNotEmpty() }

/** Валюты: выбранная первой, затем по коду; без повторов. */
internal fun orderedCurrencies(
    currencies: Collection<String>,
    preferredCurrency: String?,
): List<String> = currencies.distinct().sortedWith(
    compareBy<String> { if (it == preferredCurrency) 0 else 1 }.thenBy { it },
)

/** Итоги по валютам для уже отфильтрованных открытых долгов. */
internal fun debtBalancesByCurrency(
    openDebts: List<DebtSummary>,
    preferredCurrency: String?,
): List<DebtCurrencyBalance> = openDebts.groupBy { it.currency }
    .map { (currency, rows) ->
        DebtCurrencyBalance(
            currency = currency,
            receivableMinor = rows.filter { it.currentSide == DebtSide.RECEIVABLE }
                .sumOf { abs(it.balanceMinor) },
            payableMinor = rows.filter { it.currentSide == DebtSide.PAYABLE }
                .sumOf { abs(it.balanceMinor) },
        )
    }
    .sortedWith(
        compareBy<DebtCurrencyBalance> { if (it.currency == preferredCurrency) 0 else 1 }
            .thenBy { it.currency },
    )

/** Самый старый долг: известная дата открытия раньше, при равенстве — меньший id. */
internal fun oldestDebt(rows: List<DebtSummary>): DebtSummary = rows.minWith(
    compareBy<DebtSummary> { it.openingDate ?: Long.MAX_VALUE }.thenBy { it.id.toString() },
)

/** Самый крупный долг направления: максимум суммы, затем более старый, затем id. */
private fun largestDebt(rows: List<DebtSummary>): DebtSummary = rows.sortedWith(
    compareByDescending<DebtSummary> { abs(it.balanceMinor) }
        .thenBy { it.openingDate ?: Long.MAX_VALUE }
        .thenBy { it.id.toString() },
).first()

private fun ratio(part: Long, total: Long): Float =
    if (total > 0L) part.toFloat() / total.toFloat() else 0f

private fun debtGroups(
    openDebts: List<DebtSummary>,
    partiesById: Map<UUID, PartySummary>,
    filter: DebtListFilter,
    selectedCurrency: String?,
    zone: ZoneId,
): List<DebtPartyGroup> {
    val query = filter.query.trim()
    val filtered = openDebts.asSequence()
        .filter { debt ->
            when (filter.direction) {
                DebtDirectionFilter.ALL -> true
                DebtDirectionFilter.RECEIVABLE -> debt.currentSide == DebtSide.RECEIVABLE
                DebtDirectionFilter.PAYABLE -> debt.currentSide == DebtSide.PAYABLE
            } &&
                (filter.currency == null || debt.currency == filter.currency) &&
                (filter.counterpartyId == null || debt.partyId == filter.counterpartyId) &&
                (!filter.overdueOnly || debt.overdue)
        }
        .filter { debt ->
            query.isEmpty() ||
                partiesById[debt.partyId]?.name.orEmpty().contains(query, ignoreCase = true) ||
                debt.title.contains(query, ignoreCase = true) ||
                debt.note.contains(query, ignoreCase = true)
        }
        .toList()

    return filtered.groupBy { it.partyId }
        .mapNotNull { (partyId, partyDebts) ->
            val party = partiesById[partyId]
            val name = resolvedPartyName(party)
            val sections = partyDebts.groupBy { it.currency }
                .mapNotNull { (currency, rows) ->
                    val sortedRows = rows.sortedWith(
                        compareBy<DebtSummary> { it.openingDate ?: Long.MAX_VALUE }
                            .thenBy { it.id.toString() },
                    )
                    val receivable = sortedRows.filter { it.currentSide == DebtSide.RECEIVABLE }
                    val payable = sortedRows.filter { it.currentSide == DebtSide.PAYABLE }
                    val receivableMinor = receivable.sumOf { abs(it.balanceMinor) }
                    val payableMinor = payable.sumOf { abs(it.balanceMinor) }
                    if (filter.mutualOnly && (receivableMinor == 0L || payableMinor == 0L)) {
                        return@mapNotNull null
                    }
                    DebtCurrencySection(
                        currency = currency,
                        receivableMinor = receivableMinor,
                        payableMinor = payableMinor,
                        debts = sortedRows,
                        receivableDebtIds = receivable.map { it.id },
                        payableDebtIds = payable.map { it.id },
                        oldestReceivableId = receivable.firstOrNull()?.id,
                        oldestPayableId = payable.firstOrNull()?.id,
                        oldestDate = sortedRows.mapNotNull { debtOpeningDate(it, zone) }.minOrNull(),
                        overdue = sortedRows.any { it.overdue },
                    )
                }
                .sortedWith(
                    compareBy<DebtCurrencySection> { if (it.currency == selectedCurrency) 0 else 1 }
                        .thenBy { it.currency },
                )
            if (sections.isEmpty()) return@mapNotNull null
            DebtPartyGroup(
                partyId = partyId,
                partyName = name,
                partyType = party?.type,
                initials = HomeDebts.debtInitials(name),
                currencySections = sections,
            )
        }
        .sortedWith(
            // Сначала группы с основной валютой; внутри — по модулю net этой валюты.
            // Дальше сравниваются только коды «лучшей» валюты и имя: суммы разных
            // валют между собой не сравниваются.
            compareBy<DebtPartyGroup> { group ->
                if (group.currencySections.any { it.currency == selectedCurrency }) 0 else 1
            }
                .thenByDescending { group ->
                    group.currencySections.firstOrNull { it.currency == selectedCurrency }
                        ?.let { abs(it.netMinor) } ?: 0L
                }
                .thenBy { group -> group.currencySections.first().currency }
                .thenBy { group -> group.partyName?.lowercase(Locale.ROOT).orEmpty() }
                .thenBy { group -> group.partyId.toString() },
        )
}
