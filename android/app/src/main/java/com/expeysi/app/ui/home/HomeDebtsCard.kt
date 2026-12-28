package com.expeysi.app.ui.home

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.ledger.DebtCurrencyBalance
import com.expeysi.app.ui.ledger.FinanceAutoSizeMoneyText
import com.expeysi.app.ui.ledger.ReportCurrencyChip
import com.expeysi.app.ui.ledger.SegmentedAmountIndicator
import com.expeysi.app.ui.ledger.debtAmount
import com.expeysi.app.ui.ledger.debtBalanceColor
import com.expeysi.app.ui.ledger.debtBalanceLabel
import com.expeysi.app.ui.ledger.debtDirectionLabel
import com.expeysi.app.ui.ledger.homeMoney
import com.expeysi.app.ui.motion.AnimatedFinancialAmountState
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import java.util.Locale

/**
 * Компактная аналитическая сводка долгов для главной. В отличие от полной
 * сводки Debts Screen показывает один явно выбранный валютный контекст;
 * остальные валюты доступны отдельной строкой без пересчёта и конвертации.
 */
@Composable
internal fun HomeDebtsCard(
    balances: List<DebtCurrencyBalance>,
    selectedCurrency: String?,
    onSelectCurrency: (String) -> Unit,
    onOpenDebts: () -> Unit,
    modifier: Modifier = Modifier,
    locale: Locale = Locale.getDefault(),
    expanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val selected = remember(balances, selectedCurrency) {
        balances.firstOrNull { it.currency == selectedCurrency } ?: balances.firstOrNull()
    }
    val currencies = remember(balances) { balances.map { it.currency } }
    val others = remember(balances, selected) {
        if (selected == null) emptyList() else balances.filter { it.currency != selected.currency }
    }
    val windowWidth = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val stacked = windowWidth < 360.dp || LocalDensity.current.fontScale > 1.15f
    val active = selected?.takeIf { it.hasReceivable || it.hasPayable }
    val financeColors = LocalFinanceColors.current
    val titleStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    )
    HomeExpandableCard(
        title = stringResource(R.string.debts_section_debts),
        titleStyle = titleStyle,
        titleColor = MaterialTheme.colorScheme.onSurface,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
        contentPadding = PaddingValues(
            start = ExpeysiSpacing.CardPadding,
            top = ExpeysiSpacing.InnerGap,
            end = ExpeysiSpacing.CardPadding,
        ),
        headerActions = {
            if (selected != null && currencies.size > 1) {
                ReportCurrencyChip(
                    currency = selected.currency,
                    currencies = currencies,
                    onCurrency = onSelectCurrency,
                )
            }
            HomeCardAction(
                text = stringResource(R.string.home_debts_all),
                onClick = onOpenDebts,
            )
        },
        collapsedContent = {
            if (active == null) {
                Text(
                    text = stringResource(R.string.debts_summary_no_debts),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(ExpeysiSpacing.CardPadding))
            } else {
                Column(Modifier.fillMaxWidth()) {
                    HomeTwoColumnMetrics(
                        left = HomeMetric(
                            label = stringResource(R.string.debt_direction_receivable),
                            amountText = homeMoney(active.receivableMinor, active.currency),
                            amountColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        right = HomeMetric(
                            label = stringResource(R.string.debt_direction_payable),
                            amountText = homeMoney(active.payableMinor, active.currency),
                            amountColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                    Spacer(Modifier.height(ExpeysiSpacing.CardPadding))
                }
            }
        },
        expandedContent = {
            if (active == null) {
                Text(
                    text = stringResource(R.string.debts_summary_no_debts),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(ExpeysiSpacing.CardPadding))
            } else {
                Column(Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            text = stringResource(debtBalanceLabel(active.receivableMinor, active.payableMinor)),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            letterSpacing = 0.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
                        val amount = debtAmount(active.netMinor, active.currency)
                        AnimatedFinancialAmountState(state = amount to debtBalanceColor(active.netMinor)) { (value, color) ->
                            FinanceAutoSizeMoneyText(
                                text = value,
                                color = color,
                                maxFontSize = 26.sp,
                                minFontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeightRatio = 32f / 26f,
                            )
                        }
                    }
                    Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                    val receivableIndicator = MaterialTheme.colorScheme.primary
                    val payableIndicator = MaterialTheme.colorScheme.outline
                    SegmentedAmountIndicator(
                        leadingFraction = active.receivableRatio,
                        trailingFraction = active.payableRatio,
                        leadingColor = receivableIndicator,
                        trailingColor = payableIndicator,
                        height = 6.dp,
                        minTrailingWidth = 0.dp,
                        gap = 0.dp,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentDescription = stringResource(
                            R.string.debts_balance_bar_cd,
                            homeMoney(active.receivableMinor, active.currency),
                            homeMoney(active.payableMinor, active.currency),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                    if (stacked) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CardGroupGap),
                        ) {
                            HomeDebtDirection(
                                label = stringResource(R.string.debt_direction_receivable),
                                amountText = homeMoney(active.receivableMinor, active.currency),
                                icon = Icons.Filled.SouthWest,
                                accent = financeColors.income,
                            )
                            HomeDebtDirection(
                                label = stringResource(R.string.debt_direction_payable),
                                amountText = homeMoney(active.payableMinor, active.currency),
                                icon = Icons.Filled.NorthEast,
                                accent = financeColors.expense,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HomeDebtDirection(
                                label = stringResource(R.string.debt_direction_receivable),
                                amountText = homeMoney(active.receivableMinor, active.currency),
                                icon = Icons.Filled.SouthWest,
                                accent = financeColors.income,
                                modifier = Modifier.weight(1f),
                            )
                            HomeDebtDirection(
                                label = stringResource(R.string.debt_direction_payable),
                                amountText = homeMoney(active.payableMinor, active.currency),
                                icon = Icons.Filled.NorthEast,
                                accent = financeColors.expense,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (others.isNotEmpty()) {
                        Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                        HomeCardDivider()
                        HomeOtherCurrenciesRow(
                            balances = others,
                            locale = locale,
                            onClick = onOpenDebts,
                        )
                        Spacer(Modifier.height(ExpeysiSpacing.TinyGap))
                    } else {
                        Spacer(Modifier.height(ExpeysiSpacing.CardPadding))
                    }
                }
            }
        },
    )
}

@Composable
private fun HomeDebtDirection(
    label: String,
    amountText: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = MaterialTheme.colorScheme.onSurface,
            maxFontSize = 20.sp,
            minFontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            lineHeightRatio = 26f / 20f,
            fillWidth = true,
        )
    }
}

@Composable
private fun HomeOtherCurrenciesRow(
    balances: List<DebtCurrencyBalance>,
    locale: Locale,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(
                balances.singleOrNull()?.let { debtDirectionLabel(it.netMinor) } ?: R.string.debts_other_currencies,
            ),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
        if (balances.size == 1) {
            val other = balances.first()
            FinanceAutoSizeMoneyText(
                text = debtAmount(other.netMinor, other.currency),
                color = debtBalanceColor(other.netMinor),
                maxFontSize = 14.sp,
                minFontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                fillWidth = false,
                lineHeightRatio = 20f / 14f,
            )
        } else {
            Text(
                text = pluralStringResource(
                    R.plurals.debts_other_currencies_count,
                    balances.size,
                    balances.size,
                ),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
internal fun DebtInitialsCircle(
    initials: String,
    circleSize: Dp = 32.dp,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    val actualContainer = containerColor ?: MaterialTheme.colorScheme.secondaryContainer
    val actualContent = contentColor ?: MaterialTheme.colorScheme.onSecondaryContainer
    Box(
        modifier = Modifier
            .size(circleSize)
            .background(actualContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            fontSize = if (circleSize >= 40.dp) 16.sp else 13.sp,
            lineHeight = if (circleSize >= 40.dp) 20.sp else 16.sp,
            fontWeight = FontWeight.Medium,
            color = actualContent,
            maxLines = 1,
        )
    }
}

/** Сумма строки: 15sp medium; длинная сумма или крупный шрифт слегка уменьшается, чтобы имя и подпись остались читаемыми. */
@Composable
internal fun DebtRowAmount(
    text: String,
    color: Color,
    maxWidth: Dp = 120.dp,
    minFontSize: Float = 11f,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    )
    BoxWithConstraints(
        modifier = Modifier.widthIn(max = maxWidth),
        contentAlignment = Alignment.CenterEnd,
    ) {
        val availablePx = with(density) { this@BoxWithConstraints.maxWidth.toPx() }
        val fontSize = remember(text, availablePx, baseStyle, minFontSize) {
            var probeSize = 15f
            while (probeSize > minFontSize) {
                val probe = baseStyle.copy(
                    fontSize = probeSize.sp,
                    lineHeight = (probeSize + 5f).sp,
                )
                val width = measurer.measure(
                    text = text,
                    style = probe,
                    maxLines = 1,
                    softWrap = false,
                ).size.width
                if (width <= availablePx) break
                probeSize -= 0.5f
            }
            probeSize.sp
        }
        Text(
            text = text,
            fontSize = fontSize,
            lineHeight = (fontSize.value + 5f).sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}
