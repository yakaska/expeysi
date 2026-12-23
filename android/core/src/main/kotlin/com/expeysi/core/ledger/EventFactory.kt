package com.expeysi.core.ledger

import java.util.UUID

data class AllocationPart(val categoryId: UUID, val amount: LedgerMoney)

/** Снимок нужных для команды справочников и активных начальных событий по счетам. */
class EventFactory(
    internal val ledgerId: UUID,
    accounts: Collection<LedgerAccount>,
    categories: Collection<LedgerCategory>,
    private val openingByAccount: Map<UUID, UUID> = emptyMap(),
    debts: Collection<Debt> = emptyList(),
) {
    private val accountsById = accounts.associateBy { it.id }
    internal val categoriesById = categories.associateBy { it.id }

    internal val debtsById = debts.associateBy { it.id }

    init {
        ensure(debtsById.size == debts.size, LedgerError.DUPLICATE_ID)
        ensure(debts.all { it.ledgerId == ledgerId }, LedgerError.WRONG_LEDGER)
        ensure(accountsById.size == accounts.size && categoriesById.size == categories.size, LedgerError.DUPLICATE_ID)
        ensure(accounts.all { it.ledgerId == ledgerId } && categories.all { it.ledgerId == ledgerId }, LedgerError.WRONG_LEDGER)
    }

    /** Собираем хранимую версию целиком, сохраняя исходные идентификаторы строк. */
    fun restore(
        header: EventHeader,
        type: EventType,
        movements: List<AccountMovement>,
        allocations: List<CategoryAllocation>,
        claims: List<DebtMovement>,
    ): FinancialEvent = validate(
        FinancialEvent(header, type, movements.toList(), allocations.toList(), claims.toList()),
        historical = true,
    )

    fun opening(header: EventHeader, accountId: UUID, amount: LedgerMoney): FinancialEvent = validate(FinancialEvent(header, EventType.OPENING_BALANCE, listOf(AccountMovement(accountId, amount))))

    fun income(header: EventHeader, accountId: UUID, amount: LedgerMoney, categoryId: UUID): FinancialEvent = income(header, accountId, amount, listOf(AllocationPart(categoryId, amount)))

    fun expense(header: EventHeader, accountId: UUID, amount: LedgerMoney, categoryId: UUID): FinancialEvent = expense(header, accountId, amount, listOf(AllocationPart(categoryId, amount)))

    fun income(header: EventHeader, accountId: UUID, amount: LedgerMoney, parts: List<AllocationPart>): FinancialEvent = regular(header, accountId, amount, parts, Direction.INCOME)

    fun expense(header: EventHeader, accountId: UUID, amount: LedgerMoney, parts: List<AllocationPart>): FinancialEvent = regular(header, accountId, amount, parts, Direction.EXPENSE)

    private fun regular(
        header: EventHeader,
        accountId: UUID,
        amount: LedgerMoney,
        parts: List<AllocationPart>,
        direction: Direction,
    ): FinancialEvent {
        ensure(amount.amountMinor > 0, LedgerError.INVALID_AMOUNT)
        val income = direction == Direction.INCOME
        return validate(
            FinancialEvent(
                header,
                if (income) EventType.INCOME else EventType.EXPENSE,
                listOf(AccountMovement(accountId, if (income) amount else -amount)),
                parts.map { CategoryAllocation(it.categoryId, it.amount, direction) },
            ),
        )
    }

    fun transfer(
        header: EventHeader,
        sourceAccountId: UUID,
        targetAccountId: UUID,
        exchange: Exchange,
        sourceFee: LedgerMoney = LedgerMoney(0, exchange.source.currencyCode),
        targetFee: LedgerMoney = LedgerMoney(0, exchange.target.currencyCode),
    ): FinancialEvent {
        ensure(sourceFee.amountMinor >= 0 && targetFee.amountMinor in 0 until exchange.target.amountMinor, LedgerError.INVALID_FEE)
        val debit = -(exchange.source + sourceFee)
        val credit = exchange.target - targetFee
        val fees = buildList {
            if (sourceFee.amountMinor > 0) add(fee(sourceFee, AllocationRole.SOURCE_FEE))
            if (targetFee.amountMinor > 0) add(fee(targetFee, AllocationRole.TARGET_FEE))
        }
        return validate(
            FinancialEvent(
                header,
                EventType.TRANSFER,
                listOf(AccountMovement(sourceAccountId, debit), AccountMovement(targetAccountId, credit)),
                fees,
            ),
        )
    }

    private fun fee(amount: LedgerMoney, role: AllocationRole): CategoryAllocation {
        val category = categoriesById.values.singleOrNull { it.role == CategoryRole.TRANSFER_FEE }
            ?: throw LedgerException(LedgerError.INVALID_CATEGORY)
        return CategoryAllocation(category.id, amount, Direction.EXPENSE, role)
    }

    /** Общая проверка для команд и входящих данных. Архивная ссылка допустима в сохранённой истории. */
    fun validate(event: FinancialEvent, historical: Boolean = false): FinancialEvent {
        val header = event.header
        ensure(header.ledgerId == ledgerId, LedgerError.WRONG_LEDGER)
        ensure(header.createdBy.isNotBlank() && header.updatedBy.isNotBlank(), LedgerError.INVALID_SHAPE)
        ensure(header.note.codePointCount(0, header.note.length) <= 500, LedgerError.COMMENT_TOO_LONG)
        if (event.type in setOf(EventType.INCOME, EventType.EXPENSE, EventType.OPENING_BALANCE, EventType.TRANSFER)) {
            ensure(event.debtMovements.isEmpty(), LedgerError.INVALID_SHAPE)
        }
        val ids = mutableSetOf(header.id)
        for (movement in event.accountMovements) {
            ensure(ids.add(movement.id), LedgerError.DUPLICATE_ID)
            val account = accountsById[movement.accountId] ?: throw LedgerException(LedgerError.UNKNOWN_REFERENCE)
            ensure(historical || !account.archived, LedgerError.ARCHIVED_REFERENCE)
            ensure(movement.amount.currencyCode == account.currencyCode, LedgerError.CURRENCY_MISMATCH)
            ensure(movement.amount.amountMinor != 0L, LedgerError.INVALID_AMOUNT)
        }
        for (part in event.categoryAllocations) {
            ensure(ids.add(part.id), LedgerError.DUPLICATE_ID)
            val category = categoriesById[part.categoryId] ?: throw LedgerException(LedgerError.UNKNOWN_REFERENCE)
            ensure(historical || !category.archived, LedgerError.ARCHIVED_REFERENCE)
            ensure(part.amount.amountMinor > 0, LedgerError.INVALID_AMOUNT)
            ensure(part.direction == category.direction, LedgerError.INVALID_CATEGORY)
            if (event.type == EventType.TRANSFER) {
                ensure(category.role == CategoryRole.TRANSFER_FEE && part.direction == Direction.EXPENSE, LedgerError.INVALID_CATEGORY)
            }
        }
        when (event.type) {
            EventType.TRANSFER -> event.exchange()
            EventType.OPENING_BALANCE -> {
                val movement = event.accountMovements.singleOrNull() ?: throw LedgerException(LedgerError.INVALID_SHAPE)
                ensure(event.categoryAllocations.isEmpty(), LedgerError.INVALID_SHAPE)
                val previous = openingByAccount[movement.accountId]
                ensure(header.deleted || previous == null || previous == header.id, LedgerError.DUPLICATE_OPENING)
            }
            EventType.INCOME, EventType.EXPENSE -> validateRegular(event)
            else -> event.validateDebtShape(debtsById, ids)
        }
        return event
    }

    private fun validateRegular(event: FinancialEvent) {
        val amount = event.accountMovements.singleOrNull()?.amount ?: throw LedgerException(LedgerError.INVALID_SHAPE)
        val direction = if (event.type == EventType.INCOME) Direction.INCOME else Direction.EXPENSE
        val expected = if (direction == Direction.INCOME) amount else -amount
        ensure(expected.amountMinor > 0, LedgerError.INVALID_AMOUNT)
        val parts = event.categoryAllocations
        ensure(parts.isNotEmpty(), LedgerError.INVALID_SHAPE)
        ensure(parts.all { it.direction == direction && it.role == AllocationRole.REGULAR }, LedgerError.INVALID_CATEGORY)
        val total = LedgerMoney.sum(amount.currencyCode, parts.asSequence().map { it.amount })
        ensure(total == expected, LedgerError.ALLOCATION_MISMATCH)
    }
}
