package com.expeysi.app.ui.ledger

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategoryKey
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.domain.CategoryShares
import com.expeysi.app.ui.home.DashboardCardShape
import com.expeysi.app.ui.home.HomeCard
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Готовое представление строки операции; собирается один раз из DebtEventSummary. */
internal data class HistoryOperationUi(
    val id: UUID,
    val title: String,
    val subtitle: String?,
    val note: String?,
    val fees: String?,
    val iconKey: String,
    val colorKey: String,
    val debtIncoming: Boolean?,
    val primaryAmount: String?,
    val secondaryAmount: String?,
    val secondaryNote: String?,
)

/** Основной переключатель режимов истории — тот же pill, что и в отчёте по переводам. */
@Composable
internal fun HistoryModeSelector(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = listOf(
        R.string.history_mode_transactions,
        R.string.history_mode_categories,
        R.string.history_mode_accounts,
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.labelLarge.copy(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    )
    val texts = labels.map { stringResource(it) }
    val scrollState = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gapPx = with(density) { ExpeysiSpacing.InnerGap.toPx() }
        val perPillPx = ((constraints.maxWidth - gapPx * 2) / 3f).coerceAtLeast(1f)
        val requiredPx = texts.maxOf { text ->
            measurer.measure(text, labelStyle, maxLines = 1, softWrap = false).size.width +
                with(density) { 13.dp.toPx() }
        }
        val needsScroll = requiredPx > perPillPx
        LaunchedEffect(needsScroll, selectedIndex, constraints.maxWidth) {
            if (needsScroll) {
                val stride = requiredPx + gapPx
                val maxScroll = (stride * texts.size - gapPx - constraints.maxWidth).coerceAtLeast(0f)
                scrollState.animateScrollTo((stride * selectedIndex).coerceAtMost(maxScroll).toInt())
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (needsScroll) Modifier.horizontalScroll(scrollState) else Modifier)
                .height(IntrinsicSize.Min)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
        ) {
            texts.forEachIndexed { index, label ->
                AnalysisTypePill(
                    label = label,
                    selected = index == selectedIndex,
                    ensureTouchTarget = true,
                    dense = true,
                    singleLine = true,
                    onClick = { onSelect(index) },
                    modifier = if (needsScroll) {
                        Modifier
                            .width(with(density) { requiredPx.toDp() })
                            .height(48.dp)
                    } else {
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    },
                )
            }
        }
    }
}

/** Лёгкий текстовый переключатель направления с тонким primary-индикатором. */
@Composable
internal fun HistoryDirectionTabs(
    direction: Direction?,
    onDirection: (Direction?) -> Unit,
    showAll: Boolean,
    totalText: String?,
    modifier: Modifier = Modifier,
) {
    val stacked = LocalDensity.current.fontScale > 1.2f
    val options = buildList {
        if (showAll) add(null to R.string.history_filter_all)
        add(Direction.EXPENSE to R.string.home_expenses)
        add(Direction.INCOME to R.string.home_income)
    }
    if (stacked) {
        Column(modifier = modifier.fillMaxWidth()) {
            HistoryDirectionTabRow(options, direction, onDirection)
            if (totalText != null) {
                Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
                FinanceAutoSizeMoneyText(
                    text = totalText,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 16.sp,
                    minFontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    fillWidth = true,
                    lineHeightRatio = 20f / 16f,
                )
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                HistoryDirectionTabRow(options, direction, onDirection)
            }
            if (totalText != null) {
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                FinanceAutoSizeMoneyText(
                    text = totalText,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 16.sp,
                    minFontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    fillWidth = false,
                    lineHeightRatio = 20f / 16f,
                )
            }
        }
    }
}

@Composable
private fun HistoryDirectionTabRow(
    options: List<Pair<Direction?, Int>>,
    direction: Direction?,
    onDirection: (Direction?) -> Unit,
) {
    Row(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, labelRes) ->
            val selected = direction == value
            Column(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .selectable(
                        selected = selected,
                        role = androidx.compose.ui.semantics.Role.Tab,
                        onClick = { onDirection(value) },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(labelRes),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    letterSpacing = 0.sp,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .width(20.dp)
                        .height(2.dp)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            RoundedCornerShape(1.dp),
                        ),
                )
            }
        }
    }
}

/** Компактная строка режима «Операции». */
@Composable
internal fun HistoryOperationRow(
    ui: HistoryOperationUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (ui.debtIncoming != null) {
            DebtCashIcon(ui.debtIncoming)
        } else {
            CategoryIcon(ui.iconKey, ui.colorKey, size = 40.dp)
        }
        Spacer(Modifier.width(ExpeysiSpacing.TextGap))
        Column(Modifier.weight(1f)) {
            Text(
                text = ui.title,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ui.subtitle?.let { subtitle ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ui.note?.let { note ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = note,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ui.fees?.let { fees ->
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .size(5.dp)
                            .background(LocalFinanceColors.current.fee, CircleShape),
                    )
                    Text(
                        text = fees,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
        Column(
            modifier = Modifier.widthIn(max = 132.dp),
            horizontalAlignment = Alignment.End,
        ) {
            ui.primaryAmount?.let { amount ->
                FinanceAutoSizeMoneyText(
                    text = amount,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 16.sp,
                    minFontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    fillWidth = false,
                    lineHeightRatio = 22f / 16f,
                )
            }
            ui.secondaryAmount?.let { amount ->
                Spacer(Modifier.height(2.dp))
                FinanceAutoSizeMoneyText(
                    text = amount,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxFontSize = 13.sp,
                    minFontSize = 10.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.End,
                    fillWidth = false,
                    lineHeightRatio = 18f / 13f,
                )
            }
            ui.secondaryNote?.let { note ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = note,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** Заголовок дня: дата, количество операций и итог за день. */
@Composable
internal fun HistoryDayHeader(
    date: LocalDate,
    operationCount: Int,
    totalText: String?,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = ledgerDayLabel(date, today),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = pluralStringResource(R.plurals.common_operations, operationCount, operationCount),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (totalText != null) {
            Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
            FinanceAutoSizeMoneyText(
                text = totalText,
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 16.sp,
                minFontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                fillWidth = false,
                lineHeightRatio = 20f / 16f,
            )
        }
    }
}

/** Одна общая карточка для операций календарного дня. */
@Composable
internal fun HistoryDayCard(
    entries: List<DebtEventSummary>,
    catalog: BookCatalog,
    currency: String,
    categoryOnly: Boolean,
    categoryDrilldown: Boolean,
    onOpen: (UUID) -> Unit,
) {
    HomeCard(
        shape = DashboardCardShape,
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            entries.forEachIndexed { index, entry ->
                key(entry.id) {
                    HistoryOperationRow(
                        ui = historyOperationUi(
                            entry = entry,
                            catalog = catalog,
                            currency = currency,
                            categoryOnly = categoryOnly,
                            categoryDrilldown = categoryDrilldown,
                        ),
                        onClick = { onOpen(entry.id) },
                    )
                }
                if (index != entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 52.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

@Composable
private fun historyOperationUi(
    entry: DebtEventSummary,
    catalog: BookCatalog,
    currency: String,
    categoryOnly: Boolean,
    categoryDrilldown: Boolean,
): HistoryOperationUi {
    val transfer = entry.type == EventType.TRANSFER
    val debtIncoming = debtCashIncoming(entry)
    val category = catalog.categories.firstOrNull { it.id == entry.categoryAllocations.firstOrNull()?.categoryId }
    val accounts = entry.accountMovements.mapNotNull { move -> catalog.accounts.find { it.id == move.accountId } }
    val transferMovements = if (transfer) entry.allAccountMovements else entry.accountMovements
    val sourceAccount = transferMovements.firstOrNull { it.amountMinor < 0 }
        ?.let { move -> catalog.accounts.firstOrNull { it.id == move.accountId } }
    val targetAccount = transferMovements.firstOrNull { it.amountMinor > 0 }
        ?.let { move -> catalog.accounts.firstOrNull { it.id == move.accountId } }
    val debt = catalog.debts.firstOrNull { it.id == entry.debtMovements.firstOrNull()?.debtId }
    val party = catalog.parties.firstOrNull { it.id == debt?.partyId }
    val time = historyTimeText(entry.date)
    val transferTitle = when {
        sourceAccount != null && targetAccount != null -> "${sourceAccount.name} → ${targetAccount.name}"
        accounts.isNotEmpty() -> accounts.joinToString(" → ") { it.name }
        else -> stringResource(R.string.transfer_title)
    }
    val title = when (entry.type) {
        EventType.OPENING_BALANCE -> stringResource(R.string.account_opening_balance)
        EventType.TRANSFER -> transferTitle
        EventType.INCOME, EventType.EXPENSE -> category?.name ?: stringResource(R.string.report_uncategorized)
        else -> debtEventTypeLabel(entry.type)
    }
    val subtitle = if (transfer) {
        stringResource(R.string.history_category_meta, stringResource(R.string.transfer_title), time)
    } else {
        buildList {
            party?.name?.takeIf { it.isNotBlank() }?.let(::add)
            accounts.map { it.name }.filter { it.isNotBlank() }.distinct().joinToString(" → ")
                .takeIf { it.isNotBlank() }?.let(::add)
            add(time)
        }.joinToString(" · ")
    }
    val tags = entry.categoryAllocations.filter { it.role != AllocationRole.REGULAR }
    val fees = if (tags.isEmpty()) {
        null
    } else {
        val amounts = tags.groupBy { it.currency }.toSortedMap().map { (code, rows) ->
            homeMoney(rows.sumOf { it.amountMinor }, code)
        }.joinToString(" · ")
        stringResource(R.string.history_fees_sum, amounts)
    }
    var primary: String? = null
    var secondary: String? = null
    var secondaryNote: String? = null
    if (categoryOnly) {
        val part = entry.categoryAllocations.firstOrNull()
        if (part != null) {
            val amount = homeMoney(entry.categoryAllocations.sumOf { it.amountMinor }, part.currency)
            primary = stringResource(
                if (part.direction == Direction.INCOME) R.string.operations_amount_income else R.string.operations_amount_expense,
                amount,
            )
            if (categoryDrilldown) {
                secondaryNote = historySplitCaption(entry, currency)
            }
        }
    }
    if (primary == null) {
        val movements = entry.accountMovements
        if (transfer) {
            val debit = transferMovements.firstOrNull { it.amountMinor < 0 }
            val credit = transferMovements.firstOrNull { it.amountMinor > 0 }
            primary = debit?.let { homeMoney(it.amountMinor, it.currency) }
            secondary = credit?.let {
                stringResource(R.string.operations_amount_income, homeMoney(it.amountMinor, it.currency))
            }
        } else if (movements.isNotEmpty()) {
            val amounts = movements.map { move ->
                if (move.amountMinor > 0) {
                    stringResource(R.string.operations_amount_income, homeMoney(move.amountMinor, move.currency))
                } else {
                    homeMoney(move.amountMinor, move.currency)
                }
            }
            primary = amounts.firstOrNull()
            secondary = amounts.drop(1).takeIf { it.isNotEmpty() }?.joinToString(" · ")
        } else {
            val amounts = entry.debtMovements.map { homeMoney(it.amountMinor, it.currency) }
            primary = amounts.firstOrNull()
            secondary = amounts.drop(1).takeIf { it.isNotEmpty() }?.joinToString(" · ")
        }
    }
    val iconKey = if (transfer) {
        IconCatalog.TRANSFER_KEY
    } else {
        category?.iconKey ?: accounts.firstOrNull()?.iconKey.orEmpty()
    }
    val colorKey = if (transfer) {
        category?.colorKey ?: sourceAccount?.colorKey ?: targetAccount?.colorKey ?: accounts.firstOrNull()?.colorKey.orEmpty()
    } else {
        category?.colorKey ?: accounts.firstOrNull()?.colorKey.orEmpty()
    }
    return HistoryOperationUi(
        id = entry.id,
        title = title,
        subtitle = subtitle.takeIf { it.isNotBlank() },
        note = entry.note.trim().takeIf { it.isNotEmpty() },
        fees = fees,
        iconKey = iconKey,
        colorKey = colorKey,
        debtIncoming = debtIncoming,
        primaryAmount = primary,
        secondaryAmount = secondary,
        secondaryNote = secondaryNote,
    )
}

private val historyTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun historyTimeText(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(historyTimeFormatter)

@Composable
private fun historySplitCaption(entry: DebtEventSummary, currency: String): String? {
    if (entry.type != EventType.INCOME && entry.type != EventType.EXPENSE) return null
    val part = entry.categoryAllocations.firstOrNull() ?: return null
    val rowAmount = entry.categoryAllocations.sumOf { it.amountMinor }
    val operationTotal = entry.allCategoryAllocations
        .filter { it.currency == currency && it.direction == part.direction }
        .sumOf { it.amountMinor }
    if (rowAmount >= operationTotal) return null
    return stringResource(R.string.history_split_of_total, homeMoney(operationTotal, currency))
}

/** Относительные доли для общего масштаба diverging-индикаторов. */
internal data class HistoryDivergingFraction(
    val negative: Float,
    val positive: Float,
)

internal fun historyDivergingFractions(values: List<Long>): List<HistoryDivergingFraction> {
    fun magnitude(value: Long): Double =
        if (value == Long.MIN_VALUE) -(value.toDouble()) else abs(value).toDouble()

    val maxAbs = values.maxOfOrNull(::magnitude) ?: 0.0
    if (maxAbs <= 0.0) return values.map { HistoryDivergingFraction(negative = 0f, positive = 0f) }
    return values.map { value ->
        val fraction = (magnitude(value) / maxAbs).toFloat().coerceIn(0f, 1f)
        if (value < 0L) HistoryDivergingFraction(negative = fraction, positive = 0f)
        else HistoryDivergingFraction(negative = 0f, positive = fraction)
    }
}

/** Сводный блок режимов «Категории» и «Счета». */
@Composable
internal fun HistorySummaryBlock(
    label: String,
    amountText: String,
    meta: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = label,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = MaterialTheme.colorScheme.onSurface,
            maxFontSize = 30.sp,
            minFontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Start,
            fillWidth = true,
            lineHeightRatio = 36f / 30f,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = meta,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun HistorySummaryMeta(vararg parts: String): String =
    parts.filter { it.isNotBlank() }.joinToString(" · ")

/** Пропорциональная stacked-полоса без осей и легенды. */
@Composable
internal fun HistoryCategoryDistributionBar(
    fractions: List<Float>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp)),
    ) {
        val positive = fractions.indices.filter { fractions[it] > 0f }
        if (positive.isEmpty() || size.width <= 0f) return@Canvas
        val gapPx = 2.dp.toPx()
        val gaps = gapPx * (positive.size - 1)
        val gap = if (positive.size > 1 && gaps <= size.width * 0.3f) gapPx else 0f
        val available = (size.width - gap * (positive.size - 1)).coerceAtLeast(0f)
        var cursor = 0f
        positive.forEach { index ->
            val width = available * fractions[index].coerceIn(0f, 1f)
            val left = if (rtl) size.width - cursor - width else cursor
            drawRect(
                color = colors.getOrElse(index) { Color.Transparent },
                topLeft = Offset(left, 0f),
                size = Size(width, size.height),
            )
            cursor += width + gap
        }
    }
}

internal data class HistoryCategoryItem(
    val id: UUID,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val amountMinor: Long,
    val operations: Int,
)

@Composable
internal fun HistoryCategoryRow(
    item: HistoryCategoryItem,
    fraction: Float,
    totalMinor: Long,
    currency: String,
    onClick: () -> Unit,
) {
    val lessThanOne = stringResource(R.string.history_share_less_than_one)
    val percent = remember(item.amountMinor, totalMinor, lessThanOne) {
        historyShareText(item.amountMinor, totalMinor, lessThanOne)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CategoryIcon(
            iconKey = item.iconKey,
            colorKey = item.colorKey,
            size = 40.dp,
        )
        Spacer(Modifier.width(ExpeysiSpacing.TextGap))
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.name,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                FinanceAutoSizeMoneyText(
                    text = homeMoney(item.amountMinor, currency),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 15.sp,
                    minFontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    fillWidth = false,
                    lineHeightRatio = 20f / 15f,
                    modifier = Modifier.widthIn(max = 132.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = pluralStringResource(R.plurals.common_operations, item.operations, item.operations),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                Text(
                    text = percent,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            ShareBar(
                fraction = fraction.coerceIn(0f, 1f),
                color = CategoryPalette.color(item.colorKey),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }
    }
}

internal fun historyShareText(amountMinor: Long, totalMinor: Long, lessThanOne: String): String {
    val format = java.text.NumberFormat.getPercentInstance(Locale.getDefault()).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 1
        roundingMode = java.math.RoundingMode.HALF_UP
    }
    if (totalMinor <= 0L || amountMinor <= 0L) return format.format(0)
    val percent = java.math.BigDecimal.valueOf(amountMinor)
        .multiply(java.math.BigDecimal.valueOf(100))
        .divide(java.math.BigDecimal.valueOf(totalMinor), 1, java.math.RoundingMode.HALF_UP)
    if (percent.compareTo(java.math.BigDecimal.ZERO) == 0) return lessThanOne
    return format.format(percent.movePointLeft(2))
}

/** Содержимое вкладки категорий: сводка, полоса долей и общая карточка рейтинга. */
@Composable
internal fun HistoryCategoriesContent(
    rows: List<HistoryCategoryItem>,
    totalMinor: Long,
    currency: String,
    direction: Direction,
    filterBar: @Composable () -> Unit,
    typeSelector: @Composable () -> Unit,
    onSelect: (UUID) -> Unit,
    resetAction: (() -> Unit)?,
) {
    val list = rememberLazyListState()
    val positiveAmounts = remember(rows) { rows.map { it.amountMinor.coerceAtLeast(0L) } }
    val fractions = remember(positiveAmounts) { CategoryShares.of(positiveAmounts) }
    val colors = remember(rows) { rows.map { CategoryPalette.color(it.colorKey) } }
    val operations = remember(rows) { rows.sumOf { it.operations } }
    val lessThanOne = stringResource(R.string.history_share_less_than_one)
    val meta = HistorySummaryMeta(
        pluralStringResource(R.plurals.common_operations, operations, operations),
        pluralStringResource(R.plurals.common_categories, rows.size, rows.size),
    )
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
    ) {
        item(key = "filters") { filterBar() }
        item(key = "type") { Box(Modifier.padding(top = 12.dp)) { typeSelector() } }
        if (rows.isEmpty()) {
            item(key = "empty") {
                HistoryEmptyState(
                    icon = Icons.Outlined.Category,
                    title = stringResource(
                        if (direction == Direction.EXPENSE) R.string.history_no_expenses else R.string.history_no_income,
                    ),
                    actionLabel = if (resetAction != null) stringResource(R.string.history_filter_reset) else null,
                    onAction = resetAction,
                )
            }
        } else {
            item(key = "summary") {
                HistorySummaryBlock(
                    label = stringResource(
                        if (direction == Direction.EXPENSE) R.string.history_total_expenses else R.string.history_total_income,
                    ),
                    amountText = homeMoney(totalMinor, currency),
                    meta = meta,
                    modifier = Modifier.padding(top = 12.dp, bottom = 12.dp),
                )
            }
            if (totalMinor > 0L) {
                item(key = "bar") {
                    HistoryCategoryDistributionBar(
                        fractions = fractions,
                        colors = colors,
                    )
                }
            }
            item(key = "categories") {
                HomeCard(
                    shape = DashboardCardShape,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.padding(top = if (totalMinor > 0L) 20.dp else 4.dp),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        rows.forEachIndexed { index, item ->
                            key(item.id) {
                                HistoryCategoryRow(
                                    item = item,
                                    fraction = fractions[index],
                                    totalMinor = totalMinor,
                                    currency = currency,
                                    onClick = { onSelect(item.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class HistoryAccountItem(
    val id: UUID,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val netMinor: Long,
    val currency: String,
)

/** Содержимое вкладки счетов: общая сводка и интегрированные diverging-индикаторы. */
@Composable
internal fun HistoryAccountsContent(
    rows: List<HistoryAccountItem>,
    currency: String,
    filterBar: @Composable () -> Unit,
    onSelect: (UUID) -> Unit,
    resetAction: (() -> Unit)?,
) {
    val list = rememberLazyListState()
    val totalMinor = remember(rows) { rows.sumOf { it.netMinor } }
    val fractions = remember(rows) { historyDivergingFractions(rows.map { it.netMinor }) }
    val meta = pluralStringResource(R.plurals.common_accounts, rows.size, rows.size)
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
    ) {
        item(key = "filters") { filterBar() }
        if (rows.isEmpty()) {
            item(key = "empty") {
                HistoryEmptyState(
                    icon = Icons.Outlined.AccountBalanceWallet,
                    title = stringResource(R.string.history_no_account_changes),
                    actionLabel = if (resetAction != null) stringResource(R.string.history_filter_reset) else null,
                    onAction = resetAction,
                )
            }
        } else {
            item(key = "summary") {
                HistorySummaryBlock(
                    label = stringResource(R.string.history_net),
                    amountText = homeMoney(totalMinor, currency),
                    meta = meta,
                    modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
                )
            }
            item(key = "accounts") {
                HomeCard(
                    shape = DashboardCardShape,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        rows.forEachIndexed { index, item ->
                            key(item.id) {
                                HistoryAccountRow(
                                    item = item,
                                    fraction = fractions[index],
                                    onClick = { onSelect(item.id) },
                                )
                            }
                        }
                    }
                }
            }
            if (fractions.any { it.negative > 0f || it.positive > 0f }) {
                item(key = "legend") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HistoryLegendItem(
                            color = LocalFinanceColors.current.expense.copy(alpha = 0.82f),
                            label = stringResource(R.string.history_legend_decrease),
                        )
                        Spacer(Modifier.width(ExpeysiSpacing.BlockGap))
                        HistoryLegendItem(
                            color = LocalFinanceColors.current.income.copy(alpha = 0.82f),
                            label = stringResource(R.string.history_legend_increase),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryAccountRow(
    item: HistoryAccountItem,
    fraction: HistoryDivergingFraction,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CategoryIcon(
            iconKey = item.iconKey,
            colorKey = item.colorKey,
            size = 40.dp,
        )
        Spacer(Modifier.width(ExpeysiSpacing.TextGap))
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.name,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                FinanceAutoSizeMoneyText(
                    text = homeMoney(item.netMinor, item.currency),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 16.sp,
                    minFontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    fillWidth = false,
                    lineHeightRatio = 22f / 16f,
                    modifier = Modifier.widthIn(max = 132.dp),
                )
            }
            Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
            HistoryDivergingIndicator(
                fraction = fraction,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(ExpeysiSpacing.CompactGap))
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 3.dp)
                .size(18.dp),
        )
    }
}

/** Интегрированный индикатор изменения счёта: ноль ровно посередине. */
@Composable
internal fun HistoryDivergingIndicator(
    fraction: HistoryDivergingFraction,
    modifier: Modifier = Modifier,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val marker = MaterialTheme.colorScheme.outline
    val positive = LocalFinanceColors.current.income.copy(alpha = 0.82f)
    val negative = LocalFinanceColors.current.expense.copy(alpha = 0.82f)
    Canvas(modifier.height(10.dp)) {
        val center = size.width / 2f
        val trackHeight = 6.dp.toPx()
        val trackTop = (size.height - trackHeight) / 2f
        drawRoundRect(
            color = track,
            topLeft = Offset(0f, trackTop),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        val half = center
        val activeWidth = half * fraction.positive.coerceIn(0f, 1f)
        val negativeWidth = half * fraction.negative.coerceIn(0f, 1f)
        if (activeWidth > 0f) {
            val left = if (rtl) center - activeWidth else center
            drawRoundRect(
                color = positive,
                topLeft = Offset(left, trackTop),
                size = Size(activeWidth, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f),
            )
        }
        if (negativeWidth > 0f) {
            val left = if (rtl) center else center - negativeWidth
            drawRoundRect(
                color = negative,
                topLeft = Offset(left, trackTop),
                size = Size(negativeWidth, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f),
            )
        }
        drawLine(
            color = marker,
            start = Offset(center, 0f),
            end = Offset(center, size.height),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

@Composable
private fun HistoryLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun HistoryEmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 32.dp, bottom = 24.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** Загрузка текущей вкладки: общие фильтры остаются видимыми. */
@Composable
internal fun HistoryTabLoading(
    filterBar: @Composable () -> Unit,
    secondary: (@Composable () -> Unit)? = null,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
    ) {
        item(key = "filters") { filterBar() }
        if (secondary != null) {
            item(key = "secondary") { Box(Modifier.padding(top = 12.dp)) { secondary() } }
        }
        item(key = "loading") {
            LinearProgressIndicator(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
            )
        }
    }
}

@Composable
internal fun HistoryCategoriesTab(
    filter: JournalFilter,
    page: JournalPage?,
    catalog: BookCatalog,
    direction: Direction,
    currency: String,
    filterBar: @Composable () -> Unit,
    typeSelector: @Composable () -> Unit,
    onSelect: (UUID) -> Unit,
    resetAction: (() -> Unit)?,
) {
    if (page == null || page.filter != filter) {
        HistoryTabLoading(filterBar = filterBar, secondary = typeSelector)
        return
    }
    val unavailable = stringResource(R.string.category_unavailable_title)
    val locale = Locale.getDefault()
    val rows = remember(page, catalog.categories, direction, currency, unavailable) {
        page.totals
            .filter { it.direction == direction && it.currency == currency }
            .map { total ->
                val category = catalog.categories.firstOrNull { it.id == total.categoryId }
                HistoryCategoryItem(
                    id = total.categoryId,
                    name = category?.name ?: unavailable,
                    iconKey = category?.iconKey.orEmpty(),
                    colorKey = category?.colorKey.orEmpty(),
                    amountMinor = total.total,
                    operations = page.counts[CategoryKey(total.categoryId, direction, currency)] ?: 0,
                )
            }
            .sortedWith(
                compareByDescending<HistoryCategoryItem> { it.amountMinor }
                    .thenBy { it.name.lowercase(locale) },
            )
    }
    val totalMinor = remember(rows) { rows.sumOf { it.amountMinor } }
    HistoryCategoriesContent(
        rows = rows,
        totalMinor = totalMinor,
        currency = currency,
        direction = direction,
        filterBar = filterBar,
        typeSelector = typeSelector,
        onSelect = onSelect,
        resetAction = resetAction,
    )
}

@Composable
internal fun HistoryAccountsTab(
    page: JournalPage?,
    filter: JournalFilter,
    catalog: BookCatalog,
    currency: String,
    filterBar: @Composable () -> Unit,
    onSelect: (UUID) -> Unit,
    resetAction: (() -> Unit)?,
) {
    if (page == null || page.filter != filter) {
        HistoryTabLoading(filterBar = filterBar)
        return
    }
    val unavailable = stringResource(R.string.account_unavailable_title)
    val rows = remember(page, catalog.accounts, currency, unavailable) {
        page.activity
            .filter { it.currency == currency }
            .map { activity ->
                val account = catalog.accounts.firstOrNull { it.id == activity.accountId }
                HistoryAccountItem(
                    id = activity.accountId,
                    name = account?.name ?: unavailable,
                    iconKey = account?.iconKey.orEmpty(),
                    colorKey = account?.colorKey.orEmpty(),
                    netMinor = activity.net,
                    currency = activity.currency,
                )
            }
    }
    HistoryAccountsContent(
        rows = rows,
        currency = currency,
        filterBar = filterBar,
        onSelect = onSelect,
        resetAction = resetAction,
    )
}
