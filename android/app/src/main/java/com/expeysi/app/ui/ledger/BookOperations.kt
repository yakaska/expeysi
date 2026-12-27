package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.OperationSummary
import com.expeysi.core.ledger.EventType

/** Операцию с архивным счётом/категорией можно удалить, но не редактировать. */
internal fun operationEditable(
    operation: OperationSummary,
    accounts: List<AccountSummary>,
    categories: List<CategorySummary>,
): Boolean = !(operation.type == EventType.INCOME && operation.categoryAllocations.size > 1) &&
    operation.accountMovements.none { movement ->
        accounts.any { it.id == movement.accountId && it.archived }
    } &&
    operation.categoryAllocations.none { allocation ->
        categories.any { it.id == allocation.categoryId && it.archived }
    }
