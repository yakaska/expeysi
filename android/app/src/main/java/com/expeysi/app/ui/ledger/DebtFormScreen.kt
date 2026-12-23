package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.icons.BalanceIcon
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.LedgerMoney
import java.time.LocalDate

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
) {
    val editing = debt != null
    val activeAccounts = remember(accounts) { accounts.filterNot { it.archived } }
    val activeParties = remember(parties) { parties.filterNot { it.archived } }
    val debtParty = debt?.let { item -> parties.firstOrNull { it.id == item.partyId } }
    val initialPartyId = debt?.partyId?.toString() ?: activeParties.firstOrNull()?.id?.toString().orEmpty()
    val initialCurrency = debt?.currency ?: activeAccounts.firstOrNull()?.currency ?: "RUB"
    val initialSide = debt?.originalSide ?: DebtSide.RECEIVABLE
    var partyId by rememberSaveable(debt?.id) { mutableStateOf(initialPartyId) }
    var accountId by rememberSaveable(debt?.id) { mutableStateOf("") }
    var currency by rememberSaveable(debt?.id) { mutableStateOf(initialCurrency) }
    var sideName by rememberSaveable(debt?.id) { mutableStateOf(initialSide.name) }
    var title by rememberSaveable(debt?.id) { mutableStateOf(debt?.title.orEmpty()) }
    var note by rememberSaveable(debt?.id) { mutableStateOf(debt?.note.orEmpty()) }
    var amountText by rememberSaveable(debt?.id) { mutableStateOf("") }
    var paymentText by rememberSaveable(debt?.id) { mutableStateOf("") }
    var dateEpochDay by rememberSaveable(debt?.id) {
        mutableLongStateOf(
            debt?.openingDate?.let { millisToLocalDate(it).toEpochDay() } ?: LocalDate.now().toEpochDay(),
        )
    }
    var dueEpochDay by rememberSaveable(debt?.id) { mutableStateOf(debt?.dueDate) }
    var showPartyPicker by remember { mutableStateOf(false) }
    var showCurrencyPicker by remember { mutableStateOf(false) }
    var showAccountPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDuePicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<Int?>(null) }
    val errorText = error?.asString()
    val side = runCatching { DebtSide.valueOf(sideName) }.getOrDefault(DebtSide.RECEIVABLE)
    val selectedParty = parties.firstOrNull { it.id.toString() == partyId }
    val selectedAccount = accounts.firstOrNull { it.id.toString() == accountId }
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(null)) }
    val dueDate = dueEpochDay?.let { LocalDate.ofEpochDay(it) }
    val crossCurrencyPayment = selectedAccount != null && selectedAccount.currency != currency

    fun clearErrors() {
        localError = null
        if (error != null) onClearError()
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

    if (showPartyPicker) {
        val choices = ArrayList<LedgerChoice>()
        for (party in activeParties) {
            choices.add(
                LedgerChoice(
                    key = party.id.toString(),
                    title = party.name,
                    supporting = partyTypeLabel(party.type),
                    iconKey = "person",
                    colorKey = "blue",
                ),
            )
        }
        LedgerChoiceDialog(
            title = stringResource(R.string.debt_party_label),
            choices = choices,
            selectedKey = partyId,
            onSelect = {
                showPartyPicker = false
                partyId = it
                clearErrors()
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
        val choices = ArrayList<LedgerChoice>()
        choices.add(
            LedgerChoice(
                key = "",
                title = stringResource(R.string.debt_no_account),
            ),
        )
        for (account in activeAccounts) {
            choices.add(
                LedgerChoice(
                    key = account.id.toString(),
                    title = account.name,
                    supporting = stringResource(
                        R.string.accounts_balance_row,
                        formatMoney(account.balanceMinor, account.currency),
                        account.currency,
                    ),
                    iconKey = account.iconKey,
                    colorKey = account.colorKey,
                ),
            )
        }
        LedgerChoiceDialog(
            title = stringResource(R.string.debt_account_optional),
            choices = choices,
            selectedKey = accountId,
            onSelect = {
                showAccountPicker = false
                accountId = it
                paymentText = ""
                clearErrors()
            },
            onDismiss = { showAccountPicker = false },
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

    val deadline = dueDate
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
            SaveButton(
                enabled = !busy && (editing || activeParties.isNotEmpty()),
                onClick = { if (editing) saveEdit() else saveCreate() },
                onDisabledClick = {
                    if (localError == null) {
                        if (editing) saveEdit() else saveCreate()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(16.dp),
            )
        },
    ) { innerPadding ->
        androidx.activity.compose.BackHandler(enabled = busy) { }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (!editing && activeParties.isEmpty()) {
                Text(
                    text = stringResource(R.string.debt_error_no_party),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (editing) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.common_day_header_total, stringResource(R.string.debt_party_label), debtParty?.name ?: stringResource(R.string.common_select)),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (debt != null) {
                        Text(
                            text = stringResource(
                                R.string.common_day_header_total,
                                stringResource(R.string.book_currency_title),
                                debt.currency,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.debt_original_label, debtSideLabel(debt.originalSide)),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    Text(
                        text = stringResource(R.string.debt_edit_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                FieldButton(
                    label = stringResource(R.string.debt_party_label),
                    value = selectedParty?.name ?: stringResource(R.string.common_select),
                    onClick = { showPartyPicker = true },
                    isError = localError == R.string.debt_error_party,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    BalanceIcon(
                        name = selectedParty?.name.orEmpty(),
                        iconKey = "person",
                        colorKey = "blue",
                        size = 36.dp,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.debt_direction_label), style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = side == DebtSide.RECEIVABLE,
                                onClick = {
                                    sideName = DebtSide.RECEIVABLE.name
                                    clearErrors()
                                },
                                enabled = !busy,
                                label = { Text(stringResource(R.string.debt_direction_receivable)) },
                            )
                            FilterChip(
                                selected = side == DebtSide.PAYABLE,
                                onClick = {
                                    sideName = DebtSide.PAYABLE.name
                                    clearErrors()
                                },
                                enabled = !busy,
                                label = { Text(stringResource(R.string.debt_direction_payable)) },
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.book_currency_title), style = MaterialTheme.typography.titleSmall)
                    androidx.compose.material3.OutlinedButton(
                        onClick = { showCurrencyPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(com.expeysi.app.ui.common.CurrencyLabels.title(currency))
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        clearErrors()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.debt_amount_label, currency)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
                FieldButton(
                    label = stringResource(R.string.debt_account_optional),
                    value = selectedAccount?.name ?: stringResource(R.string.debt_no_account),
                    onClick = { showAccountPicker = true },
                )
                if (selectedAccount != null && !crossCurrencyPayment) {
                    Text(
                        text = stringResource(R.string.debt_opening_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (crossCurrencyPayment) {
                    OutlinedTextField(
                        value = paymentText,
                        onValueChange = {
                            paymentText = it
                            clearErrors()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.debt_payment_amount_label, selectedAccount.currency)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    )
                }
                FieldButton(
                    label = stringResource(R.string.add_date),
                    value = formatOperationDate(date),
                    onClick = { showDatePicker = true },
                )
                ClockField(clock) { clock = it }
            }
            FieldButton(
                label = stringResource(R.string.debt_due_date),
                value = deadline?.let { formatOperationDate(it) } ?: stringResource(R.string.debt_due_none),
                onClick = { showDuePicker = true },
            )
            if (deadline != null) {
                TextButton(
                    onClick = {
                        dueEpochDay = null
                        clearErrors()
                    },
                ) {
                    Text(stringResource(R.string.debt_due_clear))
                }
            }
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.debt_title_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { value ->
                    if (value.codePointCount(0, value.length) <= 500) note = value
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.add_note_label)) },
                minLines = 2,
                maxLines = 5,
            )
            if (localError != null) {
                Text(
                    text = stringResource(localError!!),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (errorText != null) {
                Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
