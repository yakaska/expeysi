package com.expeysi.app.ui.ledger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.expeysi.app.R
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.motion.AnimatedFinancialAmountState
import com.expeysi.app.ui.motion.MotionChipLabel
import com.expeysi.app.ui.motion.motionChevron

/**
 * Сумма отчёта с переключателем валюты внутри неё: «420,00 ₽ ▾». При одной
 * валюте стрелки нет. Нажатие на сумму открывает компактный выбор валюты
 * книги; меняется общая выбранная валюта, а не только этот отчёт.
 */
@Composable
internal fun ReportCurrencyAmount(
    amount: Long,
    currency: String,
    currencies: List<String>,
    onCurrency: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
) {
    val canSwitch = currencies.size > 1
    var open by remember { mutableStateOf(false) }
    val changeLabel = stringResource(R.string.report_currency_cd, currency)
    Row(
        modifier = modifier
            .heightIn(min = if (canSwitch) 48.dp else 0.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (canSwitch) {
                    Modifier.clickable(onClickLabel = changeLabel) { open = true }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = if (canSwitch) 4.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedFinancialAmountState(state = amount to currency) { snapshot ->
            Text(
                text = homeMoney(snapshot.first, snapshot.second),
                style = style,
            )
        }
        if (canSwitch) {
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(iconSize)
                    .motionChevron(open),
            )
        }
    }
    if (open) {
        LedgerCurrencyPickerDialog(
            selectedCode = currency,
            currencies = currencies,
            subtitle = stringResource(R.string.currency_picker_subtitle_report),
            onSelect = { code ->
                open = false
                if (code != currency) onCurrency(code)
            },
            onDismiss = { open = false },
        )
    }
}

/** Один переключатель валюты на весь отчёт: код валюты со стрелкой без привязки к сумме. */
@Composable
internal fun ReportCurrencyChip(
    currency: String,
    currencies: List<String>,
    onCurrency: (String) -> Unit,
) {
    if (currencies.size <= 1) return
    var open by remember { mutableStateOf(false) }
    val chipPress = remember { MutableInteractionSource() }
    val description = stringResource(R.string.report_currency_cd, currency)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(interactionSource = chipPress, indication = null, onClick = { open = true })
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .widthIn(max = 140.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .indication(chipPress, LocalIndication.current)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MotionChipLabel(
                text = currency,
                modifier = Modifier.weight(1f, fill = false),
            ) { currentCurrency ->
                Text(
                    text = currentCurrency,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .motionChevron(open),
            )
        }
    }
    if (open) {
        LedgerCurrencyPickerDialog(
            selectedCode = currency,
            currencies = currencies,
            subtitle = stringResource(R.string.currency_picker_subtitle_report),
            onSelect = { code ->
                open = false
                if (code != currency) onCurrency(code)
            },
            onDismiss = { open = false },
        )
    }
}

/**
 * Компактный выбор валюты из небольшого списка (валюты книги): hero главной,
 * отчёты. Карточки-строки с полным локализованным названием, выбранная строка
 * выделена фоном и рамкой; выбор закрывает диалог сразу. Для длинного списка
 * появляется поиск, высота списка ограничена и прокручивается.
 */
@Composable
internal fun LedgerCurrencyPickerDialog(
    selectedCode: String,
    currencies: List<String>,
    subtitle: String? = null,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val dialogColor = if (isDark) Color(0xFF1E1E1E) else MaterialTheme.colorScheme.surface
    val cardColor = if (isDark) Color(0xFF2C2C2E) else MaterialTheme.colorScheme.surfaceContainerHigh
    val selectedColor = if (isDark) Color(0xFF25344A) else MaterialTheme.colorScheme.primaryContainer
    val accent = if (isDark) Color(0xFF7CB8FF) else MaterialTheme.colorScheme.primary
    val titleColor = if (isDark) Color(0xFFEDEDED) else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (isDark) Color(0xFFB8B8BE) else MaterialTheme.colorScheme.onSurfaceVariant

    val labels = remember(currencies) {
        currencies.associateWith { code -> CurrencyLabels.title(code).ifBlank { code } }
    }
    val showSearch = currencies.size > 4
    var query by remember { mutableStateOf("") }
    val scrimInteraction = remember { MutableInteractionSource() }
    val visible = remember(currencies, query, showSearch, labels) {
        val needle = query.trim()
        if (!showSearch || needle.isEmpty()) {
            currencies
        } else {
            currencies.filter { code ->
                code.contains(needle, ignoreCase = true) ||
                    labels[code].orEmpty().contains(needle, ignoreCase = true)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Тап вне карточки закрывает диалог без применения выбора.
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    // Пустая часть карточки не должна считаться тапом по фону.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(28.dp),
                color = dialogColor,
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(accent.copy(alpha = 0.16f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.CurrencyExchange,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.book_currency_title),
                                fontSize = 20.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = titleColor,
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    color = secondaryColor,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.currency_picker_close_cd),
                                tint = secondaryColor,
                            )
                        }
                    }
                    if (showSearch) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            label = { Text(stringResource(R.string.common_search)) },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                        ) {
                            if (visible.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.currency_picker_no_results),
                                    fontSize = 14.sp,
                                    color = secondaryColor,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            } else {
                                visible.forEach { code ->
                                    CurrencyOptionCard(
                                        code = code,
                                        name = labels[code].orEmpty().ifBlank { code },
                                        selected = code == selectedCode,
                                        cardColor = cardColor,
                                        selectedColor = selectedColor,
                                        accent = accent,
                                        titleColor = titleColor,
                                        secondaryColor = secondaryColor,
                                        onClick = { onSelect(code) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrencyOptionCard(
    code: String,
    name: String,
    selected: Boolean,
    cardColor: Color,
    selectedColor: Color,
    accent: Color,
    titleColor: Color,
    secondaryColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) selectedColor else cardColor,
        border = if (selected) BorderStroke(1.dp, accent) else null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = code,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp,
                    color = secondaryColor,
                )
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
