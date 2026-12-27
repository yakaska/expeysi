package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.motion.motionAnimateItem
import com.expeysi.app.ui.motion.rememberMotionItemsReady
import com.expeysi.core.ledger.Direction
import java.util.UUID

/**
 * Число в минимальных единицах валюты без символа: соседние экраны сами добавляют
 * код валюты через accounts_balance_row. Форматирование — общее, из [MoneyText].
 */
internal fun formatMoney(minor: Long, currency: String): String = MoneyText.number(minor, currency)

@Composable
internal fun AccountsTab(
    accounts: List<AccountSummary>,
    readOnly: Boolean,
    onAccount: (UUID) -> Unit,
    onEdit: (UUID) -> Unit,
    onArchive: (UUID) -> Unit,
    onRestore: (UUID) -> Unit,
    onDelete: (UUID) -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    var archiveTarget by remember { mutableStateOf<AccountSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<AccountSummary?>(null) }
    // Счёт, для которого открыта шторка действий; архивирование и удаление из неё идут через подтверждение.
    var actionsTarget by remember { mutableStateOf<AccountSummary?>(null) }
    archiveTarget?.let { account ->
        ConfirmDialog(
            title = stringResource(R.string.account_archive_confirm_title, account.name),
            text = stringResource(R.string.account_archive_confirm_text),
            confirm = stringResource(R.string.common_archive),
            onConfirm = {
                archiveTarget = null
                onArchive(account.id)
            },
            onDismiss = { archiveTarget = null },
        )
    }
    deleteTarget?.let { account ->
        ConfirmDialog(
            title = stringResource(R.string.account_delete_title),
            text = stringResource(R.string.account_delete_body, account.name),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteTarget = null
                onDelete(account.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
    actionsTarget?.let { account ->
        // Порядок: шторка закрывается, затем при необходимости показывается диалог подтверждения.
        // Набор действий прежний: архивному элементу доступно только восстановление,
        // у активного удаление зависит от модели.
        val actions = buildList {
            if (account.archived) {
                add(
                    GroupSheetAction(stringResource(R.string.common_restore)) {
                        actionsTarget = null
                        onRestore(account.id)
                    },
                )
            } else {
                add(
                    GroupSheetAction(stringResource(R.string.common_edit)) {
                        actionsTarget = null
                        onEdit(account.id)
                    },
                )
                add(
                    GroupSheetAction(stringResource(R.string.common_archive)) {
                        actionsTarget = null
                        archiveTarget = account
                    },
                )
                if (account.canDelete) {
                    add(
                        GroupSheetAction(stringResource(R.string.common_delete)) {
                            actionsTarget = null
                            deleteTarget = account
                        },
                    )
                }
            }
        }
        if (actions.isNotEmpty()) {
            GroupActionsSheet(
                name = account.name,
                actions = actions,
                onDismiss = { actionsTarget = null },
            )
        }
    }
    // Активные счета по валютам: группы в порядке кода валюты, внутри — по имени.
    val activeGroups = remember(accounts) {
        accounts.filterNot { it.archived }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
            .groupBy { it.currency }
            .toSortedMap()
    }
    // Архивные счета группируются так же, но итоги в заголовках не повторяются: валюта уже посчитана в активной группе.
    val archivedGroups = remember(accounts) {
        accounts.filter { it.archived }
            .sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
            .groupBy { it.currency }
            .toSortedMap()
    }
    // Итог валюты считается по всем её счетам, включая архивные из секции ниже.
    val totals = remember(accounts) {
        accounts.groupBy { it.currency }.mapValues { (_, items) -> items.sumOf { it.balanceMinor } }
    }
    val itemsReady = rememberMotionItemsReady(
        contextKey = listState to accounts.isEmpty(),
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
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
            // Одна группа — один элемент списка: заголовок снаружи, под ним карточка.
            activeGroups.entries.forEach { (currency, list) ->
                item(key = "currency-$currency") {
                    val total = totals[currency] ?: 0L
                    Column(Modifier.then(motionAnimateItem(itemsReady))) {
                        GroupHeaderRow(
                            label = CurrencyLabels.title(currency),
                            total = homeMoney(total, currency),
                            negative = total < 0,
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(GroupCardCornerSize),
                            colors = CardDefaults.cardColors(containerColor = GroupCardContentColor),
                        ) {
                            list.forEachIndexed { index, account ->
                                // В режиме просмотра действий нет: работает только тап.
                                val onShowActions: (() -> Unit)?
                                if (readOnly) {
                                    onShowActions = null
                                } else {
                                    onShowActions = { actionsTarget = account }
                                }
                                GroupItemRow(
                                    iconKey = account.iconKey,
                                    colorKey = account.colorKey,
                                    headline = account.name,
                                    onClick = { onAccount(account.id) },
                                    onLongClick = onShowActions,
                                    subtitle = {
                                        // Бейдж виден только у архивного счёта.
                                        if (account.archived) {
                                            Text(
                                                text = stringResource(R.string.account_archived_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    },
                                    trailing = {
                                        // Название и сумма одного размера (16sp); длинное имя не перекрывает сумму.
                                        Text(
                                            text = homeMoney(account.balanceMinor, account.currency),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (account.balanceMinor < 0) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (index < list.lastIndex) {
                                    GroupCardDivider()
                                }
                            }
                        }
                    }
                }
            }
            if (archivedGroups.isNotEmpty()) {
                item(key = "archived-header") {
                    GroupHeaderRow(label = stringResource(R.string.categories_archived_section))
                }
                archivedGroups.entries.forEach { (currency, list) ->
                    item(key = "archived-currency-$currency") {
                        Column(Modifier.then(motionAnimateItem(itemsReady))) {
                            GroupHeaderRow(label = CurrencyLabels.title(currency))
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(GroupCardCornerSize),
                                colors = CardDefaults.cardColors(containerColor = GroupCardContentColor),
                            ) {
                                list.forEachIndexed { index, account ->
                                    // В режиме просмотра действий нет: работает только тап.
                                    val onShowActions: (() -> Unit)?
                                    if (readOnly) {
                                        onShowActions = null
                                    } else {
                                        onShowActions = { actionsTarget = account }
                                    }
                                    GroupItemRow(
                                        iconKey = account.iconKey,
                                        colorKey = account.colorKey,
                                        headline = account.name,
                                        onClick = { onAccount(account.id) },
                                        onLongClick = onShowActions,
                                        subtitle = {
                                            // Бейдж виден только у архивного счёта.
                                            if (account.archived) {
                                                Text(
                                                    text = stringResource(R.string.account_archived_badge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        },
                                        trailing = {
                                            // Название и сумма одного размера (16sp); длинное имя не перекрывает сумму.
                                            Text(
                                                text = homeMoney(account.balanceMinor, account.currency),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (account.balanceMinor < 0) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (index < list.lastIndex) {
                                        GroupCardDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CategoriesTab(
    categories: List<CategorySummary>,
    readOnly: Boolean,
    onEdit: (UUID) -> Unit,
    onArchive: (UUID) -> Unit,
    onRestore: (UUID) -> Unit,
    onDelete: (UUID) -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    var archiveTarget by remember { mutableStateOf<CategorySummary?>(null) }
    var deleteTarget by remember { mutableStateOf<CategorySummary?>(null) }
    // Категория, для которой открыта шторка действий; архивирование и удаление из неё идут через подтверждение.
    var actionsTarget by remember { mutableStateOf<CategorySummary?>(null) }
    archiveTarget?.let { category ->
        ConfirmDialog(
            title = stringResource(R.string.category_archive_confirm_title, category.name),
            text = stringResource(R.string.category_archive_confirm_text),
            confirm = stringResource(R.string.common_archive),
            onConfirm = {
                archiveTarget = null
                onArchive(category.id)
            },
            onDismiss = { archiveTarget = null },
        )
    }
    deleteTarget?.let { category ->
        ConfirmDialog(
            title = stringResource(R.string.category_delete_title),
            text = stringResource(R.string.category_delete_body, category.name),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteTarget = null
                onDelete(category.id)
            },
            onDismiss = { deleteTarget = null },
        )
    }
    actionsTarget?.let { category ->
        // Порядок: шторка закрывается, затем при необходимости показывается диалог подтверждения.
        // Набор действий прежний: системная категория не архивируется, использованная — не удаляется.
        val actions = buildList {
            if (category.archived) {
                add(
                    GroupSheetAction(stringResource(R.string.common_restore)) {
                        actionsTarget = null
                        onRestore(category.id)
                    },
                )
            } else {
                add(
                    GroupSheetAction(stringResource(R.string.common_edit)) {
                        actionsTarget = null
                        onEdit(category.id)
                    },
                )
                if (category.canArchive) {
                    add(
                        GroupSheetAction(stringResource(R.string.common_archive)) {
                            actionsTarget = null
                            archiveTarget = category
                        },
                    )
                }
                if (category.canDelete) {
                    add(
                        GroupSheetAction(stringResource(R.string.common_delete)) {
                            actionsTarget = null
                            deleteTarget = category
                        },
                    )
                }
            }
        }
        if (actions.isNotEmpty()) {
            GroupActionsSheet(
                name = category.name,
                actions = actions,
                onDismiss = { actionsTarget = null },
            )
        }
    }
    // Активные категории по направлениям; обычные по имени, системные внизу списка.
    val expense = remember(categories) {
        categories.filter { !it.archived && it.direction == Direction.EXPENSE }
            .sortedWith(compareBy({ it.isSystem }, { it.name.lowercase() }, { it.id }))
    }
    val income = remember(categories) {
        categories.filter { !it.archived && it.direction == Direction.INCOME }
            .sortedWith(compareBy({ it.isSystem }, { it.name.lowercase() }, { it.id }))
    }
    val archived = remember(categories) {
        categories.filter { it.archived }.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
    }
    val itemsReady = rememberMotionItemsReady(
        contextKey = listState to categories.isEmpty(),
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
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
            // «Расходы»: заголовок группы снаружи, под ним строки в общей заливке карточки.
            item(key = "header-expense") {
                GroupHeaderRow(
                    label = stringResource(R.string.categories_expense_section),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (expense.isEmpty()) {
                item(key = "empty-expense") {
                    Text(
                        text = stringResource(R.string.categories_empty_expense),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                expense.forEachIndexed { index, category ->
                    item(key = category.id) {
                        CategoryGroupRowItem(
                            category = category,
                            isFirst = index == 0,
                            isLast = index == expense.lastIndex,
                            readOnly = readOnly,
                            onEdit = { onEdit(category.id) },
                            onShowActions = { actionsTarget = category },
                            modifier = motionAnimateItem(itemsReady),
                        )
                    }
                }
            }
            // Отступ между группами, как между карточками счетов.
            item(key = "gap-income") { Spacer(modifier = Modifier.height(24.dp)) }
            // «Доходы».
            item(key = "header-income") {
                GroupHeaderRow(
                    label = stringResource(R.string.categories_income_section),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (income.isEmpty()) {
                item(key = "empty-income") {
                    Text(
                        text = stringResource(R.string.categories_empty_income),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                income.forEachIndexed { index, category ->
                    item(key = category.id) {
                        CategoryGroupRowItem(
                            category = category,
                            isFirst = index == 0,
                            isLast = index == income.lastIndex,
                            readOnly = readOnly,
                            onEdit = { onEdit(category.id) },
                            onShowActions = { actionsTarget = category },
                            modifier = motionAnimateItem(itemsReady),
                        )
                    }
                }
            }
            // «В архиве»: секция появляется только при наличии архивных категорий.
            if (archived.isNotEmpty()) {
                item(key = "gap-archived") { Spacer(modifier = Modifier.height(24.dp)) }
                item(key = "header-archived") {
                    GroupHeaderRow(
                        label = stringResource(R.string.categories_archived_section),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                archived.forEachIndexed { index, category ->
                    // Архивная категория не открывается: действия — только восстановление.
                    item(key = category.id) {
                        CategoryGroupRowItem(
                            category = category,
                            isFirst = index == 0,
                            isLast = index == archived.lastIndex,
                            readOnly = readOnly,
                            onEdit = {},
                            onShowActions = { actionsTarget = category },
                            modifier = motionAnimateItem(itemsReady),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Строка категории в карточке группы: заливку и скругления даёт сам контейнер,
 * isFirst/isLast задают скругление краёв у первой и последней строки.
 */
@Composable
private fun CategoryGroupRowItem(
    category: CategorySummary,
    isFirst: Boolean,
    isLast: Boolean,
    readOnly: Boolean,
    onEdit: () -> Unit,
    onShowActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Контейнер-колонка (не Box): строка и разделитель под ней складываются вертикально,
    // иначе разделитель накладывался бы на верх кромки строки.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(groupCardRowShape(isFirst, isLast))
            .background(GroupCardContentColor),
    ) {
        if (category.archived) {
            // Архивная категория не открывается: долгое нажатие показывает восстановление (если не readOnly).
            GroupItemRow(
                iconKey = category.iconKey,
                colorKey = category.colorKey,
                headline = category.name,
                onClick = null,
                onLongClick = if (readOnly) null else onShowActions,
                subtitle = {
                    // В архивной секции показываем бейдж и направление.
                    Column {
                        Text(
                            text = stringResource(R.string.account_archived_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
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
                },
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (readOnly) {
            // Архивная книга: строка без действий.
            GroupItemRow(
                iconKey = category.iconKey,
                colorKey = category.colorKey,
                headline = category.name,
                onClick = null,
                onLongClick = null,
                // Бейдж «Система» в ряд с названием, высоту строки не увеличивает.
                badge = if (category.isSystem) {
                    {
                        Text(
                            text = stringResource(R.string.categories_system_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            GroupItemRow(
                iconKey = category.iconKey,
                colorKey = category.colorKey,
                headline = category.name,
                // Тап открывает редактирование, долгое нажатие — шторку действий.
                onClick = onEdit,
                onLongClick = onShowActions,
                // Бейдж «Система» в ряд с названием, высоту строки не увеличивает.
                badge = if (category.isSystem) {
                    {
                        Text(
                            text = stringResource(R.string.categories_system_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!isLast) {
            GroupCardDivider()
        }
    }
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
