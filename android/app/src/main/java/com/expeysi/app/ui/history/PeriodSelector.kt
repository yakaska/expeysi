package com.expeysi.app.ui.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.common.DateRangePickerDialog
import com.expeysi.app.ui.motion.MotionChipLabel
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import kotlinx.coroutines.launch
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

private const val SELECTION_MS = 150

private val quickPeriods = listOf(
    HistoryPeriod.DAY,
    HistoryPeriod.WEEK,
    HistoryPeriod.MONTH,
    HistoryPeriod.QUARTER,
    HistoryPeriod.HALF_YEAR,
    HistoryPeriod.YEAR,
)

/** Общая шторка периода. Дополнительные настройки отчёта размещаются после диапазона. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeriodPickerSheet(
    period: HistoryPeriod,
    customRange: DateRangeFilter?,
    onPeriodSelected: (HistoryPeriod) -> Unit,
    onRangeSelected: ((LocalDate, LocalDate) -> Unit)?,
    onDismiss: () -> Unit,
    availablePeriods: Collection<HistoryPeriod> = HistoryPeriod.entries,
    initialStart: LocalDate? = customRange?.startLocalDate(),
    initialEnd: LocalDate? = customRange?.endLocalDate(),
    extraContent: (@Composable () -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var showRangePicker by rememberSaveable { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                closing = false
                if (!sheetState.isVisible) onDismiss()
            }
        }
    }
    val choose: (HistoryPeriod) -> Unit = { value ->
        if (!closing) {
            onPeriodSelected(value)
            close()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = ExpeysiSpacing.ScreenHorizontal).padding(bottom = 16.dp),
        ) {
            Text(
                stringResource(R.string.period_title),
                style = MaterialTheme.typography.titleLarge,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val presets = quickPeriods.filter { it in availablePeriods }
            val all = HistoryPeriod.ALL in availablePeriods
            if (presets.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                PeriodGrid(presets, period.takeIf { customRange == null }, choose)
                if (all || onRangeSelected != null) {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
            }
            Spacer(Modifier.height(12.dp))
            if (all) {
                PeriodAction(
                    label = stringResource(R.string.period_all),
                    selected = customRange == null && period == HistoryPeriod.ALL,
                    onClick = { choose(HistoryPeriod.ALL) },
                )
            }
            if (onRangeSelected != null) {
                PeriodAction(
                    label = stringResource(R.string.common_date_range),
                    selected = customRange != null,
                    rangeAction = true,
                    subtitle = customRange?.let { rangeLabel(it) },
                    onClick = { if (!closing) showRangePicker = true },
                )
            }
            extraContent?.invoke()
        }
        if (showRangePicker && onRangeSelected != null) {
            DateRangePickerDialog(
                initialStart = initialStart,
                initialEnd = initialEnd,
                onConfirm = onRangeSelected,
                onDismiss = {
                    showRangePicker = false
                    close()
                },
            )
        }
    }
}

@Composable
private fun PeriodGrid(
    periods: List<HistoryPeriod>,
    selected: HistoryPeriod?,
    onSelect: (HistoryPeriod) -> Unit,
) {
    val labels = periods.map { stringResource(it.labelRes()) }
    val style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = remember(labels, style, measurer, density) {
        labels.maxOf { measurer.measure(it, style, softWrap = false).size.width }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = ExpeysiSpacing.InnerGap
        val minWidth = with(density) { widest.toDp() } + 12.dp
        val columns = if (maxWidth >= minWidth * 3 + gap * 2) 3 else 2
        val colors = MaterialTheme.colorScheme
        Column(Modifier.selectableGroup()) {
            periods.indices.chunked(columns).forEach { indices ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    indices.forEach { index ->
                        val value = periods[index]
                        val active = selected == value
                        val press = remember { MutableInteractionSource() }
                        val fill by animateColorAsState(
                            if (active) colors.secondaryContainer else colors.surfaceContainerHighest,
                            ExpeysiMotion.standard(SELECTION_MS),
                            label = "PeriodFill",
                        )
                        val ink by animateColorAsState(
                            if (active) colors.onSecondaryContainer else colors.onSurface,
                            ExpeysiMotion.standard(SELECTION_MS),
                            label = "PeriodLabel",
                        )
                        // Визуальная высота 40 dp, область нажатия 48 dp.
                        Box(
                            Modifier.weight(1f)
                                .selectable(
                                    selected = active,
                                    interactionSource = press,
                                    indication = null,
                                    role = Role.RadioButton,
                                ) { onSelect(value) }
                                .padding(vertical = 4.dp)
                                .clip(CircleShape)
                                .background(fill)
                                .indication(press, LocalIndication.current)
                                .heightIn(min = 40.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(labels[index], color = ink, style = style, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(columns - indices.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun PeriodAction(
    label: String,
    selected: Boolean,
    rangeAction: Boolean = false,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        if (selected) colors.primary.copy(alpha = 0.15f) else Color.Transparent,
        ExpeysiMotion.standard(SELECTION_MS),
        label = "PeriodAction",
    )
    val iconColor = if (selected) colors.primary else colors.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp))
            .background(fill).selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            if (rangeAction) Icons.Outlined.CalendarToday else Icons.Filled.AllInclusive,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(24.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = if (selected) colors.primary else colors.onSurface,
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        if (rangeAction) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = iconColor)
        } else {
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(ExpeysiMotion.enter(SELECTION_MS)) + scaleIn(ExpeysiMotion.enter(SELECTION_MS)),
                exit = fadeOut(ExpeysiMotion.exit(SELECTION_MS)),
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = colors.primary)
            }
        }
    }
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
        expanded = showSheet,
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
    expanded: Boolean = false,
) {
    val pickLabel = stringResource(R.string.period_pick_cd)
    val periodPress = remember { MutableInteractionSource() }
    val containerHeight = with(LocalDensity.current) {
        maxOf(32.dp, MaterialTheme.typography.labelLarge.lineHeight.toDp())
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(containerHeight)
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
                PeriodArrow(
                    onClick = onPrevious,
                    enabled = previousEnabled,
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
                    .heightIn(min = 48.dp)
                    .clickable(
                        interactionSource = periodPress,
                        indication = null,
                        onClickLabel = pickLabel,
                        onClick = onClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.matchParentSize()
                        .padding(vertical = 8.dp)
                        .clip(CircleShape)
                        .indication(periodPress, LocalIndication.current),
                )
                Row(
                    modifier = Modifier.padding(horizontal = ExpeysiSpacing.CompactGap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    MotionChipLabel(
                        text = label,
                        modifier = Modifier.weight(1f, fill = false),
                    ) { currentLabel ->
                        Text(
                            text = currentLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(ExpeysiSpacing.TinyGap))
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .motionChevron(expanded),
                    )
                }
            }
            if (onNext != null) {
                PeriodArrow(
                    onClick = onNext,
                    enabled = nextEnabled,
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

/** Индикация ограничена высотой плашки, область нажатия остаётся 48 dp. */
@Composable
private fun PeriodArrow(enabled: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(
                interactionSource = press,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(8.dp)
            .clip(CircleShape)
            .indication(press, LocalIndication.current),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides
                if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ) {
            icon()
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
