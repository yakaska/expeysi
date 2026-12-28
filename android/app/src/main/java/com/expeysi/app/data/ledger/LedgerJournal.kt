package com.expeysi.app.data.ledger

import androidx.room.withTransaction
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Direction
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

internal const val REPORT_FILTER = """
 WHERE e.book=:book AND e.deleted=0 AND e.date>=:start AND e.date<:end
 AND (:transfers=0 OR e.type='TRANSFER')
"""

// Сторона комиссии определяется знаком движения, в том числе при одной валюте.
internal const val SIDE = """
 (:accountFilter = 0 OR EXISTS (
 SELECT 1 FROM CashRow m WHERE m.book=e.book AND m.eventId=e.id AND m.accountId IN (:accounts)
 AND (a.role='REGULAR' OR (a.role='SOURCE_FEE' AND m.amount<0) OR (a.role='TARGET_FEE' AND m.amount>0))))
"""

internal const val JOURNAL_FILTER = "FROM EventRow e " + REPORT_FILTER + """
 AND (:currency IS NULL OR EXISTS (SELECT 1 FROM CashRow c WHERE c.book=e.book AND c.eventId=e.id AND c.currency=:currency)
 OR (NOT EXISTS (SELECT 1 FROM CashRow c WHERE c.book=e.book AND c.eventId=e.id) AND (
 EXISTS (SELECT 1 FROM AllocationRow p WHERE p.book=e.book AND p.eventId=e.id AND p.currency=:currency)
 OR EXISTS (SELECT 1 FROM ClaimRow d WHERE d.book=e.book AND d.eventId=e.id AND d.currency=:currency))))
 AND (:accountFilter = 0 OR EXISTS (SELECT 1 FROM CashRow c WHERE c.book=e.book AND c.eventId=e.id AND c.accountId IN (:accounts)))
 AND ((:categoryFilter = 0 AND :direction IS NULL) OR EXISTS (SELECT 1 FROM AllocationRow a WHERE a.book=e.book AND a.eventId=e.id AND (:currency IS NULL OR a.currency=:currency) AND (:categoryFilter = 0 OR a.categoryId IN (:categories)) AND (:direction IS NULL OR a.direction=:direction) AND
""" + SIDE + "))"

private val EMPTY_FILTER_ID = UUID(0L, 0L)

data class TransferTotal(val currency: String, val outgoing: Boolean, val total: Long)

data class JournalFilter(
    val book: UUID,
    val first: LocalDate? = null,
    val last: LocalDate? = null,
    val account: UUID? = null,
    val category: UUID? = null,
    val transfers: Boolean = false,
    val direction: Direction? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
    val currency: String? = null,
    val summaryOnly: Boolean = false,
    val groupAccounts: Boolean = false,
    val feedOnly: Boolean = false,
    val accounts: Set<UUID> = emptySet(),
    val categories: Set<UUID> = emptySet(),
    val countOperations: Boolean = false,
) {
    init {
        require((first == null && last == null) || (first != null && last != null && !last.isBefore(first)))
    }
    fun midnight(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val accountIds: Set<UUID> get() = accounts.ifEmpty { setOfNotNull(account) }
    val categoryIds: Set<UUID> get() = categories.ifEmpty { setOfNotNull(category) }
    val start = first?.let(::midnight) ?: Long.MIN_VALUE
    val end = last?.plusDays(1)?.let(::midnight) ?: Long.MAX_VALUE
    val previousStart = if (first != null && last != null) midnight(first.minusDays(last.toEpochDay() - first.toEpochDay() + 1)) else null
}

data class JournalCursor(val date: Long, val id: UUID)
data class AccountActivity(val accountId: UUID, val currency: String, val net: Long)

data class CategoryCount(val categoryId: UUID, val currency: String, val direction: Direction, val operations: Int)

data class JournalPage(
    val filter: JournalFilter,
    val totals: List<CategoryTotal>,
    val previous: List<CategoryTotal>,
    val transfers: List<TransferTotal>,
    val daily: Map<LocalDate, List<CategoryTotal>>,
    val entries: List<DebtEventSummary>,
    val next: JournalCursor?,
    val activity: List<AccountActivity> = emptyList(),
    val counts: Map<CategoryKey, Int> = emptyMap(),
    val operationCount: Int? = null,
)

internal fun LedgerDao.project(
    book: UUID,
    events: List<EventRow>,
    accounts: Set<UUID> = emptySet(),
    categories: Set<UUID> = emptySet(),
    currency: String? = null,
): List<DebtEventSummary> {
    if (events.isEmpty()) return emptyList()
    val ids = events.map { it.id }
    val cash = pageCash(book, ids).groupBy { it.eventId }
    val parts = pageParts(book, ids).groupBy { it.eventId }
    val claims = pageClaims(book, ids).groupBy { it.eventId }
    return events.map { e ->
        val allMoves = cash[e.id].orEmpty()
        val allParts = parts[e.id].orEmpty()
        val moves = allMoves.filter { accounts.isEmpty() || it.accountId in accounts }
        val allocations = allParts.filter { p ->
            (currency == null || p.currency == currency) &&
                (categories.isEmpty() || p.categoryId in categories) &&
                (
                    accounts.isEmpty() ||
                        moves.any { m ->
                            when (p.role) {
                                AllocationRole.REGULAR -> true
                                AllocationRole.SOURCE_FEE -> m.amount < 0
                                AllocationRole.TARGET_FEE -> m.amount > 0
                            }
                        }
                    )
        }
        DebtEventSummary(
            e.id,
            e.type,
            e.date,
            e.note,
            moves.map { OperationMovement(it.accountId, it.amount, it.currency) },
            allocations.map { OperationAllocation(it.categoryId, it.amount, it.currency, it.direction, it.role) },
            claims[e.id].orEmpty().map { DebtMovementSummary(it.debtId, it.amount, it.currency) },
            e.revision.updatedAt,
            searchAccountIds = allMoves.mapTo(mutableSetOf()) { it.accountId },
            searchCategoryIds = allParts.mapTo(mutableSetOf()) { it.categoryId },
            allCategoryAllocations = allParts.map {
                OperationAllocation(it.categoryId, it.amount, it.currency, it.direction, it.role)
            },
            allAccountMovements = allMoves.map {
                OperationMovement(it.accountId, it.amount, it.currency)
            },
        )
    }
}

internal suspend fun LedgerDatabase.journal(filter: JournalFilter, cursor: JournalCursor? = null, size: Int = 50) = withTransaction {
    require(size in 1..200)
    val dao = dao()
    with(filter) {
        val filterAccounts = accountIds
        val filterCategories = categoryIds
        val accountList = filterAccounts.toList().ifEmpty { listOf(EMPTY_FILTER_ID) }
        val categoryList = filterCategories.toList().ifEmpty { listOf(EMPTY_FILTER_ID) }
        val accountFilter = if (filterAccounts.isEmpty()) 0 else 1
        val categoryFilter = if (filterCategories.isEmpty()) 0 else 1
        val rows = if (summaryOnly) {
            emptyList()
        } else {
            dao.history(
                book,
                start,
                end,
                accountList,
                accountFilter,
                categoryList,
                categoryFilter,
                transfers,
                direction,
                cursor?.date,
                cursor?.id,
                size + 1,
                currency,
            )
        }
        val entries = dao.project(book, rows.take(size), filterAccounts, filterCategories, currency)
        fun summary(a: Long, b: Long) = dao.reportTotals(
            book,
            a,
            b,
            accountList,
            accountFilter,
            categoryList,
            categoryFilter,
            transfers,
            direction,
            currency,
        )
        val operationCount = if (countOperations && !feedOnly) {
            dao.journalCount(
                book,
                start,
                end,
                accountList,
                accountFilter,
                categoryList,
                categoryFilter,
                transfers,
                direction,
                currency,
            )
        } else {
            null
        }
        // Шапка охватывает и записи за пределами видимой страницы того же дня.
        val days = entries.map { java.time.Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate() }.distinct()
        JournalPage(
            filter,
            if (feedOnly) emptyList() else summary(start, end),
            previousStart?.takeUnless { summaryOnly }?.let { summary(it, start) } ?: emptyList(),
            if (transfers && filterCategories.isEmpty()) {
                dao.transferTotals(book, start, end, accountList, accountFilter, currency)
            } else {
                emptyList()
            },
            days.associateWith { summary(midnight(it), midnight(it.plusDays(1))) },
            entries,
            if (rows.size > size) entries.last().let { JournalCursor(it.date, it.id) } else null,
            if (groupAccounts) {
                dao.accountActivity(
                    book,
                    start,
                    end,
                    accountList,
                    accountFilter,
                    categoryList,
                    categoryFilter,
                    transfers,
                    direction,
                    currency,
                )
            } else {
                emptyList()
            },
            if (summaryOnly && !groupAccounts) {
                dao.categoryCounts(
                    book,
                    start,
                    end,
                    accountList,
                    accountFilter,
                    categoryList,
                    categoryFilter,
                    transfers,
                    direction,
                    currency,
                ).associate { CategoryKey(it.categoryId, it.direction, it.currency) to it.operations }
            } else {
                emptyMap()
            },
            operationCount,
        )
    }
}

data class CurrentTotals(val cash: Map<String, Long>, val receivable: Map<String, Long>, val payable: Map<String, Long>)

fun BookCatalog.currentTotals(account: UUID?): CurrentTotals {
    val cash = accounts.filter { account == null || it.id == account }.groupBy { it.currency }.mapValues { (_, rows) -> rows.sumOf { it.balanceMinor } }
    val values = debts.filter { account == null && !it.closed }
    return CurrentTotals(
        cash,
        values.filter { it.balanceMinor > 0 }.groupBy { it.currency }.mapValues { (_, rows) -> rows.sumOf { it.balanceMinor } },
        values.filter { it.balanceMinor < 0 }.groupBy { it.currency }.mapValues { (_, rows) -> rows.sumOf { -it.balanceMinor } },
    )
}

fun List<CategoryTotal>.amounts() = groupBy { it.direction to it.currency }.mapValues { (_, rows) -> rows.sumOf { it.total } }

data class CategoryKey(val categoryId: UUID, val direction: Direction, val currency: String)

data class CategoryComparison(val key: CategoryKey, val current: Long, val previous: Long, val fraction: Float)

fun JournalPage.comparisonRows(compare: Boolean): List<CategoryComparison> {
    val amounts = totals.amounts()
    val current = totals.associate { CategoryKey(it.categoryId, it.direction, it.currency) to it.total }
    val prior = if (compare) previous.associate { CategoryKey(it.categoryId, it.direction, it.currency) to it.total } else emptyMap()
    return (current.keys + prior.keys).map { key ->
        val amount = current[key] ?: 0L
        val total = amounts[key.direction to key.currency] ?: 0L
        CategoryComparison(key, amount, prior[key] ?: 0L, if (total == 0L) 0f else amount.toFloat() / total)
    }.sortedWith(compareBy<CategoryComparison> { it.key.currency }.thenByDescending { it.current })
}
