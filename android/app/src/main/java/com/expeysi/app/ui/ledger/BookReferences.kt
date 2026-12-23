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
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.ui.icons.BalanceIcon
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.LedgerMoney
import java.util.Locale
import java.util.UUID

internal fun formatMoney(minor: Long, currency: String): String = LedgerMoney(minor, currency).format(Locale.getDefault())

@Composable
internal fun AccountsTab(
    accounts: List<AccountSummary>,
    readOnly: Boolean,
    onEdit: (UUID) -> Unit,
    onArchive: (UUID) -> Unit,
    onRestore: (UUID) -> Unit,
    onDelete: (UUID) -> Unit,
) {
    var deleteTarget by remember { mutableStateOf<AccountSummary?>(null) }
    deleteTarget?.let { account ->
        ConfirmDialog(
            title = stringResource(R.string.account_delete_title),
            text = stringResource(R.string.account_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteTarget = null
                onDelete(account.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
    val sorted = remember(accounts) { accounts.sortedWith(compareBy({ it.archived }, { it.name.lowercase() })) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (accounts.isEmpty()) {
            item {
                ReferencesEmpty(
                    icon = Icons.Outlined.AccountBalance,
                    title = stringResource(R.string.accounts_empty_title),
                    body = stringResource(R.string.accounts_empty_body),
                )
            }
        } else {
            item(key = "totals") { AccountsTotal(accounts) }
            items(sorted, key = { it.id }) { account ->
                AccountCard(
                    account = account,
                    readOnly = readOnly,
                    onEdit = { onEdit(account.id) },
                    onArchive = { onArchive(account.id) },
                    onRestore = { onRestore(account.id) },
                    onDelete = { deleteTarget = account },
                )
            }
        }
    }
}

@Composable
private fun AccountsTotal(accounts: List<AccountSummary>) {
    val totals = remember(accounts) {
        accounts.groupBy { it.currency }
            .mapValues { (_, items) -> items.sumOf { it.balanceMinor } }
            .toSortedMap()
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.accounts_total_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            totals.forEach { (currency, total) ->
                Text(
                    text = stringResource(R.string.accounts_total_row, currency, formatMoney(total, currency)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun AccountCard(
    account: AccountSummary,
    readOnly: Boolean,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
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
                name = account.name,
                iconKey = account.iconKey,
                colorKey = account.colorKey,
                size = 44.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.accounts_balance_row, formatMoney(account.balanceMinor, account.currency), account.currency),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (account.archived) {
                    Text(
                        text = stringResource(R.string.account_archived_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (account.used) {
                    Text(
                        text = stringResource(R.string.account_used_hint),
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
                        if (account.archived) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_restore)) },
                                onClick = {
                                    menuOpen = false
                                    onRestore()
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_edit)) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_archive)) },
                                onClick = {
                                    menuOpen = false
                                    onArchive()
                                },
                            )
                            if (account.canDelete) {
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
    }
}

@Composable
internal fun CategoriesTab(
    categories: List<CategorySummary>,
    readOnly: Boolean,
    onEdit: (UUID) -> Unit,
    onArchive: (UUID) -> Unit,
    onRestore: (UUID) -> Unit,
    onDelete: (UUID) -> Unit,
) {
    var deleteTarget by remember { mutableStateOf<CategorySummary?>(null) }
    deleteTarget?.let { category ->
        ConfirmDialog(
            title = stringResource(R.string.category_delete_title),
            text = stringResource(R.string.category_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteTarget = null
                onDelete(category.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
    val active = remember(categories) {
        categories.filterNot { it.archived }
            .sortedWith(compareBy({ it.isSystem }, { it.name.lowercase() }))
    }
    val archived = remember(categories) {
        categories.filter { it.archived }.sortedBy { it.name.lowercase() }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (categories.isEmpty()) {
            item {
                ReferencesEmpty(
                    icon = Icons.Outlined.Category,
                    title = stringResource(R.string.categories_empty_title),
                    body = stringResource(R.string.categories_empty_body),
                )
            }
        } else {
            listOf(
                Direction.EXPENSE to R.string.categories_expense_section,
                Direction.INCOME to R.string.categories_income_section,
            ).forEach { (direction, titleRes) ->
                val group = active.filter { it.direction == direction }
                if (group.isNotEmpty()) {
                    item(key = "header-$direction") { ReferenceSectionHeader(stringResource(titleRes)) }
                    items(group, key = { it.id }) { category ->
                        CategoryCard(
                            category = category,
                            readOnly = readOnly,
                            showDirection = false,
                            onEdit = { onEdit(category.id) },
                            onArchive = { onArchive(category.id) },
                            onRestore = { onRestore(category.id) },
                            onDelete = { deleteTarget = category },
                        )
                    }
                }
            }
            if (archived.isNotEmpty()) {
                item(key = "header-archived") { ReferenceSectionHeader(stringResource(R.string.categories_archived_section)) }
                items(archived, key = { it.id }) { category ->
                    CategoryCard(
                        category = category,
                        readOnly = readOnly,
                        showDirection = true,
                        onEdit = { onEdit(category.id) },
                        onArchive = { onArchive(category.id) },
                        onRestore = { onRestore(category.id) },
                        onDelete = { deleteTarget = category },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: CategorySummary,
    readOnly: Boolean,
    showDirection: Boolean,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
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
                name = category.name,
                iconKey = category.iconKey,
                colorKey = category.colorKey,
                size = 44.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (category.isSystem) {
                    Text(
                        text = stringResource(R.string.categories_system_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (category.archived) {
                    Text(
                        text = stringResource(R.string.account_archived_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (showDirection) {
                    Text(
                        text = stringResource(
                            if (category.direction == Direction.EXPENSE) {
                                R.string.category_direction_expense
                            } else {
                                R.string.category_direction_income
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (category.used) {
                    Text(
                        text = stringResource(R.string.account_used_hint),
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
                        if (category.archived) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_restore)) },
                                onClick = {
                                    menuOpen = false
                                    onRestore()
                                },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.common_edit)) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                            if (category.canArchive) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_archive)) },
                                    onClick = {
                                        menuOpen = false
                                        onArchive()
                                    },
                                )
                            }
                            if (category.canDelete) {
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
    }
}

@Composable
private fun ReferenceSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 4.dp),
    )
}

@Composable
private fun ReferencesEmpty(
    icon: ImageVector,
    title: String,
    body: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
