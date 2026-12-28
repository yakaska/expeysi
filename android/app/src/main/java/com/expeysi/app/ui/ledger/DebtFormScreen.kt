package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.home.DebtInitialsCircle
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.LedgerMoney
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val debtFormDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private const val CALCULATOR_AMOUNT = 0
private const val CALCULATOR_PAYMENT = 1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtFormScreen(
    accounts: List<AccountSummary>,
    parties: List<PartySummary>,
    debt: DebtSummary?,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onCreate: (
        partyId: java.util.UUID,
        currency: String,
        side: DebtSide,
        title: String,
        dueDate: LocalDate?,
        note: String,
        openingAmount: LedgerMoney,
        accountId: java.util.UUID?,
        paymentAmount: LedgerMoney?,
        date: java.time.LocalDateTime,
    ) -> Unit,
    onUpdate: (debtId: java.util.UUID, title: String, dueDate: LocalDate?, note: String) -> Unit,
    preselectedPartyId: java.util.UUID? = null,
    preselectedCurrency: String? = null,
    preselectedAccountId: java.util.UUID? = null,
    currencies: List<String> = emptyList(),
    initiallyPartyError: Boolean = false,
    initiallyAmountText: String = "",
    initiallyPaymentText: String = "",
    initiallyDueDate: LocalDate? = null,
    onCreateParty: () -> Unit = {},
    returnedPartyId: java.util.UUID? = null,
    onReturnedPartyHandled: () -> Unit = {},
    initiallySide: DebtSide? = null,
) {
    val editing = debt != null
    val locale = LocalConfiguration.current.locales[0]
    val activeAccounts = remember(accounts) { accounts.filterNot { it.archived } }
    val activeParties = remember(parties) { parties.filterNot { it.archived } }
    val debtParty = debt?.let { item -> parties.firstOrNull { it.id == item.partyId } }
    val preferredParty = preselectedPartyId?.takeIf { id -> activeParties.any { it.id == id } }
    val preferredAccount = if (debt == null) {
        preselectedAccountId?.let { id -> activeAccounts.firstOrNull { it.id == id } }
    } else {
        null
    }
    // Выбор контрагента не подставляем автоматически: пустая форма должна просить выбрать его.
    val initialPartyId = debt?.partyId?.toString() ?: preferredParty?.toString().orEmpty()
    val initialCurrency = debt?.currency ?: preselectedCurrency ?: preferredAccount?.currency
        ?: activeAccounts.firstOrNull()?.currency ?: "RUB"
    val initialSide = debt?.originalSide ?: initiallySide ?: DebtSide.RECEIVABLE
    var partyId by rememberSaveable(debt?.id) { mutableStateOf(initialPartyId) }
    var accountId by rememberSaveable(debt?.id) { mutableStateOf(preferredAccount?.id?.toString().orEmpty()) }
    var currency by rememberSaveable(debt?.id) { mutableStateOf(initialCurrency) }
    var sideName by rememberSaveable(debt?.id) { mutableStateOf(initialSide.name) }
    var title by rememberSaveable(debt?.id) { mutableStateOf(debt?.title.orEmpty()) }
    var note by rememberSaveable(debt?.id) { mutableStateOf(debt?.note.orEmpty()) }
    var amountText by rememberSaveable(debt?.id) { mutableStateOf(initiallyAmountText) }
    var paymentText by rememberSaveable(debt?.id) { mutableStateOf(initiallyPaymentText) }
    var dateEpochDay by rememberSaveable(debt?.id) {
        mutableLongStateOf(
            debt?.openingDate?.let { millisToLocalDate(it).toEpochDay() } ?: LocalDate.now().toEpochDay(),
        )
    }
    var dueEpochDay by rememberSaveable(debt?.id) {
        mutableStateOf(debt?.dueDate ?: initiallyDueDate?.toEpochDay())
    }
    var showPartyPicker by remember { mutableStateOf(false) }
    var showCurrencyPicker by remember { mutableStateOf(false) }
    var showAccountPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDuePicker by remember { mutableStateOf(false) }
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    var calculatorTarget by rememberSaveable { mutableIntStateOf(CALCULATOR_AMOUNT) }
    var localError by remember {
        mutableStateOf<Int?>(if (initiallyPartyError) R.string.debt_error_party else null)
    }
    val errorText = error?.asString()
    val side = runCatching { DebtSide.valueOf(sideName) }.getOrDefault(DebtSide.RECEIVABLE)
    val selectedParty = parties.firstOrNull { it.id.toString() == partyId }
    val selectedAccount = accounts.firstOrNull { it.id.toString() == accountId }
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(null)) }
    val dueDate = dueEpochDay?.let { LocalDate.ofEpochDay(it) }
    val crossCurrencyPayment = selectedAccount != null && selectedAccount.currency != currency
    val availableCurrencies = remember(currencies, accounts, currency) {
        (currencies + accounts.map { it.currency } + currency)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }
    val showCurrencyButton = availableCurrencies.size > 1
    val partyError = localError == R.string.debt_error_party
    val scope = rememberCoroutineScope()
    val amountBring = remember { BringIntoViewRequester() }
    val paymentBring = remember { BringIntoViewRequester() }
    val titleBring = remember { BringIntoViewRequester() }
    val noteBring = remember { BringIntoViewRequester() }
    val paymentFocus = remember { FocusRequester() }
    val titleFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    var initialAmountFocusDone by rememberSaveable { mutableStateOf(false) }

    fun clearErrors() {
        localError = null
        if (error != null) onClearError()
    }

    fun isPositiveAmount(text: String, code: String): Boolean = when (val result = parseOperationMoney(text, code)) {
        is OperationParseResult.Value -> result.minor > 0L
        else -> false
    }

    fun parsePositive(text: String, code: String): Long? = when (val result = parseOperationMoney(text, code)) {
        is OperationParseResult.Value -> if (result.minor > 0L) {
            result.minor
        } else {
            localError = R.string.operation_error_amount
            null
        }
        is OperationParseResult.Empty -> {
            localError = R.string.operation_error_amount
            null
        }
        is OperationParseResult.Invalid -> {
            localError = if (result.error.error == com.expeysi.core.ledger.LedgerError.EXCESS_PRECISION) {
                R.string.operation_error_precision
            } else {
                R.string.operation_error_number
            }
            null
        }
    }

    fun saveCreate() {
        localError = null
        val party = selectedParty?.takeIf { !it.archived } ?: run {
            localError = R.string.debt_error_party
            return
        }
        val amountMinor = parsePositive(amountText, currency) ?: return
        val paymentMinor: Long? = if (selectedAccount == null) {
            null
        } else if (!crossCurrencyPayment) {
            amountMinor
        } else {
            if (paymentText.isBlank()) {
                localError = R.string.debt_error_payment
                return
            }
            parsePositive(paymentText, selectedAccount.currency) ?: return
        }
        if (note.codePointCount(0, note.length) > 500) {
            localError = R.string.operation_error_comment
            return
        }
        onCreate(
            party.id,
            currency,
            side,
            title.trim(),
            dueDate,
            note,
            LedgerMoney(amountMinor, currency),
            selectedAccount?.id,
            paymentMinor?.let { LedgerMoney(it, selectedAccount?.currency.orEmpty()) },
            date.atTime(clock),
        )
    }

    fun saveEdit() {
        localError = null
        if (note.codePointCount(0, note.length) > 500) {
            localError = R.string.operation_error_comment
            return
        }
        if (debt != null) onUpdate(debt.id, title.trim(), dueDate, note)
    }

    fun openCalculator(target: Int) {
        calculatorTarget = target
        showCalculator = true
    }

    LaunchedEffect(Unit) {
        if (!editing && !initialAmountFocusDone) {
            initialAmountFocusDone = true
            runCatching { amountFocus.requestFocus() }
        }
    }

    LaunchedEffect(returnedPartyId) {
        if (returnedPartyId != null) {
            partyId = returnedPartyId.toString()
            clearErrors()
            onReturnedPartyHandled()
        }
    }

    val canSave = !busy &&
        if (editing) {
            note.codePointCount(0, note.length) <= 500
        } else {
            val partyOk = selectedParty?.archived == false
            val amountOk = isPositiveAmount(amountText, currency)
            val paymentOk = !crossCurrencyPayment || isPositiveAmount(paymentText, selectedAccount?.currency.orEmpty())
            partyOk && amountOk && paymentOk && note.codePointCount(0, note.length) <= 500
        }

    if (showCalculator) {
        val calculatorValue = if (calculatorTarget == CALCULATOR_PAYMENT) paymentText else amountText
        LedgerCalculatorDialog(
            initialValue = calculatorValue,
            onDismiss = { showCalculator = false },
            onApply = { result ->
                val formatted = formatMoneyInput(result)
                if (calculatorTarget == CALCULATOR_PAYMENT) {
                    paymentText = formatted
                } else {
                    amountText = formatted
                }
                showCalculator = false
                clearErrors()
            },
        )
    }

    if (showPartyPicker) {
        PartyPickerDialog(
            title = stringResource(R.string.debt_party_label),
            parties = parties,
            selectedId = selectedParty?.id,
            onSelect = {
                showPartyPicker = false
                partyId = it.toString()
                clearErrors()
            },
            onAdd = {
                showPartyPicker = false
                onCreateParty()
            },
            onDismiss = { showPartyPicker = false },
        )
    }
    if (showCurrencyPicker) {
        LedgerCurrencyDialog(
            selectedCode = currency,
            onSelect = {
                currency = it
                paymentText = ""
                showCurrencyPicker = false
                clearErrors()
            },
            onDismiss = { showCurrencyPicker = false },
        )
    }
    if (showAccountPicker) {
        LedgerAccountSheet(
            title = stringResource(R.string.common_account),
            accounts = activeAccounts,
            selectedId = selectedAccount?.id,
            preferredCurrency = currency,
            onSelect = { id ->
                showAccountPicker = false
                accountId = id.toString()
                activeAccounts.firstOrNull { it.id == id }?.let { chosen -> currency = chosen.currency }
                paymentText = ""
                clearErrors()
            },
            onDismiss = { showAccountPicker = false },
            noneLabel = stringResource(R.string.debt_account_no_movement),
            noneSubtitle = stringResource(R.string.debt_account_no_movement_hint),
            noneSelected = selectedAccount == null,
            onSelectNone = {
                showAccountPicker = false
                accountId = ""
                paymentText = ""
                clearErrors()
            },
        )
    }
    if (showDatePicker) {
        LedgerDatePickerDialog(
            initial = date,
            onSelect = {
                dateEpochDay = it.toEpochDay()
                showDatePicker = false
                clearErrors()
            },
            onDismiss = { showDatePicker = false },
        )
    }
    if (showTimePicker) {
        LedgerTimePickerDialog(
            initial = clock,
            onSelect = {
                clock = it
                showTimePicker = false
                clearErrors()
            },
            onDismiss = { showTimePicker = false },
        )
    }
    if (showDuePicker) {
        LedgerDatePickerDialog(
            initial = dueDate ?: LocalDate.now(),
            onSelect = {
                dueEpochDay = it.toEpochDay()
                showDuePicker = false
                clearErrors()
            },
            onDismiss = { showDuePicker = false },
        )
    }

    // Высота строк подбирается по двухстрочному содержимому, чтобы строки карточки были одинаковыми.
    val selectorMetrics = selectorRowMetrics()
    val selectorRowHeight = selectorMetrics.rowHeight
    // Последняя строка карточки двухстрочная; компенсируем её центрированный нижний
    // отступ, чтобы визуальный низ карточки совпал с верхним padding 16dp.
    val card1BottomPadding = maxOf(
        0.dp,
        16.dp - (selectorMetrics.rowHeight - selectorMetrics.twoLineHeight) / 2f,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (editing) R.string.debt_edit_title else R.string.debt_new_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            FormSaveBar(
                enabled = canSave,
                busy = busy,
                onClick = { if (editing) saveEdit() else saveCreate() },
                onDisabledClick = { if (editing) saveEdit() else saveCreate() },
            )
        },
    ) { innerPadding ->
        BackHandler(enabled = busy) { }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.FieldGap),
        ) {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (errorText != null) {
                Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (!editing && activeParties.isEmpty()) {
                Text(
                    text = stringResource(R.string.debt_error_no_party),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (localError != null && localError != R.string.debt_error_party) {
                Text(
                    text = stringResource(localError!!),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (editing) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormCard(verticalSpacing = 2.dp, bottomPadding = card1BottomPadding) {
                        SelectorRow(
                            label = stringResource(R.string.debt_party_label),
                            value = debtParty?.name ?: stringResource(R.string.common_select),
                            icon = debtParty?.let { party ->
                                { DebtInitialsCircle(HomeDebts.debtInitials(party.name), circleSize = 40.dp) }
                            },
                            onClick = null,
                            showChevron = false,
                            minRowHeight = selectorRowHeight,
                        )
                        SelectorRow(
                            label = stringResource(R.string.debt_direction_label),
                            value = debtSideLabel(debt?.originalSide ?: initialSide),
                            showCaptionWhenSelected = true,
                            onClick = null,
                            showChevron = false,
                            minRowHeight = selectorRowHeight,
                        )
                        SelectorRow(
                            label = stringResource(R.string.book_currency_title),
                            value = debt?.currency.orEmpty(),
                            showCaptionWhenSelected = true,
                            onClick = null,
                            showChevron = false,
                            minRowHeight = selectorRowHeight,
                        )
                    }
                    Text(
                        text = stringResource(R.string.debt_edit_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FormCard {
                    DebtDueDateField(
                        dueDate = dueDate,
                        onOpen = { showDuePicker = true },
                        onClear = {
                            dueEpochDay = null
                            clearErrors()
                        },
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            clearErrors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(titleFocus)
                            .bringIntoViewOnFocus(titleBring, scope),
                        label = { Text(stringResource(R.string.debt_title_label)) },
                        singleLine = true,
                        colors = ledgerFieldColors(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { noteFocus.requestFocus() }),
                    )
                    LedgerNoteField(
                        value = note,
                        onValueChange = {
                            note = it
                            clearErrors()
                        },
                        suggestions = emptyList(),
                        showSuggestions = false,
                        onSuggestionClick = {},
                        onDismissSuggestions = {},
                        bringIntoViewRequester = noteBring,
                        focusRequester = noteFocus,
                    )
                }
            } else {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(DebtSide.RECEIVABLE, DebtSide.PAYABLE).forEachIndexed { index, option ->
                        val selected = side == option
                        SegmentedButton(
                            selected = selected,
                            onClick = {
                                sideName = option.name
                                clearErrors()
                            },
                            enabled = !busy,
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                            colors = operationTabColors(),
                        ) {
                            Text(
                                stringResource(
                                    if (option == DebtSide.RECEIVABLE) {
                                        R.string.debt_direction_receivable
                                    } else {
                                        R.string.debt_direction_payable
                                    },
                                ),
                            )
                        }
                    }
                }
                FormCard {
                    MoneyAmountField(
                        value = amountText,
                        onValueChange = {
                            amountText = it
                            clearErrors()
                        },
                        label = if (showCurrencyButton) {
                            stringResource(R.string.add_amount_plain)
                        } else {
                            stringResource(R.string.add_amount_label, CurrencyLabels.symbolOrCode(currency))
                        },
                        onCalculate = { openCalculator(CALCULATOR_AMOUNT) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(amountFocus)
                            .bringIntoViewOnFocus(amountBring, scope),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                if (crossCurrencyPayment) paymentFocus.requestFocus() else titleFocus.requestFocus()
                            },
                        ),
                        beforeCalculator = if (showCurrencyButton) {
                            {
                                CurrencyPickerButton(
                                    currency = currency,
                                    onClick = { showCurrencyPicker = true },
                                )
                            }
                        } else {
                            null
                        },
                    )
                    selectedAccount?.takeIf { it.currency != currency }?.let { account ->
                        MoneyAmountField(
                            value = paymentText,
                            onValueChange = {
                                paymentText = it
                                clearErrors()
                            },
                            label = stringResource(
                                R.string.debt_payment_amount_label,
                                CurrencyLabels.symbolOrCode(account.currency),
                            ),
                            onCalculate = { openCalculator(CALCULATOR_PAYMENT) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(paymentFocus)
                                .bringIntoViewOnFocus(paymentBring, scope),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { titleFocus.requestFocus() }),
                        )
                    }
                }
                FormCard(verticalSpacing = 2.dp, bottomPadding = card1BottomPadding) {
                    DateTimeRow(
                        date = date,
                        time = clock,
                        onDateClick = { showDatePicker = true },
                        onTimeClick = { showTimePicker = true },
                    )
                    SelectorRow(
                        label = stringResource(R.string.debt_party_label),
                        value = selectedParty?.name ?: stringResource(R.string.debt_error_party),
                        icon = {
                            if (selectedParty != null) {
                                DebtInitialsCircle(HomeDebts.debtInitials(selectedParty.name), circleSize = 40.dp)
                            } else {
                                DebtInitialsCircle("?", circleSize = 40.dp)
                            }
                        },
                        isError = partyError,
                        onClick = { showPartyPicker = true },
                        valueMaxLines = if (selectedParty == null) 2 else 1,
                        valueTextStyle = if (selectedParty == null) MaterialTheme.typography.bodyMedium else null,
                        minRowHeight = selectorRowHeight,
                    )
                    val accountMovementMinor: Long? = selectedAccount?.let { account ->
                        val raw = if (account.currency != currency) paymentText else amountText
                        (parseOperationMoney(raw, account.currency) as? OperationParseResult.Value)
                            ?.minor
                            ?.takeIf { it > 0L }
                    }
                    val accountAfterMinor: Long? = selectedAccount?.let { account ->
                        val moved = accountMovementMinor
                        when {
                            moved == null -> account.balanceMinor
                            side == DebtSide.RECEIVABLE -> account.balanceMinor - moved
                            else -> account.balanceMinor + moved
                        }
                    }
                    val accountSubtitle = if (selectedAccount != null) {
                        val before = MoneyText.money(
                            selectedAccount.balanceMinor,
                            selectedAccount.currency,
                            locale,
                        )
                        if (accountMovementMinor == null || accountAfterMinor == null) {
                            before
                        } else {
                            stringResource(
                                R.string.debt_account_balance_before_after,
                                before,
                                MoneyText.money(accountAfterMinor, selectedAccount.currency, locale),
                            )
                        }
                    } else {
                        stringResource(R.string.debt_account_no_movement_hint)
                    }
                    SelectorRow(
                        label = stringResource(R.string.common_account),
                        value = if (selectedAccount != null) {
                            stringResource(
                                if (side == DebtSide.RECEIVABLE) {
                                    R.string.debt_money_from_account
                                } else {
                                    R.string.debt_money_to_account
                                },
                                selectedAccount.name,
                            )
                        } else {
                            stringResource(R.string.debt_account_no_movement)
                        },
                        subtitle = accountSubtitle,
                        subtitleNegative = (accountAfterMinor ?: 0L) < 0L,
                        icon = {
                            if (selectedAccount != null) {
                                CategoryIcon(selectedAccount.iconKey, selectedAccount.colorKey)
                            } else {
                                NoAccountCircleIcon()
                            }
                        },
                        onClick = { showAccountPicker = true },
                        minRowHeight = selectorRowHeight,
                    )
                    val hasDueDate = dueDate != null
                    SelectorRow(
                        label = stringResource(R.string.debt_due_date),
                        value = stringResource(R.string.debt_due_date),
                        subtitle = dueDate?.format(debtFormDateFormatter) ?: stringResource(R.string.debt_due_none),
                        icon = { DueDateCircleIcon() },
                        onClick = { showDuePicker = true },
                        showChevron = !hasDueDate,
                        minRowHeight = selectorRowHeight,
                        trailingContent = if (hasDueDate) {
                            {
                                IconButton(
                                    onClick = {
                                        dueEpochDay = null
                                        clearErrors()
                                    },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.debt_due_clear),
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        },
                    )
                }
                FormCard {
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            clearErrors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(titleFocus)
                            .bringIntoViewOnFocus(titleBring, scope),
                        label = { Text(stringResource(R.string.debt_title_label)) },
                        singleLine = true,
                        colors = ledgerFieldColors(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { noteFocus.requestFocus() }),
                    )
                    LedgerNoteField(
                        value = note,
                        onValueChange = {
                            note = it
                            clearErrors()
                        },
                        suggestions = emptyList(),
                        showSuggestions = false,
                        onSuggestionClick = {},
                        onDismissSuggestions = {},
                        bringIntoViewRequester = noteBring,
                        focusRequester = noteFocus,
                    )
                }
            }
        }
    }
}

/** Поле срока: выглядит как поле суммы, но открывает выбор даты; крестик очищает срок. */
@Composable
private fun DebtDueDateField(
    dueDate: LocalDate?,
    onOpen: () -> Unit,
    onClear: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = dueDate?.format(debtFormDateFormatter).orEmpty(),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.debt_due_date)) },
            trailingIcon = if (dueDate != null) {
                {
                    IconButton(onClick = onClear) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.debt_due_clear),
                        )
                    }
                }
            } else {
                null
            },
            colors = ledgerFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(end = if (dueDate != null) 48.dp else 0.dp)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onOpen,
                ),
        )
    }
}

/** Нейтральный круг 40dp для иконок без выбранного счёта и для символа валюты. */
@Composable
private fun NeutralCircleIcon(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun NoAccountCircleIcon() {
    NeutralCircleIcon {
        Icon(
            Icons.Outlined.Wallet,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CurrencyPickerButton(
    currency: String,
    onClick: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val description = stringResource(
        R.string.debt_currency_picker_cd,
        CurrencyLabels.title(currency, locale),
    )
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = description },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = CurrencyLabels.symbolOrCode(currency),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun DueDateCircleIcon() {
    NeutralCircleIcon {
        Icon(
            Icons.Outlined.CalendarToday,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
