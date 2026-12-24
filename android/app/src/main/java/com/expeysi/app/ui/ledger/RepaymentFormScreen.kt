package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerError
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.core.ledger.Quote
import java.time.LocalDate
import java.util.UUID

private const val OVERPAY_COUNTER = "COUNTER"
private const val OVERPAY_SURPLUS = "SURPLUS"

@OptIn(ExperimentalMaterial3Api::class)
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
) {
    val side = debt.currentSide ?: DebtSide.RECEIVABLE
    val locale = LocalConfiguration.current.locales[0]
    val activeAccounts = remember(accounts) { accounts.filterNot { it.archived } }
    val eligibleBase = remember(debts, debt.partyId, side, debt.currency) {
        debts.filter {
            !it.closed && it.partyId == debt.partyId && it.currentSide == side && it.currency == debt.currency
        }.sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    }
    val defaultAccountId = activeAccounts.firstOrNull { it.currency == debt.currency }?.id?.toString()
        ?: activeAccounts.firstOrNull()?.id?.toString().orEmpty()
    var accountId by rememberSaveable { mutableStateOf(defaultAccountId) }
    val selectedAccount = accounts.firstOrNull { it.id.toString() == accountId }
    val sameCurrency = selectedAccount?.currency == debt.currency
    val eligibleDebts = if (sameCurrency) eligibleBase else listOf(debt)
    val initialSelected = if (sameCurrency) eligibleBase.map { it.id.toString() } else listOf(debt.id.toString())
    var selectedIds by remember(accountId) { mutableStateOf(initialSelected.toSet()) }
    var paymentText by rememberSaveable { mutableStateOf("") }
    var creditText by remember(accountId) {
        mutableStateOf(if (selectedAccount?.currency == debt.currency) "" else formatExactMoney(kotlin.math.abs(debt.balanceMinor)))
    }
    var shareTexts by remember(accountId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var surplusMode by remember(accountId) { mutableStateOf(false) }
    var surplusCategoryId by remember(accountId) {
        val direction = if (debt.balanceMinor > 0L) Direction.INCOME else Direction.EXPENSE
        val first = categories.firstOrNull { !it.archived && !it.isSystem && it.direction == direction }
        mutableStateOf(first?.id?.toString().orEmpty())
    }
    var scaleInverted by remember(accountId) { mutableStateOf(false) }
    var dateEpochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var note by rememberSaveable { mutableStateOf("") }
    var showAccountPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<Int?>(null) }
    val errorText = error?.asString()
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(null)) }
    val accountCurrency = selectedAccount?.currency.orEmpty()
    val selectedDebts = eligibleDebts.filter { it.id.toString() in selectedIds }
    val sortedSelected = selectedDebts.sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
    val paymentMinor = (parseOperationMoney(paymentText, accountCurrency) as? OperationParseResult.Value)?.minor
    val creditMinor = if (sameCurrency) paymentMinor else (parseOperationMoney(creditText, debt.currency) as? OperationParseResult.Value)?.minor
    val accountMoneyInto = side == DebtSide.RECEIVABLE
    val repaymentAccountAfterMinor = selectedAccount?.let { account ->
        val moved = paymentMinor?.takeIf { it > 0L }
        when {
            moved == null -> account.balanceMinor
            accountMoneyInto -> account.balanceMinor + moved
            else -> account.balanceMinor - moved
        }
    }
    val repaymentAccountSubtitle = selectedAccount?.let { account ->
        val before = MoneyText.money(account.balanceMinor, account.currency, locale)
        val after = repaymentAccountAfterMinor ?: account.balanceMinor
        if (paymentMinor == null || paymentMinor <= 0L) {
            before
        } else {
            stringResource(
                R.string.debt_account_balance_before_after,
                before,
                MoneyText.money(after, account.currency, locale),
            )
        }
    }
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
        refreshAllocation()
        clearErrors()
    }

    fun setSurplus(value: Boolean) {
        surplusMode = value
        refreshAllocation()
        clearErrors()
    }

    fun selectAccount(key: String) {
        accountId = key
        paymentText = ""
        shareTexts = emptyMap()
        creditText = if (activeAccounts.firstOrNull { it.id.toString() == key }?.currency != debt.currency) {
            formatExactMoney(kotlin.math.abs(debt.balanceMinor))
        } else {
            ""
        }
        surplusMode = false
        clearErrors()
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

    if (showAccountPicker) {
        val choices = ArrayList<LedgerChoice>()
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
            title = stringResource(R.string.operation_pick_account),
            choices = choices,
            selectedKey = accountId,
            onSelect = {
                showAccountPicker = false
                selectAccount(it)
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
            SaveButton(
                enabled = !busy && activeAccounts.isNotEmpty(),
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (activeAccounts.isEmpty()) {
                Text(
                    text = stringResource(R.string.operation_need_account),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Text(
                text = stringResource(R.string.common_day_header_total, stringResource(R.string.repayment_party_label), party?.name ?: stringResource(R.string.common_select)),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.common_day_header_total, stringResource(R.string.repayment_direction_label), debtSideLabel(side)),
                style = MaterialTheme.typography.titleMedium,
                color = if (side == DebtSide.PAYABLE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            SelectorRow(
                label = stringResource(R.string.common_account),
                value = selectedAccount?.let { account ->
                    stringResource(
                        if (accountMoneyInto) {
                            R.string.debt_money_to_account
                        } else {
                            R.string.debt_money_from_account
                        },
                        account.name,
                    )
                } ?: stringResource(R.string.common_select),
                subtitle = repaymentAccountSubtitle,
                subtitleNegative = (repaymentAccountAfterMinor ?: 0L) < 0L,
                icon = selectedAccount?.let { account ->
                    { CategoryIcon(account.iconKey, account.colorKey) }
                },
                onClick = { showAccountPicker = true },
            )
            OutlinedTextField(
                value = paymentText,
                onValueChange = {
                    paymentText = it
                    refreshAllocation()
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.add_amount_label, accountCurrency)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )
            if (!sameCurrency && selectedAccount != null) {
                Text(
                    text = stringResource(R.string.repayment_other_currency_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = creditText,
                    onValueChange = {
                        creditText = it
                        clearErrors()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.repayment_credit_label, debt.currency)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                )
                Text(
                    text = stringResource(
                        R.string.common_day_header_total,
                        stringResource(R.string.debt_card_title),
                        debt.title.ifBlank { party?.name ?: debt.currency },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val after = creditMinor?.let { debt.balanceMinor - (if (debt.balanceMinor > 0L) it else -it) }
                if (after != null) {
                    Text(
                        text = stringResource(
                            R.string.repayment_after,
                            stringResource(R.string.accounts_balance_row, formatMoney(after, debt.currency), debt.currency),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (sameCurrencyRate != null && selectedAccount != null) {
                    Text(
                        text = stringResource(
                            R.string.repayment_rate_caption,
                            if (!scaleInverted) accountCurrency else debt.currency,
                            formatRate(sameCurrencyRate),
                            if (!scaleInverted) debt.currency else accountCurrency,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = { scaleInverted = !scaleInverted }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.add_transfer_rate_direction_cd))
                    }
                }
            }
            if (sameCurrency) {
                Text(
                    text = stringResource(R.string.repayment_debts_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                for (item in eligibleDebts) {
                    val key = item.id.toString()
                    val checked = key in selectedIds
                    val share = shareValues[key] ?: 0L
                    val after = item.balanceMinor - (if (item.balanceMinor > 0L) share else -share)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { toggleDebt(key, it) },
                                enabled = !busy,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title.ifBlank { stringResource(R.string.debt_card_title) },
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    text = stringResource(R.string.accounts_balance_row, formatMoney(item.balanceMinor, item.currency), item.currency),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (checked) {
                            if (surplusMode) {
                                Text(
                                    text = stringResource(
                                        R.string.accounts_balance_row,
                                        formatMoney(kotlin.math.abs(item.balanceMinor), item.currency),
                                        item.currency,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(start = 48.dp),
                                )
                            } else {
                                OutlinedTextField(
                                    value = shareTexts[key].orEmpty(),
                                    onValueChange = { value ->
                                        shareTexts = shareTexts + (key to value)
                                        clearErrors()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 48.dp),
                                    label = { Text(stringResource(R.string.add_transfer_send)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.repayment_after,
                                    stringResource(R.string.accounts_balance_row, formatMoney(after, item.currency), item.currency),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 48.dp),
                            )
                        }
                    }
                }
                if (paymentMinor != null && (overpay > 0L || surplusMode)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(
                                R.string.repayment_overpayment,
                                stringResource(R.string.accounts_balance_row, formatMoney(maxOf(overpay, 0L), accountCurrency), accountCurrency),
                            ),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = !surplusMode,
                                onClick = { setSurplus(false) },
                                enabled = !busy,
                                label = { Text(stringResource(R.string.repayment_overpayment_counter), maxLines = 1) },
                            )
                            FilterChip(
                                selected = surplusMode,
                                onClick = { setSurplus(true) },
                                enabled = !busy,
                                label = {
                                    Text(
                                        stringResource(
                                            if (surplusDirection == Direction.INCOME) R.string.repayment_overpayment_income else R.string.repayment_overpayment_expense,
                                        ),
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                        if (surplusMode) {
                            FieldButton(
                                label = stringResource(R.string.add_category),
                                value = selectedSurplusCategory?.name ?: stringResource(R.string.common_select),
                                onClick = { showCategoryPicker = true },
                            )
                        }
                    }
                }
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
