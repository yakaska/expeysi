package com.expeysi.app.ui.debts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.ui.common.FormCard
import com.expeysi.app.ui.common.fieldColors
import com.expeysi.app.ui.common.selectedTabColors
import com.expeysi.app.ui.MoneyTextField
import com.expeysi.app.ui.balances.currencySubtitle
import com.expeysi.app.ui.common.LocalizedDates
import java.time.ZoneId
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtAdjustmentScreen(
    onClose: () -> Unit,
    viewModel: DebtAdjustmentViewModel = hiltViewModel(),
) {
    val amountText by viewModel.amountText.collectAsStateWithLifecycle()
    val currencyCode by viewModel.currencyCode.collectAsStateWithLifecycle()
    val date by viewModel.date.collectAsStateWithLifecycle()
    val note by viewModel.note.collectAsStateWithLifecycle()
    val countInStats by viewModel.countInStats.collectAsStateWithLifecycle()
    val remaining by viewModel.remaining.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val adjustmentState by viewModel.uiState.collectAsStateWithLifecycle()
    val currencySymbols by viewModel.currencySymbols.collectAsStateWithLifecycle()

    val writeOff = viewModel.writeOff
    val openingIOwe by viewModel.openingIOwe.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showCurrencySheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val symbol = debtDisplaySymbol(currencyCode, currencySymbols[currencyCode] ?: currencyCode)
    val overLimit by viewModel.overLimit.collectAsStateWithLifecycle()
    val canSave by viewModel.canSave.collectAsStateWithLifecycle()
    // Причина отключённой кнопки «Сохранить»: тап по ней исправляет.
    val invalidReason by viewModel.invalidReason.collectAsStateWithLifecycle()
    val amountFocus = remember { FocusRequester() }

    LaunchedEffect(saved) {
        if (saved) onClose()
    }
    // Варианты валюты пришли — доезаполняем поле значением по умолчанию.
    LaunchedEffect(adjustmentState.availableCurrencies) {
        viewModel.ensureCurrencySelected()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (writeOff) R.string.debts_write_off_title else R.string.debts_action_opening_balance,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    if (viewModel.isEdit) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.common_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            // Непрозрачная подложка: прокручиваемое содержимое не просвечивает под панелью.
            Surface(color = MaterialTheme.colorScheme.background) {
                Column {
                    // Почему «Сохранить» не активна: тап по причине исправляет —
                    // открывает выбор валюты или возвращает фокус в поле суммы.
                    invalidReason?.let { reason ->
                        Text(
                            stringResource(reason),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (reason) {
                                        R.string.debts_safe_need_currency -> showCurrencySheet = true
                                        else -> amountFocus.requestFocus()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    Button(
                        onClick = { viewModel.save(remaining) },
                        enabled = canSave && !overLimit,
                        colors = ButtonDefaults.buttonColors(
                            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(stringResource(R.string.common_save))
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FormCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true },
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp),
                    ) {
                        Text(
                            stringResource(R.string.add_date),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            LocalizedDates.inputDate(date),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                DebtSelectorRow(
                    label = stringResource(R.string.balance_currency),
                    value = currencyCode.takeIf { it.isNotEmpty() },
                    onClick = { showCurrencySheet = true },
                )
            }

            FormCard {
                // Клавиатура суммы без клавиши минуса: направление начального
                // остатка выбирается сегментом, который ставит знак при
                // сохранении — как «Отдаю/Получаю» в форме долговых операций.
                if (!writeOff) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf(false, true).forEachIndexed { index, iOwe ->
                            SegmentedButton(
                                selected = openingIOwe == iOwe,
                                onClick = { viewModel.onOpeningIOweChange(iOwe) },
                                colors = selectedTabColors(),
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                            ) {
                                Text(
                                    stringResource(
                                        if (iOwe) {
                                            R.string.debts_direction_i_owe
                                        } else {
                                            R.string.debts_direction_they_owe
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
                MoneyTextField(
                    value = amountText,
                    onValueChange = viewModel::onAmountChange,
                    // Фокус по тапу на причине «Введите сумму» над кнопкой.
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(amountFocus),
                    // %1$s — символ валюты.
                    label = {
                        Text(
                            stringResource(
                                if (writeOff) R.string.add_amount_label else R.string.debts_opening_amount_label,
                                symbol,
                            ),
                            maxLines = 1,
                        )
                    },
                    colors = fieldColors(),
                    isError = overLimit,
                    supportingText = when {
                        overLimit -> {
                            // %1$s — остаток этой валюты.
                            { Text(stringResource(R.string.debts_write_off_error_over, debtAmount(abs(remaining), symbol))) }
                        }
                        writeOff && remaining != 0L -> {
                            { Text(stringResource(R.string.debts_write_off_remaining, debtAmount(abs(remaining), symbol))) }
                        }
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
                if (writeOff) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            // Вся строка — переключатель: TalkBack озвучивает
                            // метку, подножку и состояние, тап срабатывает и по
                            // тексту, а не только по самому Switch.
                            .toggleable(
                                value = countInStats,
                                role = Role.Switch,
                                onValueChange = viewModel::onCountInStatsChange,
                            ),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.debts_write_off_count_in_stats),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            // Влияние на отчёты по стороне списываемого долга:
                            // прощается чужой долг — расход, мой — доход.
                            Text(
                                stringResource(
                                    when {
                                        remaining > 0L -> R.string.debts_safe_count_hint_their_debt
                                        remaining < 0L -> R.string.debts_safe_count_hint_my_debt
                                        else -> R.string.debts_write_off_count_hint
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // onCheckedChange = null: переключает вся строка выше.
                        Switch(checked = countInStats, onCheckedChange = null)
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = viewModel::onNoteChange,
                    label = { Text(stringResource(R.string.add_note_label)) },
                    colors = fieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let(viewModel::onDatePick)
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showCurrencySheet) {
        ModalBottomSheet(
            onDismissRequest = { showCurrencySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Text(
                stringResource(R.string.balance_currency),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                items(adjustmentState.availableCurrencies, key = { it }) { code ->
                    ListItem(
                        trailingContent = {
                            if (code == currencyCode) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        headlineContent = {
                            Text(currencySubtitle(debtDisplaySymbol(code, currencySymbols[code] ?: code), code))
                        },
                        modifier = Modifier.clickable {
                            viewModel.onCurrencySelect(code)
                            showCurrencySheet = false
                        },
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.add_delete_title)) },
            text = { Text(stringResource(R.string.add_delete_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.delete()
                    },
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}
