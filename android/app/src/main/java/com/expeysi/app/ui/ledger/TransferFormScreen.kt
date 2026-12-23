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
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.OperationSummary
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerError
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.core.ledger.Quote
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferFormScreen(
    accounts: List<AccountSummary>,
    event: OperationSummary?,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onSave: (
        sourceAccountId: UUID,
        targetAccountId: UUID,
        exchange: Exchange,
        sourceFee: LedgerMoney,
        targetFee: LedgerMoney,
        date: java.time.LocalDateTime,
        note: String,
    ) -> Unit,
) {
    val editing = event != null
    val activeAccounts = remember(accounts) { accounts.filterNot { it.archived } }
    val initialDebit = event?.accountMovements?.filter { it.amountMinor < 0 }?.minByOrNull { it.amountMinor }
    val initialCredit = event?.accountMovements?.filter { it.amountMinor > 0 }?.maxByOrNull { it.amountMinor }
    val initialSourceFee = event?.categoryAllocations?.filter { it.role == AllocationRole.SOURCE_FEE }?.sumOf { it.amountMinor } ?: 0L
    val initialTargetFee = event?.categoryAllocations?.filter { it.role == AllocationRole.TARGET_FEE }?.sumOf { it.amountMinor } ?: 0L
    val initialSourceMinor = initialDebit?.amountMinor?.let { -it - initialSourceFee }
    val initialTargetMinor = initialCredit?.amountMinor?.let { it + initialTargetFee }
    val initialSourceId = initialDebit?.accountId?.toString() ?: activeAccounts.firstOrNull()?.id?.toString().orEmpty()
    val initialTargetId = initialCredit?.accountId?.toString()
        ?: activeAccounts.firstOrNull { it.id.toString() != initialSourceId }?.id?.toString().orEmpty()
    val initialSourceCurrency = initialDebit?.currency
        ?: activeAccounts.firstOrNull { it.id.toString() == initialSourceId }?.currency.orEmpty()
    val initialTargetCurrency = initialCredit?.currency
        ?: activeAccounts.firstOrNull { it.id.toString() == initialTargetId }?.currency.orEmpty()
    val initialRate = remember(event?.id) {
        if (editing && initialSourceMinor != null && initialTargetMinor != null && initialSourceCurrency != initialTargetCurrency) {
            runCatching {
                Exchange(
                    LedgerMoney(initialSourceMinor, initialSourceCurrency),
                    LedgerMoney(initialTargetMinor, initialTargetCurrency),
                ).rate(Quote.SOURCE_PER_TARGET)
            }.getOrNull()?.let(::formatRate).orEmpty()
        } else {
            ""
        }
    }
    var sourceId by rememberSaveable(event?.id) { mutableStateOf(initialSourceId) }
    var targetId by rememberSaveable(event?.id) { mutableStateOf(initialTargetId) }
    var sourceText by rememberSaveable(event?.id) {
        mutableStateOf(initialSourceMinor?.let { formatExactMoney(it) }.orEmpty())
    }
    var targetText by rememberSaveable(event?.id) {
        mutableStateOf(
            if (initialSourceCurrency == initialTargetCurrency) {
                initialSourceMinor?.let { formatExactMoney(it) }.orEmpty()
            } else {
                initialTargetMinor?.let { formatExactMoney(it) }.orEmpty()
            },
        )
    }
    var rateText by rememberSaveable(event?.id) { mutableStateOf(initialRate) }
    var sourceFeeText by rememberSaveable(event?.id) {
        mutableStateOf(initialSourceFee.takeIf { it != 0L }?.let { formatExactMoney(it) }.orEmpty())
    }
    var targetFeeText by rememberSaveable(event?.id) {
        mutableStateOf(initialTargetFee.takeIf { it != 0L }?.let { formatExactMoney(it) }.orEmpty())
    }
    var quoteName by rememberSaveable(event?.id) { mutableStateOf(Quote.SOURCE_PER_TARGET.name) }
    var note by rememberSaveable(event?.id) { mutableStateOf(event?.note.orEmpty()) }
    var dateEpochDay by rememberSaveable(event?.id) {
        mutableLongStateOf((event?.date?.let { millisToLocalDate(it).toEpochDay() } ?: LocalDate.now().toEpochDay()))
    }
    val quote = Quote.valueOf(quoteName)
    var showSourcePicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<Int?>(null) }
    val errorText = error?.asString()
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(event?.date)) }
    val sourceAccount = accounts.firstOrNull { it.id.toString() == sourceId }
    val targetAccount = accounts.firstOrNull { it.id.toString() == targetId }
    val sourceCurrency = sourceAccount?.currency.orEmpty()
    val targetCurrency = targetAccount?.currency.orEmpty()
    val sameCurrency = sourceCurrency.isNotEmpty() && sourceCurrency == targetCurrency
    val sourceChoices = ArrayList<LedgerChoice>()
    for (account in activeAccounts) {
        sourceChoices.add(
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
    val targetChoices = ArrayList<LedgerChoice>()
    for (account in activeAccounts.filter { it.id.toString() != sourceId }) {
        targetChoices.add(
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

    fun clearErrors() {
        localError = null
        if (error != null) onClearError()
    }

    fun resetAmounts() {
        sourceText = ""
        targetText = ""
        rateText = ""
        sourceFeeText = ""
        targetFeeText = ""
    }

    fun selectSource(key: String) {
        sourceId = key
        if (targetId == key || targetId.isBlank()) {
            targetId = activeAccounts.firstOrNull { it.id.toString() != key }?.id?.toString().orEmpty()
        }
        resetAmounts()
        clearErrors()
    }

    fun selectTarget(key: String) {
        targetId = key
        resetAmounts()
        clearErrors()
    }

    fun updateTargetFromRate() {
        if (sameCurrency) {
            targetText = sourceText
            rateText = ""
            return
        }
        val src = (parseOperationMoney(sourceText, sourceCurrency) as? OperationParseResult.Value)?.minor
        if (src == null || src <= 0L || rateText.isBlank()) return
        val computed = runCatching {
            Exchange.fromSource(LedgerMoney(src, sourceCurrency), targetCurrency, rateText.filterNot(Char::isWhitespace), quote)
        }.getOrNull() ?: return
        targetText = formatExactMoney(computed.target.amountMinor)
    }

    fun onSourceChanged(value: String) {
        sourceText = value
        if (sameCurrency) {
            targetText = value
            rateText = ""
        } else {
            val src = (parseOperationMoney(value, sourceCurrency) as? OperationParseResult.Value)?.minor
            if (src != null && src > 0L) {
                if (rateText.isNotBlank()) {
                    updateTargetFromRate()
                } else {
                    val tgt = (parseOperationMoney(targetText, targetCurrency) as? OperationParseResult.Value)?.minor
                    if (tgt != null && tgt > 0L) {
                        rateText = runCatching {
                            formatRate(Exchange(LedgerMoney(src, sourceCurrency), LedgerMoney(tgt, targetCurrency)).rate(quote))
                        }.getOrDefault("")
                    }
                }
            }
        }
        clearErrors()
    }

    fun onTargetChanged(value: String) {
        targetText = value
        if (!sameCurrency) {
            val src = (parseOperationMoney(sourceText, sourceCurrency) as? OperationParseResult.Value)?.minor
            val tgt = (parseOperationMoney(value, targetCurrency) as? OperationParseResult.Value)?.minor
            if (src != null && src > 0L && tgt != null && tgt > 0L) {
                rateText = runCatching {
                    formatRate(Exchange(LedgerMoney(src, sourceCurrency), LedgerMoney(tgt, targetCurrency)).rate(quote))
                }.getOrDefault("")
            } else if (value.isBlank()) {
                rateText = ""
            }
        }
        clearErrors()
    }

    fun onRateChanged(value: String) {
        rateText = value
        if (!sameCurrency) updateTargetFromRate()
        clearErrors()
    }

    fun toggleQuote() {
        val src = (parseOperationMoney(sourceText, sourceCurrency) as? OperationParseResult.Value)?.minor
        val tgt = (parseOperationMoney(targetText, targetCurrency) as? OperationParseResult.Value)?.minor
        quoteName = if (quote == Quote.SOURCE_PER_TARGET) Quote.TARGET_PER_SOURCE.name else Quote.SOURCE_PER_TARGET.name
        if (src != null && tgt != null && src > 0L && tgt > 0L && !sameCurrency) {
            val newQuote = Quote.valueOf(quoteName)
            rateText = runCatching {
                formatRate(Exchange(LedgerMoney(src, sourceCurrency), LedgerMoney(tgt, targetCurrency)).rate(newQuote))
            }.getOrDefault(rateText)
        }
        clearErrors()
    }

    fun parseFee(text: String, currency: String): Long? {
        if (text.isBlank()) return 0L
        return when (val result = parseOperationMoney(text, currency)) {
            is OperationParseResult.Empty -> 0L
            is OperationParseResult.Invalid -> {
                localError = if (result.error.error == LedgerError.EXCESS_PRECISION) {
                    R.string.operation_error_precision
                } else {
                    R.string.operation_error_number
                }
                null
            }
            is OperationParseResult.Value -> if (result.minor < 0L) {
                localError = R.string.add_transfer_error_fee
                null
            } else {
                result.minor
            }
        }
    }

    fun save() {
        localError = null
        val source = sourceAccount ?: run {
            localError = R.string.operation_error_account
            return
        }
        val target = targetAccount ?: run {
            localError = R.string.operation_need_second_account
            return
        }
        if (source.archived || target.archived) {
            localError = R.string.operation_error_archived
            return
        }
        if (source.id == target.id) {
            localError = R.string.add_transfer_error_same_account
            return
        }
        val src = when (val result = parseOperationMoney(sourceText, sourceCurrency)) {
            is OperationParseResult.Value -> result.minor
            is OperationParseResult.Empty -> {
                localError = R.string.operation_error_amount
                return
            }
            is OperationParseResult.Invalid -> {
                localError = if (result.error.error == LedgerError.EXCESS_PRECISION) {
                    R.string.operation_error_precision
                } else {
                    R.string.operation_error_number
                }
                return
            }
        }
        if (src <= 0L) {
            localError = R.string.operation_error_amount
            return
        }
        val tgt: Long
        if (sameCurrency) {
            tgt = src
        } else {
            tgt = when (val result = parseOperationMoney(targetText, targetCurrency)) {
                is OperationParseResult.Value -> result.minor
                is OperationParseResult.Empty -> {
                    localError = R.string.operation_error_amount
                    return
                }
                is OperationParseResult.Invalid -> {
                    localError = if (result.error.error == LedgerError.EXCESS_PRECISION) {
                        R.string.operation_error_precision
                    } else {
                        R.string.operation_error_number
                    }
                    return
                }
            }
            if (tgt <= 0L) {
                localError = R.string.operation_error_amount
                return
            }
            if (rateText.isBlank()) {
                localError = R.string.operation_error_rate
                return
            }
            val rateResult = runCatching {
                Exchange.fromSource(
                    LedgerMoney(src, sourceCurrency),
                    targetCurrency,
                    rateText.filterNot(Char::isWhitespace),
                    quote,
                )
            }
            if (rateResult.isFailure) {
                localError = R.string.operation_error_rate
                return
            }
        }
        val sourceFee = parseFee(sourceFeeText, sourceCurrency) ?: return
        val targetFee = parseFee(targetFeeText, targetCurrency) ?: return
        if (targetFee >= tgt) {
            localError = R.string.operation_error_fee_high
            return
        }
        val exchange = runCatching {
            Exchange(LedgerMoney(src, sourceCurrency), LedgerMoney(tgt, targetCurrency))
        }.getOrNull()
        if (exchange == null) {
            localError = R.string.operation_error_rate
            return
        }
        if (note.codePointCount(0, note.length) > 500) {
            localError = R.string.operation_error_comment
            return
        }
        onSave(
            source.id,
            target.id,
            exchange,
            LedgerMoney(sourceFee, sourceCurrency),
            LedgerMoney(targetFee, targetCurrency),
            date.atTime(clock),
            note,
        )
    }

    if (showSourcePicker) {
        LedgerChoiceDialog(
            title = stringResource(R.string.operation_pick_account),
            choices = sourceChoices,
            selectedKey = sourceId,
            onSelect = {
                showSourcePicker = false
                selectSource(it)
            },
            onDismiss = { showSourcePicker = false },
        )
    }
    if (showTargetPicker) {
        LedgerChoiceDialog(
            title = stringResource(R.string.operation_pick_account),
            choices = targetChoices,
            selectedKey = targetId,
            onSelect = {
                showTargetPicker = false
                selectTarget(it)
            },
            onDismiss = { showTargetPicker = false },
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

    val rateForDisplay = if (sameCurrency) "" else rateText
    val rateLabel = if (rateForDisplay.isBlank()) {
        stringResource(
            R.string.add_transfer_rate_label,
            if (quote == Quote.SOURCE_PER_TARGET) sourceCurrency else targetCurrency,
            if (quote == Quote.SOURCE_PER_TARGET) targetCurrency else sourceCurrency,
        )
    } else {
        stringResource(
            R.string.add_transfer_rate_label_known,
            if (quote == Quote.SOURCE_PER_TARGET) sourceCurrency else targetCurrency,
            if (quote == Quote.SOURCE_PER_TARGET) targetCurrency else sourceCurrency,
            rateForDisplay,
        )
    }
    val rateError = localError == R.string.operation_error_rate
    val amountError = localError == R.string.operation_error_amount ||
        localError == R.string.operation_error_number ||
        localError == R.string.operation_error_precision
    val feeError = localError == R.string.add_transfer_error_fee ||
        localError == R.string.operation_error_fee_high

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (editing) R.string.operation_edit_transfer else R.string.operation_new_transfer),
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
                enabled = !busy && activeAccounts.size >= 2,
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
            if (activeAccounts.isEmpty()) {
                Text(
                    text = stringResource(R.string.operation_need_account),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else if (activeAccounts.size < 2) {
                Text(
                    text = stringResource(R.string.operation_need_second_account),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            FieldButton(
                label = stringResource(R.string.add_transfer_from),
                value = sourceAccount?.let {
                    stringResource(R.string.add_transfer_account_subtitle, it.name, it.currency)
                } ?: stringResource(R.string.common_select),
                onClick = { showSourcePicker = true },
            )
            FieldButton(
                label = stringResource(R.string.add_transfer_to),
                value = targetAccount?.let {
                    stringResource(R.string.add_transfer_account_subtitle, it.name, it.currency)
                } ?: stringResource(R.string.common_select),
                onClick = { showTargetPicker = true },
            )
            OutlinedTextField(
                value = sourceText,
                onValueChange = ::onSourceChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.add_amount_label, sourceCurrency.ifBlank { stringResource(R.string.common_select) })) },
                isError = amountError,
                supportingText = {
                    if (amountError) {
                        Text(
                            stringResource(
                                when (localError) {
                                    R.string.operation_error_precision -> R.string.operation_error_precision
                                    R.string.operation_error_number -> R.string.operation_error_number
                                    else -> R.string.operation_error_amount
                                },
                            ),
                        )
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )
            if (!sameCurrency) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = ::onTargetChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.add_amount_label, targetCurrency.ifBlank { stringResource(R.string.common_select) })) },
                    isError = amountError,
                    supportingText = {
                        if (amountError) {
                            Text(
                                stringResource(
                                    when (localError) {
                                        R.string.operation_error_precision -> R.string.operation_error_precision
                                        R.string.operation_error_number -> R.string.operation_error_number
                                        else -> R.string.operation_error_amount
                                    },
                                ),
                            )
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = rateForDisplay,
                    onValueChange = ::onRateChanged,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(rateLabel) },
                    isError = rateError,
                    supportingText = { if (rateError) Text(stringResource(R.string.operation_error_rate)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
                OutlinedButton(
                    onClick = ::toggleQuote,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.add_transfer_rate_direction_cd))
                }
            }
            OutlinedTextField(
                value = sourceFeeText,
                onValueChange = {
                    sourceFeeText = it
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.add_transfer_fee, sourceCurrency.ifBlank { stringResource(R.string.common_select) })) },
                isError = feeError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                value = targetFeeText,
                onValueChange = {
                    targetFeeText = it
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.add_transfer_fee, targetCurrency.ifBlank { stringResource(R.string.common_select) })) },
                isError = feeError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            )
            if (feeError) {
                Text(
                    text = stringResource(
                        when (localError) {
                            R.string.add_transfer_error_fee -> R.string.add_transfer_error_fee
                            R.string.operation_error_fee_high -> R.string.operation_error_fee_high
                            R.string.operation_error_precision -> R.string.operation_error_precision
                            else -> R.string.operation_error_number
                        },
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (localError != null && !rateError && !amountError && !feeError && localError != R.string.operation_error_fee_high) {
                Text(
                    text = stringResource(localError!!),
                    color = MaterialTheme.colorScheme.error,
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
