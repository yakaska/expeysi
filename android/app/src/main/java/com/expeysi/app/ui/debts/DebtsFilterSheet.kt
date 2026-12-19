package com.expeysi.app.ui.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.LocalFinanceColors

/**
 * Шторка фильтра сторон долга: «Все» / «Мне должны» / «Я должен». Иконки
 * направления тонированы стороной долга, по единой стрелочной системе
 * долгового интерфейса: зелёная вверх — дал в долг («мне должны»),
 * красная вниз — взял в долг («я должен»); у каждого варианта счётчик
 * строк, посчитанный по открытым данным до применения фильтра. Выбранный
 * вариант выделен таблеткой
 * secondaryContainer с контентом onSecondaryContainer — той же парой, что
 * у тонированной кнопки погашения и выделенного сегмента переключателя
 * «По долгам»; тёмная тема красит primaryContainer в плотный яркий синий,
 * не годится для выделения. Активный фильтр
 * сбрасывается кнопкой «Сбросить». Изменение применяется сразу, шторка
 * закрывается.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtsFilterSheet(
    selected: DebtsSideFilter,
    counts: DebtsSideFilterCounts?,
    onSelect: (DebtsSideFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DebtStyle.inset)
                .padding(bottom = DebtStyle.inset),
        ) {
            Text(
                text = stringResource(R.string.analysis_filters),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = DebtStyle.gap),
            )
            Column(verticalArrangement = Arrangement.spacedBy(DebtStyle.gap)) {
                DebtsSideFilter.entries.forEach { option ->
                    DebtsFilterOptionRow(
                        option = option,
                        counts = counts,
                        selected = option == selected,
                        onClick = { onSelect(option) },
                    )
                }
            }
            // «Все» и «Сбросить» делают одно и то же: кнопка нужна как явный
            // сброс, пока фильтр нестандартный.
            if (selected != DebtsSideFilter.ALL) {
                TextButton(
                    onClick = { onSelect(DebtsSideFilter.ALL) },
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Text(text = stringResource(R.string.analysis_reset))
                }
            }
        }
    }
}

/**
 * Вариант фильтра: иконка направления тонирована стороной долга (зелёная —
 * «мне должны», красная — «я должен»), название и число контрагентов,
 * прошедших вариант; «Все» остаётся нейтральной. Выбранный вариант —
 * «таблетка» secondaryContainer: текст и галочка на ней окрашены
 * onSecondaryContainer, а не финансовыми тонами; невыбранный остаётся
 * нейтральным. Вся строка — цель касания от 48dp.
 */
@Composable
private fun DebtsFilterOptionRow(
    option: DebtsSideFilter,
    counts: DebtsSideFilterCounts?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val count = when (option) {
        DebtsSideFilter.ALL -> counts?.all
        DebtsSideFilter.OWED_TO_ME -> counts?.owedToMe
        DebtsSideFilter.OWED_BY_ME -> counts?.owedByMe
    }
    val financeColors = LocalFinanceColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DebtStyle.pill)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    Color.Transparent
                },
            )
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = DebtStyle.gap, vertical = DebtStyle.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = when (option) {
                    DebtsSideFilter.ALL -> Icons.AutoMirrored.Filled.List
                    // Стрелки как во всём долговом интерфейсе: вверх — дал в
                    // долг, вниз — взял в долг; направление дублируется
                    // словами в подписи, стрелка тонирована стороной долга.
                    DebtsSideFilter.OWED_TO_ME -> Icons.Filled.ArrowUpward
                    DebtsSideFilter.OWED_BY_ME -> Icons.Filled.ArrowDownward
                },
                contentDescription = null,
                tint = when (option) {
                    DebtsSideFilter.ALL -> if (selected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    // Зелёный — «мне должны», красный — «я должен»: те же
                    // финансовые тона, что у сумм и аватарных бейджей.
                    DebtsSideFilter.OWED_TO_ME -> financeColors.income
                    DebtsSideFilter.OWED_BY_ME -> financeColors.expense
                },
                modifier = Modifier.size(24.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                text = stringResource(option.labelRes()),
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            if (count != null) {
                Text(
                    text = pluralStringResource(R.plurals.debts_filter_extra_counterparties, count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = stringResource(R.string.period_selected_cd),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/* ----------------------------------- Previews ----------------------------------- */

@Preview(name = "Шторка фильтра / light", showBackground = true)
@Composable
private fun PreviewDebtsFilterSheet() {
    ExpeysiTheme {
        DebtsFilterSheet(
            selected = DebtsSideFilter.OWED_TO_ME,
            counts = DebtsSideFilterCounts(all = 5, owedToMe = 3, owedByMe = 2),
            onSelect = {},
            onDismiss = {},
        )
    }
}

@Preview(name = "Шторка фильтра / сброс скрыт", showBackground = true)
@Composable
private fun PreviewDebtsFilterSheetAll() {
    ExpeysiTheme {
        DebtsFilterSheet(
            selected = DebtsSideFilter.ALL,
            counts = null,
            onSelect = {},
            onDismiss = {},
        )
    }
}
