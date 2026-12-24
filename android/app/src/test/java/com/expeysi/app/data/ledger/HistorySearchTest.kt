package com.expeysi.app.data.ledger

import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class HistorySearchTest {

    private val accountId = UUID.randomUUID()
    private val otherAccountId = UUID.randomUUID()
    private val categoryId = UUID.randomUUID()
    private val otherCategoryId = UUID.randomUUID()
    private val partyId = UUID.randomUUID()
    private val debtId = UUID.randomUUID()
    private val account = AccountSummary(
        id = accountId,
        name = "Наличные",
        currency = "RUB",
        iconKey = "payments",
        colorKey = "green",
        archived = false,
        balanceMinor = 0L,
        used = true,
    )
    private val category = CategorySummary(
        id = categoryId,
        name = "Продукты",
        direction = Direction.EXPENSE,
        role = CategoryRole.NONE,
        iconKey = "restaurant",
        colorKey = "orange",
        archived = false,
        used = true,
    )
    private val party = PartySummary(
        id = partyId,
        name = "Иван Петров",
        type = "person",
        note = "",
        archived = false,
    )
    private val debt = DebtSummary(
        id = debtId,
        partyId = partyId,
        currency = "RUB",
        originalSide = DebtSide.RECEIVABLE,
        title = "",
        dueDate = null,
        note = "",
        balanceMinor = 100_0000L,
        partial = false,
        overdue = false,
        closed = false,
        currentSide = DebtSide.RECEIVABLE,
        openingDate = 1L,
    )
    private val catalog = BookCatalog(
        accounts = listOf(account, account.copy(id = otherAccountId, name = "Карта")),
        categories = listOf(category, category.copy(id = otherCategoryId, name = "Транспорт")),
        parties = listOf(party),
        debts = listOf(debt),
    )

    private fun entry(
        note: String = "",
        accountId: UUID? = null,
        categoryId: UUID? = null,
        debtId: UUID? = null,
        allocations: List<OperationAllocation> = emptyList(),
    ) = DebtEventSummary(
        id = UUID.randomUUID(),
        type = EventType.EXPENSE,
        date = 0L,
        note = note,
        accountMovements = accountId?.let { listOf(OperationMovement(it, -100_0000L, "RUB")) }.orEmpty(),
        categoryAllocations = allocations + categoryId?.let {
            listOf(OperationAllocation(it, 100_0000L, "RUB", Direction.EXPENSE, AllocationRole.REGULAR))
        }.orEmpty(),
        debtMovements = debtId?.let { listOf(DebtMovementSummary(it, 100_0000L, "RUB")) }.orEmpty(),
        updatedAt = 0L,
    )

    @Test
    fun `blank query matches everything`() {
        assertTrue(historyEntryMatches(entry(note = "Кофе"), catalog, "   "))
    }

    @Test
    fun `matches note category account and counterparty ignoring case`() {
        assertTrue(historyEntryMatches(entry(note = "Покупка в АПТЕКЕ"), catalog, "аптек"))
        assertTrue(historyEntryMatches(entry(categoryId = categoryId), catalog, "ПРОДУКТ"))
        assertTrue(historyEntryMatches(entry(accountId = accountId), catalog, "налич"))
        assertTrue(historyEntryMatches(entry(debtId = debtId), catalog, "пЕТРОВ"))
    }

    @Test
    fun `unrelated query does not match`() {
        assertFalse(historyEntryMatches(entry(note = "Кофе", accountId = accountId, categoryId = categoryId), catalog, "такси"))
    }

    @Test
    fun `search uses all event references when the visible projection is narrowed`() {
        val projected = entry(accountId = accountId, categoryId = categoryId).copy(
            searchAccountIds = setOf(accountId, otherAccountId),
            searchCategoryIds = setOf(categoryId, otherCategoryId),
        )

        assertTrue(historyEntryMatches(projected, catalog, "карта"))
        assertTrue(historyEntryMatches(projected, catalog, "транспорт"))
    }

    @Test
    fun `matched entries total allocations by category direction and currency`() {
        val first = entry(
            allocations = listOf(
                OperationAllocation(categoryId, 120_0000L, "RUB", Direction.EXPENSE, AllocationRole.REGULAR),
                OperationAllocation(categoryId, 15_0000L, "RUB", Direction.EXPENSE, AllocationRole.SOURCE_FEE),
                OperationAllocation(categoryId, 2_0000L, "USD", Direction.INCOME, AllocationRole.REGULAR),
            ),
        )
        val second = entry(
            allocations = listOf(
                OperationAllocation(categoryId, 80_0000L, "RUB", Direction.EXPENSE, AllocationRole.REGULAR),
            ),
        )

        val totals = listOf(first, second).allocationTotals()

        assertEquals(2, totals.size)
        assertEquals(
            215_0000L,
            totals.single { it.direction == Direction.EXPENSE && it.currency == "RUB" }.total,
        )
        assertEquals(
            2_0000L,
            totals.single { it.direction == Direction.INCOME && it.currency == "USD" }.total,
        )
    }
}
