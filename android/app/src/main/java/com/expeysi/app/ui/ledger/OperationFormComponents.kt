package com.expeysi.app.ui.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.ui.icons.CategoryIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

internal val SaveBarScrollPadding = 96.dp

private val editorDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val editorTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DarkFieldBorder = Color(0xFFB5B5BA)
private val DarkFieldLabel = Color(0xFFA6A6AB)

/** Карточка формы: общая рамка и внутренний отступ 16dp. */
@Composable
internal fun FormCard(
    verticalSpacing: Dp = 12.dp,
    bottomPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        ) {
            content()
        }
    }
}

/** Метрики строки выбора: высота двухстрочной строки учитывает масштаб шрифта. */
internal data class SelectorRowMetrics(
    val rowHeight: Dp,
    val singleLineHeight: Dp,
    val twoLineHeight: Dp,
)

@Composable
internal fun selectorRowMetrics(): SelectorRowMetrics {
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val singleLineHeight = (MaterialTheme.typography.bodyLarge.lineHeight.value * fontScale).dp
    val twoLineHeight = singleLineHeight +
        (MaterialTheme.typography.bodySmall.lineHeight.value * fontScale).dp
    return SelectorRowMetrics(
        rowHeight = maxOf(64.dp, twoLineHeight + 16.dp),
        singleLineHeight = singleLineHeight,
        twoLineHeight = twoLineHeight,
    )
}

/**
 * Строка выбора (счёт, категория, доля распределения) в карточках формы:
 * пока ничего не выбрано — подпись и «Выбрать…», когда выбрано — значение
 * с деталью. Круглая иконка появляется только у выбранного элемента.
 */
@Composable
internal fun SelectorRow(
    modifier: Modifier = Modifier,
    label: String,
    value: String?,
    subtitle: String? = null,
    subtitleNegative: Boolean = false,
    showCaptionWhenSelected: Boolean = false,
    compact: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)?,
    showChevron: Boolean = true,
    isError: Boolean = false,
    valueMaxLines: Int = 1,
    valueTextStyle: TextStyle? = null,
    minRowHeight: Dp = 64.dp,
    trailingContent: (@Composable () -> Unit)? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
) {
    val valueColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val resolvedValueStyle = valueTextStyle ?: MaterialTheme.typography.bodyLarge
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (compact) {
                    Modifier.padding(vertical = 4.dp)
                } else {
                    Modifier.heightIn(min = minRowHeight).padding(vertical = 8.dp)
                },
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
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
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.common_select),
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                if (showCaptionWhenSelected) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = value,
                    style = resolvedValueStyle,
                    color = valueColor,
                    maxLines = valueMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitleContent != null) {
                    subtitleContent()
                } else if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (subtitleNegative) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (trailingContent != null) {
            trailingContent()
        } else if (showChevron) {
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else androidx.compose.material3.LocalContentColor.current,
            )
        }
    }
}

/** Дата и время операции: два центральных кликабельных столбца. */
@Composable
internal fun DateTimeRow(
    date: LocalDate,
    time: LocalTime,
    onDateClick: () -> Unit,
    onTimeClick: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .clickable { onDateClick() }
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = stringResource(R.string.add_date),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(text = date.format(editorDateFormatter), style = MaterialTheme.typography.bodyLarge)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .clickable { onTimeClick() }
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = stringResource(R.string.add_time),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(text = time.format(editorTimeFormatter), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerTimePickerDialog(
    initial: LocalTime,
    onSelect: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_time)) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(
                onClick = {
                    onSelect(LocalTime.of(state.hour, state.minute))
                    onDismiss()
                },
            ) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

/** Поле суммы с калькулятором; для перевода — код валюты справа и калькулятор в фокусе. */
@Composable
internal fun MoneyAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    onCalculate: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    suffix: String? = null,
    showCalculator: Boolean = true,
    isError: Boolean = false,
    supportingText: @Composable (() -> Unit)? = null,
    beforeCalculator: (@Composable () -> Unit)? = null,
) {
    val calculatorButton: @Composable () -> Unit = {
        IconButton(onClick = onCalculate) {
            Icon(Icons.Filled.Calculate, contentDescription = stringResource(R.string.calc_title))
        }
    }
    LedgerMoneyTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label, maxLines = 1) },
        colors = ledgerFieldColors(),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        isError = isError,
        supportingText = if (isError) supportingText else null,
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                beforeCalculator?.invoke()
                if (suffix == null) {
                    calculatorButton()
                } else {
                    Box(
                        modifier = Modifier.widthIn(min = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (showCalculator) {
                            calculatorButton()
                        } else {
                            Text(
                                text = suffix,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
    )
}

/** Кнопка разворота направления показа курса. */
@Composable
internal fun RateDirectionToggle(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(
            Icons.Filled.SwapHoriz,
            contentDescription = stringResource(R.string.add_transfer_rate_direction_cd),
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Комментарий с подсказками из истории; общий для дохода, расхода и перевода. */
@Composable
internal fun LedgerNoteField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    showSuggestions: Boolean,
    onSuggestionClick: (String) -> Unit,
    onDismissSuggestions: () -> Unit,
    bringIntoViewRequester: BringIntoViewRequester,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val scope = rememberCoroutineScope()
    var fieldValue by remember { mutableStateOf(TextFieldValue(value, selection = TextRange(value.length))) }
    LaunchedEffect(value) {
        if (fieldValue.text != value) {
            fieldValue = TextFieldValue(value, selection = TextRange(value.length))
        }
    }
    Box(modifier) {
        OutlinedTextField(
            value = fieldValue,
            onValueChange = { newValue ->
                if (newValue.text.codePointCount(0, newValue.text.length) <= 500) {
                    fieldValue = newValue
                    onValueChange(newValue.text)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) scope.launch { bringIntoViewRequester.bringIntoView() }
                },
            label = { Text(stringResource(R.string.add_note_label)) },
            colors = ledgerFieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        DropdownMenu(
            expanded = showSuggestions && suggestions.isNotEmpty(),
            onDismissRequest = onDismissSuggestions,
            properties = PopupProperties(focusable = false),
        ) {
            suggestions.forEach { suggestion ->
                DropdownMenuItem(
                    text = { Text(suggestion) },
                    onClick = { onSuggestionClick(suggestion) },
                )
            }
        }
    }
}

/** Нижняя панель сохранения: непрозрачная подложка и кнопка на всю ширину. */
@Composable
internal fun FormSaveBar(
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
    onDisabledClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: (@Composable () -> Unit)? = null,
    buttonText: String? = null,
    showBusyIndicator: Boolean = false,
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            if (summary != null) {
                summary()
                Spacer(Modifier.height(8.dp))
            }
            Box(Modifier.fillMaxWidth()) {
                Button(
                    onClick = onClick,
                    enabled = enabled && !busy,
                    colors = if (busy && showBusyIndicator) {
                        ButtonDefaults.buttonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.primary,
                            disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (busy && showBusyIndicator) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(buttonText ?: stringResource(R.string.common_save))
                }
                if (!enabled || busy) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { if (!busy) onDisabledClick() },
                    )
                }
            }
        }
    }
}

/** Общая рамка и подпись-плейсхолдер полей: в тёмной теме заметнее стандартных. */
@Composable
internal fun ledgerFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    unfocusedBorderColor = if (isSystemInDarkTheme()) DarkFieldBorder else MaterialTheme.colorScheme.outline,
    unfocusedLabelColor = if (isSystemInDarkTheme()) DarkFieldLabel else MaterialTheme.colorScheme.onSurfaceVariant,
)

/** Выбранная вкладка типа операции — залитая и контрастная. */
@Composable
internal fun operationTabColors(): SegmentedButtonColors = SegmentedButtonDefaults.colors(
    activeContainerColor = MaterialTheme.colorScheme.secondary,
    activeContentColor = MaterialTheme.colorScheme.onSecondary,
    activeBorderColor = MaterialTheme.colorScheme.secondary,
)

/** Фокус: поле дотягивается выше клавиатуры. */
internal fun Modifier.bringIntoViewOnFocus(
    requester: BringIntoViewRequester,
    scope: CoroutineScope,
): Modifier = this
    .onFocusChanged { state ->
        if (state.isFocused) scope.launch { requester.bringIntoView() }
    }
    .bringIntoViewRequester(requester)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerAccountSheet(
    title: String,
    accounts: List<AccountSummary>,
    selectedId: UUID?,
    preferredCurrency: String?,
    onSelect: (UUID) -> Unit,
    onAdd: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    noneLabel: String? = null,
    noneSubtitle: String? = null,
    noneSelected: Boolean = false,
    onSelectNone: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sorted = remember(accounts, preferredCurrency) {
        accounts.sortedWith(
            compareBy({ it.currency != preferredCurrency }, { it.currency }, { it.name.lowercase() }, { it.id }),
        )
    }
    val groups = remember(sorted) { sorted.groupBy { it.currency } }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = sheetState.currentValue == SheetValue.Expanded,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            if (noneLabel != null) {
                item(key = "no-account") {
                    ListItem(
                        headlineContent = { Text(noneLabel) },
                        supportingContent = noneSubtitle?.let { subtitle -> { Text(subtitle) } },
                        trailingContent = if (noneSelected) {
                            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        } else {
                            null
                        },
                        modifier = Modifier.clickable { onSelectNone?.invoke() },
                    )
                }
            }
            groups.forEach { (currency, currencyAccounts) ->
                item(key = "currency-$currency") {
                    Text(
                        text = currency,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp),
                    )
                }
                items(currencyAccounts, key = { it.id }) { account ->
                    ListItem(
                        leadingContent = { CategoryIcon(account.iconKey, account.colorKey) },
                        headlineContent = { Text(account.name) },
                        supportingContent = {
                            Text(
                                text = homeMoney(account.balanceMinor, account.currency),
                                color = if (account.balanceMinor < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingContent = if (account.id == selectedId) {
                            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        } else {
                            null
                        },
                        modifier = Modifier.clickable { onSelect(account.id) },
                    )
                }
            }
            if (onAdd != null) {
                item(key = "add-account") {
                    ListItem(
                        leadingContent = { Icon(Icons.Filled.Add, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.home_add_account)) },
                        modifier = Modifier.clickable { onAdd() },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerCategorySheet(
    title: String,
    categories: List<CategorySummary>,
    selectedId: UUID?,
    onSelect: (UUID) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = sheetState.currentValue == SheetValue.Expanded,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(categories, key = { it.id }) { category ->
                ListItem(
                    leadingContent = { CategoryIcon(category.iconKey, category.colorKey) },
                    headlineContent = { Text(category.name) },
                    trailingContent = if (category.id == selectedId) {
                        { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else {
                        null
                    },
                    modifier = Modifier.clickable { onSelect(category.id) },
                )
            }
            item(key = "add-category") {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Add, contentDescription = null) },
                    headlineContent = { Text(stringResource(R.string.add_add_category_row)) },
                    modifier = Modifier.clickable { onAdd() },
                )
            }
        }
    }
}

/** Компактное поле выбора для форм долгов; сохраняется как общий элемент форм. */
@Composable
internal fun FieldButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    isError: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = value,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
                textAlign = TextAlign.Start,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
