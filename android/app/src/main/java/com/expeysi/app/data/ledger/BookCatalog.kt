package com.expeysi.app.data.ledger

import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.FinancialEvent
import java.util.UUID

/** Состояние загрузки области каталога или открытой книги для интерфейса. */
enum class LoadIssue { NO_CONNECTION, ACCESS_DENIED, ERROR }

/** Книга в том виде, в котором её показывает UI; источник — только Room. */
data class BookSummary(
    val id: UUID,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
    val deleted: Boolean,
)

/**
 * Локальный каталог книг семьи. Активная книга и открытая для чтения книга —
 * локальные состояния устройства, они не синхронизируются между участниками.
 */
data class BookCatalog(
    val active: List<BookSummary> = emptyList(),
    val archived: List<BookSummary> = emptyList(),
    val trash: List<BookSummary> = emptyList(),
    val activeBookId: UUID? = null,
    val readingBookId: UUID? = null,
    val catalogLoaded: Boolean = false,
    val catalogIssue: LoadIssue? = null,
    val bookLoaded: Boolean = false,
    val bookIssue: LoadIssue? = null,
    val accounts: List<AccountSummary> = emptyList(),
    val categories: List<CategorySummary> = emptyList(),
    val operations: List<OperationSummary> = emptyList(),
)

/** Счёт открытой книги; остаток считается по неудалённым событиям, включая архивные счета. */
data class AccountSummary(
    val id: UUID,
    val name: String,
    val currency: String,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
    val balanceMinor: Long,
    val used: Boolean,
) {
    val canDelete: Boolean get() = !used && balanceMinor == 0L
}

/** Категория открытой книги; системная роль неизменна и не архивируется. */
data class CategorySummary(
    val id: UUID,
    val name: String,
    val direction: Direction,
    val role: CategoryRole,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
    val used: Boolean,
) {
    val isSystem: Boolean get() = role != CategoryRole.NONE
    val canArchive: Boolean get() = !isSystem && !archived
    val canDelete: Boolean get() = !isSystem && !used
}

/** Движение денег по счёту в сохранённой обычной операции или переводе. */
data class OperationMovement(
    val accountId: UUID,
    val amountMinor: Long,
    val currency: String,
)

/** Распределение обычной операции или комиссия перевода по категории. */
data class OperationAllocation(
    val categoryId: UUID,
    val amountMinor: Long,
    val currency: String,
    val direction: Direction,
    val role: AllocationRole,
)

/**
 * Сохранённая операция в том виде, в котором её показывает UI. Дата — начало
 * локального дня операции в epoch millis, как в EventRow.
 */
data class OperationSummary(
    val id: UUID,
    val type: EventType,
    val date: Long,
    val note: String,
    val accountMovements: List<OperationMovement>,
    val categoryAllocations: List<OperationAllocation>,
    val updatedAt: Long,
)

internal fun BookRow.summary() = BookSummary(
    id = id,
    name = name,
    iconKey = iconKey,
    colorKey = colorKey,
    archived = archived,
    deleted = revision.deleted,
)

internal fun AccountWithBalance.summary() = AccountSummary(
    id = account.id,
    name = account.name,
    currency = account.currency,
    iconKey = account.iconKey,
    colorKey = account.colorKey,
    archived = account.archived,
    balanceMinor = balance,
    used = used,
)

internal fun CategoryWithUsage.summary() = CategorySummary(
    id = category.id,
    name = category.name,
    direction = category.direction,
    role = category.role,
    iconKey = category.iconKey,
    colorKey = category.colorKey,
    archived = category.archived,
    used = used,
)

internal fun FinancialEvent.operationSummary() = OperationSummary(
    id = header.id,
    type = type,
    date = header.date.toEpochMilli(),
    note = header.note,
    accountMovements = accountMovements.map {
        OperationMovement(
            accountId = it.accountId,
            amountMinor = it.amount.amountMinor,
            currency = it.amount.currencyCode,
        )
    },
    categoryAllocations = categoryAllocations.map {
        OperationAllocation(
            categoryId = it.categoryId,
            amountMinor = it.amount.amountMinor,
            currency = it.amount.currencyCode,
            direction = it.direction,
            role = it.role,
        )
    },
    updatedAt = header.updatedAt.toEpochMilli(),
)
