package com.expeysi.app.data.ledger

/** Совпадает ли запись с поиском по заметке, категории, счёту или контрагенту. */
internal fun historyEntryMatches(entry: DebtEventSummary, catalog: BookCatalog, query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    if (entry.note.contains(needle, ignoreCase = true)) return true

    val categoryIds = entry.searchCategoryIds
    if (catalog.categories.any { it.id in categoryIds && it.name.contains(needle, ignoreCase = true) }) return true

    val accountIds = entry.searchAccountIds
    if (catalog.accounts.any { it.id in accountIds && it.name.contains(needle, ignoreCase = true) }) return true

    val debtIds = entry.debtMovements.mapTo(mutableSetOf()) { it.debtId }
    val partyIds = catalog.debts.filter { it.id in debtIds }.mapTo(mutableSetOf()) { it.partyId }
    return catalog.parties.any { it.id in partyIds && it.name.contains(needle, ignoreCase = true) }
}

/** Суммы распределений найденных записей по тем же правилам, что и в отчёте. */
internal fun Iterable<DebtEventSummary>.allocationTotals(): List<CategoryTotal> =
    flatMap { it.categoryAllocations }
        .groupBy { Triple(it.categoryId, it.direction, it.currency) }
        .map { (key, rows) ->
            CategoryTotal(
                categoryId = key.first,
                direction = key.second,
                currency = key.third,
                total = rows.sumOf { it.amountMinor },
            )
        }
