package com.expeysi.app.ui.ledger

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.ui.icons.CategoryIcon

// Общие компоненты списков-справочников (счета, категории): карточка группы вне и внутри LazyColumn.

internal val GroupCardContentColor: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
private val GroupCardDividerColor: Color
    @Composable get() = MaterialTheme.colorScheme.outlineVariant
private val GroupListHeaderColor: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val GroupCardCornerSize = 16.dp

/** Скругление элемента карточки: первая строка — верхние углы, последняя — нижние, одиночная — все. */
internal fun groupCardRowShape(isFirst: Boolean, isLast: Boolean): RoundedCornerShape = when {
    isFirst && isLast -> RoundedCornerShape(GroupCardCornerSize)
    isFirst -> RoundedCornerShape(topStart = GroupCardCornerSize, topEnd = GroupCardCornerSize)
    isLast -> RoundedCornerShape(bottomStart = GroupCardCornerSize, bottomEnd = GroupCardCornerSize)
    else -> RoundedCornerShape(0.dp)
}

/** Заголовок группы вне карточки: подпись и необязательный итог одним мелким стилем. */
@Composable
internal fun GroupHeaderRow(
    label: String,
    total: String? = null,
    negative: Boolean = false,
    style: TextStyle = MaterialTheme.typography.labelLarge,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Text(
            text = label,
            style = style,
            color = GroupListHeaderColor,
            modifier = Modifier.weight(1f),
        )
        if (total != null) {
            Text(
                text = total,
                style = style,
                color = if (negative) MaterialTheme.colorScheme.error else GroupListHeaderColor,
            )
        }
    }
}

/**
 * Разделитель между строками карточки: слева под название, не под иконки
 * (16dp паддинг строки + 48dp круг иконки + 16dp зазор = 80dp), справа до края строки.
 */
@Composable
internal fun GroupCardDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 80.dp, end = 16.dp),
        thickness = 1.dp,
        color = GroupCardDividerColor,
    )
}

/**
 * Элемент построчной карточки: общая заливка группы, скругление только у первой
 * и последней строк, разделитель между строками (не после последней).
 */
@Composable
internal fun GroupCardRowItem(
    isFirst: Boolean,
    isLast: Boolean,
    content: @Composable () -> Unit,
) {
    // Контейнер-колонка (не Box): строка и разделитель под ней складываются вертикально,
    // иначе разделитель накладывался бы на верх кромки строки.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(groupCardRowShape(isFirst, isLast))
            .background(GroupCardContentColor),
    ) {
        content()
        if (!isLast) {
            GroupCardDivider()
        }
    }
}

/**
 * Строка элемента с иконкой: круг 48dp со глифом 24dp, название 16sp, минимум высоты 72dp.
 * icon — произвольный слот иконки: если задан, рисуется вместо встроенного CategoryIcon;
 * subtitle — подписи ПОД названием (увеличивают высоту строки); badge — значок в один ряд
 * с названием справа, высоту строки не меняет; trailing — содержимое справа (например сумма).
 * onClick/onLongClick — nullable: null отключает жест целиком (строки без действий не получают ripple).
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun GroupItemRow(
    iconKey: String,
    colorKey: String,
    headline: String,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    badge: (@Composable () -> Unit)? = null,
) {
    val clickableModifier = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick,
        )
    } else {
        Modifier
    }
    Row(
        modifier = clickableModifier
            .then(modifier)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Круг иконки 48dp со глифом 24dp; слот icon заменяет встроенную иконку.
        if (icon != null) {
            icon()
        } else {
            CategoryIcon(iconKey = iconKey, colorKey = colorKey, size = 48.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            // Длинное имя обрезается и не перекрывает содержимое справа.
            Text(
                text = headline,
                style = MaterialTheme.typography.bodyLarge, // 16sp
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                subtitle()
            }
        }
        // Значок в ряд с названием: прижат к правому краю строкой названия.
        if (badge != null) {
            badge()
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/** Одно действие шторки. */
internal data class GroupSheetAction(val label: String, val action: () -> Unit)

/** Нижняя шторка действий элемента справочника: имя в заголовке и список доступных действий. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun GroupActionsSheet(
    name: String,
    actions: List<GroupSheetAction>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = sheetState.currentValue == SheetValue.Expanded,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Column(modifier = Modifier.padding(bottom = 16.dp)) {
            actions.forEach { action ->
                ListItem(
                    headlineContent = { Text(action.label) },
                    modifier = Modifier.clickable(onClick = action.action),
                )
            }
        }
    }
}
