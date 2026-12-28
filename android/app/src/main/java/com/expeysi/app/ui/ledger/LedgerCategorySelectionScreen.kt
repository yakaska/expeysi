package com.expeysi.app.ui.ledger

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.Direction

/** Контекстная шапка режима выбора: закрыть, количество выбранных и сброс. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategorySelectionTopBar(
    selectedCount: Int,
    onClose: () -> Unit,
    onReset: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = pluralStringResource(R.plurals.categoryreport_selected_count, selectedCount, selectedCount),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_close))
            }
        },
        actions = {
            IconButton(onClick = onReset, enabled = selectedCount > 0) {
                Icon(
                    Icons.Filled.Deselect,
                    contentDescription = stringResource(R.string.categoryreport_reset_selection),
                )
            }
        },
    )
}

/** Шапка экрана результата с возвратом к списку выбора. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryResultTopBar(onBack: () -> Unit) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.categoryreport_selected_title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                )
            }
        },
    )
}

/**
 * Режим выбора категорий внутри существующего отчёта. Список показывает
 * только видимую часть по фильтру и поиску; выбранный набор и итог от этого
 * не меняются. Нижняя панель закреплена над системной навигацией и IME.
 */
@Composable
internal fun CategoryReportSelectionContent(
    flow: CategoryReportFlowState,
    catalog: BookCatalog,
    currency: String,
    totals: List<CategoryTotal>,
    listState: LazyListState,
    onFlowChange: (CategoryReportFlowState) -> Unit,
) {
    val sections = remember(catalog.categories, flow.listFilter, flow.query) {
        categorySelectionSections(catalog.categories, flow.listFilter, flow.query)
    }
    val result = remember(totals, flow.selectedCategoryIds, catalog.categories, currency) {
        selectedCategoriesResult(totals, flow.selectedCategoryIds, catalog.categories, currency)
    }
    val unavailableSelected = remember(catalog.categories, flow.selectedCategoryIds) {
        val known = catalog.categories.mapTo(mutableSetOf()) { it.id }
        flow.selectedCategoryIds.filterNot { it in known }.sortedBy { it.toString() }
    }
    val showUnavailable = unavailableSelected.isNotEmpty() &&
        flow.listFilter == CategoryReportListFilter.ALL &&
        flow.query.isBlank()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        FinancialSearchField(
            query = flow.query,
            onQueryChange = { onFlowChange(flow.setCategoryQuery(it)) },
            placeholder = stringResource(R.string.categoryreport_search_categories),
            modifier = Modifier.padding(
                start = ExpeysiSpacing.ScreenHorizontal,
                end = ExpeysiSpacing.ScreenHorizontal,
                top = ExpeysiSpacing.InnerGap,
            ),
        )
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ExpeysiSpacing.ScreenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
        ) {
            FinancialFilterChip(
                label = stringResource(R.string.categoryreport_filter_all),
                selected = flow.listFilter == CategoryReportListFilter.ALL,
                onClick = { onFlowChange(flow.setListFilter(CategoryReportListFilter.ALL)) },
                animateSelection = true,
            )
            FinancialFilterChip(
                label = stringResource(R.string.home_expenses),
                selected = flow.listFilter == CategoryReportListFilter.EXPENSE,
                onClick = { onFlowChange(flow.setListFilter(CategoryReportListFilter.EXPENSE)) },
                animateSelection = true,
            )
            FinancialFilterChip(
                label = stringResource(R.string.home_income),
                selected = flow.listFilter == CategoryReportListFilter.INCOME,
                onClick = { onFlowChange(flow.setListFilter(CategoryReportListFilter.INCOME)) },
                animateSelection = true,
            )
        }
        if (sections.isEmpty() && !showUnavailable) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        if (flow.query.isNotBlank()) R.string.history_search_empty else R.string.categoryreport_no_categories,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = ExpeysiSpacing.ScreenHorizontal),
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    horizontal = ExpeysiSpacing.InnerGap,
                    vertical = ExpeysiSpacing.InnerGap,
                ),
            ) {
                if (showUnavailable) {
                    items(unavailableSelected, key = { "missing-$it" }) { id ->
                        CategorySelectionRow(
                            name = stringResource(R.string.category_unavailable_title),
                            iconKey = "",
                            colorKey = "",
                            archived = false,
                            selected = true,
                            onToggle = { onFlowChange(flow.toggleCategory(id)) },
                        )
                    }
                }
                sections.forEach { section ->
                    if (flow.listFilter == CategoryReportListFilter.ALL) {
                        item(key = "section-${section.direction.name}") {
                            Text(
                                text = stringResource(
                                    if (section.direction == Direction.EXPENSE) {
                                        R.string.home_expenses
                                    } else {
                                        R.string.home_income
                                    },
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = ExpeysiSpacing.InnerGap, vertical = ExpeysiSpacing.CardGroupGap),
                            )
                        }
                    }
                    items(section.categories, key = { it.id }) { category ->
                        CategorySelectionRow(
                            name = category.name,
                            iconKey = category.iconKey,
                            colorKey = category.colorKey,
                            archived = category.archived,
                            selected = category.id in flow.selectedCategoryIds,
                            onToggle = { onFlowChange(flow.toggleCategory(category.id)) },
                        )
                    }
                }
            }
        }
        if (flow.selectedCategoryIds.isNotEmpty()) {
            CategorySelectionBottomBar(
                result = result,
                currency = currency,
                onShow = { onFlowChange(flow.showResult()) },
            )
        }
    }
}

@Composable
private fun CategorySelectionRow(
    name: String,
    iconKey: String,
    colorKey: String,
    archived: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val background by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        } else {
            Color.Transparent
        },
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHIP_MS),
        label = "CategorySelectionRow",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = ExpeysiSpacing.TinyGap)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .padding(horizontal = ExpeysiSpacing.InnerGap, vertical = ExpeysiSpacing.InnerGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(iconKey = iconKey, colorKey = colorKey, size = 40.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = ExpeysiSpacing.TextGap),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (archived) {
                Text(
                    text = stringResource(R.string.account_archived_badge),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Строка уже переключает выбор; чекбокс только показывает состояние,
        // поэтому нажатие на него не переключает значение дважды.
        Checkbox(checked = selected, onCheckedChange = null)
    }
}

@Composable
private fun CategorySelectionBottomBar(
    result: SelectedCategoriesResult,
    currency: String,
    onShow: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        val amountMinHeight = with(LocalDensity.current) { (22.sp * 1.18f).toDp() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ExpeysiSpacing.ScreenHorizontal, vertical = ExpeysiSpacing.CardGroupGap),
        ) {
            Text(
                text = stringResource(R.string.home_total),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(ExpeysiSpacing.TinyGap))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = amountMinHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                FinanceAutoSizeMoneyText(
                    text = signedMoney(result.netMinor, currency),
                    color = financeAmountColor(result.netMinor),
                    maxFontSize = 22.sp,
                    minFontSize = 6.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Start,
                )
            }
            Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
            Button(
                onClick = onShow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.categoryreport_show_operations))
            }
        }
    }
}
