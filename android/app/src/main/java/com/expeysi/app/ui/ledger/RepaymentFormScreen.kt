package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.home.DashboardCardShape
import com.expeysi.app.ui.home.DebtInitialsCircle
import com.expeysi.app.ui.home.HomeCard
import com.expeysi.app.ui.home.HomeDebts
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.theme.ExpeysiFinanceTypography
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerError
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.core.ledger.Quote
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RepaymentFormScreen(
    debt: DebtSummary,
    party: PartySummary?,
    debts: List<DebtSummary>,
    accounts: List<AccountSummary>,
    categories: List<CategorySummary>,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onSave: (
        accountId: UUID,
        payment: LedgerMoney,
        shares: List<DebtShare>,
        surplus: AllocationPart?,
        date: java.time.LocalDateTime,
        note: String,
    ) -> Unit,
    // Необязательные стартовые значения нужны только для @Preview состояний формы.
    event: com.expeysi.app.data.ledger.DebtEventSummary? = null,
    initiallyPaymentText: String = "",
    lastAccount: UUID? = null,
    lastCategory: UUID? = null,
    initiallyCreditText: String? = null,
    initiallyShareTexts: Map<String, String> = emptyMap(),
    initiallySelectedDebtIds: Set<String>? = null,
    initiallySurplusMode: Boolean = false,
    initiallyNote: String = "",
    initiallyNoteOpen: Boolean = false,
    initiallyEditingShareId: String? = null,
    initiallyAmountEditing: Boolean = false,
    initiallyLocalErrorRes: Int? = null,
) {
    val side = debt.currentSide ?: DebtSide.RECEIVABLE
    val locale = LocalConfiguration.current.locales[0]
    val activeAccounts = remember(accounts) { accounts.filterNot { it.archived } }
    val eligibleBase = remember(debts, debt.partyId, side, debt.currency) {
        debts.filter {
            !it.closed && it.partyId == debt.partyId && it.currentSide == side && it.currency == debt.currency
        }.sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    }
    val defaultAccountId = activeAccounts.firstOrNull { it.id == lastAccount }?.id?.toString()
        ?: activeAccounts.firstOrNull { it.currency == debt.currency }?.id?.toString()
        ?: activeAccounts.firstOrNull()?.id?.toString().orEmpty()
    var accountId by rememberSaveable { mutableStateOf(defaultAccountId) }
    val selectedAccount = accounts.firstOrNull { it.id.toString() == accountId }
    val sameCurrency = selectedAccount?.currency == debt.currency
    val eligibleDebts = if (sameCurrency) eligibleBase else listOf(debt)
    val initialSelected = if (sameCurrency) eligibleBase.map { it.id.toString() } else listOf(debt.id.toString())
    val previewSeedActive = accountId == defaultAccountId
    var selectedIds by remember(selectedAccount?.currency) {
        mutableStateOf(
            if (previewSeedActive && initiallySelectedDebtIds != null) {
                initiallySelectedDebtIds
            } else {
                initialSelected.toSet()
            },
        )
    }
    var paymentText by rememberSaveable { mutableStateOf(initiallyPaymentText) }
    var creditText by remember(selectedAccount?.currency) {
        mutableStateOf(
            if (previewSeedActive && initiallyCreditText != null) {
                initiallyCreditText
            } else if (selectedAccount?.currency == debt.currency) {
                ""
            } else {
                formatExactMoney(kotlin.math.abs(debt.balanceMinor))
            },
        )
    }
    var shareTexts by remember(selectedAccount?.currency) {
        mutableStateOf(if (previewSeedActive) initiallyShareTexts else emptyMap())
    }
    var surplusMode by remember(selectedAccount?.currency) {
        mutableStateOf(previewSeedActive && initiallySurplusMode)
    }
    var surplusCategoryId by remember(selectedAccount?.currency) {
        val direction = if (debt.balanceMinor > 0L) Direction.INCOME else Direction.EXPENSE
        val eligible = categories.filter { !it.archived && !it.isSystem && it.direction == direction }
        val first = eligible.firstOrNull { it.id == lastCategory } ?: eligible.firstOrNull()
        mutableStateOf(first?.id?.toString().orEmpty())
    }
    var scaleInverted by remember(accountId) { mutableStateOf(false) }
    var dateEpochDay by rememberSaveable { mutableLongStateOf((event?.date?.let(::millisToLocalDate) ?: LocalDate.now()).toEpochDay()) }
    var note by rememberSaveable { mutableStateOf(initiallyNote) }
    var noteOpen by rememberSaveable { mutableStateOf(initiallyNoteOpen) }
    var editingShareId by rememberSaveable(accountId) {
        mutableStateOf(if (previewSeedActive) initiallyEditingShareId else null)
    }
    var amountEditing by rememberSaveable { mutableStateOf(initiallyAmountEditing) }
    var showAccountPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<Int?>(initiallyLocalErrorRes) }
    val errorText = error?.asString()
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(event?.date)) }
    val accountCurrency = selectedAccount?.currency.orEmpty()
    val selectedDebts = eligibleDebts.filter { it.id.toString() in selectedIds }
    val sortedSelected = selectedDebts.sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    val paymentMinor = (parseOperationMoney(paymentText, accountCurrency) as? OperationParseResult.Value)?.minor
    val creditMinor = if (sameCurrency) paymentMinor else (parseOperationMoney(creditText, debt.currency) as? OperationParseResult.Value)?.minor
    val accountMoneyInto = side == DebtSide.RECEIVABLE
    val amountValid = activeAccounts.isNotEmpty() &&
        selectedAccount != null &&
        accountCurrency.isNotBlank() &&
        paymentMinor != null &&
        paymentMinor > 0L
    val repaymentAccountAfterMinor = selectedAccount?.let { account ->
        val moved = paymentMinor?.takeIf { it > 0L }
        when {
            moved == null -> account.balanceMinor
            accountMoneyInto -> account.balanceMinor + moved
            else -> account.balanceMinor - moved
        }
    }
    val fullSelectedAbsolute = sortedSelected.sumOf { kotlin.math.abs(it.balanceMinor) }
    val shareValues = sortedSelected.associate { item ->
        val key = item.id.toString()
        if (surplusMode) {
            key to kotlin.math.abs(item.balanceMinor)
        } else {
            key to ((parseOperationMoney(shareTexts[key].orEmpty(), item.currency) as? OperationParseResult.Value)?.minor ?: 0L)
        }
    }
    val sharesSum = shareValues.values.sumOf { it }
    val coveredSum = sortedSelected.sumOf { item ->
        minOf(shareValues[item.id.toString()] ?: 0L, kotlin.math.abs(item.balanceMinor))
    }
    val overpay = if (paymentMinor != null && paymentMinor > 0L) paymentMinor - coveredSum else 0L
    val surplusDirection = if (debt.balanceMinor > 0L) Direction.INCOME else Direction.EXPENSE
    val surplusCategories = remember(categories, surplusDirection) {
        categories.filter { !it.archived && !it.isSystem && it.direction == surplusDirection }
    }
    val selectedSurplusCategory = surplusCategories.firstOrNull { it.id.toString() == surplusCategoryId }
    val sameCurrencyRate = if (!sameCurrency &&
        selectedAccount != null &&
        paymentMinor != null &&
        paymentMinor > 0L &&
        creditMinor != null &&
        creditMinor > 0L
    ) {
        runCatching {
            val exchange = Exchange(LedgerMoney(paymentMinor, accountCurrency), LedgerMoney(creditMinor, debt.currency))
            if (!scaleInverted) exchange.rate(Quote.TARGET_PER_SOURCE) else exchange.rate(Quote.SOURCE_PER_TARGET)
        }.getOrNull()
    } else {
        null
    }
    val sharesAllFull = sortedSelected.isNotEmpty() &&
        sortedSelected.all { item ->
            (shareValues[item.id.toString()] ?: 0L) == kotlin.math.abs(item.balanceMinor)
        }
    val fullPaymentSelected = if (sameCurrency) {
        !surplusMode &&
            paymentMinor != null &&
            paymentMinor > 0L &&
            paymentMinor == fullSelectedAbsolute &&
            sharesAllFull
    } else {
        selectedAccount != null &&
            creditMinor != null &&
            creditMinor > 0L &&
            creditMinor == kotlin.math.abs(debt.balanceMinor)
    }
    val totalDebt = eligibleBase.takeIf { it.isNotEmpty() }
        ?.sumOf { kotlin.math.abs(it.balanceMinor) }
        ?: kotlin.math.abs(debt.balanceMinor)
    val remainingAfterMinor = when {
        sameCurrency && surplusMode -> (totalDebt - sharesSum).coerceAtLeast(0L)
        sameCurrency -> (totalDebt - (paymentMinor?.takeIf { it > 0L } ?: 0L)).coerceAtLeast(0L)
        else -> (totalDebt - (creditMinor?.takeIf { it > 0L } ?: 0L)).coerceAtLeast(0L)
    }
    val amountCurrency = accountCurrency.ifBlank { debt.currency }
    val amountDisplayText = when {
        paymentText.isBlank() -> MoneyText.money(0L, amountCurrency, locale)
        paymentMinor != null -> MoneyText.money(paymentMinor, amountCurrency, locale)
        else -> paymentText + "\u00A0" + CurrencyLabels.symbolOrCode(amountCurrency)
    }.trimEnd()
    val amountPlaceholderNumber = MoneyText.number(0L, amountCurrency, locale)
    val dateFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val timeFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    }
    val noteFocus = remember { FocusRequester() }
    val noteBringIntoView = remember { BringIntoViewRequester() }
    val amountFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    fun clearErrors() {
        localError = null
        if (error != null) onClearError()
    }

    fun currentSelectedDebts(): List<DebtSummary> {
        val ids = selectedIds
        return eligibleDebts.filter { it.id.toString() in ids }
            .sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    }

    fun fullShares() {
        val selected = currentSelectedDebts()
        val map = LinkedHashMap<String, String>()
        for (item in selected) map[item.id.toString()] = formatExactMoney(kotlin.math.abs(item.balanceMinor))
        shareTexts = map
    }

    fun autoShares(amountMinor: Long) {
        val selected = currentSelectedDebts()
        val map = LinkedHashMap<String, String>()
        if (amountMinor > 0L) {
            var left = amountMinor
            for ((index, item) in selected.withIndex()) {
                if (left <= 0L) break
                val balance = kotlin.math.abs(item.balanceMinor)
                val share = if (index == selected.lastIndex) left else minOf(left, balance)
                if (share > 0L) map[item.id.toString()] = formatExactMoney(share)
                left -= share
            }
        }
        shareTexts = map
    }

    fun refreshAllocation() {
        if (!sameCurrency) return
        if (surplusMode) {
            fullShares()
        } else {
            val payment = (parseOperationMoney(paymentText, accountCurrency) as? OperationParseResult.Value)?.minor
            autoShares(payment ?: 0L)
        }
    }

    fun toggleDebt(id: String, checked: Boolean) {
        selectedIds = if (checked) selectedIds + id else selectedIds - id
        if (!checked && editingShareId == id) editingShareId = null
        refreshAllocation()
        clearErrors()
    }

    fun setSurplus(value: Boolean) {
        surplusMode = value
        if (value) editingShareId = null
        refreshAllocation()
        clearErrors()
    }

    fun selectAccount(key: String) {
        if (accountId == key) return
        val next = activeAccounts.firstOrNull { it.id.toString() == key } ?: return
        if (next.currency == accountCurrency) {
            accountId = key
            clearErrors()
            return
        }
        accountId = key
        paymentText = ""
        shareTexts = emptyMap()
        creditText = if (activeAccounts.firstOrNull { it.id.toString() == key }?.currency != debt.currency) {
            formatExactMoney(kotlin.math.abs(debt.balanceMinor))
        } else {
            ""
        }
        surplusMode = false
        editingShareId = null
        amountEditing = false
        clearErrors()
    }

    fun applyFullPayment() {
        if (sameCurrency) {
            if (selectedDebts.isEmpty()) {
                localError = R.string.repayment_error_debts
                return
            }
            surplusMode = false
            fullShares()
            paymentText = formatMoneyField(fullSelectedAbsolute)
            clearErrors()
        } else {
            creditText = formatMoneyField(kotlin.math.abs(debt.balanceMinor))
            clearErrors()
        }
    }

    fun parsePositive(text: String, code: String, errorRes: Int): Long? = when (val result = parseOperationMoney(text, code)) {
        is OperationParseResult.Value -> if (result.minor > 0L) {
            result.minor
        } else {
            localError = errorRes
            null
        }
        is OperationParseResult.Empty -> {
            localError = errorRes
            null
        }
        is OperationParseResult.Invalid -> {
            localError = when (result.error.error) {
                LedgerError.EXCESS_PRECISION -> R.string.operation_error_precision
                LedgerError.INVALID_NUMBER -> R.string.operation_error_number
                else -> errorRes
            }
            null
        }
    }

    fun save() {
        localError = null
        val account = selectedAccount ?: run {
            localError = R.string.operation_error_account
            return
        }
        val payment = parsePositive(paymentText, accountCurrency, R.string.repayment_error_payment) ?: return
        if (sameCurrency) {
            if (sortedSelected.isEmpty()) {
                localError = R.string.repayment_error_debts
                return
            }
            val shares = ArrayList<DebtShare>()
            var total = 0L
            for (item in sortedSelected) {
                val value = shareValues[item.id.toString()] ?: 0L
                if (value < 0L) {
                    localError = R.string.repayment_error_share
                    return
                }
                if (value > 0L) {
                    total = try {
                        Math.addExact(total, value)
                    } catch (_: ArithmeticException) {
                        localError = R.string.operation_error_amount
                        return
                    }
                    shares.add(DebtShare(item.id, LedgerMoney(value, item.currency)))
                }
            }
            if (shares.isEmpty()) {
                localError = R.string.repayment_error_debts
                return
            }
            if (total > payment) {
                localError = R.string.repayment_error_too_much
                return
            }
            val surplus: AllocationPart?
            if (surplusMode) {
                val category = selectedSurplusCategory ?: run {
                    localError = R.string.repayment_surplus_error
                    return
                }
                if (payment <= total) {
                    localError = R.string.repayment_surplus_error
                    return
                }
                // При отнесении переплаты в доход/расход выбранные долги закрываются полностью.
                val full = sortedSelected.all { item ->
                    (shareValues[item.id.toString()] ?: 0L) == kotlin.math.abs(item.balanceMinor)
                }
                if (!full) {
                    localError = R.string.repayment_surplus_error
                    return
                }
                surplus = AllocationPart(category.id, LedgerMoney(payment - total, accountCurrency))
            } else {
                surplus = null
            }
            val persistedShares = ArrayList(shares)
            if (!surplusMode && total < payment && sortedSelected.isNotEmpty()) {
                // Остаток сверх ручных долей по умолчанию становится встречным долгом
                // последнего выбранного обязательства.
                val last = sortedSelected.last()
                val extra = payment - total
                val index = persistedShares.indexOfFirst { it.debtId == last.id }
                if (index >= 0) {
                    persistedShares[index] = persistedShares[index].copy(
                        amount = LedgerMoney(persistedShares[index].amount.amountMinor + extra, last.currency),
                    )
                } else {
                    persistedShares.add(DebtShare(last.id, LedgerMoney(extra, last.currency)))
                }
            }
            onSave(account.id, LedgerMoney(payment, accountCurrency), persistedShares, surplus, date.atTime(clock), note)
        } else {
            val credit = parsePositive(creditText, debt.currency, R.string.operation_error_amount) ?: return
            if (credit > kotlin.math.abs(debt.balanceMinor)) {
                localError = R.string.repayment_error_too_much
                return
            }
            onSave(
                account.id,
                LedgerMoney(payment, accountCurrency),
                listOf(DebtShare(debt.id, LedgerMoney(credit, debt.currency))),
                null,
                date.atTime(clock),
                note,
            )
        }
    }

    LaunchedEffect(noteOpen) {
        if (noteOpen) {
            runCatching { noteFocus.requestFocus() }
        }
    }
    LaunchedEffect(amountEditing) {
        if (amountEditing) {
            runCatching { amountFocus.requestFocus() }
        }
    }

    if (showAccountPicker && activeAccounts.isNotEmpty()) {
        LedgerAccountSheet(
            title = stringResource(R.string.operation_pick_account),
            accounts = if (event != null && (selectedIds.size > 1 || debt.id.toString() !in selectedIds || surplusMode)) {
                activeAccounts.filter { it.currency == debt.currency }
            } else {
                activeAccounts
            },
            selectedId = selectedAccount?.id,
            preferredCurrency = debt.currency,
            onSelect = {
                selectAccount(it.toString())
                showAccountPicker = false
            },
            onDismiss = { showAccountPicker = false },
        )
    }
    if (showCategoryPicker) {
        val choices = ArrayList<LedgerChoice>()
        for (category in surplusCategories) {
            choices.add(
                LedgerChoice(
                    key = category.id.toString(),
                    title = category.name,
                    iconKey = category.iconKey,
                    colorKey = category.colorKey,
                ),
            )
        }
        LedgerChoiceDialog(
            title = stringResource(R.string.operation_pick_category),
            choices = choices,
            selectedKey = surplusCategoryId,
            onSelect = {
                surplusCategoryId = it
                showCategoryPicker = false
                clearErrors()
            },
            onDismiss = { showCategoryPicker = false },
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.repayment_title), style = MaterialTheme.typography.titleLarge) },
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
            val missingAccountError = activeAccounts.isEmpty()
            val localErrorShownAbove = missingAccountError && localError == R.string.operation_error_account
            val externalErrorShownAbove = missingAccountError &&
                errorText == stringResource(R.string.operation_need_account)
            val showErrorSummary = (localError != null && !localErrorShownAbove) ||
                (errorText != null && !externalErrorShownAbove)
            val buttonText = if (amountValid) {
                stringResource(R.string.repayment_submit_amount, MoneyText.money(paymentMinor!!, accountCurrency, locale))
            } else {
                stringResource(R.string.debt_repay_action)
            }
            FormSaveBar(
                enabled = amountValid,
                busy = busy,
                onClick = ::save,
                onDisabledClick = { if (!busy && localError == null) save() },
                showBusyIndicator = true,
                buttonText = buttonText,
                summary = if (showErrorSummary) {
                    {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            localError?.takeIf { !localErrorShownAbove }?.let { errorRes ->
                                Text(
                                    text = stringResource(errorRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            errorText?.takeIf { !externalErrorShownAbove }?.let { text ->
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                } else {
                    null
                },
            )
        },
    ) { innerPadding ->
        BackHandler(enabled = busy) { }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ExpeysiSpacing.ScreenHorizontal)
                .padding(top = ExpeysiSpacing.InnerGap, bottom = ExpeysiSpacing.BlockGap),
            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CardGroupGap),
        ) {
            if (activeAccounts.isEmpty()) {
                AppEmptyState(
                    illustration = R.drawable.empty_accounts,
                    title = stringResource(R.string.operation_need_account),
                    compact = true,
                )
            }

            // 1. Единая финансовая карточка: контрагент, сумма, долг/чип и счёт.
            HomeCard(
                modifier = Modifier.fillMaxWidth(),
                shape = DashboardCardShape,
                contentPadding = PaddingValues(ExpeysiSpacing.CardPadding),
            ) {
                val directionIncoming = side == DebtSide.RECEIVABLE
                val directionColor = MaterialTheme.colorScheme.onSurfaceVariant
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DebtInitialsCircle(
                        initials = HomeDebts.debtInitials(party?.name),
                        circleSize = 44.dp,
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = ExpeysiSpacing.TextGap),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = party?.name?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.repayment_party_unknown),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (directionIncoming) Icons.Filled.SouthWest else Icons.Filled.NorthEast,
                                contentDescription = null,
                                tint = directionColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (directionIncoming) {
                                        R.string.repayment_direction_incoming
                                    } else {
                                        R.string.repayment_direction_outgoing
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(top = ExpeysiSpacing.CardGroupGap),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                )
                Text(
                    text = stringResource(R.string.repayment_amount_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = ExpeysiSpacing.CardGroupGap),
                )
                Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (amountEditing) {
                        LedgerInlineMoneyField(
                            value = paymentText,
                            onValueChange = {
                                paymentText = it
                                refreshAllocation()
                                clearErrors()
                            },
                            currency = amountCurrency,
                            modifier = Modifier.weight(1f),
                            enabled = !busy,
                            textStyle = ExpeysiFinanceTypography.amountInput.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            maxFontSize = 36.sp,
                            minFontSize = 18.sp,
                            lineHeightRatio = 44f / 36f,
                            placeholder = amountPlaceholderNumber,
                            focusRequester = amountFocus,
                            onFocusLost = { amountEditing = false },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    amountEditing = false
                                    focusManager.clearFocus()
                                },
                            ),
                        )
                    } else {
                        FinanceAutoSizeMoneyText(
                            text = amountDisplayText,
                            color = if (paymentText.isBlank()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxFontSize = 36.sp,
                            minFontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Start,
                            lineHeightRatio = 44f / 36f,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable(
                                    enabled = !busy,
                                    onClickLabel = stringResource(R.string.repayment_amount_edit),
                                ) { amountEditing = true },
                        )
                        IconButton(
                            onClick = { if (!busy) amountEditing = true },
                            enabled = !busy,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.repayment_amount_edit),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = ExpeysiSpacing.CompactGap),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CompactGap),
                ) {
                    Row(
                        modifier = Modifier.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.repayment_debt_inline,
                                MoneyText.money(totalDebt, debt.currency, locale),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FinancialFilterChip(
                        label = stringResource(R.string.repayment_full),
                        selected = fullPaymentSelected,
                        onClick = ::applyFullPayment,
                        enabled = !busy && selectedAccount != null,
                        leadingIcon = if (fullPaymentSelected) Icons.Filled.Check else null,
                        labelMaxWidth = 200.dp,
                        animateSelection = true,
                        accentUnselected = true,
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(top = ExpeysiSpacing.CardGroupGap),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                )
                SelectorRow(
                    label = stringResource(
                        if (accountMoneyInto) R.string.repayment_account_credit else R.string.repayment_account_debit,
                    ),
                    value = selectedAccount?.name ?: stringResource(R.string.common_select),
                    subtitleContent = selectedAccount?.let { account ->
                        {
                            val before = MoneyText.money(account.balanceMinor, account.currency, locale)
                            val afterMinor = repaymentAccountAfterMinor ?: account.balanceMinor
                            if (paymentMinor != null && paymentMinor > 0L) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = before,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        text = MoneyText.money(afterMinor, account.currency, locale),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (afterMinor < 0L) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            } else {
                                Text(
                                    text = before,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    showCaptionWhenSelected = true,
                    icon = selectedAccount?.let { account ->
                        {
                            Box(
                                modifier = Modifier.size(44.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CategoryIcon(account.iconKey, account.colorKey)
                            }
                        }
                    },
                    trailingContent = {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    },
                    onClick = { if (!busy) showAccountPicker = true },
                )
                if (!sameCurrency && selectedAccount != null) {
                    HorizontalDivider(
                        modifier = Modifier.padding(top = ExpeysiSpacing.CompactGap),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    )
                    Text(
                        text = stringResource(R.string.repayment_other_currency_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = ExpeysiSpacing.CardGroupGap),
                    )
                    Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                    LedgerMoneyTextField(
                        value = creditText,
                        onValueChange = {
                            creditText = it
                            clearErrors()
                        },
                        label = { Text(stringResource(R.string.repayment_credit_label, debt.currency)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        colors = ledgerFieldColors(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ),
                    )
                    if (sameCurrencyRate != null) {
                        Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.repayment_rate_caption,
                                    if (!scaleInverted) accountCurrency else debt.currency,
                                    formatRate(sameCurrencyRate),
                                    if (!scaleInverted) debt.currency else accountCurrency,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            RateDirectionToggle(
                                enabled = !busy,
                                onClick = { scaleInverted = !scaleInverted },
                            )
                        }
                    }
                }
            }

            // 2. Распределение платежа по долгам и общий остаток задолженности.
            HomeCard(
                modifier = Modifier.fillMaxWidth(),
                shape = DashboardCardShape,
                contentPadding = PaddingValues(ExpeysiSpacing.CardPadding),
            ) {
                val singleDebt = eligibleDebts.singleOrNull()
                val overpayVisible = sameCurrency && paymentMinor != null && (overpay > 0L || surplusMode)
                if (singleDebt != null) {
                    if (singleDebt.title.isNotBlank()) {
                        Text(
                            text = singleDebt.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                    }
                    val singleKey = singleDebt.id.toString()
                    val singleShare = if (sameCurrency) shareValues[singleKey] ?: 0L else creditMinor ?: 0L
                    val singleBalance = kotlin.math.abs(singleDebt.balanceMinor)
                    RepaymentSummaryAmountRow(
                        label = stringResource(R.string.repayment_to_repay),
                        amountText = MoneyText.money(singleShare, singleDebt.currency, locale),
                        amountColor = if (singleShare > 0L) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    if (singleBalance > 0L) {
                        RepaymentProgressIndicator(
                            targetProgress = singleShare.toFloat() / singleBalance.toFloat(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    if (overpayVisible) {
                        RepaymentOverpayContent(
                            overpay = overpay,
                            accountCurrency = accountCurrency,
                            locale = locale,
                            busy = busy,
                            surplusMode = surplusMode,
                            surplusDirection = surplusDirection,
                            selectedCategoryName = selectedSurplusCategory?.name,
                            onSelectCounter = { setSurplus(false) },
                            onSelectSurplus = { setSurplus(true) },
                            onCategoryClick = { if (!busy) showCategoryPicker = true },
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    RepaymentSummaryAmountRow(
                        label = stringResource(R.string.repayment_remaining_after),
                        amountText = MoneyText.money(remainingAfterMinor, debt.currency, locale),
                        amountColor = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.repayment_debts_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (eligibleDebts.size > 1) {
                            Text(
                                text = stringResource(
                                    R.string.repayment_debts_selected_count,
                                    selectedDebts.size,
                                    eligibleDebts.size,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = ExpeysiSpacing.InnerGap),
                            )
                        }
                    }
                    for ((index, item) in eligibleDebts.withIndex()) {
                        if (index > 0) {
                            val previous = eligibleDebts[index - 1]
                            val previousHasProgress = previous.id.toString() in selectedIds &&
                                kotlin.math.abs(previous.balanceMinor) > 0L
                            if (!previousHasProgress) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                                )
                            }
                        }
                        val key = item.id.toString()
                        val checked = key in selectedIds
                        val balance = kotlin.math.abs(item.balanceMinor)
                        val share = if (sameCurrency) shareValues[key] ?: 0L else creditMinor ?: 0L
                        val canEditShare = sameCurrency && !surplusMode && !busy && checked
                        val editing = editingShareId == key && canEditShare
                        val after = item.balanceMinor - (if (item.balanceMinor > 0L) share else -share)
                        val statusText = when {
                            !checked -> stringResource(
                                R.string.repayment_debt_remaining,
                                MoneyText.money(balance, item.currency, locale),
                            )
                            share > 0L && share >= balance -> stringResource(R.string.repayment_debt_fully_repaid)
                            else -> stringResource(
                                R.string.repayment_after,
                                MoneyText.money(kotlin.math.abs(after), item.currency, locale),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = ExpeysiSpacing.InnerGap),
                            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CompactGap),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { toggleDebt(key, it) },
                                    enabled = !busy,
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 10.dp)
                                        .then(
                                            if (!busy) {
                                                Modifier.clickable { toggleDebt(key, !checked) }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    Text(
                                        text = item.title.ifBlank { stringResource(R.string.debt_card_title) },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (checked) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(ExpeysiSpacing.CompactGap))
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .then(
                                            if (canEditShare) {
                                                Modifier.clickable(
                                                    onClickLabel = stringResource(R.string.repayment_debt_edit),
                                                ) {
                                                    editingShareId = if (editingShareId == key) null else key
                                                }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(top = 10.dp),
                                    contentAlignment = Alignment.TopEnd,
                                ) {
                                    FinanceAutoSizeMoneyText(
                                        text = MoneyText.money(share, item.currency, locale),
                                        color = if (checked) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxFontSize = 16.sp,
                                        minFontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.End,
                                        maxWidth = 128.dp,
                                        lineHeightRatio = 1.25f,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                }
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 48.dp),
                            )
                            if (checked && balance > 0L) {
                                RepaymentProgressIndicator(
                                    targetProgress = share.toFloat() / balance.toFloat(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 48.dp),
                                )
                            }
                            MotionExpandable(visible = editing) {
                                LedgerMoneyTextField(
                                    value = shareTexts[key].orEmpty(),
                                    onValueChange = { value ->
                                        shareTexts = shareTexts + (key to value)
                                        clearErrors()
                                    },
                                    label = { Text(stringResource(R.string.add_amount_label, item.currency)) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 48.dp, top = 4.dp),
                                    colors = ledgerFieldColors(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            editingShareId = null
                                            focusManager.clearFocus()
                                        },
                                    ),
                                )
                            }
                        }
                    }
                    if (overpayVisible) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        )
                        RepaymentOverpayContent(
                            overpay = overpay,
                            accountCurrency = accountCurrency,
                            locale = locale,
                            busy = busy,
                            surplusMode = surplusMode,
                            surplusDirection = surplusDirection,
                            selectedCategoryName = selectedSurplusCategory?.name,
                            onSelectCounter = { setSurplus(false) },
                            onSelectSurplus = { setSurplus(true) },
                            onCategoryClick = { if (!busy) showCategoryPicker = true },
                            modifier = Modifier.padding(vertical = ExpeysiSpacing.InnerGap),
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = ExpeysiSpacing.InnerGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.repayment_remaining_after),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = ExpeysiSpacing.InnerGap),
                        )
                        Text(
                            text = MoneyText.money(remainingAfterMinor, debt.currency, locale),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            // 3. Дата, время и сворачиваемый комментарий.
            HomeCard(
                modifier = Modifier.fillMaxWidth(),
                shape = DashboardCardShape,
                contentPadding = PaddingValues(
                    start = ExpeysiSpacing.CardPadding,
                    top = ExpeysiSpacing.InnerGap,
                    end = ExpeysiSpacing.CardPadding,
                    bottom = ExpeysiSpacing.InnerGap,
                ),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CompactGap),
                ) {
                    RepaymentDateTimeItem(
                        icon = Icons.Outlined.DateRange,
                        text = date.format(dateFormatter),
                        enabled = !busy,
                        onClick = { showDatePicker = true },
                    )
                    RepaymentDateTimeItem(
                        icon = Icons.Outlined.Schedule,
                        text = clock.format(timeFormatter),
                        enabled = !busy,
                        onClick = { showTimePicker = true },
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                )
                val hasNote = note.isNotBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(enabled = !busy) {
                            val next = !noteOpen
                            noteOpen = next
                            if (!next) focusManager.clearFocus()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EditNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(ExpeysiSpacing.TextGap))
                    Text(
                        text = when {
                            noteOpen -> stringResource(R.string.repayment_comment_title)
                            hasNote -> note
                            else -> stringResource(R.string.repayment_add_comment)
                        },
                        style = if (noteOpen) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        color = if (!noteOpen && !hasNote) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            noteOpen -> Icon(
                                imageVector = Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(22.dp)
                                    .motionChevron(noteOpen),
                            )
                            hasNote -> Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            else -> Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                MotionExpandable(visible = noteOpen) {
                    LedgerNoteField(
                        value = note,
                        onValueChange = { value ->
                            if (value.codePointCount(0, value.length) <= 500) note = value
                            clearErrors()
                        },
                        suggestions = emptyList(),
                        showSuggestions = false,
                        onSuggestionClick = {},
                        onDismissSuggestions = {},
                        bringIntoViewRequester = noteBringIntoView,
                        focusRequester = noteFocus,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = ExpeysiSpacing.InnerGap),
                    )
                }
            }
        }
    }
}

/** Строка «подпись — сумма» компактной карточки единственного долга. */
@Composable
private fun RepaymentSummaryAmountRow(
    label: String,
    amountText: String,
    amountColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(end = ExpeysiSpacing.InnerGap),
        )
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = amountColor,
            maxFontSize = 16.sp,
            minFontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            maxWidth = 160.dp,
            lineHeightRatio = 1.25f,
        )
    }
}

/** Содержимое блока переплаты: заголовок, выбор назначения и категория. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepaymentOverpayContent(
    overpay: Long,
    accountCurrency: String,
    locale: Locale,
    busy: Boolean,
    surplusMode: Boolean,
    surplusDirection: Direction,
    selectedCategoryName: String?,
    onSelectCounter: () -> Unit,
    onSelectSurplus: () -> Unit,
    onCategoryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
    ) {
        Text(
            text = stringResource(
                R.string.repayment_overpayment,
                MoneyText.money(maxOf(overpay, 0L), accountCurrency, locale),
            ),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CompactGap),
        ) {
            FinancialFilterChip(
                label = stringResource(R.string.repayment_overpayment_counter),
                selected = !surplusMode,
                onClick = onSelectCounter,
                enabled = !busy,
                leadingIcon = if (!surplusMode) Icons.Filled.Check else null,
                labelMaxWidth = 240.dp,
                animateSelection = true,
            )
            FinancialFilterChip(
                label = stringResource(
                    if (surplusDirection == Direction.INCOME) {
                        R.string.repayment_overpayment_income
                    } else {
                        R.string.repayment_overpayment_expense
                    },
                ),
                selected = surplusMode,
                onClick = onSelectSurplus,
                enabled = !busy,
                leadingIcon = if (surplusMode) Icons.Filled.Check else null,
                labelMaxWidth = 240.dp,
                animateSelection = true,
            )
        }
        if (surplusMode) {
            SelectorRow(
                label = stringResource(R.string.add_category),
                value = selectedCategoryName,
                showCaptionWhenSelected = true,
                compact = true,
                onClick = onCategoryClick,
            )
        }
    }
}

/** Прогресс погашения без стоп-точки: плавно меняет заполнение нейтральным акцентом. */
@Composable
private fun RepaymentProgressIndicator(
    targetProgress: Float,
    modifier: Modifier = Modifier,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress.coerceIn(0f, 1f),
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.AMOUNT_MS),
        label = "repaymentProgress",
    )
    LinearProgressIndicator(
        progress = { animatedProgress },
        modifier = modifier.height(4.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

/** Кликабельный элемент даты или времени: иконка и локализованное значение. */
@Composable
private fun RepaymentDateTimeItem(
    icon: ImageVector,
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(ExpeysiSpacing.TextGap))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
