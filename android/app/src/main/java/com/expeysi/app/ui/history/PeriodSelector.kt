package com.expeysi.app.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.common.DateRangePickerDialog
import com.expeysi.app.ui.theme.ExpeysiSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Метка периода истории: День / Неделя / … / Всё время. */
internal fun HistoryPeriod.labelRes(): Int = when (this) {
    HistoryPeriod.DAY -> R.string.period_day
    HistoryPeriod.WEEK -> R.string.period_week
    HistoryPeriod.MONTH -> R.string.period_month
    HistoryPeriod.QUARTER -> R.string.period_quarter
    HistoryPeriod.HALF_YEAR -> R.string.period_half_year
    HistoryPeriod.YEAR -> R.string.period_year
    HistoryPeriod.ALL -> R.string.period_all
}

private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yy")

private data class PeriodSheetOption(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * Шторка выбора периода, одинаковая для отчётов и анализа:
 * скользящие периоды и произвольный диапазон дат.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeriodPickerSheet(
    period: HistoryPeriod,
    customRange: DateRangeFilter?,
    onPeriodSelected: (HistoryPeriod) -> Unit,
    onRangeSelected: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    var showRangePicker by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Text(
            text = stringResource(R.string.period_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            HistoryPeriod.entries.forEach { value ->
                val label = stringResource(value.labelRes())
                val selected = customRange == null && period == value
                PeriodOptionRow(
                    label = label,
                    selected = selected,
                    onClick = {
                        onPeriodSelected(value)
                        onDismiss()
                    },
                )
            }
            PeriodOptionRow(
                label = stringResource(R.string.period_custom_range),
                selected = customRange != null,
                onClick = { showRangePicker = true },
            )
        }
        if (showRangePicker) {
            DateRangePickerDialog(
                initialStart = customRange?.startLocalDate(),
                initialEnd = customRange?.endLocalDate(),
                onConfirm = onRangeSelected,
                onDismiss = onDismiss,
            )
        }
    }
}

/** Пункт выбора периода с галочкой у выбранного значения. */
@Composable
private fun PeriodOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = {
            Text(
                label,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        },
        trailingContent = {
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = stringResource(R.string.period_selected_cd),
                )
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** Триггер-карточка отчётов: текущий выбор периода и открытие шторки. */
@Composable
fun PeriodSelector(
    period: HistoryPeriod,
    customRange: DateRangeFilter?,
    onPeriodSelected: (HistoryPeriod) -> Unit,
    onRangeSelected: (LocalDate, LocalDate) -> Unit,
    modifier: Modifier = Modifier.padding(
        horizontal = ExpeysiSpacing.ScreenHorizontal,
        vertical = ExpeysiSpacing.CompactGap,
    ),
    label: String? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    previousEnabled: Boolean = true,
    nextEnabled: Boolean = true,
) {
    var showSheet by remember { mutableStateOf(false) }
    PeriodFilterChip(
        label = label ?: customRange?.let { rangeLabel(it) } ?: stringResource(period.labelRes()),
        onClick = { showSheet = true },
        modifier = modifier,
        onPrevious = onPrevious,
        onNext = onNext,
        previousEnabled = previousEnabled,
        nextEnabled = nextEnabled,
    )
    if (showSheet) {
        PeriodPickerSheet(
            period = period,
            customRange = customRange,
            onPeriodSelected = onPeriodSelected,
            onRangeSelected = onRangeSelected,
            onDismiss = { showSheet = false },
        )
    }
}

/**
 * Общий компактный триггер периода для фильтров отчётов: визуально та же
 * tonal-плашка, что и chips, с отдельными кнопками-стрелками по краям.
 * Стрелки имеют touch target 48dp; стрелки не показываются, если навигация
 * недоступна вызывающему экрану.
 */
@Composable
internal fun PeriodFilterChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    previousEnabled: Boolean = true,
    nextEnabled: Boolean = true,
) {
    val pickLabel = stringResource(R.string.period_pick_cd)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onPrevious != null) {
                IconButton(
                    onClick = onPrevious,
                    enabled = previousEnabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Outlined.ChevronLeft,
                        contentDescription = stringResource(R.string.analysis_prev_period_cd),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(onClickLabel = pickLabel, onClick = onClick)
                    .padding(horizontal = ExpeysiSpacing.CompactGap),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(ExpeysiSpacing.TinyGap))
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (onNext != null) {
                IconButton(
                    onClick = onNext,
                    enabled = nextEnabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = stringResource(R.string.analysis_next_period_cd),
                    )
                }
            }
        }
    }
}

internal fun rangeLabel(range: DateRangeFilter): String {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(range.startMillis).atZone(zone).format(dayFormatter)
    val end = Instant.ofEpochMilli(range.endMillisExclusive - 1).atZone(zone).format(dayFormatter)
    return "$start–$end"
}

/** Начало диапазона пикеру: millis хранятся в системной зоне (см. DateRangeFilter.ofDays). */
private fun DateRangeFilter.startLocalDate(): LocalDate = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalDate()

/** Конец диапазона пикеру: миллисекунда конца дня, у последнего дня — от неё же. */
private fun DateRangeFilter.endLocalDate(): LocalDate = Instant.ofEpochMilli(endMillisExclusive - 1).atZone(ZoneId.systemDefault()).toLocalDate()
