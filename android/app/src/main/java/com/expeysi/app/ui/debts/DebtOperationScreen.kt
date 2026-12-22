package com.expeysi.app.ui.debts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.ui.common.FormCard
import com.expeysi.app.ui.common.fieldColors
import com.expeysi.app.ui.common.selectedTabColors
import com.expeysi.app.ui.common.DateTimeRow
import com.expeysi.app.ui.MoneyTextField
import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.domain.Currency
import com.expeysi.app.domain.DebtCalculator
import com.expeysi.app.domain.Money
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.add.CalculatorDialog
import com.expeysi.app.ui.add.accountSheetGroups
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.common.LocalizedDates
import com.expeysi.app.ui.icons.BalanceIcon
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.theme.LocalFinanceColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// Резерв прокрутки под контентом: высота панели «Сохранить» (56dp + 12dp × 2) плюс 16dp.
private val SaveBarScrollPadding = 96.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtOperationScreen(
    onClose: () -> Unit,
    onCreateCounterpartyClick: () -> Unit,
    viewModel: DebtOperationViewModel = hiltViewModel(),
) {
    val date by viewModel.date.collectAsStateWithLifecycle()
    val time by viewModel.time.collectAsStateWithLifecycle()
    val amountText by viewModel.amountText.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val balances by viewModel.balances.collectAsStateWithLifecycle()
    val counterparties by viewModel.counterparties.collectAsStateWithLifecycle()
    val currencySymbols by viewModel.currencySymbols.collectAsStateWithLifecycle()
    val accountBalances by viewModel.accountBalances.collectAsStateWithLifecycle()
    val selectedAccountId by viewModel.selectedAccountId.collectAsStateWithLifecycle()
    val counterpartyId by viewModel.counterpartyId.collectAsStateWithLifecycle()
    val direction by viewModel.direction.collectAsStateWithLifecycle()
    val dueDate by viewModel.dueDate.collectAsStateWithLifecycle()
    val note by viewModel.note.collectAsStateWithLifecycle()
    val liveBalance by viewModel.liveBalance.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val flipWarning by viewModel.showFlipWarning.collectAsStateWithLifecycle()
    val target by viewModel.target.collectAsStateWithLifecycle()
    val canSave by viewModel.canSave.collectAsStateWithLifecycle()
    val linkedRepayments by viewModel.linkedRepayments.collectAsStateWithLifecycle()
    val recentCounterpartyId by viewModel.recentCounterpartyId.collectAsStateWithLifecycle()
    val pendingAccountChange by viewModel.pendingAccountChange.collectAsStateWithLifecycle()
    val deletePreview by viewModel.deletePreview.collectAsStateWithLifecycle()

    // Поле суммы дотягивается выше клавиатуры собственным requester-ом.
    val amountBringIntoView = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()
    // Done в полях суммы и поиска убирает клавиатуру вместе с фокусом.
    val focusManager = LocalFocusManager.current

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable { mutableStateOf(false) }
    var showCounterpartySheet by rememberSaveable { mutableStateOf(false) }
    var personQuery by rememberSaveable { mutableStateOf("") }
    // Подтверждение удаления открыто сразу при одноразовом заходе со ссылки
    // «Отменить погашение» карточки: флаг маршрута потреблён ViewModel,
    // отмена, возврат и смерть процесса его не повторяют.
    var showDeleteConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (viewModel.consumeOpenDeleteConfirmation()) showDeleteConfirm = true
    }
    var showCalculator by rememberSaveable { mutableStateOf(false) }

    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    val counterparty = counterparties.firstOrNull { it.id == counterpartyId }
    val selectedCode = selectedAccount
        ?.let { balances[it.balanceId]?.currencyCode ?: it.currencyCode }
        ?: Currency.DEFAULT
    val amountSymbol = debtDisplaySymbol(selectedCode, currencySymbols[selectedCode] ?: selectedCode)

    // Вид операции: фактический kind — правка без смены направления хранит
    // исходный, новая запись выводит kind из направления и знака остатка.
    val kind = viewModel.operationKind(liveBalance)
    // Сумма формы: что в неё введено и какой вклад она даёт в остаток пары.
    val amountMinor = Money.parseToMinor(amountText)
    val validAmount = amountMinor != null && amountMinor > 0L
    val deltaMinor = amountMinor
        ?.takeIf { it > 0L }
        ?.let { DebtCalculator.transactionDelta(kind, it) }
        ?: 0L
    val amountFormatted = amountMinor
        ?.takeIf { it > 0L }
        ?.let { debtAmount(it, amountSymbol) }
        .orEmpty()
    val afterBalance = liveBalance + deltaMinor
    val today = LocalDate.now(ZoneId.systemDefault())
    val chosenDue = dueDate
    val counterpartyName = counterparty?.name.orEmpty()
    // Компактная строка supporting под полем суммы: остаток пары после
    // введённой записи — показывается, когда вклад в остаток уже есть
    // (сумма валидна, счёт и контрагент выбраны).
    val showAfterOutstanding = validAmount && deltaMinor != 0L && counterparty != null && selectedAccount != null
    // Долг, который гасится: точный остаток цели погашения или знак пары
    // против направления денег.
    val payableMinor = repaymentPayableMinor(kind, target?.remainingMinor, liveBalance)

    LaunchedEffect(saved) {
        if (saved) onClose()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        // Контекстный заголовок: что именно делаем — даём в долг,
                        // возвращаем, принимаем возврат; правка — нейтральный.
                        text = stringResource(
                            if (viewModel.isEdit) {
                                R.string.debts_payment_title_edit
                            } else {
                                operationScreenTitleRes(kind)
                            },
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Причина, почему сохранить нельзя: названо действие и, где
                    // возможно, клик сразу открывает нужную шторку выбора.
                    val counterpartyAction: (() -> Unit)? = if (viewModel.counterpartyLocked) {
                        null
                    } else {
                        { showCounterpartySheet = true }
                    }
                    val saveBlocker = when {
                        !validAmount -> SaveBlocker(stringResource(R.string.debts_payment_reason_amount))
                        counterparty == null -> SaveBlocker(
                            stringResource(R.string.debts_payment_reason_counterparty),
                            counterpartyAction,
                        )
                        selectedAccount == null -> SaveBlocker(
                            stringResource(R.string.debts_payment_reason_account),
                            onClick = { showAccountSheet = true },
                        )
                        viewModel.targetRequired && (target?.remainingMinor ?: 0L) <= 0L ->
                            SaveBlocker(stringResource(R.string.debts_payment_reason_target))
                        !canSave -> SaveBlocker(stringResource(R.string.debts_form_unavailable))
                        else -> null
                    }
                    saveBlocker?.let { blocker ->
                        val action = blocker.onClick
                        Text(
                            text = blocker.text,
                            style = MaterialTheme.typography.bodySmall,
                            // Кликабельная причина — в цвет действия: она исправима.
                            color = if (action != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .padding(top = 10.dp, start = 16.dp, end = 16.dp)
                                .then(if (action != null) Modifier.clickable { action() } else Modifier),
                        )
                    }
                    Button(
                        onClick = viewModel::save,
                        enabled = canSave,
                        colors = ButtonDefaults.buttonColors(
                            // В-disabled подпись чуть контрастнее стандартных 38% непрозрачности.
                            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = when {
                                viewModel.isEdit -> stringResource(R.string.debts_form_save_changes)
                                validAmount -> stringResource(operationTitleRes(kind), amountFormatted)
                                else -> stringResource(R.string.common_save)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                // Последняя карточка дотягивается выше панели сохранения.
                .padding(bottom = SaveBarScrollPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FormCard {
                // Время погашения — как на часах телефона: настройка «24-часовой
                // формат» главнее локали, тот же fallback, что у подписей записей.
                DateTimeRow(
                    date = date,
                    time = time,
                    onDateClick = { showDatePicker = true },
                    onTimeClick = { showTimePicker = true },
                    timeText = debtClockTimeText(time),
                )
                // Направление: два сегмента с живыми подписями вида
                // операции. Маршрут погашения направление фиксирует — свитча нет.
                if (!viewModel.isRepaymentRoute) {
                    DirectionSwitchRow(
                        direction = direction,
                        kind = kind,
                        liveBalanceMinor = liveBalance,
                        onChange = viewModel::onDirectionChange,
                    )
                }
                // Погашение со строки истории: сумма уменьшает конкретную
                // операцию; подсказка показывает дату, исходную сумму и остаток.
                target?.let { hint ->
                    TargetHint(target = hint, symbol = amountSymbol)
                }
                // Контрагент перед счётом: долговая операция — про человека.
                // Контрагент задан маршрутом или правкой — строка только
                // для чтения, иначе открывает шторку выбора.
                val onCounterpartyClick: (() -> Unit)? = if (viewModel.counterpartyLocked) {
                    null
                } else {
                    { showCounterpartySheet = true }
                }
                DebtSelectorRow(
                    label = stringResource(R.string.debts_counterparty_label),
                    value = counterparty?.name,
                    icon = counterparty?.let {
                        {
                            DebtIcon(
                                Icons.Filled.Handshake,
                                MaterialTheme.colorScheme.primaryContainer,
                                glyphTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    },
                    onClick = onCounterpartyClick,
                )
                DebtSelectorRow(
                    label = stringResource(R.string.common_account),
                    value = selectedAccount?.name,
                    // %1$s — код валюты, %2$s — остаток.
                    subtitle = selectedAccount
                        ?.let { accountBalances[it.id] }
                        ?.let { stringResource(R.string.add_transfer_account_subtitle, selectedCode, AmountFormat.amount(it)) },
                    subtitleNegative = (selectedAccount?.let { accountBalances[it.id] } ?: 0L) < 0,
                    icon = selectedAccount?.let { account ->
                        { CategoryIcon(account.iconKey, account.colorKey) }
                    },
                    onClick = { showAccountSheet = true },
                )
            }

            FormCard {
                MoneyTextField(
                    value = amountText,
                    onValueChange = viewModel::onAmountChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus(amountBringIntoView, coroutineScope),
                    label = { Text(stringResource(R.string.add_amount_label, amountSymbol), maxLines = 1) },
                    colors = fieldColors(),
                    trailingIcon = {
                        IconButton(onClick = { showCalculator = true }) {
                            Icon(Icons.Filled.Calculate, contentDescription = stringResource(R.string.calc_title))
                        }
                    },
                    // Единственное поле на форме: Done закрывает клавиатуру и сбрасывает фокус.
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    // Живой остаток пары после введённой записи — прямо в поле
                    // суммы: читается над клавиатурой, не дожидаясь сохранения.
                    supportingText = if (showAfterOutstanding) {
                        {
                            AfterOutstandingLine(
                                balanceMinor = afterBalance,
                                name = counterpartyName,
                                symbol = amountSymbol,
                            )
                        }
                    } else null,
                )
                // Быстрые доли погашения: точные суммы в минорных единицах;
                // «целиком» закрывает точный остаток (у цели — её остаток).
                if (payableMinor > 0L) {
                    RepaymentQuickRow(
                        payableMinor = payableMinor,
                        enteredMinor = amountMinor,
                        onPick = viewModel::onQuickAmount,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (validAmount && selectedAccount != null) {
                    accountBalances[selectedAccount.id]?.let { current ->
                        Text(
                            stringResource(
                                R.string.debts_form_account_after,
                                debtAmount(current - deltaMinor, amountSymbol),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // Живой остаток пары словами: кто и сколько должен, закрыт ли он.
                if (counterparty != null && selectedAccount != null) {
                    DebtBalanceLine(
                        balanceMinor = liveBalance,
                        name = counterparty.name,
                        symbol = amountSymbol,
                    )
                }
                // Срок: запись углубляет долг или правка с уже заданным сроком.
                if (viewModel.dueDateVisible(liveBalance)) {
                    Text(
                        stringResource(R.string.debts_due_date),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DebtDueChipsRow(
                        dueDate = chosenDue,
                        today = today,
                        onSet = { localDate ->
                            viewModel.onDueDatePick(
                                localDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli(),
                            )
                        },
                        onClear = viewModel::clearDueDate,
                        onCalendarClick = { showDueDatePicker = true },
                    )
                    // Показываем точную дату и для быстрых вариантов.
                    if (chosenDue != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                LocalizedDates.inputDate(chosenDue),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = viewModel::clearDueDate) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.debts_due_clear_cd),
                                )
                            }
                        }
                    }
                    // Срок уже прошёл: предупреждение, а не блокировка —
                    // возвращать долг задним числом законно, но просрочку
                    // полезно заметить прямо на форме.
                    if (chosenDue != null && chosenDue < today) {
                        Text(
                            text = stringResource(R.string.debts_due_past_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                DebtCollapsibleNote(
                    value = note,
                    onValueChange = viewModel::onNoteChange,
                )
            }
        }
    }

    if (showCalculator) {
        CalculatorDialog(
            initialValue = amountText,
            onDismiss = { showCalculator = false },
            onApply = { result ->
                viewModel.onAmountChange(result)
                showCalculator = false
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.add_delete_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.add_delete_text))
                    // Превью остатка пары в валюте записи: сейчас и после
                    // удаления; привязанные погашения остаются и продолжают
                    // влиять на остаток — каскадного удаления нет.
                    deletePreview?.let { preview ->
                        val previewSymbol = debtDisplaySymbol(
                            preview.currencyCode,
                            currencySymbols[preview.currencyCode] ?: preview.currencyCode,
                        )
                        // Что именно удаляется и что платёж гасил: сумма
                        // погашения числом; весь раздел по долгам назван,
                        // только когда платёж делился между несколькими
                        // долгами. Не у погашения строки нет.
                        preview.repaymentAmountMinor?.let { amount ->
                            Text(
                                stringResource(
                                    R.string.debts_delete_repayment_amount,
                                    debtAmount(amount, previewSymbol),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            // Платёж делился между несколькими долгами:
                            // весь раздел, доли в другие долги тоже.
                            if (preview.covers.size > 1) {
                                Text(
                                    pluralStringResource(
                                        R.plurals.debts_delete_repayment_covers,
                                        preview.covers.size,
                                        preview.covers.size,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                                preview.covers.forEach { cover ->
                                    Text(
                                        stringResource(
                                            R.string.debts_delete_repayment_cover_item,
                                            stringResource(
                                                CounterpartyDebtHistory.debtKindLabelRes(cover.debt.kind),
                                            ),
                                            LocalizedDates.mediumDate(
                                                Instant.ofEpochMilli(cover.debt.date)
                                                    .atZone(ZoneId.systemDefault())
                                                    .toLocalDate(),
                                            ),
                                            debtAmount(cover.coveredMinor, previewSymbol),
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                                    )
                                }
                            } else if (preview.covers.size == 1) {
                                // Обычное цельное погашение: предупреждение
                                // только в подтверждении — весь платёж
                                // отменяется, долг возвращается целиком.
                                // Число не повторяем: сумма названа строкой
                                // выше, баланс до и после — ниже.
                                Text(
                                    stringResource(R.string.debts_confirm_repayment_whole),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                        Text(
                            stringResource(
                                R.string.debts_payment_delete_before,
                                flipBalancePhrase(preview.beforeMinor, previewSymbol),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(
                            stringResource(
                                R.string.debts_payment_delete_after,
                                flipBalancePhrase(preview.afterMinor, previewSymbol),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    if (linkedRepayments > 0) {
                        // У операции уже есть погашения: удаляемая запись
                        // пропадёт, а привязанные к ней погашения останутся.
                        Text(
                            text = pluralStringResource(
                                R.plurals.debts_form_delete_linked,
                                linkedRepayments,
                                linkedRepayments,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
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

    if (showDatePicker) {
        // Открытие на существующей дате: правка записи не должна прыгать на «сегодня».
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

    if (showDueDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = chosenDue
                ?.atStartOfDay(ZoneId.of("UTC"))?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let(viewModel::onDueDatePick)
                        showDueDatePicker = false
                    },
                ) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = time.hour,
            initialMinute = time.minute,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.add_time)) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.onTimePick(pickerState.hour, pickerState.minute)
                        showTimePicker = false
                    },
                ) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    if (showAccountSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            sheetState = rememberModalBottomSheetState(),
        ) {
            Text(
                stringResource(R.string.common_account),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                // Фиксированная валюта «Погасить» может не иметь живых счетов:
                // пустой лист — дед-энд, сохранение без счёта невозможно.
                if (viewModel.pickableAccounts().isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.debts_no_accounts),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                accountSheetGroups(viewModel.pickableAccounts(), balances).forEach { group ->
                    if (group.balanceName.isNotBlank()) {
                        item(key = "group-${group.balanceId}") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 8.dp, top = 12.dp),
                            ) {
                                BalanceIcon(
                                    name = group.balanceName,
                                    iconKey = group.iconKey,
                                    colorKey = group.colorKey,
                                    size = 24.dp,
                                )
                                Text(
                                    text = group.balanceName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                    items(group.accounts, key = { it.id }) { account ->
                        AccountSheetItem(
                            account = account,
                            balances = balances,
                            accountBalances = accountBalances,
                            onClick = {
                                // Валидный счёт применяется сразу; смена валюты
                                // при введённой сумме уходит на подтверждение,
                                // недействительный отбрасывается с сохранением
                                // прежнего счёта.
                                if (viewModel.onAccountSelect(account.id)) showAccountSheet = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCounterpartySheet) {
        ModalBottomSheet(
            onDismissRequest = { showCounterpartySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Text(
                stringResource(R.string.debts_counterparty_label),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            OutlinedTextField(
                value = personQuery,
                onValueChange = { personQuery = it },
                label = { Text(stringResource(R.string.debts_form_person_search_hint)) },
                colors = fieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                // Done в поиске закрывает клавиатуру и сбрасывает фокус.
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            val personRows = personSheetRows(counterparties, recentCounterpartyId, personQuery)
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                if (counterparties.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.debts_no_counterparties),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    if (personRows.isEmpty()) {
                        item(key = "no-match") {
                            Text(
                                stringResource(R.string.debts_form_person_search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                    items(personRows, key = { it.id }) { person ->
                        ListItem(
                            leadingContent = {
                                DebtIcon(
                                    Icons.Filled.Handshake,
                                    MaterialTheme.colorScheme.primaryContainer,
                                    glyphTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            },
                            headlineContent = { Text(person.name) },
                            modifier = Modifier.clickable {
                                viewModel.onCounterpartySelect(person.id)
                                showCounterpartySheet = false
                            },
                        )
                    }
                    item(key = "add") {
                        ListItem(
                            leadingContent = {
                                DebtIcon(
                                    Icons.Filled.Add,
                                    MaterialTheme.colorScheme.primary,
                                    glyphTint = MaterialTheme.colorScheme.onPrimary,
                                )
                            },
                            headlineContent = { Text(stringResource(R.string.counterparty_add_title)) },
                            modifier = Modifier.clickable {
                                showCounterpartySheet = false
                                onCreateCounterpartyClick()
                            },
                        )
                    }
                }
            }
        }
    }

    flipWarning?.let { preview ->
        AlertDialog(
            onDismissRequest = viewModel::dismissFlip,
            title = { Text(stringResource(R.string.debts_flip_title)) },
            text = {
                Column {
                    Text(
                        // %1$s — фраза «до», %2$s — фраза «после»: в словах, кто
                        // кому должен, без знаков числа.
                        stringResource(
                            R.string.debts_form_flip_text,
                            flipBalancePhrase(preview.before, amountSymbol),
                            flipBalancePhrase(preview.after, amountSymbol),
                        ),
                    )
                    // Точные суммы до и после переворота — числом, а не
                    // только словами, чтобы решение принималось явно.
                    Text(
                        stringResource(
                            R.string.debts_payment_flip_details,
                            debtAmount(abs(preview.before), amountSymbol),
                            debtAmount(abs(preview.after), amountSymbol),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmFlip) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissFlip) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    // Смена счёта меняет валюту при введённой сумме: подтверждение до записи.
    pendingAccountChange?.let { change ->
        AlertDialog(
            onDismissRequest = viewModel::cancelAccountChange,
            title = { Text(stringResource(R.string.debts_payment_currency_title)) },
            text = {
                Text(
                    // %1$s — введённая сумма уже с символом новой валюты,
                    // %2$s и %3$s — коды новой и прежней валюты.
                    stringResource(
                        R.string.debts_payment_currency_text,
                        debtAmount(
                            amountMinor ?: 0L,
                            debtDisplaySymbol(change.newCurrency, currencySymbols[change.newCurrency] ?: change.newCurrency),
                        ),
                        change.newCurrency,
                        change.currentCurrency,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmAccountChange) {
                    Text(stringResource(R.string.debts_payment_currency_confirm, change.newCurrency))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelAccountChange) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
}

/** Ресурс заголовка-действия: «Дать в долг 1 000 ₽», «Погасить 500 ₽»… */
private fun operationTitleRes(type: TxType): Int = when (type) {
    TxType.DEBT_LEND -> R.string.debts_form_title_lend
    TxType.DEBT_BORROW -> R.string.debts_form_title_borrow
    TxType.DEBT_REPAY_OUT -> R.string.debts_form_title_repay_out
    TxType.DEBT_REPAY_IN -> R.string.debts_form_title_repay_in
    else -> R.string.debts_operation_add_title
}

/** Контекстный заголовок формы по виду операции: что именно сейчас делаем. */
private fun operationScreenTitleRes(type: TxType): Int = when (type) {
    TxType.DEBT_LEND -> R.string.debts_payment_title_lend
    TxType.DEBT_BORROW -> R.string.debts_payment_title_borrow
    TxType.DEBT_REPAY_IN -> R.string.debts_payment_title_receive
    TxType.DEBT_REPAY_OUT -> R.string.debts_payment_title_return
    else -> R.string.debts_operation_add_title
}

/** Причина неактивной кнопки сохранения; [onClick] — клик, устраняющий причину. */
private data class SaveBlocker(val text: String, val onClick: (() -> Unit)? = null)

/**
 * Долг, который гасит форма, в минорных единицах: у целевого погашения —
 * точный остаток цели, иначе — знак пары против направления денег. Ноль,
 * когда гасить нечего или вид операции не погашение.
 */
private fun repaymentPayableMinor(
    kind: TxType,
    targetRemainingMinor: Long?,
    liveBalanceMinor: Long,
): Long {
    if (kind != TxType.DEBT_REPAY_IN && kind != TxType.DEBT_REPAY_OUT) return 0L
    if (targetRemainingMinor != null) return targetRemainingMinor.coerceAtLeast(0L)
    val towardZero = when (kind) {
        TxType.DEBT_REPAY_IN -> liveBalanceMinor
        TxType.DEBT_REPAY_OUT -> -liveBalanceMinor
        else -> 0L
    }
    return towardZero.takeIf { it > 0L } ?: 0L
}

/** Подпись сегмента направления по виду операции: «Даю в долг», «Принимаю возврат»… */
private fun directionKindLabelRes(type: TxType): Int = when (type) {
    TxType.DEBT_LEND -> R.string.debts_op_direction_lend
    TxType.DEBT_BORROW -> R.string.debts_op_direction_borrow
    TxType.DEBT_REPAY_OUT -> R.string.debts_form_direction_repay_out
    TxType.DEBT_REPAY_IN -> R.string.debts_form_direction_repay_in
    else -> R.string.debts_op_direction_lend
}

/**
 * Переключатель направления с живыми подписями: у выбранного направления —
 * фактический kind записи, у альтернативного — вид операции, который дал бы
 * противоложный поток денег при том же остатке ([DebtCalculator.kindFor]).
 */
@Composable
private fun DirectionSwitchRow(
    direction: DebtDirection,
    kind: TxType,
    liveBalanceMinor: Long,
    onChange: (DebtDirection) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        listOf(DebtDirection.OUT, DebtDirection.IN).forEachIndexed { index, directionItem ->
            val labelRes = if (direction == directionItem) {
                directionKindLabelRes(kind)
            } else {
                directionKindLabelRes(
                    DebtCalculator.kindFor(
                        outgoing = directionItem == DebtDirection.OUT,
                        balanceMinor = liveBalanceMinor,
                    ),
                )
            }
            SegmentedButton(
                selected = direction == directionItem,
                onClick = { onChange(directionItem) },
                colors = selectedTabColors(),
                shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
            ) {
                Text(stringResource(labelRes), maxLines = 2)
            }
        }
    }
}

/** Подсказка погашения со строки истории: дата, исходная сумма и остаток. */
@Composable
private fun TargetHint(
    target: DebtOperationViewModel.TargetPreview,
    symbol: String,
) {
    Text(
        // %1$s — дата операции, %2$s — остаток, %3$s — исходная сумма.
        text = stringResource(
            R.string.debts_form_repay_target,
            LocalizedDates.mediumDate(
                Instant.ofEpochMilli(target.date).atZone(ZoneId.systemDefault()).toLocalDate(),
            ),
            debtAmount(target.remainingMinor, symbol),
            debtAmount(target.amountMinor, symbol),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Живая строка остатка в словах: «Ашот должен вам 1 000 ₽», «Вы должны
 * Ашот 500 ₽», ноль — «Расчёты закрыты». Цвет — как в списке долгов:
 * зелёный в вашу пользу, красный против вас.
 */
@Composable
private fun DebtBalanceLine(
    balanceMinor: Long,
    name: String,
    symbol: String,
) {
    val color = when {
        balanceMinor > 0L -> LocalFinanceColors.current.income
        balanceMinor < 0L -> LocalFinanceColors.current.expense
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val phrase = when {
        balanceMinor > 0L -> stringResource(
            R.string.debts_form_who_owes_you,
            name,
            debtAmount(balanceMinor, symbol),
        )
        balanceMinor < 0L -> stringResource(
            R.string.debts_form_you_owe,
            name,
            debtAmount(-balanceMinor, symbol),
        )
        else -> stringResource(R.string.debts_form_settled_with, name)
    }
    Text(
        text = phrase,
        style = MaterialTheme.typography.bodySmall,
        color = color,
    )
}

/**
 * Компактная строка supporting под полем суммы: остаток пары после
 * введённой записи. Живёт прямо в поле, поэтому видна над клавиатурой
 * до сохранения; цвет — по направлению остатка, строка не переносится.
 */
@Composable
private fun AfterOutstandingLine(
    balanceMinor: Long,
    name: String,
    symbol: String,
) {
    val color = when {
        balanceMinor > 0L -> LocalFinanceColors.current.income
        balanceMinor < 0L -> LocalFinanceColors.current.expense
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val phrase = when {
        balanceMinor > 0L -> stringResource(
            R.string.debts_form_after_owes_you,
            name,
            debtAmount(balanceMinor, symbol),
        )
        balanceMinor < 0L -> stringResource(
            R.string.debts_form_after_you_owe,
            name,
            debtAmount(-balanceMinor, symbol),
        )
        else -> stringResource(R.string.debts_form_after_settled, name)
    }
    Text(
        text = phrase,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Быстрые доли погашения: 25%, 50%, 75% и «целиком». Каждая подставляет
 * точную сумму в минорных единицах, «целиком» закрывает точный остаток
 * (у цели погашения — её остаток). Нулевая доля чипа не рисуется, активная
 * доля подсвечена, когда в поле стоит её точная сумма.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepaymentQuickRow(
    payableMinor: Long,
    enteredMinor: Long?,
    modifier: Modifier = Modifier,
    onPick: (Long) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        listOf(25, 50, 75).forEach { percent ->
            val share = repaymentQuickAmount(payableMinor, percent)
            if (share > 0L) {
                FilterChip(
                    selected = enteredMinor == share,
                    onClick = { onPick(share) },
                    label = { Text(stringResource(R.string.debts_payment_quick_percent, percent)) },
                )
            }
        }
        FilterChip(
            selected = enteredMinor == payableMinor,
            onClick = { onPick(payableMinor) },
            label = { Text(stringResource(R.string.debts_payment_quick_full)) },
        )
    }
}

/**
 * Фраза остатка без имени для диалога перепогашения: «вам должны 1 000 ₽»,
 * «вы должны 100 ₽», ноль — «расчёты закрыты».
 */
@Composable
private fun flipBalancePhrase(balanceMinor: Long, symbol: String): String = when {
    balanceMinor > 0L -> stringResource(
        R.string.debts_form_flip_they_owe,
        debtAmount(balanceMinor, symbol),
    )
    balanceMinor < 0L -> stringResource(
        R.string.debts_form_flip_you_owe,
        debtAmount(-balanceMinor, symbol),
    )
    else -> stringResource(R.string.debts_form_flip_settled)
}

/** Строка счёта в шторке: иконка, имя и остаток; код валюты берётся из баланса. */
@Composable
private fun AccountSheetItem(
    account: AccountEntity,
    balances: Map<String, BalanceEntity>,
    accountBalances: Map<String, Long>,
    onClick: () -> Unit,
) {
    val code = account.let { balances[it.balanceId]?.currencyCode ?: it.currencyCode } ?: Currency.DEFAULT
    ListItem(
        leadingContent = {
            CategoryIcon(account.iconKey, account.colorKey)
        },
        headlineContent = { Text(account.name) },
        supportingContent = {
            accountBalances[account.id]?.let { balance ->
                Text(
                    // %1$s — код валюты, %2$s — остаток.
                    stringResource(R.string.add_transfer_account_subtitle, code, AmountFormat.amount(balance)),
                    style = MaterialTheme.typography.bodySmall,
                    // Отрицательный остаток красится, как в строке выбранного счёта.
                    color = if (balance < 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        modifier = Modifier
            .padding(start = 20.dp)
            .clickable { onClick() },
    )
}

/**
 * Фокус: поле дотягивается выше клавиатуры — панель сохранения с imePadding
 * поджимает контент, а перемещение запроса доводит его до видимой зоны.
 */
private fun Modifier.bringIntoViewOnFocus(
    requester: BringIntoViewRequester,
    scope: CoroutineScope,
): Modifier = this
    .onFocusChanged { state ->
        if (state.isFocused) scope.launch { requester.bringIntoView() }
    }
    .bringIntoViewRequester(requester)
