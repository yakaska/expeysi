package com.expeysi.app.ui.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.common.fieldColors
import com.expeysi.app.data.db.CounterpartyEntity
import java.time.LocalDate

/**
 * Строка выбора (счёт, контрагент, срок) в карточках форм долгов: пока
 * ничего не выбрано — подпись поля и подсказка «Выбрать…», когда выбрано —
 * значение; круглый слот иконки слева необязателен. Строка с [onClick] = null
 * показывается только для чтения: без клика и без шеврона-подсказки выбора.
 */
@Composable
internal fun DebtSelectorRow(
    modifier: Modifier = Modifier,
    label: String,
    value: String?,
    subtitle: String? = null,
    subtitleNegative: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(vertical = 8.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
    ) {
        if (icon != null) {
            icon()
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = if (icon != null) 12.dp else 0.dp),
        ) {
            if (value == null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.common_select),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (subtitleNegative) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        // Шеврон — подсказка, что строку можно открыть: строке только
        // для чтения он не нужен.
        if (onClick != null) {
            Icon(Icons.Filled.ChevronRight, contentDescription = null)
        }
    }
}

/**
 * Кружок со смысловой иконкой: фон красится tint полупрозрачно (18%), глиф —
 * отдельным цветом. По умолчанию они совпадают; пастельные фоны (primaryContainer)
 * получают контрастный глиф onPrimaryContainer — иначе pastel-on-pastel.
 */
@Composable
internal fun DebtIcon(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    glyphTint: Color = tint,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(tint.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // Иконка в кружке вдвое меньше круга — пропорции CategoryIcon.
        Icon(
            icon,
            contentDescription = null,
            tint = glyphTint,
            modifier = Modifier.size(size / 2),
        )
    }
}

/** Однострочная подпись заметки: длинный комментарий не ломает строку. */
@Composable
internal fun DebtNoteLine(note: String, modifier: Modifier = Modifier) {
    if (note.isBlank()) return
    Text(
        text = note,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Проверка срока: ноль (не задан) или одна из быстрых дат завтра/через 7/через 30 дней. */
internal fun LocalDate?.isQuickDueOption(today: LocalDate): Boolean =
    this == null || this == today.plusDays(1) || this == today.plusDays(7) || this == today.plusDays(30)

/**
 * Быстрый выбор срока возврата чипами: «Без срока», «Завтра», «+7 дней»,
 * «+30 дней» и календарь для произвольной даты. Строка чипов
 * переносится, чтобы календарь оставался видимым на узком экране.
 */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
internal fun DebtDueChipsRow(
    dueDate: LocalDate?,
    today: LocalDate,
    onSet: (LocalDate) -> Unit,
    onClear: () -> Unit,
    onCalendarClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        FilterChip(
            selected = dueDate == null,
            onClick = onClear,
            label = { Text(stringResource(R.string.debts_form_due_none)) },
        )
        FilterChip(
            selected = dueDate == today.plusDays(1),
            onClick = { onSet(today.plusDays(1)) },
            label = { Text(stringResource(R.string.debts_form_due_tomorrow)) },
        )
        FilterChip(
            selected = dueDate == today.plusDays(7),
            onClick = { onSet(today.plusDays(7)) },
            label = { Text(stringResource(R.string.debts_form_due_in_7)) },
        )
        FilterChip(
            selected = dueDate == today.plusDays(30),
            onClick = { onSet(today.plusDays(30)) },
            label = { Text(stringResource(R.string.debts_form_due_in_30)) },
        )
        // Календарь: чип выделен, когда срок вне быстрых дат — он и есть
        // «произвольная дата», клик снова открывает календарь.
        FilterChip(
            selected = dueDate != null && !dueDate.isQuickDueOption(today),
            onClick = onCalendarClick,
            label = {
                Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = stringResource(R.string.debts_form_due_calendar_cd),
                )
            },
        )
    }
}

/**
 * Заметка формы: пока заметки нет — свёрнутая строка «Добавить заметку»,
 * разворачивается по клику и не сворачивается, пока есть текст; правка
 * с сохранённой заметкой открывается развернутой. Крестика у поля нет —
 * сворачивание доступно, только когда заметка пуста.
 */
@Composable
internal fun DebtCollapsibleNote(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Заметка с текстом всегда развернута: правка записи не теряет её в свёртке.
    LaunchedEffect(value.isNotBlank()) {
        if (value.isNotBlank()) expanded = true
    }
    if (expanded) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(stringResource(R.string.add_note_label)) },
                colors = fieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            if (value.isBlank()) {
                TextButton(onClick = { expanded = false }) {
                    Text(stringResource(R.string.debts_form_note_collapse))
                }
            }
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(vertical = 8.dp),
        ) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.debts_form_note_add),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}

/**
 * Строки шторки выбора контрагента: фильтр по имени без регистра и
 * «свежесозданный» контрагент (последний использованный) первым при
 * просмотре без запроса.
 */
internal fun personSheetRows(
    counterparties: List<CounterpartyEntity>,
    recentCounterpartyId: String?,
    query: String,
): List<CounterpartyEntity> {
    val cleaned = query.trim()
    val filtered = if (cleaned.isEmpty()) {
        counterparties
    } else {
        counterparties.filter { it.name.contains(cleaned, ignoreCase = true) }
    }
    val recent = recentCounterpartyId?.let { id -> filtered.firstOrNull { it.id == id } }
    return if (recent == null) {
        filtered
    } else {
        listOf(recent) + filtered.filter { it.id != recent.id }
    }
}
