package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.core.ledger.Quote
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffsetFormScreen(
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onSave: (
        firstDebtId: UUID,
        firstAmount: LedgerMoney,
        secondDebtId: UUID,
        secondAmount: LedgerMoney,
        date: java.time.LocalDateTime,
        note: String,
    ) -> Unit,
) {
    val receivables = remember(debts) {
        debts.filter { !it.closed && it.currentSide == DebtSide.RECEIVABLE }
            .sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    }
    val payables = remember(debts) {
        debts.filter { !it.closed && it.currentSide == DebtSide.PAYABLE }
            .sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    }
    val partiesById = remember(parties) { parties.associateBy { it.id } }
    val initialFirst = receivables.firstOrNull()
    val initialSecond = payables.firstOrNull()
    val initialFirstText = initialFirst?.let { firstDebt ->
        val secondDebt = initialSecond
        if (secondDebt != null && firstDebt.currency == secondDebt.currency) {
            formatExactMoney(minOf(kotlin.math.abs(firstDebt.balanceMinor), kotlin.math.abs(secondDebt.balanceMinor)))
        } else {
            formatExactMoney(kotlin.math.abs(firstDebt.balanceMinor))
        }
    }.orEmpty()
    val initialSecondText = initialSecond?.let { secondDebt ->
        val firstDebt = initialFirst
        if (firstDebt != null && firstDebt.currency == secondDebt.currency) {
            formatExactMoney(minOf(kotlin.math.abs(firstDebt.balanceMinor), kotlin.math.abs(secondDebt.balanceMinor)))
        } else {
            formatExactMoney(kotlin.math.abs(secondDebt.balanceMinor))
        }
    }.orEmpty()
    var firstId by rememberSaveable { mutableStateOf(receivables.firstOrNull()?.id?.toString().orEmpty()) }
    var secondId by rememberSaveable { mutableStateOf(payables.firstOrNull()?.id?.toString().orEmpty()) }
    var firstText by rememberSaveable { mutableStateOf(initialFirstText) }
    var secondText by rememberSaveable { mutableStateOf(initialSecondText) }
    var rateInverted by rememberSaveable { mutableStateOf(false) }
    var dateEpochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var note by rememberSaveable { mutableStateOf("") }
    var showFirstPicker by remember { mutableStateOf(false) }
    var showSecondPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<Int?>(null) }
    val errorText = error?.asString()
    val first = debts.firstOrNull { it.id.toString() == firstId }
    val second = debts.firstOrNull { it.id.toString() == secondId }
    val sameCurrency = first != null && second != null && first.currency == second.currency
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(null)) }

    fun defaultAmounts(firstDebt: DebtSummary?, secondDebt: DebtSummary?) {
        if (firstDebt == null || secondDebt == null) {
            firstText = ""
            secondText = ""
            return
        }
        val firstBalance = kotlin.math.abs(firstDebt.balanceMinor)
        val secondBalance = kotlin.math.abs(secondDebt.balanceMinor)
        if (firstDebt.currency == secondDebt.currency) {
            val value = minOf(firstBalance, secondBalance)
            firstText = formatExactMoney(value)
            secondText = formatExactMoney(value)
        } else {
            firstText = formatExactMoney(firstBalance)
            secondText = formatExactMoney(secondBalance)
        }
    }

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

    fun chooseFirst(key: String) {
        firstId = key
        val newFirst = debts.firstOrNull { it.id.toString() == key }
        defaultAmounts(newFirst, second)
        clearErrors()
    }

    fun chooseSecond(key: String) {
        secondId = key
        val newSecond = debts.firstOrNull { it.id.toString() == key }
        defaultAmounts(first, newSecond)
        clearErrors()
    }

    fun save() {
        localError = null
        val firstDebt = first ?: run {
            localError = R.string.offset_error_first
            return
        }
        val secondDebt = second ?: run {
            localError = R.string.offset_error_second
            return
        }
        val firstMinor = parsePositive(firstText, firstDebt.currency) ?: return
        val secondMinor = if (sameCurrency) {
            firstMinor
        } else {
            parsePositive(secondText, secondDebt.currency) ?: return
        }
        if (firstMinor > kotlin.math.abs(firstDebt.balanceMinor)) {
            localError = R.string.offset_error_too_large
            return
        }
        if (secondMinor > kotlin.math.abs(secondDebt.balanceMinor)) {
            localError = R.string.offset_error_too_large
            return
        }
        if (sameCurrency && firstMinor != secondMinor) {
            localError = R.string.offset_error_same_currency
            return
        }
        if (note.codePointCount(0, note.length) > 500) {
            localError = R.string.operation_error_comment
            return
        }
        onSave(
            firstDebt.id,
            LedgerMoney(firstMinor, firstDebt.currency),
            secondDebt.id,
            LedgerMoney(secondMinor, secondDebt.currency),
            date.atTime(clock),
            note,
        )
    }

    val firstChoices = ArrayList<LedgerChoice>()
    for (debt in receivables) {
        firstChoices.add(
            LedgerChoice(
                key = debt.id.toString(),
                title = partiesById[debt.partyId]?.name ?: stringResource(R.string.debt_party_label),
                supporting = stringResource(
                    R.string.common_day_header_total,
                    formatMoney(kotlin.math.abs(debt.balanceMinor), debt.currency),
                    debt.title.ifBlank { debt.currency },
                ),
                iconKey = "handshake",
                colorKey = "blue",
            ),
        )
    }
    val secondChoices = ArrayList<LedgerChoice>()
    for (debt in payables) {
        secondChoices.add(
            LedgerChoice(
                key = debt.id.toString(),
                title = partiesById[debt.partyId]?.name ?: stringResource(R.string.debt_party_label),
                supporting = stringResource(
                    R.string.common_day_header_total,
                    formatMoney(kotlin.math.abs(debt.balanceMinor), debt.currency),
                    debt.title.ifBlank { debt.currency },
                ),
                iconKey = "handshake",
                colorKey = "blue",
            ),
        )
    }

    if (showFirstPicker) {
        LedgerChoiceDialog(
            title = stringResource(R.string.offset_first_label),
            choices = firstChoices,
            selectedKey = firstId,
            onSelect = {
                showFirstPicker = false
                chooseFirst(it)
            },
            onDismiss = { showFirstPicker = false },
        )
    }
    if (showSecondPicker) {
        LedgerChoiceDialog(
            title = stringResource(R.string.offset_second_label),
            choices = secondChoices,
            selectedKey = secondId,
            onSelect = {
                showSecondPicker = false
                chooseSecond(it)
            },
            onDismiss = { showSecondPicker = false },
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

    val firstMinor = (parseOperationMoney(firstText, first?.currency.orEmpty()) as? OperationParseResult.Value)?.minor
    val secondMinor = if (sameCurrency) firstMinor else (parseOperationMoney(secondText, second?.currency.orEmpty()) as? OperationParseResult.Value)?.minor
    val rate = if (!sameCurrency &&
        first != null &&
        second != null &&
        firstMinor != null &&
        firstMinor > 0L &&
        secondMinor != null &&
        secondMinor > 0L
    ) {
        runCatching {
            val exchange = Exchange(LedgerMoney(firstMinor, first.currency), LedgerMoney(secondMinor, second.currency))
            if (!rateInverted) exchange.rate(Quote.TARGET_PER_SOURCE) else exchange.rate(Quote.SOURCE_PER_TARGET)
        }.getOrNull()
    } else {
        null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.offset_title), style = MaterialTheme.typography.titleLarge) },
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
                enabled = !busy && receivables.isNotEmpty() && payables.isNotEmpty(),
                onClick = ::save,
                onDisabledClick = { if (localError == null) save() },
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(16.dp),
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.offset_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (receivables.isEmpty() || payables.isEmpty()) {
                Text(
                    text = stringResource(R.string.offset_no_debts),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            FieldButton(
                label = stringResource(R.string.offset_first_label),
                value = first?.let {
                    stringResource(
                        R.string.common_day_header_total,
                        partiesById[it.partyId]?.name ?: stringResource(R.string.debt_party_label),
                        formatMoney(kotlin.math.abs(it.balanceMinor), it.currency),
                    )
                } ?: stringResource(R.string.common_select),
                onClick = { showFirstPicker = true },
            )
            FieldButton(
                label = stringResource(R.string.offset_second_label),
                value = second?.let {
                    stringResource(
                        R.string.common_day_header_total,
                        partiesById[it.partyId]?.name ?: stringResource(R.string.debt_party_label),
                        formatMoney(kotlin.math.abs(it.balanceMinor), it.currency),
                    )
                } ?: stringResource(R.string.common_select),
                onClick = { showSecondPicker = true },
            )
            if (first != null) {
                OutlinedTextField(
                    value = firstText,
                    onValueChange = {
                        firstText = it
                        if (sameCurrency) secondText = it
                        clearErrors()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.offset_amount_label, first.currency)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
            }
            if (second != null && !sameCurrency) {
                OutlinedTextField(
                    value = secondText,
                    onValueChange = {
                        secondText = it
                        clearErrors()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.offset_amount_label, second.currency)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
                if (first != null) {
                    if (rate != null) {
                        Text(
                            text = stringResource(
                                R.string.offset_rate_caption,
                                if (!rateInverted) first.currency else second.currency,
                                formatRate(rate),
                                if (!rateInverted) second.currency else first.currency,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    OutlinedButton(onClick = { rateInverted = !rateInverted }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.add_transfer_rate_direction_cd))
                    }
                }
            }
            if (first != null && firstMinor != null && firstMinor > 0L) {
                val after = first.balanceMinor - firstMinor
                Text(
                    text = stringResource(
                        R.string.offset_after,
                        stringResource(R.string.accounts_balance_row, formatMoney(after, first.currency), first.currency),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (second != null && secondMinor != null && secondMinor > 0L) {
                val after = second.balanceMinor + secondMinor
                Text(
                    text = stringResource(
                        R.string.offset_after,
                        stringResource(R.string.accounts_balance_row, formatMoney(after, second.currency), second.currency),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            FieldButton(
                label = stringResource(R.string.add_date),
                value = formatOperationDate(date),
                onClick = { showDatePicker = true },
            )
            ClockField(clock) { clock = it }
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
