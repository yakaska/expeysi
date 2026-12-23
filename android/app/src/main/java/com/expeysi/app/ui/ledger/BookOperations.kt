package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.OperationAllocation
import com.expeysi.app.data.ledger.OperationSummary
import com.expeysi.app.ui.icons.BalanceIcon
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.EventType
import java.time.LocalDate
import java.util.UUID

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

@Composable
internal fun OperationsTab(
    operations: List<OperationSummary>,
    more: Boolean,
    loadMore: () -> Unit,
    accounts: List<AccountSummary>,
    categories: List<CategorySummary>,
    readOnly: Boolean,
    onAddIncome: () -> Unit,
    onAddExpense: () -> Unit,
    onAddTransfer: () -> Unit,
    onEdit: (UUID) -> Unit,
    onDelete: (UUID) -> Unit,
) {
    var deleteTarget by remember { mutableStateOf<OperationSummary?>(null) }
    deleteTarget?.let {
        ConfirmDialog(
            title = stringResource(R.string.add_delete_title),
            text = stringResource(R.string.add_delete_text),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteTarget = null
                onDelete(it.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }
    val categoriesById = remember(categories) { categories.associateBy { it.id } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!readOnly) {
            item(key = "add-buttons") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onAddIncome,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Text(stringResource(R.string.operation_type_income), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onAddExpense,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Text(stringResource(R.string.operation_type_expense), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onAddTransfer,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Text(stringResource(R.string.add_mode_transfer), maxLines = 1)
                    }
                }
            }
        }
        if (operations.isEmpty()) {
            item(key = "empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp),
                    )
                    Text(
                        text = stringResource(R.string.operations_empty_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    Text(
                        text = stringResource(R.string.operations_empty_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        } else {
            items(operations, key = { it.id }) { operation ->
                OperationCard(
                    operation = operation,
                    accountsById = accountsById,
                    categoriesById = categoriesById,
                    readOnly = readOnly,
                    editable = operationEditable(operation, accounts, categories),
                    onEdit = { onEdit(operation.id) },
                    onDelete = { deleteTarget = operation },
                )
            }
            if (more) {
                item {
                    androidx.compose.material3.TextButton(onClick = loadMore) { Text(stringResource(R.string.journal_more)) }
                }
            }
        }
    }
}

@Composable
private fun OperationCard(
    operation: OperationSummary,
    accountsById: Map<UUID, AccountSummary>,
    categoriesById: Map<UUID, CategorySummary>,
    readOnly: Boolean,
    editable: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val regularMovement = operation.accountMovements.firstOrNull()
    val regularAccount = regularMovement?.let { accountsById[it.accountId] }
    val regularMinor = regularMovement?.amountMinor?.let { kotlin.math.abs(it) } ?: 0L
    val regularCurrency = regularMovement?.currency.orEmpty()
    val debit = operation.accountMovements.filter { it.amountMinor < 0 }.minByOrNull { it.amountMinor }
    val credit = operation.accountMovements.filter { it.amountMinor > 0 }.maxByOrNull { it.amountMinor }
    val sourceFee = operation.categoryAllocations.filter { it.role == AllocationRole.SOURCE_FEE }.sumOf { it.amountMinor }
    val targetFee = operation.categoryAllocations.filter { it.role == AllocationRole.TARGET_FEE }.sumOf { it.amountMinor }
    val regularAllocations = operation.categoryAllocations.filter { it.role == AllocationRole.REGULAR }
    val isTransfer = operation.type == EventType.TRANSFER
    val sourceAccount = debit?.let { accountsById[it.accountId] }
    val targetAccount = credit?.let { accountsById[it.accountId] }
    val categoryNames = regularAllocations.mapNotNull { categoriesById[it.categoryId]?.name }
    val title = when {
        isTransfer -> stringResource(
            R.string.operations_transfer_route,
            sourceAccount?.name ?: stringResource(R.string.add_mode_transfer),
            targetAccount?.name ?: stringResource(R.string.common_select),
        )
        categoryNames.isNotEmpty() -> categoryNames.joinToString(stringResource(R.string.common_list_separator))
        operation.type == EventType.INCOME -> stringResource(R.string.operation_type_income)
        else -> stringResource(R.string.operation_type_expense)
    }
    val amountText = when {
        isTransfer -> {
            val sourceAmount = ((debit?.amountMinor ?: 0L).let { -it }) - sourceFee
            val targetAmount = (credit?.amountMinor ?: 0L) + targetFee
            if (debit?.currency == credit?.currency) {
                stringResource(
                    R.string.accounts_balance_row,
                    formatMoney(sourceAmount, debit?.currency.orEmpty()),
                    debit?.currency.orEmpty(),
                )
            } else {
                stringResource(
                    R.string.operations_amount_transfer,
                    stringResource(
                        R.string.accounts_balance_row,
                        formatMoney(sourceAmount, debit?.currency.orEmpty()),
                        debit?.currency.orEmpty(),
                    ),
                    stringResource(
                        R.string.accounts_balance_row,
                        formatMoney(targetAmount, credit?.currency.orEmpty()),
                        credit?.currency.orEmpty(),
                    ),
                )
            }
        }
        operation.type == EventType.INCOME -> stringResource(
            R.string.operations_amount_income,
            stringResource(
                R.string.accounts_balance_row,
                formatMoney(regularMinor, regularCurrency),
                regularCurrency,
            ),
        )
        else -> stringResource(
            R.string.operations_amount_expense,
            stringResource(
                R.string.accounts_balance_row,
                formatMoney(regularMinor, regularCurrency),
                regularCurrency,
            ),
        )
    }
    val subtitle = stringResource(
        R.string.common_day_header_total,
        if (isTransfer) {
            stringResource(R.string.add_mode_transfer)
        } else {
            regularAccount?.name ?: stringResource(R.string.common_account)
        },
        formatMoment(operation.date),
    )
    val feeAllocations: List<OperationAllocation> = operation.categoryAllocations.filter {
        it.role == AllocationRole.SOURCE_FEE || it.role == AllocationRole.TARGET_FEE
    }
    val feeSeparator = stringResource(R.string.common_list_separator)
    val feeTexts = ArrayList<String>()
    for (fee in feeAllocations) {
        feeTexts.add(
            stringResource(
                R.string.accounts_balance_row,
                formatMoney(fee.amountMinor, fee.currency),
                fee.currency,
            ),
        )
    }
    val iconAccount = sourceAccount ?: targetAccount
    val iconAccountForRegular = regularAccount ?: iconAccount
    val iconCategory = regularAllocations.firstOrNull()?.let { categoriesById[it.categoryId] }
    val future = millisToLocalDate(operation.date) > LocalDate.now()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BalanceIcon(
                name = title,
                iconKey = iconCategory?.iconKey ?: iconAccountForRegular?.iconKey.orEmpty(),
                colorKey = iconCategory?.colorKey ?: iconAccountForRegular?.colorKey.orEmpty(),
                size = 44.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (feeAllocations.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.operations_fee_short, feeTexts.joinToString(feeSeparator)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (future) {
                    Text(
                        text = stringResource(R.string.operations_future_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (editable.not() && !readOnly) {
                    Text(
                        text = stringResource(R.string.operation_archived_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!readOnly) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.references_more_cd),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (editable) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_edit)) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.common_delete)) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}
