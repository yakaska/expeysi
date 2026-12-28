package com.expeysi.app.ui.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ContextualFlowRow
import androidx.compose.foundation.layout.ContextualFlowRowOverflow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.analysis.ErrorState
import com.expeysi.app.ui.common.ContentLoadingIndicator
import com.expeysi.app.ui.history.PeriodSelector
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.Direction
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private data class SelectedCategoryChipItem(
    val id: UUID,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
)

/** Последняя загруженная выборка для того же периода и валюты. */
private class ResultPagesCache {
    var pages: List<JournalPage> = emptyList()
}

/**
 * Экран «Выбранные категории»: период, валюта, chips, карточка результата и
 * существующая лента операций в одном вертикальном LazyColumn. Верхняя часть
 * (кроме TopAppBar) прокручивается вместе с лентой.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SelectedCategoriesResultContent(
    bookId: UUID,
    flow: CategoryReportFlowState,
    catalog: BookCatalog,
    load: JournalLoader,
    currency: String,
    listState: LazyListState,
    onCurrency: (String) -> Unit,
    onRetry: () -> Unit,
    onEditOperation: ((UUID) -> Unit)?,
    onFlowChange: (CategoryReportFlowState) -> Unit,
) {
    val selectedIds = flow.selectedCategoryIds
    if (selectedIds.isEmpty()) return
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val filter = remember(bookId, flow.currentFirst, flow.currentLast, currency, selectedIds) {
        JournalFilter(
            book = bookId,
            first = flow.currentFirst,
            last = flow.currentLast,
            currency = currency,
            categories = selectedIds,
            countOperations = true,
        )
    }
    val pagesCache = remember(bookId, flow.currentFirst, flow.currentLast, currency) { ResultPagesCache() }
    val loadedPages = rememberJournalPages(filter, listState, load)
    if (loadedPages.isNotEmpty()) pagesCache.pages = loadedPages
    val pages = loadedPages.ifEmpty { pagesCache.pages }
    val page = pages.firstOrNull()
    val entries = remember(pages) { pages.flatMap { it.entries }.distinctBy { it.id } }
    val totals: List<CategoryTotal> = page?.totals.orEmpty()
    val result = remember(totals, selectedIds, catalog.categories, currency) {
        selectedCategoriesResult(totals, selectedIds, catalog.categories, currency)
    }
    val unavailableName = stringResource(R.string.category_unavailable_title)
    val chipItems = remember(catalog.categories, selectedIds, unavailableName) {
        selectedChipItems(selectedIds, catalog.categories, unavailableName)
    }
    val incomeBreakdown = remember(totals, selectedIds, currency) {
        categoryBreakdown(totals, Direction.INCOME, selectedIds, currency)
    }
    val expenseBreakdown = remember(totals, selectedIds, currency) {
        categoryBreakdown(totals, Direction.EXPENSE, selectedIds, currency)
    }
    val chipsById = remember(chipItems) { chipItems.associateBy { it.id } }
    val incomeBreakdownUi = remember(incomeBreakdown, chipsById) {
        incomeBreakdown.toBreakdownUi(chipsById)
    }
    val expenseBreakdownUi = remember(expenseBreakdown, chipsById) {
        expenseBreakdown.toBreakdownUi(chipsById)
    }
    val currentPreset = flow.presetOrNull
    val currentYear = today.year
    val rangeText = rangeLabel(flow.currentFirst, flow.currentLast, currentYear)
        ?: stringResource(R.string.period_all)
    var showAllSelected by rememberSaveable(bookId) { mutableStateOf(false) }
    var showCurrencyPicker by rememberSaveable(bookId) { mutableStateOf(false) }

    if (showAllSelected) {
        SelectedCategoriesSheet(
            items = chipItems,
            onDismiss = { showAllSelected = false },
            onRemove = { id -> onFlowChange(flow.removeSelectedCategory(id)) },
            onAdd = {
                showAllSelected = false
                onFlowChange(flow.editSelection())
            },
        )
    }
    if (showCurrencyPicker) {
        LedgerCurrencyPickerDialog(
            selectedCode = currency,
            currencies = catalog.currencies,
            subtitle = stringResource(R.string.currency_picker_subtitle_report),
            onSelect = { code ->
                showCurrencyPicker = false
                if (code != currency) onCurrency(code)
            },
            onDismiss = { showCurrencyPicker = false },
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = ledgerListPadding(),
    ) {
        item(key = "controls") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
            ) {
                PeriodSelector(
                    period = currentPreset ?: HistoryPeriod.ALL,
                    customRange = if (currentPreset == null && flow.currentFirst != null && flow.currentLast != null) {
                        DateRangeFilter.ofDays(flow.currentFirst, flow.currentLast, zone)
                    } else {
                        null
                    },
                    onPeriodSelected = { preset -> onFlowChange(flow.selectReportPreset(preset, today)) },
                    onRangeSelected = { start, end -> onFlowChange(flow.selectReportRange(start, end)) },
                    modifier = Modifier.weight(1f),
                    label = rangeText,
                )
                CompactCurrencySelector(
                    currency = currency,
                    currencies = catalog.currencies,
                    onCurrency = onCurrency,
                )
            }
        }
        item(key = "chips") {
            SelectedCategoryChips(
                items = chipItems,
                onRemove = { id -> onFlowChange(flow.removeSelectedCategory(id)) },
                onAdd = { onFlowChange(flow.editSelection()) },
                onShowAll = { showAllSelected = true },
            )
        }
        when {
            page == null && catalog.bookIssue != null -> item(key = "error") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = ExpeysiSpacing.ScreenBottom),
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorState(onRetry = onRetry)
                }
            }
            page == null -> item(key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = ExpeysiSpacing.ScreenBottom),
                    contentAlignment = Alignment.Center,
                ) {
                    ContentLoadingIndicator(Modifier.fillMaxWidth())
                }
            }
            else -> {
                item(key = "result-card") {
                    val operationCount = page.operationCount ?: entries.size
                    SelectedCategoriesResultCard(
                        result = result,
                        operationCount = operationCount,
                        currency = currency,
                        incomeBreakdown = incomeBreakdownUi,
                        expenseBreakdown = expenseBreakdownUi,
                        modifier = Modifier.padding(top = ExpeysiSpacing.InnerGap),
                    )
                }
                item(key = "operations-title") {
                    OperationsHeading(
                        modifier = Modifier.padding(
                            top = ExpeysiSpacing.BlockGap + ExpeysiSpacing.CompactGap,
                            bottom = ExpeysiSpacing.CompactGap,
                        ),
                    )
                }
                if (entries.isEmpty()) {
                    item(key = "empty") {
                        EmptySelectedOperations(
                            currency = currency,
                            canChangeCurrency = catalog.currencies.size > 1,
                            onChangeCurrency = { showCurrencyPicker = true },
                        )
                    }
                } else {
                    ledgerOperationsFeed(
                        pages = pages,
                        entries = entries,
                        catalog = catalog,
                        onEntryClick = onEditOperation,
                    )
                }
            }
        }
    }
}

private fun selectedChipItems(
    selectedIds: Set<UUID>,
    categories: List<CategorySummary>,
    unavailableName: String,
): List<SelectedCategoryChipItem> {
    val known = categories.filter { it.id in selectedIds }
        .map { SelectedCategoryChipItem(it.id, it.name, it.iconKey, it.colorKey, it.archived) }
    val knownIds = known.mapTo(mutableSetOf()) { it.id }
    val missing = selectedIds.filterNot { it in knownIds }
        .sortedBy { it.toString() }
        .map { SelectedCategoryChipItem(it, unavailableName, "", "", archived = false) }
    return known + missing
}

@Composable
private fun CompactCurrencySelector(
    currency: String,
    currencies: List<String>,
    onCurrency: (String) -> Unit,
) {
    if (currencies.size > 1) {
        ReportCurrencyChip(
            currency = currency,
            currencies = currencies,
            onCurrency = onCurrency,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    } else {
        Box(
            modifier = Modifier.heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = currency,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun CategoryBreakdown.toBreakdownUi(
    chipsById: Map<UUID, SelectedCategoryChipItem>,
): CategoryBreakdownUi = CategoryBreakdownUi(
    items = items.map { item ->
        val chip = chipsById[item.categoryId]
        CategoryBreakdownUiItem(
            categoryId = item.categoryId,
            name = chip?.name.orEmpty(),
            colorKey = chip?.colorKey.orEmpty(),
            amountMinor = item.amountMinor,
            percentHundredths = item.percentHundredths,
            fraction = item.fraction,
        )
    },
    sharesValid = sharesValid,
)

@Composable
private fun SelectedCategoryChips(
    items: List<SelectedCategoryChipItem>,
    onRemove: (UUID) -> Unit,
    onAdd: () -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visualSize = with(LocalDensity.current) {
        maxOf(32.dp, MaterialTheme.typography.labelLarge.lineHeight.toDp())
    }
    AnimatedContent(
        targetState = items,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
            (
                fadeIn(tween(220)) togetherWith
                    fadeOut(tween(180))
                ).using(SizeTransform(clip = false) { _, _ -> tween(220) })
        },
        label = "SelectedCategoryChips",
    ) { animatedItems ->
        SelectedCategoryChipsRow(
            items = animatedItems,
            visualSize = visualSize,
            onRemove = onRemove,
            onAdd = onAdd,
            onShowAll = onShowAll,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedCategoryChipsRow(
    items: List<SelectedCategoryChipItem>,
    visualSize: Dp,
    onRemove: (UUID) -> Unit,
    onAdd: () -> Unit,
    onShowAll: () -> Unit,
) {
    val addDescription = stringResource(R.string.categoryreport_add_categories)
    val showAllDescription = stringResource(R.string.categoryreport_show_all_selected_cd)
    ContextualFlowRow(
        itemCount = items.size + 1,
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
        verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
        maxLines = 2,
        overflow = ContextualFlowRowOverflow.expandIndicator {
            val hiddenItems = (totalItemCount - shownItemCount).coerceAtLeast(0)
            val hiddenCategories = (hiddenItems - 1).coerceAtLeast(0)
            Row(
                horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hiddenCategories > 0) {
                    FinancialFilterChip(
                        label = stringResource(R.string.home_more_accounts, hiddenCategories),
                        selected = false,
                        onClick = onShowAll,
                        modifier = Modifier.semantics { contentDescription = showAllDescription },
                    )
                }
                AddCategoryButton(
                    visualSize = visualSize,
                    description = addDescription,
                    onClick = onAdd,
                )
            }
        },
    ) { index ->
        if (index == items.size) {
            AddCategoryButton(
                visualSize = visualSize,
                description = addDescription,
                onClick = onAdd,
            )
        } else {
            val item = items[index]
            key(item.id) {
                CategoryReportChip(
                    item = item,
                    onRemove = { onRemove(item.id) },
                )
            }
        }
    }
}

@Composable
private fun CategoryReportChip(
    item: SelectedCategoryChipItem,
    onRemove: () -> Unit,
) {
    val baseColor = CategoryPalette.color(item.colorKey)
    val containerColor = baseColor.copy(alpha = CATEGORY_CHIP_ALPHA)
    val blendedBackground = containerColor.compositeOver(MaterialTheme.colorScheme.surface)
    val iconColor = readableCategoryIconColor(baseColor, blendedBackground)
    RemovableFilterChip(
        label = item.name,
        onRemove = onRemove,
        leadingIcon = {
            Icon(
                imageVector = IconCatalog.icon(item.iconKey),
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(18.dp),
            )
        },
        removeContentDescription = stringResource(
            R.string.categoryreport_remove_category_cd,
            item.name,
        ),
        containerColor = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        trailingIconTint = MaterialTheme.colorScheme.onSurfaceVariant,
        trailingIconEndPadding = 2.dp,
    )
}

@Composable
private fun AddCategoryButton(
    visualSize: Dp,
    description: String,
    onClick: () -> Unit,
) {
    val touchSize = maxOf(48.dp, visualSize)
    Box(
        modifier = Modifier
            .size(touchSize)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private const val CATEGORY_CHIP_ALPHA = 0.14f

private fun readableCategoryIconColor(base: Color, background: Color): Color {
    if (contrastRatio(base, background) >= 3f) return base
    val target = if (background.luminance() < 0.5f) Color.White else Color.Black
    var amount = 0.1f
    while (amount < 1f) {
        val candidate = lerp(base, target, amount)
        if (contrastRatio(candidate, background) >= 3f) return candidate
        amount += 0.1f
    }
    return target
}

private fun contrastRatio(first: Color, second: Color): Float {
    val firstLuminance = first.luminance()
    val secondLuminance = second.luminance()
    val lighter = maxOf(firstLuminance, secondLuminance)
    val darker = minOf(firstLuminance, secondLuminance)
    return (lighter + 0.05f) / (darker + 0.05f)
}

@Composable
private fun OperationsHeading(
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(R.string.home_transactions),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun EmptySelectedOperations(
    currency: String,
    canChangeCurrency: Boolean,
    onChangeCurrency: () -> Unit,
) {
    AppEmptyState(
        illustration = R.drawable.empty_operations,
        title = stringResource(R.string.categoryreport_empty_currency, currency),
        actionLabel = if (canChangeCurrency) stringResource(R.string.categoryreport_change_currency) else null,
        onAction = if (canChangeCurrency) onChangeCurrency else null,
        modifier = Modifier.padding(vertical = ExpeysiSpacing.InnerGap),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectedCategoriesSheet(
    items: List<SelectedCategoryChipItem>,
    onDismiss: () -> Unit,
    onRemove: (UUID) -> Unit,
    onAdd: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.categoryreport_selected_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(
                    horizontal = ExpeysiSpacing.ScreenHorizontal,
                    vertical = ExpeysiSpacing.InnerGap,
                ),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .toggleable(
                                value = true,
                                role = Role.Checkbox,
                                onValueChange = { onRemove(item.id) },
                            )
                            .padding(
                                horizontal = ExpeysiSpacing.ScreenHorizontal,
                                vertical = ExpeysiSpacing.InnerGap,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryIcon(iconKey = item.iconKey, colorKey = item.colorKey, size = 40.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = ExpeysiSpacing.TextGap),
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.archived) {
                                Text(
                                    text = stringResource(R.string.account_archived_badge),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Checkbox(checked = true, onCheckedChange = null)
                    }
                }
            }
            TextButton(
                onClick = onAdd,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = ExpeysiSpacing.ScreenHorizontal,
                        vertical = ExpeysiSpacing.InnerGap,
                    ),
            ) {
                Text(stringResource(R.string.categoryreport_add_categories))
            }
        }
    }
}
