package com.expeysi.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.DebtSide
import java.util.Locale
import java.util.UUID

/**
 * Карточка долгов главной. Оболочка, разделители, строки и «+ Новый долг»
 * переиспользуются из карточки баланса.
 */
@Composable
internal fun HomeDebtsCard(
    model: HomeDebtsModel,
    onOpenDebts: () -> Unit,
    onAddDebt: (() -> Unit)?,
    onOpenDebt: ((UUID) -> Unit)?,
    onOpenDebtGroup: ((UUID, DebtSide, String) -> Unit)?,
    modifier: Modifier = Modifier,
    locale: Locale = Locale.getDefault(),
) {
    HomeCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.debts_section_debts),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (model.hasHistory) {
                AllDebtsButton(onClick = onOpenDebts)
            }
        }
        if (!model.hasOpenDebts) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.home_debts_empty),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onAddDebt != null) {
                Spacer(Modifier.height(12.dp))
                HomeCardDivider()
                HomeAddRow(label = stringResource(R.string.debts_add), onClick = onAddDebt)
            }
        } else {
            Spacer(Modifier.height(12.dp))
            DebtsSummary(
                receivable = model.receivable,
                payable = model.payable,
                locale = locale,
            )
            Spacer(Modifier.height(12.dp))
            model.rows.forEach { row ->
                HomeCardDivider()
                DebtRow(
                    row = row,
                    onClick = debtRowClick(row, onOpenDebt, onOpenDebtGroup),
                    locale = locale,
                )
            }
            if (onAddDebt != null) {
                HomeCardDivider()
                HomeAddRow(label = stringResource(R.string.debts_add), onClick = onAddDebt)
            }
        }
    }
}

@Composable
private fun AllDebtsButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            // Обычный clickable: системный слой сам расширяет область нажатия до 48dp,
            // не растягивая строку заголовка 32dp.
            .clickable(role = Role.Button, onClick = onClick)
            // Слева оставляем воздух; справа его нет — шеврон совпадает с колонкой сумм.
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_debts_all),
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun DebtsSummary(
    receivable: List<HomeDebtTotal>,
    payable: List<HomeDebtTotal>,
    locale: Locale,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DebtSummaryColumn(
            label = stringResource(R.string.journal_receivable),
            totals = receivable,
            amountColor = LocalFinanceColors.current.income,
            locale = locale,
            modifier = Modifier.weight(1f),
        )
        DebtSummaryColumn(
            label = stringResource(R.string.journal_payable),
            totals = payable,
            amountColor = MaterialTheme.colorScheme.error,
            locale = locale,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DebtSummaryColumn(
    label: String,
    totals: List<HomeDebtTotal>,
    amountColor: Color,
    locale: Locale,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            totals.forEach { total ->
                DebtSummaryAmount(
                    text = MoneyText.money(total.amountMinor, total.currency, locale),
                    color = if (total.amountMinor == 0L) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        amountColor
                    },
                )
            }
        }
    }
}

/** 22sp medium; длинная сумма или увеличенный шрифт подбирает размер по ширине колонки. */
@Composable
private fun DebtSummaryAmount(
    text: String,
    color: Color,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium,
    )
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val availablePx = with(density) { maxWidth.toPx() }
        val fontSize = remember(text, availablePx, baseStyle) {
            var probeSize = 22f
            while (probeSize > 12f) {
                val probe = baseStyle.copy(
                    fontSize = probeSize.sp,
                    lineHeight = (probeSize + 4f).sp,
                )
                val width = measurer.measure(
                    text = text,
                    style = probe,
                    maxLines = 1,
                    softWrap = false,
                ).size.width
                if (width <= availablePx) break
                probeSize -= 1f
            }
            probeSize.sp
        }
        Text(
            text = text,
            fontSize = fontSize,
            lineHeight = (fontSize.value + 4f).sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun debtRowClick(
    row: HomeDebtRow,
    onOpenDebt: ((UUID) -> Unit)?,
    onOpenDebtGroup: ((UUID, DebtSide, String) -> Unit)?,
): (() -> Unit)? {
    if (onOpenDebt == null && onOpenDebtGroup == null) return null
    if (row.debtIds.size == 1 && onOpenDebt != null) {
        return { onOpenDebt(row.debtIds.single()) }
    }
    if (onOpenDebtGroup != null) {
        return { onOpenDebtGroup(row.partyId, row.side, row.currency) }
    }
    return { onOpenDebt?.invoke(row.debtIds.first()) }
}

@Composable
private fun DebtRow(
    row: HomeDebtRow,
    onClick: (() -> Unit)?,
    locale: Locale,
) {
    HomeListRow(onClick = onClick) {
        DebtInitialsCircle(row.initials)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                text = row.partyName ?: stringResource(R.string.debt_party_label),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    if (row.side == DebtSide.RECEIVABLE) {
                        R.string.home_debts_receivable_subtitle
                    } else {
                        R.string.home_debts_payable_subtitle
                    },
                ),
                fontSize = 13.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        DebtRowAmount(
            text = MoneyText.money(row.amountMinor, row.currency, locale),
            color = if (row.side == DebtSide.RECEIVABLE) {
                LocalFinanceColors.current.income
            } else {
                MaterialTheme.colorScheme.error
            },
        )
    }
}

@Composable
internal fun DebtInitialsCircle(
    initials: String,
    circleSize: Dp = 32.dp,
) {
    Box(
        modifier = Modifier
            .size(circleSize)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            fontSize = if (circleSize >= 40.dp) 16.sp else 13.sp,
            lineHeight = if (circleSize >= 40.dp) 20.sp else 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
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
        val availablePx = with(density) { maxWidth.toPx() }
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
