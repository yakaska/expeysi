package com.expeysi.app.ui.ledger

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.OperationSummary
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerError
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.core.ledger.Quote
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlin.math.abs

private const val CALCULATOR_REGULAR = 0
private const val CALCULATOR_TARGET = 1
private const val CALCULATOR_PART = 2

private data class ExpensePart(val categoryId: String, val amountText: String)

private val ExpensePartsSaver = listSaver<SnapshotStateList<ExpensePart>, String>(
    save = { list -> list.map { "${it.categoryId}|${it.amountText}" } },
    restore = { saved ->
        mutableStateListOf<ExpensePart>().apply {
            addAll(
                saved.map { item ->
                    val separator = item.indexOf('|')
                    ExpensePart(item.substring(0, separator), item.substring(separator + 1))
                },
            )
        }
    },
)

private fun currencySymbol(code: String): String = CurrencyLabels.symbolOrCode(code)

private fun parsePositiveMinor(text: String, currency: String): Long? = (parseOperationMoney(text, currency) as? OperationParseResult.Value)?.minor?.takeIf { it > 0L }

private fun parseFeeMinor(text: String, currency: String): Long? {
    if (text.isBlank()) return 0L
    return (parseOperationMoney(text, currency) as? OperationParseResult.Value)?.minor?.takeIf { it >= 0L }
}

private fun amountErrorRes(text: String, currency: String): Int? = when (val result = parseOperationMoney(text, currency)) {
    OperationParseResult.Empty -> R.string.operation_error_amount
    is OperationParseResult.Invalid -> if (result.error.error == LedgerError.EXCESS_PRECISION) {
        R.string.operation_error_precision
    } else {
        R.string.operation_error_number
    }
    is OperationParseResult.Value -> if (result.minor <= 0L) R.string.operation_error_amount else null
}

private fun parseRateDecimal(text: String): BigDecimal? {
    val separator = decimalSeparator()
    val normalized = text.filterNot { it.isWhitespace() }.map { char ->
        if (char == separator) '.' else char
    }.joinToString("")
    return normalized.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
}

/**
 * Направление показа курса «крупная валюта слева»: выбираем такое, чтобы
 * числовое значение курса было не меньше единицы. Суммы от этого не меняются.
 */
private fun preferredQuote(sourceMinor: Long, targetMinor: Long): Quote {
    if (sourceMinor <= 0L || targetMinor <= 0L) return Quote.TARGET_PER_SOURCE
    val rate = BigDecimal.valueOf(targetMinor).divide(BigDecimal.valueOf(sourceMinor), 8, RoundingMode.HALF_EVEN)
    return if (rate < BigDecimal.ONE) Quote.SOURCE_PER_TARGET else Quote.TARGET_PER_SOURCE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorScreen(
    bookId: UUID,
    initialType: EventType,
    event: OperationSummary?,
    accounts: List<AccountSummary>,
    categories: List<CategorySummary>,
    preferredCurrency: String?,
    lastAccount: UUID? = null,
    lastTarget: UUID? = null,
    lastExpense: UUID? = null,
    lastIncome: UUID? = null,
    noteSuggestions: List<String>,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onCreateAccount: () -> Unit,
    onCreateCategory: (Direction) -> Unit,
    onSaveIncome: (
        eventId: UUID?,
        accountId: UUID,
        amount: LedgerMoney,
        categoryId: UUID,
        dateTime: LocalDateTime,
        note: String,
    ) -> Unit,
    onSaveExpense: (
        eventId: UUID?,
        accountId: UUID,
        amount: LedgerMoney,
        parts: List<AllocationPart>,
        dateTime: LocalDateTime,
        note: String,
    ) -> Unit,
    onSaveTransfer: (
        eventId: UUID?,
        sourceAccountId: UUID,
        targetAccountId: UUID,
        exchange: Exchange,
        sourceFee: LedgerMoney,
        targetFee: LedgerMoney,
        dateTime: LocalDateTime,
        note: String,
    ) -> Unit,
    onDelete: (UUID) -> Unit,
) {
    val editing = event != null
    val editingEvent = event
    val initialMode = editingEvent?.type ?: initialType

    val activeAccounts = remember(accounts) { accounts.filterNot { it.archived } }
    val expenseCategories = remember(categories) {
        categories.filter { !it.archived && !it.isSystem && it.direction == Direction.EXPENSE }
    }
    val incomeCategories = remember(categories) {
        categories.filter { !it.archived && !it.isSystem && it.direction == Direction.INCOME }
    }

    val preferredActive = preferredCurrency?.let { code -> activeAccounts.firstOrNull { it.currency == code } }
    val defaultSourceId = activeAccounts.firstOrNull { it.id == lastAccount }?.id?.toString()
        ?: preferredActive?.id?.toString()
        ?: if (preferredCurrency == null) activeAccounts.firstOrNull()?.id?.toString().orEmpty() else ""
    val targetCandidates = if (defaultSourceId.isBlank()) {
        emptyList()
    } else {
        activeAccounts.filter { it.id.toString() != defaultSourceId }
    }
    val defaultTargetId = (
        targetCandidates.firstOrNull { it.id == lastTarget }
            ?: targetCandidates.firstOrNull { it.currency == preferredCurrency } ?: targetCandidates.firstOrNull()
        )?.id?.toString().orEmpty()
    val defaultRegularAccountId = if (editingEvent != null && editingEvent.type != EventType.TRANSFER) {
        editingEvent.accountMovements.firstOrNull()?.accountId?.toString().orEmpty()
    } else {
        defaultSourceId
    }

    val initialAllocations = editingEvent?.categoryAllocations.orEmpty()
    val initialMovement = editingEvent?.accountMovements?.firstOrNull()
    val initialAmountMinor = initialMovement?.let { abs(it.amountMinor) }
    val initialExpenseCategoryId = when {
        editingEvent?.type == EventType.EXPENSE -> initialAllocations.firstOrNull()?.categoryId?.toString().orEmpty()
        editingEvent == null -> (
            expenseCategories.firstOrNull { it.id == lastExpense }
                ?: expenseCategories.firstOrNull()
            )?.id?.toString().orEmpty()
        else -> expenseCategories.firstOrNull()?.id?.toString().orEmpty()
    }
    val initialIncomeCategoryId = when {
        editingEvent?.type == EventType.INCOME -> initialAllocations.firstOrNull()?.categoryId?.toString().orEmpty()
        editingEvent == null -> (
            incomeCategories.firstOrNull { it.id == lastIncome }
                ?: incomeCategories.firstOrNull()
            )?.id?.toString().orEmpty()
        else -> incomeCategories.firstOrNull()?.id?.toString().orEmpty()
    }
    val initialParts = if (editingEvent?.type == EventType.EXPENSE && initialAllocations.size > 1) {
        initialAllocations.map { ExpensePart(it.categoryId.toString(), formatMoneyField(it.amountMinor)) }
    } else {
        emptyList()
    }

    val initialDebit = editingEvent?.accountMovements?.filter { it.amountMinor < 0 }?.minByOrNull { it.amountMinor }
    val initialCredit = editingEvent?.accountMovements?.filter { it.amountMinor > 0 }?.maxByOrNull { it.amountMinor }
    val initialSourceFee = editingEvent?.categoryAllocations?.filter { it.role == AllocationRole.SOURCE_FEE }?.sumOf { it.amountMinor } ?: 0L
    val initialTargetFee = editingEvent?.categoryAllocations?.filter { it.role == AllocationRole.TARGET_FEE }?.sumOf { it.amountMinor } ?: 0L
    val initialSourceMinor = initialDebit?.let { -it.amountMinor - initialSourceFee }
    val initialTargetMinor = initialCredit?.let { it.amountMinor + initialTargetFee }
    val initialSourceId = if (editingEvent?.type == EventType.TRANSFER) {
        initialDebit?.accountId?.toString().orEmpty()
    } else {
        defaultSourceId
    }
    val initialTargetId = if (editingEvent?.type == EventType.TRANSFER) {
        initialCredit?.accountId?.toString().orEmpty()
    } else {
        defaultTargetId
    }
    val initialSourceCurrency = accounts.firstOrNull { it.id == initialDebit?.accountId }?.currency.orEmpty()
    val initialTargetCurrency = accounts.firstOrNull { it.id == initialCredit?.accountId }?.currency.orEmpty()
    val initialQuote = if (
        editingEvent?.type == EventType.TRANSFER &&
        initialSourceMinor != null &&
        initialTargetMinor != null &&
        initialSourceMinor > 0L &&
        initialTargetMinor > 0L &&
        initialSourceCurrency.isNotEmpty() &&
        initialTargetCurrency.isNotEmpty() &&
        initialSourceCurrency != initialTargetCurrency
    ) {
        preferredQuote(initialSourceMinor, initialTargetMinor)
    } else {
        Quote.TARGET_PER_SOURCE
    }
    val initialRateText = if (
        editingEvent?.type == EventType.TRANSFER &&
        initialSourceMinor != null &&
        initialTargetMinor != null &&
        initialSourceMinor > 0L &&
        initialTargetMinor > 0L &&
        initialSourceCurrency.isNotEmpty() &&
        initialTargetCurrency.isNotEmpty() &&
        initialSourceCurrency != initialTargetCurrency
    ) {
        runCatching {
            formatMoneyInput(
                formatRate(
                    Exchange(
                        LedgerMoney(initialSourceMinor, initialSourceCurrency),
                        LedgerMoney(initialTargetMinor, initialTargetCurrency),
                    ).rate(initialQuote),
                ),
            )
        }.getOrDefault("")
    } else {
        ""
    }
    val initialSourceText = initialSourceMinor?.let { formatMoneyField(it) }.orEmpty()
    val initialTargetText = when {
        initialSourceMinor == null || initialTargetMinor == null -> ""
        initialSourceCurrency == initialTargetCurrency -> initialSourceText
        else -> formatMoneyField(initialTargetMinor)
    }

    var modeName by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialMode.name) }
    val mode = runCatching { EventType.valueOf(modeName) }.getOrDefault(initialMode)
    val isTransfer = mode == EventType.TRANSFER
    val isIncome = mode == EventType.INCOME

    var accountId by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(defaultRegularAccountId) }
    var amountText by rememberSaveable(bookId, editingEvent?.id) {
        mutableStateOf(
            if (editingEvent != null && editingEvent.type != EventType.TRANSFER) {
                initialAmountMinor?.let { formatMoneyField(it) }.orEmpty()
            } else {
                ""
            },
        )
    }
    var expenseCategoryId by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialExpenseCategoryId) }
    var incomeCategoryId by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialIncomeCategoryId) }
    var splitMode by rememberSaveable(bookId, editingEvent?.id) {
        mutableStateOf(editingEvent?.type == EventType.EXPENSE && initialAllocations.size > 1)
    }
    val isSplitExpense = !isIncome && splitMode
    val parts = rememberSaveable(bookId, editingEvent?.id, saver = ExpensePartsSaver) {
        mutableStateListOf<ExpensePart>().apply { addAll(initialParts) }
    }

    var sourceId by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialSourceId) }
    var targetId by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialTargetId) }
    var sourceText by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialSourceText) }
    var targetText by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialTargetText) }
    var rateText by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialRateText) }
    var quoteName by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialQuote.name) }
    var rateDirectionManual by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(false) }
    var sourceFeeText by rememberSaveable(bookId, editingEvent?.id) {
        mutableStateOf(initialSourceFee.takeIf { it > 0L }?.let { formatMoneyField(it) }.orEmpty())
    }
    var targetFeeText by rememberSaveable(bookId, editingEvent?.id) {
        mutableStateOf(initialTargetFee.takeIf { it > 0L }?.let { formatMoneyField(it) }.orEmpty())
    }
    var rateFieldVisible by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(false) }
    var feeVisible by rememberSaveable(bookId, editingEvent?.id) {
        mutableStateOf(initialSourceFee > 0L || initialTargetFee > 0L)
    }
    val quote = runCatching { Quote.valueOf(quoteName) }.getOrDefault(Quote.TARGET_PER_SOURCE)

    var dateEpochDay by rememberSaveable(bookId, editingEvent?.id) {
        mutableLongStateOf(
            editingEvent?.date?.let { millisToLocalDate(it).toEpochDay() } ?: LocalDate.now().toEpochDay(),
        )
    }
    var clock by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(initialTime(editingEvent?.date)) }
    var note by rememberSaveable(bookId, editingEvent?.id) { mutableStateOf(editingEvent?.note.orEmpty()) }

    var localError by remember { mutableStateOf<Int?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showCalculator by rememberSaveable { mutableStateOf(false) }
    var calculatorTarget by rememberSaveable { mutableIntStateOf(CALCULATOR_REGULAR) }
    var calculatorPartIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var accountSheetForTarget by rememberSaveable { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var categoryPickerTarget by remember { mutableStateOf<Int?>(null) }
    var showNoteSuggestions by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var feeAwaitFocus by rememberSaveable { mutableStateOf(false) }
    var rateAwaitFocus by remember { mutableStateOf(false) }

    val selectedAccount = activeAccounts.firstOrNull { it.id.toString() == accountId }
    val selectedFromAccount = activeAccounts.firstOrNull { it.id.toString() == sourceId }
    val selectedToAccount = activeAccounts.firstOrNull { it.id.toString() == targetId }
    val sourceCurrency = selectedFromAccount?.currency.orEmpty()
    val targetCurrency = selectedToAccount?.currency.orEmpty()
    val bothCurrenciesKnown = sourceCurrency.isNotEmpty() && targetCurrency.isNotEmpty()
    val crossCurrency = bothCurrenciesKnown && sourceCurrency != targetCurrency
    val sameCurrency = bothCurrenciesKnown && sourceCurrency == targetCurrency

    val regularCategories = if (isIncome) incomeCategories else expenseCategories
    val singleCategoryId = if (isIncome) incomeCategoryId else expenseCategoryId
    val singleCategory = regularCategories.firstOrNull { it.id.toString() == singleCategoryId }

    val date = LocalDate.ofEpochDay(dateEpochDay)
    val errorText = error?.asString()

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val noteFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val rateFocus = remember { FocusRequester() }
    val receiveFocus = remember { FocusRequester() }
    val sourceFeeFocus = remember { FocusRequester() }
    val targetFeeFocus = remember { FocusRequester() }
    val amountBringIntoView = remember { BringIntoViewRequester() }
    val receiveBringIntoView = remember { BringIntoViewRequester() }
    val rateBringIntoView = remember { BringIntoViewRequester() }
    val sourceFeeBringIntoView = remember { BringIntoViewRequester() }
    val noteBringIntoView = remember { BringIntoViewRequester() }
    var sourceAmountFocused by remember { mutableStateOf(false) }
    var targetAmountFocused by remember { mutableStateOf(false) }
    var rateHadFocus by remember { mutableStateOf(false) }

    fun clearErrors() {
        localError = null
        if (error != null) onClearError()
    }

    fun openCalculator(target: Int, partIndex: Int = 0) {
        calculatorTarget = target
        calculatorPartIndex = partIndex
        showCalculator = true
    }

    // Начальные значения для новой операции, когда каталог счетов/категорий приходит позже.
    LaunchedEffect(activeAccounts, expenseCategories, incomeCategories, preferredCurrency, editing) {
        if (editing) return@LaunchedEffect
        val preferred = preferredCurrency?.let { code -> activeAccounts.firstOrNull { it.currency == code } }
        if (accountId.isBlank() && preferred != null) accountId = preferred.id.toString()
        if (sourceId.isBlank()) {
            val candidate = preferred ?: if (preferredCurrency == null) activeAccounts.firstOrNull() else null
            if (candidate != null) sourceId = candidate.id.toString()
        }
        if (targetId.isBlank() && sourceId.isNotBlank()) {
            val candidates = activeAccounts.filter { it.id.toString() != sourceId }
            val target = candidates.firstOrNull { it.currency == preferredCurrency } ?: candidates.firstOrNull()
            if (target != null) targetId = target.id.toString()
        }
        if (expenseCategoryId.isBlank()) expenseCategoryId = expenseCategories.firstOrNull()?.id?.toString().orEmpty()
        if (incomeCategoryId.isBlank()) incomeCategoryId = incomeCategories.firstOrNull()?.id?.toString().orEmpty()
    }

    LaunchedEffect(feeVisible, feeAwaitFocus) {
        if (feeVisible && feeAwaitFocus) {
            runCatching { sourceFeeFocus.requestFocus() }
            feeAwaitFocus = false
        }
    }
    LaunchedEffect(rateFieldVisible, rateAwaitFocus) {
        if (rateFieldVisible && rateAwaitFocus) {
            runCatching { rateFocus.requestFocus() }
            rateAwaitFocus = false
        }
    }

    LaunchedEffect(mode, editing, isSplitExpense, activeAccounts.size) {
        if (!editing && !isTransfer && !isSplitExpense && activeAccounts.isNotEmpty()) {
            runCatching { amountFocus.requestFocus() }
        }
    }

    fun onRegularAmountChange(value: String) {
        amountText = value
        clearErrors()
    }

    fun onRegularAccountSelected(id: UUID) {
        val oldCurrency = accounts.firstOrNull { it.id.toString() == accountId }?.currency
        val newAccount = activeAccounts.firstOrNull { it.id == id }
        accountId = id.toString()
        if (newAccount != null && oldCurrency != null && newAccount.currency != oldCurrency) {
            amountText = ""
            parts.forEachIndexed { index, part ->
                parts[index] = part.copy(amountText = "")
            }
        }
        clearErrors()
    }

    fun onSingleCategorySelected(id: UUID) {
        if (isIncome) incomeCategoryId = id.toString() else expenseCategoryId = id.toString()
        clearErrors()
    }

    fun toggleSplitMode() {
        if (isIncome) return
        if (!splitMode) {
            if (parts.isEmpty()) {
                val firstCategory = expenseCategoryId.takeIf { id ->
                    expenseCategories.any { it.id.toString() == id }
                } ?: expenseCategories.firstOrNull()?.id?.toString().orEmpty()
                if (firstCategory.isNotEmpty()) expenseCategoryId = firstCategory
                parts.add(ExpensePart(firstCategory, amountText))
            }
            splitMode = true
        } else {
            val firstCategory = parts.firstOrNull()?.categoryId
            if (firstCategory != null && expenseCategories.any { it.id.toString() == firstCategory }) {
                expenseCategoryId = firstCategory
            }
            splitMode = false
        }
        clearErrors()
    }

    fun addExpensePart() {
        val used = parts.map { it.categoryId }.toSet()
        val category = expenseCategories.firstOrNull { it.id.toString() !in used }
            ?: expenseCategories.firstOrNull()
        if (category != null) {
            parts.add(ExpensePart(category.id.toString(), ""))
            clearErrors()
        }
    }

    fun removeExpensePart(index: Int) {
        if (index in parts.indices && parts.size > 1) {
            parts.removeAt(index)
            clearErrors()
        }
    }

    fun onPartCategorySelected(index: Int, id: UUID) {
        if (index in parts.indices) {
            parts[index] = parts[index].copy(categoryId = id.toString())
            clearErrors()
        }
    }

    fun onPartAmountChange(index: Int, value: String) {
        if (index in parts.indices) {
            parts[index] = parts[index].copy(amountText = value)
            clearErrors()
        }
    }

    fun onTransferSourceInput(value: String) {
        sourceText = value
        if (sameCurrency) {
            targetText = value
            rateText = ""
            clearErrors()
            return
        }
        if (!crossCurrency) {
            clearErrors()
            return
        }
        val sourceMinor = parsePositiveMinor(value, sourceCurrency)
        if (sourceMinor != null) {
            if (rateText.isNotBlank()) {
                val computed = runCatching {
                    Exchange.fromSource(
                        LedgerMoney(sourceMinor, sourceCurrency),
                        targetCurrency,
                        rateText.filterNot(Char::isWhitespace),
                        quote,
                    )
                }.getOrNull()
                if (computed != null) targetText = formatMoneyField(computed.target.amountMinor)
            } else {
                val targetMinor = parsePositiveMinor(targetText, targetCurrency)
                if (targetMinor != null) {
                    val exchange = runCatching {
                        Exchange(LedgerMoney(sourceMinor, sourceCurrency), LedgerMoney(targetMinor, targetCurrency))
                    }.getOrNull()
                    if (exchange != null) {
                        if (!rateDirectionManual) quoteName = preferredQuote(sourceMinor, targetMinor).name
                        rateText = runCatching {
                            formatMoneyInput(formatRate(exchange.rate(Quote.valueOf(quoteName))))
                        }.getOrDefault("")
                    }
                }
            }
        }
        clearErrors()
    }

    fun onTransferTargetInput(value: String) {
        targetText = value
        if (sameCurrency) {
            sourceText = value
            rateText = ""
            clearErrors()
            return
        }
        if (!crossCurrency) {
            clearErrors()
            return
        }
        val sourceMinor = parsePositiveMinor(sourceText, sourceCurrency)
        val targetMinor = parsePositiveMinor(value, targetCurrency)
        if (sourceMinor != null && targetMinor != null) {
            val exchange = runCatching {
                Exchange(LedgerMoney(sourceMinor, sourceCurrency), LedgerMoney(targetMinor, targetCurrency))
            }.getOrNull()
            if (exchange != null) {
                if (!rateDirectionManual) quoteName = preferredQuote(sourceMinor, targetMinor).name
                rateText = runCatching {
                    formatMoneyInput(formatRate(exchange.rate(Quote.valueOf(quoteName))))
                }.getOrDefault("")
            }
        }
        clearErrors()
    }

    fun onTransferRateInput(value: String) {
        rateText = value
        rateDirectionManual = true
        if (crossCurrency) {
            val sourceMinor = parsePositiveMinor(sourceText, sourceCurrency)
            if (sourceMinor != null) {
                val computed = runCatching {
                    Exchange.fromSource(
                        LedgerMoney(sourceMinor, sourceCurrency),
                        targetCurrency,
                        value.filterNot(Char::isWhitespace),
                        quote,
                    )
                }.getOrNull()
                if (computed != null) targetText = formatMoneyField(computed.target.amountMinor)
            }
        }
        clearErrors()
    }

    fun toggleRateDirection() {
        val nextQuote = if (quote == Quote.SOURCE_PER_TARGET) Quote.TARGET_PER_SOURCE else Quote.SOURCE_PER_TARGET
        val sourceMinor = parsePositiveMinor(sourceText, sourceCurrency)
        val targetMinor = parsePositiveMinor(targetText, targetCurrency)
        quoteName = nextQuote.name
        rateDirectionManual = true
        if (sourceMinor != null && targetMinor != null && crossCurrency) {
            val exchange = runCatching {
                Exchange(LedgerMoney(sourceMinor, sourceCurrency), LedgerMoney(targetMinor, targetCurrency))
            }.getOrNull()
            if (exchange != null) {
                rateText = runCatching { formatMoneyInput(formatRate(exchange.rate(nextQuote))) }.getOrDefault(rateText)
            }
        } else {
            val currentRate = parseRateDecimal(rateText)
            if (currentRate != null) {
                val inverted = runCatching {
                    BigDecimal.ONE.divide(currentRate, 8, RoundingMode.HALF_EVEN)
                }.getOrNull()
                if (inverted != null) rateText = formatMoneyInput(formatRate(inverted))
            }
        }
        clearErrors()
    }

    /**
     * Смена одного из счетов перевода. Если меняется валюта стороны, её сумма
     * и комиссия очищаются: молчаливой конвертации старых чисел нет. Если
     * меняется только счёт той же валюты, введённые значения сохраняются.
     */
    fun changeTransferAccounts(newSourceId: String, newTargetId: String) {
        val oldSourceCurrency = selectedFromAccount?.currency
        val oldTargetCurrency = selectedToAccount?.currency
        val newSource = activeAccounts.firstOrNull { it.id.toString() == newSourceId }
        val newTarget = activeAccounts.firstOrNull { it.id.toString() == newTargetId }
        sourceId = newSourceId
        targetId = newTargetId
        val sourceCurrencyChanged = newSource != null && oldSourceCurrency != newSource.currency
        val targetCurrencyChanged = newTarget != null && oldTargetCurrency != newTarget.currency
        if (sourceCurrencyChanged) {
            sourceText = ""
            sourceFeeText = ""
        }
        if (targetCurrencyChanged) {
            targetText = ""
            targetFeeText = ""
        }
        if (sourceCurrencyChanged || targetCurrencyChanged) {
            rateText = ""
            rateDirectionManual = false
        }
        if (newSource != null && newTarget != null) {
            if (newSource.currency == newTarget.currency) {
                targetText = sourceText
                rateText = ""
            } else if (sourceCurrencyChanged || targetCurrencyChanged) {
                val src = parsePositiveMinor(sourceText, newSource.currency)
                val tgt = parsePositiveMinor(targetText, newTarget.currency)
                if (src != null && tgt != null) {
                    val exchange = runCatching {
                        Exchange(LedgerMoney(src, newSource.currency), LedgerMoney(tgt, newTarget.currency))
                    }.getOrNull()
                    if (exchange != null) {
                        val newQuote = preferredQuote(src, tgt)
                        quoteName = newQuote.name
                        rateText = runCatching {
                            formatMoneyInput(formatRate(exchange.rate(newQuote)))
                        }.getOrDefault("")
                    }
                }
            }
        }
        clearErrors()
    }

    /**
     * Разворот перевода после анимации: счета, суммы и комиссии меняются
     * сторонами, курс пересчитывается из точных сумм в удобном направлении.
     */
    fun swapTransferAccounts() {
        val oldSourceId = sourceId
        val oldTargetId = targetId
        val oldSourceText = sourceText
        val oldTargetText = targetText
        val oldSourceFee = sourceFeeText
        val oldTargetFee = targetFeeText
        sourceId = oldTargetId
        targetId = oldSourceId
        sourceText = oldTargetText
        targetText = oldSourceText
        sourceFeeText = oldTargetFee
        targetFeeText = oldSourceFee
        rateDirectionManual = false
        val newSource = activeAccounts.firstOrNull { it.id.toString() == sourceId }
        val newTarget = activeAccounts.firstOrNull { it.id.toString() == targetId }
        if (newSource != null && newTarget != null && newSource.currency != newTarget.currency) {
            val src = parsePositiveMinor(sourceText, newSource.currency)
            val tgt = parsePositiveMinor(targetText, newTarget.currency)
            if (src != null && tgt != null) {
                val exchange = runCatching {
                    Exchange(LedgerMoney(src, newSource.currency), LedgerMoney(tgt, newTarget.currency))
                }.getOrNull()
                if (exchange != null) {
                    val newQuote = preferredQuote(src, tgt)
                    quoteName = newQuote.name
                    rateText = runCatching {
                        formatMoneyInput(formatRate(exchange.rate(newQuote)))
                    }.getOrDefault("")
                }
            } else {
                rateText = ""
            }
        } else {
            rateText = ""
            if (newSource != null && newTarget != null && newSource.currency == newTarget.currency) {
                targetText = sourceText
            }
        }
        clearErrors()
    }

    fun switchMode(next: EventType) {
        if (editing || busy || next == mode) return
        modeName = next.name
        val preferred = preferredCurrency?.let { code -> activeAccounts.firstOrNull { it.currency == code } }
        if (next == EventType.TRANSFER) {
            if (sourceId.isBlank() && preferred != null) sourceId = preferred.id.toString()
            if (targetId.isBlank() && sourceId.isNotBlank()) {
                val candidates = activeAccounts.filter { it.id.toString() != sourceId }
                val target = candidates.firstOrNull { it.currency == preferredCurrency } ?: candidates.firstOrNull()
                if (target != null) targetId = target.id.toString()
            }
        } else {
            if (accountId.isBlank() && preferred != null) accountId = preferred.id.toString()
            if (next == EventType.INCOME && incomeCategoryId.isBlank()) {
                incomeCategoryId = incomeCategories.firstOrNull()?.id?.toString().orEmpty()
            }
            if (next == EventType.EXPENSE && expenseCategoryId.isBlank()) {
                expenseCategoryId = expenseCategories.firstOrNull()?.id?.toString().orEmpty()
            }
        }
        clearErrors()
    }

    val amountErrorForRegular = selectedAccount?.let { amountErrorRes(amountText, it.currency) }?.takeIf {
        amountText.isNotBlank() ||
            localError == R.string.operation_error_amount ||
            localError == R.string.operation_error_number ||
            localError == R.string.operation_error_precision
    }
    val partsParsed = selectedAccount?.let { account ->
        parts.map { parsePositiveMinor(it.amountText, account.currency) }
    }
    val partsValid = splitMode &&
        parts.isNotEmpty() &&
        parts.all { part -> expenseCategories.any { it.id.toString() == part.categoryId } } &&
        partsParsed != null &&
        partsParsed.all { it != null } &&
        partsParsed.filterNotNull().sum() == parsePositiveMinor(amountText, selectedAccount.currency)
    val regularValid = selectedAccount != null &&
        parsePositiveMinor(amountText, selectedAccount.currency) != null &&
        (
            if (isIncome) {
                singleCategory != null
            } else if (splitMode) {
                partsValid
            } else {
                singleCategory != null
            }
            )

    val sourceMinorForSave = selectedFromAccount?.let { parsePositiveMinor(sourceText, it.currency) }
    val targetMinorForSave = selectedToAccount?.let { account ->
        if (sameCurrency) {
            sourceMinorForSave
        } else {
            parsePositiveMinor(targetText, account.currency)
        }
    }
    val sourceFeeForSave = selectedFromAccount?.let { parseFeeMinor(sourceFeeText, it.currency) }
    val targetFeeForSave = selectedToAccount?.let { parseFeeMinor(targetFeeText, it.currency) }
    val crossRateValid = if (!crossCurrency) {
        true
    } else if (sourceMinorForSave == null || rateText.isBlank()) {
        false
    } else {
        runCatching {
            Exchange.fromSource(
                LedgerMoney(sourceMinorForSave, sourceCurrency),
                targetCurrency,
                rateText.filterNot(Char::isWhitespace),
                quote,
            )
        }.isSuccess
    }
    val transferValid = selectedFromAccount != null &&
        selectedToAccount != null &&
        selectedFromAccount.id != selectedToAccount.id &&
        sourceMinorForSave != null &&
        targetMinorForSave != null &&
        targetMinorForSave > 0L &&
        sourceFeeForSave != null &&
        targetFeeForSave != null &&
        targetFeeForSave < targetMinorForSave &&
        crossRateValid

    val canSave = !busy &&
        note.codePointCount(0, note.length) <= 500 &&
        if (isTransfer) transferValid else regularValid

    fun saveRegular() {
        val account = selectedAccount
        if (account == null) {
            localError = R.string.operation_error_account
            return
        }
        val amountMinor = parsePositiveMinor(amountText, account.currency)
        if (amountMinor == null) {
            localError = amountErrorRes(amountText, account.currency) ?: R.string.operation_error_amount
            return
        }
        if (note.codePointCount(0, note.length) > 500) {
            localError = R.string.operation_error_comment
            return
        }
        val dateTime = date.atTime(clock)
        if (isIncome) {
            val category = incomeCategories.firstOrNull { it.id.toString() == incomeCategoryId }
            if (category == null) {
                localError = R.string.operation_error_category
                return
            }
            onSaveIncome(
                editingEvent?.id,
                account.id,
                LedgerMoney(amountMinor, account.currency),
                category.id,
                dateTime,
                note,
            )
            return
        }
        if (!splitMode) {
            val category = expenseCategories.firstOrNull { it.id.toString() == expenseCategoryId }
            if (category == null) {
                localError = R.string.operation_error_category
                return
            }
            onSaveExpense(
                editingEvent?.id,
                account.id,
                LedgerMoney(amountMinor, account.currency),
                listOf(AllocationPart(category.id, LedgerMoney(amountMinor, account.currency))),
                dateTime,
                note,
            )
            return
        }
        if (parts.isEmpty()) {
            localError = R.string.operation_error_category
            return
        }
        val allocations = mutableListOf<AllocationPart>()
        var sum = 0L
        parts.forEach { part ->
            val category = expenseCategories.firstOrNull { it.id.toString() == part.categoryId }
            if (category == null) {
                localError = R.string.operation_error_category
                return
            }
            val minor = parsePositiveMinor(part.amountText, account.currency)
            if (minor == null) {
                localError = R.string.operation_error_amount
                return
            }
            allocations += AllocationPart(category.id, LedgerMoney(minor, account.currency))
            sum += minor
        }
        if (sum != amountMinor) {
            localError = R.string.operation_error_split_sum
            return
        }
        onSaveExpense(
            editingEvent?.id,
            account.id,
            LedgerMoney(amountMinor, account.currency),
            allocations,
            dateTime,
            note,
        )
    }

    fun feeForSave(text: String, currency: String): Long? {
        if (text.isBlank()) return 0L
        return when (val result = parseOperationMoney(text, currency)) {
            OperationParseResult.Empty -> 0L
            is OperationParseResult.Invalid -> {
                localError = if (result.error.error == LedgerError.EXCESS_PRECISION) {
                    R.string.operation_error_precision
                } else {
                    R.string.add_transfer_error_fee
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

    fun saveTransfer() {
        val source = selectedFromAccount
        val target = selectedToAccount
        if (source == null || target == null) {
            localError = R.string.operation_error_account
            return
        }
        if (source.id == target.id) {
            localError = R.string.add_transfer_error_same_account
            return
        }
        val sourceMinor = parsePositiveMinor(sourceText, source.currency)
        if (sourceMinor == null) {
            localError = amountErrorRes(sourceText, source.currency) ?: R.string.operation_error_amount
            return
        }
        val cross = source.currency != target.currency
        val targetMinor = if (cross) parsePositiveMinor(targetText, target.currency) else sourceMinor
        if (targetMinor == null) {
            localError = amountErrorRes(targetText, target.currency) ?: R.string.operation_error_amount
            return
        }
        if (cross) {
            if (rateText.isBlank()) {
                localError = R.string.operation_error_rate
                return
            }
            val rateCheck = runCatching {
                Exchange.fromSource(
                    LedgerMoney(sourceMinor, source.currency),
                    target.currency,
                    rateText.filterNot(Char::isWhitespace),
                    quote,
                )
            }
            if (rateCheck.isFailure) {
                localError = R.string.operation_error_rate
                return
            }
        }
        val sourceFee = feeForSave(sourceFeeText, source.currency) ?: return
        val targetFee = feeForSave(targetFeeText, target.currency) ?: return
        if (targetFee >= targetMinor) {
            localError = R.string.operation_error_fee_high
            return
        }
        if (note.codePointCount(0, note.length) > 500) {
            localError = R.string.operation_error_comment
            return
        }
        val exchange = runCatching {
            Exchange(LedgerMoney(sourceMinor, source.currency), LedgerMoney(targetMinor, target.currency))
        }.getOrNull()
        if (exchange == null) {
            localError = R.string.operation_error_rate
            return
        }
        onSaveTransfer(
            editingEvent?.id,
            source.id,
            target.id,
            exchange,
            LedgerMoney(sourceFee, source.currency),
            LedgerMoney(targetFee, target.currency),
            date.atTime(clock),
            note,
        )
    }

    fun save() {
        if (busy) return
        clearErrors()
        if (isTransfer) saveTransfer() else saveRegular()
    }

    val regularNoteSuggestions = remember(note, noteSuggestions, editingEvent?.id) {
        val query = note.trim()
        val ownNote = editingEvent?.note.orEmpty()
        noteSuggestions
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != ownNote && it != note }
            .filter { query.isEmpty() || it.contains(query, ignoreCase = true) }
            .distinct()
            .take(5)
            .toList()
    }

    val selectedAccountSubtitle = selectedAccount?.let {
        stringResource(R.string.add_transfer_account_subtitle, it.currency, homeNumber(it.balanceMinor, it.currency))
    }
    val selectedFromSubtitle = selectedFromAccount?.let {
        stringResource(R.string.add_transfer_account_subtitle, it.currency, homeNumber(it.balanceMinor, it.currency))
    }
    val selectedToSubtitle = selectedToAccount?.let {
        stringResource(R.string.add_transfer_account_subtitle, it.currency, homeNumber(it.balanceMinor, it.currency))
    }
    val preferredMissing = !editing &&
        preferredCurrency != null &&
        activeAccounts.isNotEmpty() &&
        activeAccounts.none { it.currency == preferredCurrency }

    val rateLabels = if (quote == Quote.SOURCE_PER_TARGET) {
        targetCurrency to sourceCurrency
    } else {
        sourceCurrency to targetCurrency
    }
    val parsedRate = parseRateDecimal(rateText)
    val rateToggleEnabled = if (crossCurrency) {
        parsedRate != null || (parsePositiveMinor(sourceText, sourceCurrency) != null && parsePositiveMinor(targetText, targetCurrency) != null)
    } else {
        false
    }
    val amountError = localError?.takeIf {
        it == R.string.operation_error_amount ||
            it == R.string.operation_error_number ||
            it == R.string.operation_error_precision
    }
    val sourceAmountError = selectedFromAccount?.let { amountErrorRes(sourceText, it.currency) }?.takeIf {
        sourceText.isNotBlank() || amountError != null
    }
    val targetAmountError = if (bothCurrenciesKnown && crossCurrency) {
        selectedToAccount?.let { amountErrorRes(targetText, it.currency) }?.takeIf {
            targetText.isNotBlank() || amountError != null
        }
    } else {
        null
    }
    val rateError = localError?.takeIf {
        it == R.string.operation_error_rate || it == R.string.add_transfer_error_rate
    }
    val feeError = localError?.takeIf {
        it == R.string.add_transfer_error_fee || it == R.string.operation_error_fee_high
    }
    val splitError = localError?.takeIf { it == R.string.operation_error_split_sum }
    val commentError = localError?.takeIf { it == R.string.operation_error_comment }

    val accountAmountLabel = selectedAccount?.currency?.let { code ->
        stringResource(R.string.add_amount_label, currencySymbol(code))
    } ?: stringResource(R.string.add_amount_plain)

    if (showCalculator) {
        val calculatorValue = when {
            calculatorTarget == CALCULATOR_TARGET -> targetText
            calculatorTarget == CALCULATOR_PART -> parts.getOrNull(calculatorPartIndex)?.amountText.orEmpty()
            isTransfer -> sourceText
            else -> amountText
        }
        LedgerCalculatorDialog(
            initialValue = calculatorValue,
            onDismiss = { showCalculator = false },
            onApply = { result ->
                val formatted = formatMoneyInput(result)
                when {
                    calculatorTarget == CALCULATOR_TARGET -> onTransferTargetInput(formatted)
                    calculatorTarget == CALCULATOR_PART -> onPartAmountChange(calculatorPartIndex, formatted)
                    isTransfer -> onTransferSourceInput(formatted)
                    else -> onRegularAmountChange(formatted)
                }
                showCalculator = false
            },
        )
    }

    if (showDeleteConfirm && editingEvent != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.add_delete_title)) },
            text = { Text(stringResource(R.string.add_delete_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(editingEvent.id)
                    },
                    enabled = !busy,
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.common_cancel)) }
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

    if (showAccountSheet) {
        val sheetTitle = stringResource(
            when {
                isTransfer && accountSheetForTarget -> R.string.add_transfer_to
                isTransfer -> R.string.add_transfer_from
                else -> R.string.common_account
            },
        )
        val sheetSelected = when {
            isTransfer && accountSheetForTarget -> selectedToAccount?.id
            isTransfer -> selectedFromAccount?.id
            else -> selectedAccount?.id
        }
        LedgerAccountSheet(
            title = sheetTitle,
            accounts = activeAccounts,
            selectedId = sheetSelected,
            preferredCurrency = preferredCurrency,
            onSelect = { id ->
                showAccountSheet = false
                if (isTransfer) {
                    if (accountSheetForTarget) {
                        changeTransferAccounts(sourceId, id.toString())
                    } else {
                        changeTransferAccounts(id.toString(), targetId)
                    }
                } else {
                    onRegularAccountSelected(id)
                }
            },
            onAdd = {
                showAccountSheet = false
                onCreateAccount()
            },
            onDismiss = { showAccountSheet = false },
        )
    }

    if (showCategorySheet) {
        val pickerIndex = categoryPickerTarget
        val sheetSelected = if (pickerIndex == null) {
            singleCategory?.id
        } else {
            parts.getOrNull(pickerIndex)?.categoryId?.let {
                runCatching { UUID.fromString(it) }.getOrNull()
            }
        }
        LedgerCategorySheet(
            title = stringResource(if (isIncome) R.string.add_category_income else R.string.add_category_expense),
            categories = regularCategories,
            selectedId = sheetSelected,
            onSelect = { id ->
                showCategorySheet = false
                categoryPickerTarget = null
                if (pickerIndex == null) onSingleCategorySelected(id) else onPartCategorySelected(pickerIndex, id)
            },
            onAdd = {
                showCategorySheet = false
                categoryPickerTarget = null
                onCreateCategory(if (isIncome) Direction.INCOME else Direction.EXPENSE)
            },
            onDismiss = {
                showCategorySheet = false
                categoryPickerTarget = null
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (editing) R.string.add_title_edit else R.string.add_title_new))
                },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    if (editingEvent != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            enabled = !busy,
                        ) {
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
            FormSaveBar(
                enabled = canSave,
                busy = busy,
                onClick = ::save,
                onDisabledClick = ::save,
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
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(EventType.EXPENSE, EventType.INCOME, EventType.TRANSFER).forEachIndexed { index, modeItem ->
                    SegmentedButton(
                        selected = mode == modeItem,
                        onClick = { switchMode(modeItem) },
                        enabled = !editing || mode == modeItem,
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                        colors = operationTabColors(),
                    ) {
                        Text(
                            when (modeItem) {
                                EventType.EXPENSE -> stringResource(R.string.operation_type_expense)
                                EventType.INCOME -> stringResource(R.string.operation_type_income)
                                EventType.TRANSFER -> stringResource(R.string.add_mode_transfer)
                                else -> ""
                            },
                        )
                    }
                }
            }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (errorText != null) {
                Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (localError != null) {
                Text(
                    text = stringResource(localError!!),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (isTransfer) {
                var swapRunning by remember { mutableStateOf(false) }
                var fromRowHeightPx by remember { mutableIntStateOf(0) }
                var dividerRowHeightPx by remember { mutableIntStateOf(0) }
                var toRowHeightPx by remember { mutableIntStateOf(0) }
                val swapProgress = remember { Animatable(0f) }
                val swapRowGapPx = with(density) { 2.dp.toPx() }

                FormCard(verticalSpacing = 2.dp) {
                    DateTimeRow(
                        date = date,
                        time = clock,
                        onDateClick = { showDatePicker = true },
                        onTimeClick = { showTimePicker = true },
                    )
                    if (activeAccounts.isEmpty()) {
                        AppEmptyState(
                            illustration = R.drawable.empty_accounts,
                            title = stringResource(R.string.operation_need_account),
                            actionLabel = stringResource(R.string.home_add_account),
                            onAction = onCreateAccount,
                            addAction = true,
                            compact = true,
                        )
                    } else {
                        SelectorRow(
                            modifier = Modifier
                                .onSizeChanged { fromRowHeightPx = it.height }
                                .graphicsLayer {
                                    translationY = swapProgress.value *
                                        (fromRowHeightPx + swapRowGapPx * 2 + dividerRowHeightPx)
                                },
                            label = stringResource(R.string.add_transfer_from),
                            value = selectedFromAccount?.name,
                            subtitle = selectedFromSubtitle,
                            subtitleNegative = (selectedFromAccount?.balanceMinor ?: 0L) < 0L,
                            showCaptionWhenSelected = true,
                            compact = true,
                            icon = selectedFromAccount?.let { account ->
                                { CategoryIcon(account.iconKey, account.colorKey) }
                            },
                            onClick = {
                                accountSheetForTarget = false
                                showAccountSheet = true
                            },
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.onSizeChanged { dividerRowHeightPx = it.height },
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    if (swapRunning) return@IconButton
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val animationsOn = Settings.Global.getFloat(
                                        context.contentResolver,
                                        Settings.Global.ANIMATOR_DURATION_SCALE,
                                        1f,
                                    ) > 0f
                                    if (animationsOn) {
                                        swapRunning = true
                                        scope.launch {
                                            swapProgress.animateTo(
                                                1f,
                                                ExpeysiMotion.standard(ExpeysiMotion.NAVIGATION_MS),
                                            )
                                            swapTransferAccounts()
                                            swapProgress.snapTo(0f)
                                            swapRunning = false
                                        }
                                    } else {
                                        swapTransferAccounts()
                                    }
                                },
                                enabled = !swapRunning && !busy && activeAccounts.size >= 2,
                            ) {
                                Icon(
                                    Icons.Filled.SwapVert,
                                    contentDescription = stringResource(R.string.add_transfer_swap_cd),
                                    modifier = Modifier.graphicsLayer { rotationZ = swapProgress.value * 180f },
                                )
                            }
                            HorizontalDivider(modifier = Modifier.weight(1f))
                        }
                        if (activeAccounts.size >= 2) {
                            SelectorRow(
                                modifier = Modifier
                                    .onSizeChanged { toRowHeightPx = it.height }
                                    .graphicsLayer {
                                        translationY = -swapProgress.value *
                                            (toRowHeightPx + swapRowGapPx * 2 + dividerRowHeightPx)
                                    },
                                label = stringResource(R.string.add_transfer_to),
                                value = selectedToAccount?.name,
                                subtitle = selectedToSubtitle,
                                subtitleNegative = (selectedToAccount?.balanceMinor ?: 0L) < 0L,
                                showCaptionWhenSelected = true,
                                compact = true,
                                icon = selectedToAccount?.let { account ->
                                    { CategoryIcon(account.iconKey, account.colorKey) }
                                },
                                onClick = {
                                    accountSheetForTarget = true
                                    showAccountSheet = true
                                },
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.operation_need_second_account),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            TextButton(onClick = onCreateAccount) {
                                Text(stringResource(R.string.home_add_account))
                            }
                        }
                        if (preferredMissing && selectedFromAccount == null) {
                            Text(
                                text = stringResource(R.string.operation_preferred_currency_missing),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (localError == R.string.operation_error_account || localError == R.string.operation_error_archived) {
                            Text(
                                text = stringResource(localError!!),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (selectedFromAccount != null &&
                            selectedToAccount != null &&
                            selectedFromAccount.id == selectedToAccount.id
                        ) {
                            Text(
                                text = stringResource(R.string.add_transfer_error_same_account),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }

                if (activeAccounts.size >= 2) {
                    FormCard {
                        if (!crossCurrency) {
                            MoneyAmountField(
                                value = sourceText,
                                onValueChange = ::onTransferSourceInput,
                                label = stringResource(R.string.add_transfer_send),
                                onCalculate = { openCalculator(CALCULATOR_REGULAR) },
                                modifier = Modifier
                                    .bringIntoViewOnFocus(amountBringIntoView, scope)
                                    .onFocusChanged { sourceAmountFocused = it.isFocused },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(
                                    onNext = {
                                        if (feeVisible) sourceFeeFocus.requestFocus() else noteFocus.requestFocus()
                                    },
                                ),
                                suffix = sourceCurrency.ifEmpty { null },
                                showCalculator = sourceAmountFocused,
                                isError = sourceAmountError != null,
                                supportingText = if (sourceAmountError != null) {
                                    { Text(stringResource(sourceAmountError)) }
                                } else {
                                    null
                                },
                            )
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MoneyAmountField(
                                    value = sourceText,
                                    onValueChange = ::onTransferSourceInput,
                                    label = stringResource(R.string.add_transfer_send),
                                    onCalculate = { openCalculator(CALCULATOR_REGULAR) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus(amountBringIntoView, scope)
                                        .onFocusChanged { sourceAmountFocused = it.isFocused },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(
                                        onNext = {
                                            if (rateFieldVisible) rateFocus.requestFocus() else receiveFocus.requestFocus()
                                        },
                                    ),
                                    suffix = sourceCurrency,
                                    showCalculator = sourceAmountFocused,
                                    isError = sourceAmountError != null,
                                    supportingText = if (sourceAmountError != null) {
                                        { Text(stringResource(sourceAmountError)) }
                                    } else {
                                        null
                                    },
                                )
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                                MoneyAmountField(
                                    value = targetText,
                                    onValueChange = ::onTransferTargetInput,
                                    label = stringResource(R.string.add_transfer_receive),
                                    onCalculate = { openCalculator(CALCULATOR_TARGET) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(receiveFocus)
                                        .bringIntoViewOnFocus(receiveBringIntoView, scope)
                                        .onFocusChanged { targetAmountFocused = it.isFocused },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(
                                        onNext = {
                                            if (feeVisible) sourceFeeFocus.requestFocus() else noteFocus.requestFocus()
                                        },
                                    ),
                                    suffix = targetCurrency,
                                    showCalculator = targetAmountFocused,
                                    isError = targetAmountError != null,
                                    supportingText = if (targetAmountError != null) {
                                        { Text(stringResource(targetAmountError)) }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }

                        if (crossCurrency) {
                            if (rateFieldVisible) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    LedgerMoneyTextField(
                                        value = rateText,
                                        onValueChange = ::onTransferRateInput,
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(rateFocus)
                                            .bringIntoViewOnFocus(rateBringIntoView, scope)
                                            .onFocusChanged { state ->
                                                if (state.isFocused) {
                                                    rateHadFocus = true
                                                } else if (rateHadFocus && parsedRate != null) {
                                                    rateFieldVisible = false
                                                }
                                            },
                                        colors = ledgerFieldColors(),
                                        isError = rateError != null,
                                        supportingText = if (rateError != null) {
                                            { Text(stringResource(rateError)) }
                                        } else {
                                            null
                                        },
                                        label = {
                                            Text(
                                                if (parsedRate != null) {
                                                    stringResource(
                                                        R.string.add_transfer_rate_label_known,
                                                        rateLabels.first,
                                                        rateLabels.second,
                                                        rateText,
                                                    )
                                                } else {
                                                    stringResource(
                                                        R.string.add_transfer_rate_label,
                                                        rateLabels.first,
                                                        rateLabels.second,
                                                    )
                                                },
                                            )
                                        },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(
                                            onNext = {
                                                if (feeVisible) sourceFeeFocus.requestFocus() else noteFocus.requestFocus()
                                            },
                                        ),
                                    )
                                    RateDirectionToggle(
                                        enabled = rateToggleEnabled,
                                        onClick = ::toggleRateDirection,
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            rateAwaitFocus = true
                                            rateFieldVisible = true
                                        },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp, horizontal = 48.dp),
                                    ) {
                                        Text(
                                            text = if (parsedRate != null) {
                                                stringResource(
                                                    R.string.add_transfer_rate_caption,
                                                    rateLabels.first,
                                                    rateText,
                                                    rateLabels.second,
                                                )
                                            } else {
                                                stringResource(
                                                    R.string.add_transfer_rate_caption_unknown,
                                                    rateLabels.first,
                                                    rateLabels.second,
                                                )
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (parsedRate != null) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(start = 8.dp)
                                                .size(16.dp),
                                        )
                                    }
                                    RateDirectionToggle(
                                        enabled = rateToggleEnabled,
                                        onClick = ::toggleRateDirection,
                                        modifier = Modifier.align(Alignment.CenterEnd),
                                    )
                                }
                            }
                            if (localError == R.string.operation_error_rate) {
                                Text(
                                    text = stringResource(R.string.operation_error_rate),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        if (bothCurrenciesKnown) {
                            if (feeVisible) {
                                LedgerMoneyTextField(
                                    value = sourceFeeText,
                                    onValueChange = {
                                        sourceFeeText = it
                                        clearErrors()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(sourceFeeFocus)
                                        .bringIntoViewOnFocus(sourceFeeBringIntoView, scope),
                                    colors = ledgerFieldColors(),
                                    isError = feeError != null,
                                    label = { Text(stringResource(R.string.add_transfer_fee_source, sourceCurrency)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(
                                        onNext = { targetFeeFocus.requestFocus() },
                                    ),
                                )
                                LedgerMoneyTextField(
                                    value = targetFeeText,
                                    onValueChange = {
                                        targetFeeText = it
                                        clearErrors()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(targetFeeFocus),
                                    colors = ledgerFieldColors(),
                                    isError = feeError != null,
                                    label = { Text(stringResource(R.string.add_transfer_fee_target, targetCurrency)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { noteFocus.requestFocus() }),
                                )
                                if (feeError != null) {
                                    Text(
                                        text = stringResource(feeError),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            } else {
                                TextButton(onClick = {
                                    feeAwaitFocus = true
                                    feeVisible = true
                                    clearErrors()
                                }) {
                                    Text(stringResource(R.string.add_transfer_add_fee))
                                }
                            }
                        }

                        if (selectedFromAccount != null && selectedToAccount != null) {
                            val debitSource = sourceMinorForSave
                            val debitFee = sourceFeeForSave
                            val creditTarget = targetMinorForSave
                            val creditFee = targetFeeForSave
                            if (debitSource != null && debitFee != null && creditTarget != null && creditFee != null && creditFee < creditTarget) {
                                Text(
                                    text = stringResource(
                                        R.string.add_transfer_total_debit,
                                        homeMoney(debitSource + debitFee, sourceCurrency),
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.add_transfer_total_credit,
                                        homeMoney(creditTarget - creditFee, targetCurrency),
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        LedgerNoteField(
                            value = note,
                            onValueChange = { value ->
                                note = value
                                showNoteSuggestions = true
                                clearErrors()
                            },
                            suggestions = regularNoteSuggestions,
                            showSuggestions = showNoteSuggestions,
                            onSuggestionClick = { suggestion ->
                                note = suggestion
                                showNoteSuggestions = false
                                clearErrors()
                            },
                            onDismissSuggestions = { showNoteSuggestions = false },
                            bringIntoViewRequester = noteBringIntoView,
                            focusRequester = noteFocus,
                        )
                        if (commentError != null) {
                            Text(
                                text = stringResource(commentError),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            } else {
                if (!isSplitExpense && activeAccounts.isNotEmpty()) {
                    FormCard {
                        RegularAmountField(
                            value = amountText,
                            onValueChange = ::onRegularAmountChange,
                            label = accountAmountLabel,
                            onCalculate = { openCalculator(CALCULATOR_REGULAR) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(amountFocus)
                                .bringIntoViewOnFocus(amountBringIntoView, scope),
                            keyboardActions = KeyboardActions(onNext = { noteFocus.requestFocus() }),
                            isError = amountErrorForRegular != null,
                            supportingText = if (amountErrorForRegular != null) {
                                { Text(stringResource(amountErrorForRegular)) }
                            } else {
                                null
                            },
                        )
                    }
                }
                FormCard {
                    DateTimeRow(
                        date = date,
                        time = clock,
                        onDateClick = { showDatePicker = true },
                        onTimeClick = { showTimePicker = true },
                    )
                    if (activeAccounts.isEmpty()) {
                        AppEmptyState(
                            illustration = R.drawable.empty_accounts,
                            title = stringResource(R.string.operation_need_account),
                            actionLabel = stringResource(R.string.home_add_account),
                            onAction = onCreateAccount,
                            addAction = true,
                            compact = true,
                        )
                    } else {
                        SelectorRow(
                            label = stringResource(R.string.common_account),
                            value = selectedAccount?.name,
                            subtitle = selectedAccountSubtitle,
                            subtitleNegative = (selectedAccount?.balanceMinor ?: 0L) < 0L,
                            icon = selectedAccount?.let { account ->
                                { CategoryIcon(account.iconKey, account.colorKey) }
                            },
                            onClick = {
                                accountSheetForTarget = false
                                showAccountSheet = true
                            },
                        )
                        if (preferredMissing && selectedAccount == null) {
                            Text(
                                text = stringResource(R.string.operation_preferred_currency_missing),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (localError == R.string.operation_error_account || localError == R.string.operation_error_archived) {
                            Text(
                                text = stringResource(localError!!),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    if (regularCategories.isEmpty()) {
                        AppEmptyState(
                            illustration = R.drawable.empty_categories,
                            title = stringResource(R.string.operation_need_category),
                            actionLabel = stringResource(R.string.add_add_category_row),
                            onAction = { onCreateCategory(if (isIncome) Direction.INCOME else Direction.EXPENSE) },
                            addAction = true,
                            compact = true,
                        )
                    } else if (isSplitExpense) {
                        TextButton(onClick = ::toggleSplitMode) {
                            Text(stringResource(R.string.operation_single_category))
                        }
                    } else {
                        SelectorRow(
                            label = stringResource(R.string.add_category),
                            value = singleCategory?.name,
                            icon = singleCategory?.let { category ->
                                { CategoryIcon(category.iconKey, category.colorKey) }
                            },
                            onClick = {
                                categoryPickerTarget = null
                                showCategorySheet = true
                            },
                        )
                        if (localError == R.string.operation_error_category) {
                            Text(
                                text = stringResource(R.string.operation_error_category),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (!isIncome) {
                            TextButton(onClick = ::toggleSplitMode) {
                                Text(stringResource(R.string.operation_split_categories))
                            }
                        }
                    }
                }

                if (isSplitExpense && expenseCategories.isNotEmpty()) {
                    FormCard(verticalSpacing = 8.dp) {
                        parts.forEachIndexed { index, part ->
                            val category = expenseCategories.firstOrNull { it.id.toString() == part.categoryId }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SelectorRow(
                                    compact = true,
                                    label = stringResource(R.string.add_category),
                                    value = category?.name,
                                    icon = category?.let { item ->
                                        { CategoryIcon(item.iconKey, item.colorKey) }
                                    },
                                    onClick = {
                                        categoryPickerTarget = index
                                        showCategorySheet = true
                                    },
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MoneyAmountField(
                                        value = part.amountText,
                                        onValueChange = { onPartAmountChange(index, it) },
                                        label = selectedAccount?.currency?.let { code ->
                                            stringResource(R.string.add_amount_label, currencySymbol(code))
                                        } ?: stringResource(R.string.add_amount_plain),
                                        onCalculate = { openCalculator(CALCULATOR_PART, index) },
                                        modifier = Modifier.weight(1f),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    )
                                    if (parts.size > 1) {
                                        IconButton(onClick = { removeExpensePart(index) }) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = stringResource(R.string.operation_remove_category_cd),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (localError == R.string.operation_error_category) {
                            Text(
                                text = stringResource(R.string.operation_error_category),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (splitError != null) {
                            Text(
                                text = stringResource(splitError),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        TextButton(onClick = ::addExpensePart) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.operation_add_category),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }

                if (activeAccounts.isNotEmpty()) {
                    FormCard {
                        if (isSplitExpense) {
                            RegularAmountField(
                                value = amountText,
                                onValueChange = ::onRegularAmountChange,
                                label = accountAmountLabel,
                                onCalculate = { openCalculator(CALCULATOR_REGULAR) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(amountFocus)
                                    .bringIntoViewOnFocus(amountBringIntoView, scope),
                                keyboardActions = KeyboardActions(onNext = { noteFocus.requestFocus() }),
                                isError = amountErrorForRegular != null,
                                supportingText = if (amountErrorForRegular != null) {
                                    { Text(stringResource(amountErrorForRegular)) }
                                } else {
                                    null
                                },
                            )
                        }
                        LedgerNoteField(
                            value = note,
                            onValueChange = { value ->
                                note = value
                                showNoteSuggestions = true
                                clearErrors()
                            },
                            suggestions = regularNoteSuggestions,
                            showSuggestions = showNoteSuggestions,
                            onSuggestionClick = { suggestion ->
                                note = suggestion
                                showNoteSuggestions = false
                                clearErrors()
                            },
                            onDismissSuggestions = { showNoteSuggestions = false },
                            bringIntoViewRequester = noteBringIntoView,
                            focusRequester = noteFocus,
                        )
                        if (commentError != null) {
                            Text(
                                text = stringResource(commentError),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RegularAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    onCalculate: () -> Unit,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    isError: Boolean = false,
    supportingText: @Composable (() -> Unit)? = null,
) {
    MoneyAmountField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        onCalculate = onCalculate,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        keyboardActions = keyboardActions,
        isError = isError,
        supportingText = supportingText,
    )
}
