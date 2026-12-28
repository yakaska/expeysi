package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.home.DebtInitialsCircle
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.core.ledger.Quote
import java.time.LocalDate
import java.util.UUID

private const val OFFSET_CALCULATOR_FIRST = 0
private const val OFFSET_CALCULATOR_SECOND = 1

/**
 * Короткое имя для строки выбора долга: у человека — имя и инициал фамилии,
 * у организации — полное название. Долгие имена не раздувают строку.
 */
internal fun offsetShortPartyName(name: String, type: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return ""
    if (type == PARTY_TYPE_ORGANIZATION) return trimmed
    val words = trimmed.split(Regex("\\s+"))
    if (words.size == 1) return words[0]
    val initial = words.last().firstOrNull()?.uppercaseChar()
    return if (initial == null) words[0] else "${words.first()} $initial."
}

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
    event: com.expeysi.app.data.ledger.DebtEventSummary? = null,
    partyFilter: UUID? = null,
    initialFirstDebtId: UUID? = null,
    initialSecondDebtId: UUID? = null,
) {
    val scopedDebts = remember(debts, partyFilter) {
        if (partyFilter == null) debts else debts.filter { it.partyId == partyFilter }
    }
    val receivables = remember(scopedDebts) {
        scopedDebts.filter { !it.closed && it.currentSide == DebtSide.RECEIVABLE }
            .sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    }
    val payables = remember(scopedDebts) {
        scopedDebts.filter { !it.closed && it.currentSide == DebtSide.PAYABLE }
            .sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    }
    val partiesById = remember(parties) { parties.associateBy { it.id } }
    val initialFirst = receivables.firstOrNull { it.id == initialFirstDebtId } ?: receivables.firstOrNull()
    val initialSecond = payables.firstOrNull { it.id == initialSecondDebtId } ?: payables.firstOrNull()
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
    var firstId by rememberSaveable { mutableStateOf(initialFirst?.id?.toString().orEmpty()) }
    var secondId by rememberSaveable { mutableStateOf(initialSecond?.id?.toString().orEmpty()) }
    var firstText by rememberSaveable {
        mutableStateOf(
            event?.debtMovements?.firstOrNull { it.debtId == initialFirstDebtId }
                ?.let { formatExactMoney(kotlin.math.abs(it.amountMinor)) } ?: initialFirstText,
        )
    }
    var secondText by rememberSaveable {
        mutableStateOf(
            event?.debtMovements?.firstOrNull { it.debtId == initialSecondDebtId }
                ?.let { formatExactMoney(kotlin.math.abs(it.amountMinor)) } ?: initialSecondText,
        )
    }
    var rateInverted by rememberSaveable { mutableStateOf(false) }
    var dateEpochDay by rememberSaveable { mutableLongStateOf((event?.date?.let(::millisToLocalDate) ?: LocalDate.now()).toEpochDay()) }
    var note by rememberSaveable { mutableStateOf(event?.note.orEmpty()) }
    var showFirstPicker by remember { mutableStateOf(false) }
    var showSecondPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    var calculatorTarget by rememberSaveable { mutableIntStateOf(OFFSET_CALCULATOR_FIRST) }
    var localError by remember { mutableStateOf<Int?>(null) }
    val errorText = error?.asString()
    val first = debts.firstOrNull { it.id.toString() == firstId }
    val second = debts.firstOrNull { it.id.toString() == secondId }
    val sameCurrency = first != null && second != null && first.currency == second.currency
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(event?.date)) }
    val locale = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()
    val secondFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }
    val secondBring = remember { BringIntoViewRequester() }
    val noteBring = remember { BringIntoViewRequester() }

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

    fun openCalculator(target: Int) {
        calculatorTarget = target
        showCalculator = true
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
    if (showCalculator) {
        val calculatorValue = if (calculatorTarget == OFFSET_CALCULATOR_SECOND) secondText else firstText
        LedgerCalculatorDialog(
            initialValue = calculatorValue,
            onDismiss = { showCalculator = false },
            onApply = { result ->
                val formatted = formatMoneyInput(result)
                if (calculatorTarget == OFFSET_CALCULATOR_SECOND) {
                    secondText = formatted
                } else {
                    firstText = formatted
                    if (sameCurrency) secondText = formatted
                }
                showCalculator = false
                clearErrors()
            },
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

    val amountParseErrors = setOf(
        R.string.operation_error_amount,
        R.string.operation_error_number,
        R.string.operation_error_precision,
    )
    val firstBalance = first?.let { kotlin.math.abs(it.balanceMinor) } ?: 0L
    val secondBalance = second?.let { kotlin.math.abs(it.balanceMinor) } ?: 0L
    val firstEntered = firstMinor?.takeIf { it > 0L }
    val secondEntered = if (sameCurrency) firstEntered else secondMinor?.takeIf { it > 0L }
    val firstExceeds = localError == R.string.offset_error_too_large &&
        firstEntered != null &&
        firstEntered > firstBalance
    val secondExceeds = localError == R.string.offset_error_too_large &&
        !sameCurrency &&
        secondEntered != null &&
        secondEntered > secondBalance
    val firstInvalid = localError in amountParseErrors && (firstMinor == null || firstMinor <= 0L)
    val secondInvalid = localError in amountParseErrors && !sameCurrency && (secondMinor == null || secondMinor <= 0L)
    val firstFieldError: Int? = when {
        localError == R.string.offset_error_too_large ->
            if (firstExceeds || !secondExceeds) localError else null
        localError == R.string.offset_error_same_currency -> localError
        localError in amountParseErrors ->
            if (firstInvalid || sameCurrency || !secondInvalid) localError else null
        else -> null
    }
    val secondFieldError: Int? = when {
        localError == R.string.offset_error_too_large ->
            if (secondExceeds) localError else null
        localError in amountParseErrors ->
            if (!sameCurrency && !firstInvalid && secondInvalid) localError else null
        else -> null
    }
    val generalError = localError?.takeIf {
        it !in amountParseErrors &&
            it != R.string.offset_error_too_large &&
            it != R.string.offset_error_same_currency
    }

    val firstParty = first?.let { partiesById[it.partyId] }
    val secondParty = second?.let { partiesById[it.partyId] }
    val firstHeading: String? = first?.let { debt ->
        debt.title.trim().takeIf { it.isNotEmpty() }
            ?: firstParty?.let { offsetShortPartyName(it.name, it.type) }?.takeIf { it.isNotEmpty() }
            ?: stringResource(R.string.debt_party_label)
    }
    val secondHeading: String? = second?.let { debt ->
        debt.title.trim().takeIf { it.isNotEmpty() }
            ?: secondParty?.let { offsetShortPartyName(it.name, it.type) }?.takeIf { it.isNotEmpty() }
            ?: stringResource(R.string.debt_party_label)
    }
    val firstRowTitle = if (firstHeading != null) {
        stringResource(R.string.offset_row_title_receivable, firstHeading)
    } else {
        stringResource(R.string.offset_select_debt)
    }
    val secondRowTitle = if (secondHeading != null) {
        stringResource(R.string.offset_row_title_payable, secondHeading)
    } else {
        stringResource(R.string.offset_select_debt)
    }
    val firstApplied = firstMinor?.takeIf { it > 0L }
    val secondApplied = if (sameCurrency) firstApplied else secondMinor?.takeIf { it > 0L }
    val firstRowSubtitle = first?.let { debt ->
        val before = MoneyText.money(firstBalance, debt.currency, locale)
        if (firstApplied == null) {
            before
        } else {
            stringResource(
                R.string.debt_account_balance_before_after,
                before,
                MoneyText.money((firstBalance - firstApplied).coerceAtLeast(0L), debt.currency, locale),
            )
        }
    }
    val secondRowSubtitle = second?.let { debt ->
        val before = MoneyText.money(secondBalance, debt.currency, locale)
        if (secondApplied == null) {
            before
        } else {
            stringResource(
                R.string.debt_account_balance_before_after,
                before,
                MoneyText.money((secondBalance - secondApplied).coerceAtLeast(0L), debt.currency, locale),
            )
        }
    }
    val selectorMetrics = selectorRowMetrics()
    val selectorRowHeight = selectorMetrics.rowHeight
    // Как в форме долга: нижняя строка карточки двухстрочная, компенсируем её
    // центрированный внутренний отступ, чтобы визуальный низ карточки был 16dp.
    val cardBottomPadding = maxOf(
        0.dp,
        16.dp - (selectorMetrics.rowHeight - selectorMetrics.twoLineHeight) / 2f,
    )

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
            FormSaveBar(
                enabled = !busy && receivables.isNotEmpty() && payables.isNotEmpty(),
                busy = busy,
                onClick = ::save,
                onDisabledClick = { if (localError == null) save() },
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
            Text(
                text = stringResource(R.string.offset_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (receivables.isEmpty() || payables.isEmpty()) {
                AppEmptyState(
                    illustration = R.drawable.empty_debts,
                    title = stringResource(R.string.offset_no_debts),
                    compact = true,
                )
            }
            if (errorText != null) {
                Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (generalError != null) {
                Text(
                    text = stringResource(generalError),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            FormCard {
                MoneyAmountField(
                    value = firstText,
                    onValueChange = {
                        firstText = it
                        if (sameCurrency) secondText = it
                        clearErrors()
                    },
                    label = if (first != null) {
                        stringResource(
                            R.string.offset_amount_label,
                            CurrencyLabels.symbolOrCode(first.currency),
                        )
                    } else {
                        stringResource(R.string.offset_amount_plain)
                    },
                    onCalculate = { if (first != null) openCalculator(OFFSET_CALCULATOR_FIRST) },
                    enabled = first != null,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            if (second != null && !sameCurrency) {
                                secondFocus.requestFocus()
                            } else {
                                noteFocus.requestFocus()
                            }
                        },
                    ),
                    isError = firstFieldError != null,
                    supportingText = {
                        if (firstFieldError != null) {
                            Text(stringResource(firstFieldError))
                        }
                    },
                )
                if (first != null && second != null && !sameCurrency) {
                    MoneyAmountField(
                        value = secondText,
                        onValueChange = {
                            secondText = it
                            clearErrors()
                        },
                        label = stringResource(
                            R.string.offset_amount_label,
                            CurrencyLabels.symbolOrCode(second.currency),
                        ),
                        onCalculate = { openCalculator(OFFSET_CALCULATOR_SECOND) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(secondFocus)
                            .bringIntoViewOnFocus(secondBring, scope),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onNext = { noteFocus.requestFocus() }),
                        isError = secondFieldError != null,
                        supportingText = {
                            if (secondFieldError != null) {
                                Text(stringResource(secondFieldError))
                            }
                        },
                    )
                    if (rate != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.offset_rate_caption,
                                    if (!rateInverted) first.currency else second.currency,
                                    formatRate(rate),
                                    if (!rateInverted) second.currency else first.currency,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            RateDirectionToggle(
                                enabled = !busy,
                                onClick = { rateInverted = !rateInverted },
                            )
                        }
                    }
                }
            }
            FormCard(verticalSpacing = 2.dp, bottomPadding = cardBottomPadding) {
                DateTimeRow(
                    date = date,
                    time = clock,
                    onDateClick = { showDatePicker = true },
                    onTimeClick = { showTimePicker = true },
                )
                SelectorRow(
                    label = stringResource(R.string.offset_first_label),
                    value = firstRowTitle,
                    subtitle = firstRowSubtitle,
                    icon = { DebtInitialsCircle(HomeDebts.debtInitials(firstParty?.name), circleSize = 40.dp) },
                    onClick = { showFirstPicker = true },
                    minRowHeight = selectorRowHeight,
                    valueMaxLines = 2,
                )
                SelectorRow(
                    label = stringResource(R.string.offset_second_label),
                    value = secondRowTitle,
                    subtitle = secondRowSubtitle,
                    icon = { DebtInitialsCircle(HomeDebts.debtInitials(secondParty?.name), circleSize = 40.dp) },
                    onClick = { showSecondPicker = true },
                    minRowHeight = selectorRowHeight,
                    valueMaxLines = 2,
                )
            }
            FormCard {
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
