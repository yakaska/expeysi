package com.expeysi.app.ui.ledger

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.common.RuDates
import com.expeysi.app.ui.home.DebtInitialsCircle
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.motion.MotionChipLabel
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.theme.ExpeysiFinanceTypography
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.ExpeysiTextStyles
import com.expeysi.app.ui.theme.LocalFinanceColors
import java.util.Locale
import java.util.UUID

/**
 * Общий тональный фильтр-чип для финансовых экранов (History, «Долги»,
 * «Контрагенты»). Внешний вид вынесен из History без изменений: скруглённая
 * «капсула» без рамки, высота не меньше 32dp. Активное состояние — та же
 * светлая нейтральная плашка inverseSurface, что у tonal-переключателей
 * отчётов, без синего secondaryContainer. Семантика остаётся у FilterChip.
 */
@Composable
internal fun FinancialFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    labelMaxWidth: Dp = 160.dp,
    expanded: Boolean = false,
    animateSelection: Boolean = false,
    enabled: Boolean = true,
    accentUnselected: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val background = when {
        selected -> scheme.inverseSurface
        accentUnselected -> scheme.primary.copy(alpha = 0.10f)
        else -> scheme.surfaceContainerHigh
    }
    val foreground = when {
        selected -> scheme.inverseOnSurface
        accentUnselected -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    val iconColor = if (!selected && accentUnselected) scheme.primary else scheme.onSurfaceVariant
    val disabledContainer = scheme.onSurface.copy(alpha = 0.12f)
    val disabledContent = scheme.onSurface.copy(alpha = 0.38f)
    val container = if (animateSelection) {
        animateColorAsState(background, ExpeysiMotion.standard(ExpeysiMotion.CHIP_MS), label = "ChipContainer").value
    } else {
        background
    }
    val labelColor = if (animateSelection) {
        animateColorAsState(foreground, ExpeysiMotion.standard(ExpeysiMotion.CHIP_MS), label = "ChipLabel").value
    } else {
        foreground
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = {
            MotionChipLabel(text = label, modifier = Modifier.widthIn(max = labelMaxWidth)) { currentLabel ->
                Text(
                    text = currentLabel,
                    style = ExpeysiTextStyles.chipLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingIcon = leadingIcon?.let { icon ->
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(18.dp)
                        .motionChevron(expanded),
                )
            }
        },
        trailingIcon = trailingIcon?.let { icon ->
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        shape = CircleShape,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = container,
            labelColor = labelColor,
            iconColor = iconColor,
            disabledContainerColor = disabledContainer,
            disabledLabelColor = disabledContent,
            disabledLeadingIconColor = disabledContent,
            disabledTrailingIconColor = disabledContent,
            selectedContainerColor = container,
            disabledSelectedContainerColor = disabledContainer,
            selectedLabelColor = labelColor,
            selectedLeadingIconColor = MaterialTheme.colorScheme.inverseOnSurface,
            selectedTrailingIconColor = MaterialTheme.colorScheme.inverseOnSurface,
        ),
        modifier = modifier.heightIn(min = 32.dp),
    )
}

/**
 * Активный дополнительный фильтр: тот же тональный чип, но выбран и удаляется
 * нажатием на крестик (нажатие на весь чип). Material FilterChip сам добавляет
 * минимальную область касания 48dp.
 */
@Composable
internal fun RemovableFilterChip(
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    removeContentDescription: String? = null,
    containerColor: Color? = null,
    contentColor: Color? = null,
    trailingIconTint: Color? = null,
    labelMaxWidth: Dp = 160.dp,
    trailingIconEndPadding: Dp = 0.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val selectedContainer = containerColor ?: scheme.inverseSurface
    val labelColor = contentColor ?: scheme.inverseOnSurface
    val trailingTint = trailingIconTint ?: scheme.inverseOnSurface
    val removeDescription = removeContentDescription ?: stringResource(R.string.common_remove_filter_cd, label)
    FilterChip(
        selected = true,
        onClick = onRemove,
        leadingIcon = leadingIcon,
        label = {
            MotionChipLabel(text = label, modifier = Modifier.widthIn(max = labelMaxWidth)) { currentLabel ->
                Text(
                    text = currentLabel,
                    style = ExpeysiTextStyles.chipLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailingIcon = {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = removeDescription,
                tint = trailingTint,
                modifier = Modifier
                    .padding(end = trailingIconEndPadding)
                    .size(18.dp),
            )
        },
        shape = CircleShape,
        border = null,
        elevation = FilterChipDefaults.filterChipElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = containerColor ?: scheme.surfaceContainerHigh,
            labelColor = labelColor,
            iconColor = labelColor,
            selectedContainerColor = selectedContainer,
            selectedLabelColor = labelColor,
            selectedLeadingIconColor = labelColor,
            selectedTrailingIconColor = trailingTint,
        ),
        modifier = modifier.heightIn(min = 32.dp),
    )
}

/**
 * Универсальная горизонтальная полоса с двумя сегментами. Доли — только
 * геометрия: сумма денег в неё не превращается. Ведущий сегмент занимает всё
 * место слева от хвостового (с учётом gap), хвостовой растёт справа. Доли
 * нормализуются относительно их суммы, поэтому полоса всегда заполнена.
 *
 * По умолчанию нет искусственных минимальных ширин: нулевая сторона не
 * рисуется. [minTrailingWidth], [gap] и [trackColor] позволяют сохранить
 * прежний вид полосы комиссий переводов. [contentDescription] — готовая
 * локализованная подпись с обеими суммами.
 */
@Composable
internal fun SegmentedAmountIndicator(
    leadingFraction: Float,
    trailingFraction: Float,
    leadingColor: Color,
    trailingColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    minTrailingWidth: Dp = 0.dp,
    gap: Dp = 0.dp,
    trackColor: Color = Color.Transparent,
    contentDescription: String? = null,
    animationLabel: String = "segmentedAmountShare",
) {
    val safeLeading = leadingFraction.coerceAtLeast(0f)
    val safeTrailing = trailingFraction.coerceAtLeast(0f)
    val total = safeLeading + safeTrailing
    val hasLeading = total > 0f && safeLeading > 0f
    val hasTrailing = total > 0f && safeTrailing > 0f
    val targetShare = if (total > 0f) (safeTrailing / total).coerceIn(0f, 1f) else 0f
    val animatedTrailingShare by animateFloatAsState(
        targetValue = targetShare,
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHART_MS),
        label = animationLabel,
    )
    val description = contentDescription
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .then(
                if (description != null) {
                    Modifier.semantics { this.contentDescription = description }
                } else {
                    Modifier
                },
            ),
    ) {
        val radius = size.height / 2f
        if (trackColor != Color.Transparent) {
            drawRoundRect(
                color = trackColor,
                cornerRadius = CornerRadius(radius, radius),
            )
        }
        if (!hasLeading && !hasTrailing) return@Canvas
        if (gap.value > 0f) {
            // С зазором (полоса комиссий переводов) сегменты — отдельные
            // скруглённые «капсулы»; так было в исходном индикаторе.
            if (!hasTrailing) {
                if (hasLeading) {
                    drawRoundRect(
                        color = leadingColor,
                        size = size,
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
                return@Canvas
            }
            val trailingWidth = (size.width * animatedTrailingShare)
                .coerceAtLeast(minTrailingWidth.toPx())
                .coerceAtMost(size.width)
            val leadingWidth = if (hasLeading) {
                (size.width - trailingWidth - gap.toPx()).coerceAtLeast(0f)
            } else {
                0f
            }
            if (leadingWidth > 0f) {
                drawRoundRect(
                    color = leadingColor,
                    size = Size(leadingWidth, size.height),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
            if (trailingWidth > 0f) {
                drawRoundRect(
                    color = trailingColor,
                    topLeft = Offset(size.width - trailingWidth, 0f),
                    size = Size(trailingWidth, size.height),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
        } else {
            // Без зазора части образуют одну «пилюлю»: скруглены только
            // внешние края, а стык двух цветов прямой.
            val trailingWidth = if (hasTrailing) {
                (size.width * animatedTrailingShare)
                    .coerceAtLeast(minTrailingWidth.toPx())
                    .coerceAtMost(size.width)
            } else {
                0f
            }
            val leadingWidth = if (hasLeading) {
                (size.width - trailingWidth).coerceAtLeast(0f)
            } else {
                0f
            }
            val trailingStart = size.width - trailingWidth
            val pillPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        Rect(0f, 0f, size.width, size.height),
                        CornerRadius(radius, radius),
                    ),
                )
            }
            clipPath(pillPath) {
                if (leadingWidth > 0f) {
                    drawRect(
                        color = leadingColor,
                        size = Size(leadingWidth, size.height),
                    )
                }
                if (trailingWidth > 0f) {
                    drawRect(
                        color = trailingColor,
                        topLeft = Offset(trailingStart, 0f),
                        size = Size(trailingWidth, size.height),
                    )
                }
            }
        }
    }
}

/**
 * Ряд из трёх (или другого числа) равных тональных быстрых действий.
 * Кнопки не primary: нейтральный контейнер surfaceContainer, подписи
 * onSurface, цвет несёт только приглушённая иконка. Высота ряда выравнивает
 * кнопки по самому высокому переносу подписи, но не ниже 56dp.
 */
@Composable
internal fun QuickActionRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * Одно тональное действие. [label] уже локализован. Подпись всегда нейтральная
 * (onSurface), иконка — единый приглушённый primary. В выключенном состоянии
 * остаётся читаемая нейтральная подпись. Семантика — Role.Button, касание не
 * меньше 56dp по высоте.
 */
@Composable
internal fun RowScope.QuickActionItem(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labelColor = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }
    val iconColor = if (enabled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.82f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    }
    val windowWidth = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val compactLabel = windowWidth < 360.dp && LocalDensity.current.fontScale > 1.15f
    val labelSize = if (compactLabel) 10.5.sp else 13.sp
    Column(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = labelColor,
            fontSize = labelSize,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Компактная строка просрочки: часы + «Просрочено с 24 дек.». Если
 * просрочено несколько обязательств, показывается их количество; срок —
 * самый ранний среди реально просроченных. Цвет только приглушённый error,
 * без отдельной красной карточки или крупного бейджа.
 */
@Composable
internal fun DebtOverdueIndicator(
    summary: DebtOverdueSummary,
    modifier: Modifier = Modifier,
    locale: Locale = Locale.getDefault(),
) {
    if (summary.count <= 0) return
    val accent = MaterialTheme.colorScheme.error.copy(alpha = 0.86f)
    val dateText = summary.earliestDueDate?.let { RuDates.dayMonthShort(it, locale) }
    val text = when {
        dateText != null && summary.count == 1 -> stringResource(R.string.debts_overdue_since, dateText)
        dateText != null -> stringResource(R.string.debts_overdue_since_count, summary.count, dateText)
        summary.count == 1 -> stringResource(R.string.debt_overdue_badge)
        else -> stringResource(R.string.debts_overdue_count, summary.count)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            color = accent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/**
 * Компактная tonal-кнопка взаимозачёта внутри валютной секции. Визуальная
 * высота 36dp, но внешняя область касания — не меньше 48dp. Фон нейтральный
 * surfaceContainerHigh, акцент только у иконки и подписи.
 */
@Composable
internal fun DebtOffsetButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (enabled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    }
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .indication(interaction, LocalIndication.current)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SwapHoriz,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/**
 * Аватар контрагента: для организации — иконка здания, для человека — круг
 * с инициалами. Тон берётся детерминированно из [seed] (id контрагента), а не
 * из имени или случайного числа: одинаковый человек имеет одинаковый цвет во
 * всех списках. Используется уже существующая палитра приложения, но на
 * небольшой прозрачной подложке, чтобы не спорить с финансовыми акцентами.
 */
@Composable
internal fun CounterpartyAvatar(
    name: String,
    type: String?,
    size: Dp = 42.dp,
    seed: UUID? = null,
) {
    val palette = remember { listOf("blue", "deep_purple", "teal", "amber", "pink") }
    val hash = seed?.hashCode() ?: name.hashCode()
    val index = ((hash % palette.size) + palette.size) % palette.size
    val container = CategoryPalette.color(palette[index]).copy(alpha = 0.18f)
    val content = MaterialTheme.colorScheme.onSurface
    if (type == "ORGANIZATION") {
        Box(
            modifier = Modifier
                .size(size)
                .background(container, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Apartment,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(if (size >= 40.dp) 20.dp else 17.dp),
            )
        }
    } else {
        DebtInitialsCircle(
            initials = HomeDebts.debtInitials(name),
            circleSize = size,
            containerColor = container,
            contentColor = content,
        )
    }
}

/**
 * Компактное округлое поле поиска в тоне верхней панели приложения:
 * surfaceContainerHigh, радиус 24dp, иконка слева, крестик очистки справа.
 * [requestFocus] — одноразовый запрос фокуса (например, после раскрытия
 * поиска по иконке); после запроса вызывается [onFocusRequested], чтобы
 * повторный вход в композицию (скролл списка) не открывал клавиатуру снова.
 */
@Composable
internal fun FinancialSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    requestFocus: Boolean = false,
    onFocusRequested: () -> Unit = {},
    onTune: (() -> Unit)? = null,
) {
    val inputStyle = if (onTune != null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            runCatching { focusRequester.requestFocus() }
            onFocusRequested()
        }
    }
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = inputStyle.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = inputStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.common_search_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else if (onTune == null) {
                    Spacer(Modifier.width(8.dp))
                }
                if (onTune != null) {
                    IconButton(onClick = onTune) {
                        Icon(Icons.Filled.Tune, stringResource(R.string.analysis_filters), Modifier.size(22.dp))
                    }
                }
            }
        },
    )
}

/** Денежная сумма со знаком: плюс для положительной, минус форматтера для отрицательной, ноль без плюса. */
internal fun signedHomeMoney(amountMinor: Long, currency: String): String = if (amountMinor > 0L) {
    "+" + homeMoney(amountMinor, currency)
} else {
    homeMoney(amountMinor, currency)
}

/** Базовый стиль с табличными цифрами: суммы не «прыгают» при смене значения. */
@Composable
internal fun tnumTextStyle(): TextStyle = ExpeysiFinanceTypography.amountSmall

/** Смысловой цвет суммы: доходы, расходы, ноль — нейтральный onSurface. */
@Composable
internal fun financeAmountColor(amountMinor: Long): Color {
    val financeColors = LocalFinanceColors.current
    return when {
        amountMinor > 0L -> financeColors.income
        amountMinor < 0L -> financeColors.expense
        else -> MaterialTheme.colorScheme.onSurface
    }
}

/**
 * Денежная сумма в одну строку: при нехватке ширины или крупном шрифте
 * уменьшается только кегль, не обрезая сумму. [maxWidth] ограничивает
 * колонку, [fillWidth] растягивает текстовый блок на доступное место.
 */
@Composable
internal fun FinanceAutoSizeMoneyText(
    text: String,
    color: Color,
    maxFontSize: TextUnit,
    minFontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Medium,
    textAlign: TextAlign = TextAlign.Start,
    fillWidth: Boolean = true,
    maxWidth: Dp? = null,
    lineHeightRatio: Float = 1.18f,
    letterSpacing: TextUnit = 0.sp,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = ExpeysiFinanceTypography.amountMedium.copy(
        fontWeight = fontWeight,
        letterSpacing = letterSpacing,
    )
    val containerModifier = when {
        maxWidth != null -> modifier.widthIn(max = maxWidth)
        fillWidth -> modifier.fillMaxWidth()
        else -> modifier
    }
    BoxWithConstraints(
        modifier = containerModifier,
        contentAlignment = if (textAlign == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        val availablePx = constraints.maxWidth
        val fontSize = remember(
            text,
            availablePx,
            density,
            maxFontSize,
            minFontSize,
            fontWeight,
            baseStyle,
            lineHeightRatio,
        ) {
            var probe = maxFontSize.value
            while (probe > minFontSize.value) {
                val width = measurer.measure(
                    text = text,
                    style = baseStyle.copy(
                        fontSize = probe.sp,
                        lineHeight = (probe * lineHeightRatio).sp,
                    ),
                    maxLines = 1,
                    softWrap = false,
                ).size.width
                if (width <= availablePx) break
                probe -= 0.5f
            }
            probe.sp
        }
        val fittedStyle = remember(fontSize, fontWeight, baseStyle, lineHeightRatio) {
            baseStyle.copy(
                fontSize = fontSize,
                lineHeight = (fontSize.value * lineHeightRatio).sp,
            )
        }
        Text(
            text = text,
            color = color,
            style = fittedStyle,
            textAlign = textAlign,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fillWidth && maxWidth == null) Modifier.fillMaxWidth() else Modifier,
        )
    }
}
