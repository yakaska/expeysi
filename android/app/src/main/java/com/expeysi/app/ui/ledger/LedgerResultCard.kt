package com.expeysi.app.ui.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.home.DashboardCardShape
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import java.util.UUID

internal data class CategoryBreakdownUiItem(
    val categoryId: UUID,
    val name: String,
    val colorKey: String,
    val amountMinor: Long,
    val percentHundredths: Int?,
    val fraction: Float?,
)

internal data class CategoryBreakdownUi(
    val items: List<CategoryBreakdownUiItem>,
    val sharesValid: Boolean,
)

/** Карточка финансового результата: заголовок, количество операций, сумма и доли категорий. */
@Composable
internal fun SelectedCategoriesResultCard(
    result: SelectedCategoriesResult,
    operationCount: Int,
    currency: String,
    incomeBreakdown: CategoryBreakdownUi,
    expenseBreakdown: CategoryBreakdownUi,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(ExpeysiMotion.standard(220)),
        shape = DashboardCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        AnimatedContent(
            targetState = result.scenario,
            transitionSpec = {
                (
                    fadeIn(ExpeysiMotion.standard(220)) togetherWith
                        fadeOut(ExpeysiMotion.standard(180))
                    ).using(null)
            },
            label = "SelectedCategoriesScenario",
        ) { scenario ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ExpeysiSpacing.CardPadding),
            ) {
                val titleRes = when (scenario) {
                    SelectedCategoriesScenario.INCOME_ONLY -> R.string.categoryreport_income_for_period
                    SelectedCategoriesScenario.EXPENSE_ONLY -> R.string.categoryreport_expenses_for_period
                    SelectedCategoriesScenario.BOTH,
                    SelectedCategoriesScenario.NONE,
                    -> R.string.categoryreport_net_for_period
                }
                ResultTopRow(
                    title = stringResource(titleRes),
                    operationCount = operationCount,
                )
                Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
                FinanceAutoSizeMoneyText(
                    text = signedMoney(result.netMinor, currency),
                    color = financeAmountColor(result.netMinor),
                    maxFontSize = 32.sp,
                    minFontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    fillWidth = true,
                    lineHeightRatio = 1.12f,
                    modifier = Modifier.heightIn(
                        min = with(LocalDensity.current) { (32.sp * 1.12f).toDp() },
                    ),
                )
                when (scenario) {
                    SelectedCategoriesScenario.INCOME_ONLY -> SingleDirectionBreakdown(
                        breakdown = incomeBreakdown,
                        currency = currency,
                        saveKey = "single-income",
                    )
                    SelectedCategoriesScenario.EXPENSE_ONLY -> SingleDirectionBreakdown(
                        breakdown = expenseBreakdown,
                        currency = currency,
                        saveKey = "single-expense",
                    )
                    SelectedCategoriesScenario.BOTH -> MixedResult(
                        result = result,
                        currency = currency,
                        incomeBreakdown = incomeBreakdown,
                        expenseBreakdown = expenseBreakdown,
                    )
                    SelectedCategoriesScenario.NONE -> Unit
                }
            }
        }
    }
}

@Composable
private fun ResultTopRow(
    title: String,
    operationCount: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .alignByBaseline(),
        )
        Text(
            text = pluralStringResource(R.plurals.common_operations, operationCount, operationCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@Composable
private fun SingleDirectionBreakdown(
    breakdown: CategoryBreakdownUi,
    currency: String,
    saveKey: String,
) {
    if (breakdown.items.size <= 1) return
    Spacer(Modifier.height(ExpeysiSpacing.BlockGap))
    if (breakdown.sharesValid) {
        CategoryDistributionBar(items = breakdown.items)
        Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
    }
    CategoryBreakdownLegend(
        items = breakdown.items,
        currency = currency,
        sharesValid = breakdown.sharesValid,
        saveKey = saveKey,
    )
}

@Composable
private fun MixedResult(
    result: SelectedCategoriesResult,
    currency: String,
    incomeBreakdown: CategoryBreakdownUi,
    expenseBreakdown: CategoryBreakdownUi,
) {
    Spacer(Modifier.height(ExpeysiSpacing.BlockGap))
    MixedTotals(result = result, currency = currency)
    val hasIncome = incomeBreakdown.items.isNotEmpty()
    val hasExpense = expenseBreakdown.items.isNotEmpty()
    if (!hasIncome && !hasExpense) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    Spacer(Modifier.height(ExpeysiSpacing.BlockGap))
    DistributionToggle(expanded = expanded, onToggle = { expanded = !expanded })
    MotionExpandable(visible = expanded) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = ExpeysiSpacing.CardGroupGap),
        ) {
            if (hasIncome) {
                CategoryBreakdownBlock(
                    title = stringResource(R.string.home_income),
                    breakdown = incomeBreakdown,
                    currency = currency,
                    saveKey = "mixed-income",
                )
            }
            if (hasIncome && hasExpense) {
                Spacer(Modifier.height(ExpeysiSpacing.BlockGap))
            }
            if (hasExpense) {
                CategoryBreakdownBlock(
                    title = stringResource(R.string.home_expenses),
                    breakdown = expenseBreakdown,
                    currency = currency,
                    saveKey = "mixed-expense",
                )
            }
        }
    }
}

@Composable
private fun MixedTotals(
    result: SelectedCategoriesResult,
    currency: String,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val horizontal = maxWidth >= 300.dp && fontScale <= 1.25f
        if (horizontal) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.BlockGap),
            ) {
                MixedTotalColumn(
                    labelRes = R.string.home_income,
                    amountText = signedMoney(result.incomeMinor, currency),
                    amountMinor = result.incomeMinor,
                    modifier = Modifier.weight(1f),
                )
                MixedTotalColumn(
                    labelRes = R.string.home_expenses,
                    amountText = MoneyText.money(-result.expenseMinor, currency),
                    amountMinor = -result.expenseMinor,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CardGroupGap),
            ) {
                MixedTotalColumn(
                    labelRes = R.string.home_income,
                    amountText = signedMoney(result.incomeMinor, currency),
                    amountMinor = result.incomeMinor,
                    modifier = Modifier.fillMaxWidth(),
                )
                MixedTotalColumn(
                    labelRes = R.string.home_expenses,
                    amountText = MoneyText.money(-result.expenseMinor, currency),
                    amountMinor = -result.expenseMinor,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun MixedTotalColumn(
    labelRes: Int,
    amountText: String,
    amountMinor: Long,
    modifier: Modifier = Modifier,
) {
    val amountMinHeight = with(LocalDensity.current) { (18.sp * 1.18f).toDp() }
    Column(modifier) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = financeAmountColor(amountMinor),
            maxFontSize = 18.sp,
            minFontSize = 8.sp,
            fontWeight = FontWeight.Medium,
            fillWidth = true,
            modifier = Modifier.heightIn(min = amountMinHeight),
        )
    }
}

@Composable
private fun DistributionToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = ExpeysiSpacing.InnerGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.categoryreport_distribution_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(ExpeysiSpacing.CompactGap))
        Icon(
            imageVector = Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(18.dp)
                .motionChevron(expanded),
        )
    }
}

@Composable
private fun CategoryBreakdownBlock(
    title: String,
    breakdown: CategoryBreakdownUi,
    currency: String,
    saveKey: String,
) {
    if (breakdown.items.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
        if (breakdown.sharesValid) {
            CategoryDistributionBar(items = breakdown.items)
            Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
        }
        CategoryBreakdownLegend(
            items = breakdown.items,
            currency = currency,
            sharesValid = breakdown.sharesValid,
            saveKey = saveKey,
        )
    }
}

@Composable
private fun CategoryDistributionBar(items: List<CategoryBreakdownUiItem>) {
    val fractions = items.map { item ->
        key(item.categoryId) {
            animateFloatAsState(
                targetValue = item.fraction ?: 0f,
                animationSpec = ExpeysiMotion.standard(220),
                label = "CategoryShare-${item.categoryId}",
            ).value
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
    ) {
        val count = items.size
        if (count == 0) return@Canvas
        val total = fractions.sum()
        if (total <= 0f) return@Canvas
        val maxGap = 2.dp.toPx()
        val gap = if (count <= 1) 0f else minOf(maxGap, size.width / (count * 4f))
        val usable = (size.width - gap * (count - 1)).coerceAtLeast(0f)
        if (usable <= 0f) return@Canvas
        var startX = 0f
        fractions.forEachIndexed { index, fraction ->
            val width = usable * (fraction / total)
            if (width > 0f) {
                drawRect(
                    color = CategoryPalette.color(items[index].colorKey),
                    topLeft = Offset(startX, 0f),
                    size = Size(width, size.height),
                )
            }
            startX += width + gap
        }
    }
}

@Composable
private fun CategoryBreakdownLegend(
    items: List<CategoryBreakdownUiItem>,
    currency: String,
    sharesValid: Boolean,
    saveKey: String,
) {
    if (items.isEmpty()) return
    var expanded by rememberSaveable(saveKey) { mutableStateOf(false) }
    val amountStyle = MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    val percentStyle = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val amountTexts = remember(items, currency) {
        items.associate { it.categoryId to MoneyText.money(it.amountMinor, currency) }
    }
    val percentTexts = remember(items, sharesValid) {
        items.associate { item ->
            item.categoryId to item.percentHundredths
                ?.takeIf { sharesValid }
                ?.let(::formatCategorySharePercent)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gapPx = with(density) { 8.dp.roundToPx() }
        val dotPx = with(density) { 8.dp.roundToPx() }
        val minNamePx = with(density) { 64.dp.roundToPx() }
        val maxAmountPx = remember(amountTexts, amountStyle, density, measurer) {
            amountTexts.values.maxOfOrNull { measurer.measure(it, amountStyle, maxLines = 1, softWrap = false).size.width } ?: 0
        }
        val maxPercentPx = remember(percentTexts, percentStyle, density, measurer) {
            percentTexts.values.filterNotNull().maxOfOrNull {
                measurer.measure(it, percentStyle, maxLines = 1, softWrap = false).size.width
            } ?: 0
        }
        val showPercent = sharesValid && maxPercentPx > 0
        val fixed = dotPx + gapPx * (if (showPercent) 3 else 2) + maxPercentPx + maxAmountPx
        val horizontal = constraints.maxWidth - fixed >= minNamePx
        val percentColumnWidth: Dp = with(density) { maxPercentPx.toDp() }
        val legendModifier = Modifier.fillMaxWidth()
        Column(legendModifier) {
            items.take(3).forEachIndexed { index, item ->
                if (index > 0) Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                LegendRow(
                    item = item,
                    amountText = amountTexts[item.categoryId].orEmpty(),
                    percentText = percentTexts[item.categoryId].takeIf { showPercent },
                    percentColumnWidth = percentColumnWidth,
                    horizontal = horizontal,
                    amountStyle = amountStyle,
                    percentStyle = percentStyle,
                )
            }
            if (items.size > 3) {
                MotionExpandable(visible = expanded) {
                    Column(Modifier.fillMaxWidth()) {
                        items.drop(3).forEach { item ->
                            Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                            LegendRow(
                                item = item,
                                amountText = amountTexts[item.categoryId].orEmpty(),
                                percentText = percentTexts[item.categoryId].takeIf { showPercent },
                                percentColumnWidth = percentColumnWidth,
                                horizontal = horizontal,
                                amountStyle = amountStyle,
                                percentStyle = percentStyle,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                LegendExpandAction(
                    expanded = expanded,
                    remaining = items.size - 3,
                    onClick = { expanded = !expanded },
                )
            }
        }
    }
}

@Composable
private fun LegendRow(
    item: CategoryBreakdownUiItem,
    amountText: String,
    percentText: String?,
    percentColumnWidth: Dp,
    horizontal: Boolean,
    amountStyle: TextStyle,
    percentStyle: TextStyle,
) {
    val nameStyle = MaterialTheme.typography.bodyMedium
    if (horizontal) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(colorKey = item.colorKey)
            Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
            Text(
                text = item.name,
                style = nameStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (percentText != null) {
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                Text(
                    text = percentText,
                    style = percentStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.width(percentColumnWidth),
                )
            }
            Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
            FinanceAutoSizeMoneyText(
                text = amountText,
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = amountStyle.fontSize,
                minFontSize = 8.sp,
                fontWeight = FontWeight.Medium,
                fillWidth = false,
            )
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(colorKey = item.colorKey)
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                Text(
                    text = item.name,
                    style = nameStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (percentText != null) {
                    Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                    Text(
                        text = percentText,
                        style = percentStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.width(percentColumnWidth),
                    )
                }
            }
            Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
            FinanceAutoSizeMoneyText(
                text = amountText,
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = amountStyle.fontSize,
                minFontSize = 8.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                fillWidth = true,
            )
        }
    }
}

@Composable
private fun LegendDot(colorKey: String) {
    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(CategoryPalette.color(colorKey)),
    )
}

@Composable
private fun LegendExpandAction(
    expanded: Boolean,
    remaining: Int,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Text(
            text = if (expanded) {
                stringResource(R.string.analysis_collapse)
            } else {
                pluralStringResource(R.plurals.categoryreport_legend_more, remaining, remaining)
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.width(ExpeysiSpacing.CompactGap))
        Icon(
            imageVector = Icons.Filled.ExpandMore,
            contentDescription = null,
            modifier = Modifier
                .size(18.dp)
                .motionChevron(expanded),
        )
    }
}
