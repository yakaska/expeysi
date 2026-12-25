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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.theme.LocalFinanceColors
import java.util.Locale

/**
 * Карточка долгов главной. При открытых долгах показывает только заголовок
 * и сводку по всем валютам, без открытых — заголовок и действие «Новый долг».
 * Вся карточка, кроме строки «Новый долг», открывает экран долгов.
 */
@Composable
internal fun HomeDebtsCard(
    model: HomeDebtsModel,
    onOpenDebts: () -> Unit,
    onAddDebt: (() -> Unit)?,
    modifier: Modifier = Modifier,
    locale: Locale = Locale.getDefault(),
) {
    HomeCard(modifier = modifier.clickable(onClick = onOpenDebts)) {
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
        if (model.hasOpenDebts) {
            Spacer(Modifier.height(12.dp))
            DebtsSummary(
                receivable = model.receivable,
                payable = model.payable,
                locale = locale,
            )
            Spacer(Modifier.height(12.dp))
        } else if (onAddDebt != null) {
            Spacer(Modifier.height(12.dp))
            HomeCardDivider()
            HomeAddRow(label = stringResource(R.string.debts_add), onClick = onAddDebt)
        } else {
            // Только чтение: строку добавления не показываем, оставляем прежнюю подсказку.
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.home_debts_empty),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    receivableLabel: String = stringResource(R.string.journal_receivable),
    payableLabel: String = stringResource(R.string.journal_payable),
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DebtSummaryColumn(
            label = receivableLabel,
            totals = receivable,
            amountColor = LocalFinanceColors.current.income,
            locale = locale,
            modifier = Modifier.weight(1f),
        )
        DebtSummaryColumn(
            label = payableLabel,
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
