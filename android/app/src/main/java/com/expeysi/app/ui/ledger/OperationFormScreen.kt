package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.OperationSummary
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.LedgerError
import com.expeysi.core.ledger.LedgerMoney
import java.time.LocalDate
import java.util.UUID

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperationFormScreen(
    accounts: List<AccountSummary>,
    categories: List<CategorySummary>,
    event: OperationSummary?,
    initialType: EventType,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onSave: (accountId: UUID, amount: LedgerMoney, parts: List<AllocationPart>, date: java.time.LocalDateTime, note: String) -> Unit,
) {
    val editing = event != null
    val type = event?.type ?: initialType
    val income = type == EventType.INCOME
    val direction = if (income) Direction.INCOME else Direction.EXPENSE
    val activeAccounts = remember(accounts) { accounts.filterNot { it.archived } }
    val selectableCategories = remember(categories, direction) {
        categories.filter { !it.archived && !it.isSystem && it.direction == direction }
    }
    val initialDebit = event?.accountMovements?.firstOrNull()
    val initialAccountId = initialDebit?.accountId?.toString()
        ?: activeAccounts.firstOrNull()?.id?.toString().orEmpty()
    var accountId by rememberSaveable(event?.id) { mutableStateOf(initialAccountId) }
    var amountText by rememberSaveable(event?.id) {
        mutableStateOf(initialDebit?.amountMinor?.let { formatExactMoney(kotlin.math.abs(it)) }.orEmpty())
    }
    var note by rememberSaveable(event?.id) { mutableStateOf(event?.note.orEmpty()) }
    var dateEpochDay by rememberSaveable(event?.id) {
        mutableLongStateOf((event?.date?.let { millisToLocalDate(it).toEpochDay() } ?: LocalDate.now().toEpochDay()))
    }
    var singleCategoryId by rememberSaveable(event?.id) {
        mutableStateOf(
            event?.categoryAllocations?.firstOrNull()?.categoryId?.toString()
                ?: selectableCategories.firstOrNull()?.id?.toString().orEmpty(),
        )
    }
    var splitMode by rememberSaveable(event?.id) { mutableStateOf((event?.categoryAllocations?.size ?: 0) > 1) }
    val initialParts = remember(event?.id) {
        val existing = event?.categoryAllocations.orEmpty()
        if (existing.size > 1) {
            existing.map { ExpensePart(it.categoryId.toString(), formatExactMoney(it.amountMinor)) }
        } else {
            listOf(
                ExpensePart(
                    singleCategoryId,
                    if (existing.size == 1) formatExactMoney(existing.single().amountMinor) else "",
                ),
            )
        }
    }
    val parts = rememberSaveable(event?.id, saver = ExpensePartsSaver) {
        mutableStateListOf<ExpensePart>().apply { addAll(initialParts) }
    }
    val selectedAccount = accounts.firstOrNull { it.id.toString() == accountId }
    val selectableAccounts = activeAccounts
    var showAccountPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var categoryPickerTarget by remember { mutableStateOf<Int?>(null) }
    var localError by remember { mutableStateOf<Int?>(null) }
    val errorText = error?.asString()
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(event?.date)) }

    val accountChoices = ArrayList<LedgerChoice>()
    for (account in selectableAccounts) {
        accountChoices.add(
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
    val categoryChoices = ArrayList<LedgerChoice>()
    for (category in selectableCategories) {
        categoryChoices.add(
            LedgerChoice(
                key = category.id.toString(),
                title = category.name,
                iconKey = category.iconKey,
                colorKey = category.colorKey,
            ),
        )
    }

    fun clearErrors() {
        localError = null
        if (error != null) onClearError()
    }

    fun clearPartsForCurrency() {
        amountText = ""
        parts.clear()
        parts.add(ExpensePart(singleCategoryId, ""))
    }

    fun updateAccount(key: String) {
        val previousCurrency = selectedAccount?.currency
        accountId = key
        val nextCurrency = activeAccounts.firstOrNull { it.id.toString() == key }?.currency
        if (previousCurrency != null && previousCurrency != nextCurrency) clearPartsForCurrency()
        clearErrors()
    }

    fun updateSingleCategory(key: String) {
        singleCategoryId = key
        if (parts.isNotEmpty()) parts[0] = parts[0].copy(categoryId = key)
        clearErrors()
    }

    fun toggleSplit(checked: Boolean) {
        if (checked) {
            if (parts.isEmpty()) {
                parts.add(ExpensePart(singleCategoryId, amountText))
            } else {
                val first = parts[0]
                parts[0] = first.copy(
                    categoryId = singleCategoryId.ifBlank { first.categoryId },
                    amountText = first.amountText.ifBlank { amountText },
                )
            }
        } else {
            singleCategoryId = parts.firstOrNull()?.categoryId ?: singleCategoryId
        }
        splitMode = checked
        clearErrors()
    }

    fun parseAmount(text: String, currency: String): Long? = when (val result = parseOperationMoney(text, currency)) {
        is OperationParseResult.Empty -> {
            localError = R.string.operation_error_amount
            null
        }
        is OperationParseResult.Invalid -> {
            localError = when (result.error.error) {
                LedgerError.EXCESS_PRECISION -> R.string.operation_error_precision
                else -> R.string.operation_error_number
            }
            null
        }
        is OperationParseResult.Value -> if (result.minor <= 0L) {
            localError = R.string.operation_error_amount
            null
        } else {
            result.minor
        }
    }

    fun save() {
        localError = null
        val account = selectedAccount ?: run {
            localError = R.string.operation_error_account
            return
        }
        if (account.archived) {
            localError = R.string.operation_error_archived
            return
        }
        val amountMinor = parseAmount(amountText, account.currency) ?: return
        val effectiveCategoryId = singleCategoryId
        val partsToSave: List<AllocationPart>
        if (income || !splitMode) {
            val category = selectableCategories.firstOrNull { it.id.toString() == effectiveCategoryId } ?: run {
                localError = R.string.operation_error_category
                return
            }
            partsToSave = listOf(AllocationPart(category.id, LedgerMoney(amountMinor, account.currency)))
        } else {
            if (parts.isEmpty()) {
                localError = R.string.operation_error_category
                return
            }
            val result = ArrayList<AllocationPart>()
            var total = 0L
            for (part in parts) {
                val category = selectableCategories.firstOrNull { it.id.toString() == part.categoryId } ?: run {
                    localError = R.string.operation_error_category
                    return
                }
                val partMinor = parseAmount(part.amountText, account.currency) ?: return
                total = try {
                    Math.addExact(total, partMinor)
                } catch (_: ArithmeticException) {
                    localError = R.string.operation_error_amount
                    return
                }
                result.add(AllocationPart(category.id, LedgerMoney(partMinor, account.currency)))
            }
            if (total != amountMinor) {
                localError = R.string.operation_error_split_sum
                return
            }
            partsToSave = result
        }
        if (note.codePointCount(0, note.length) > 500) {
            localError = R.string.operation_error_comment
            return
        }
        onSave(account.id, LedgerMoney(amountMinor, account.currency), partsToSave, date.atTime(clock), note)
    }

    if (showAccountPicker) {
        LedgerChoiceDialog(
            title = stringResource(R.string.operation_pick_account),
            choices = accountChoices,
            selectedKey = accountId,
            onSelect = {
                showAccountPicker = false
                updateAccount(it)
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
    val pickerTarget = categoryPickerTarget
    if (pickerTarget != null) {
        val currentKey = if (pickerTarget < 0) singleCategoryId else parts.getOrNull(pickerTarget)?.categoryId.orEmpty()
        LedgerChoiceDialog(
            title = stringResource(R.string.operation_pick_category),
            choices = categoryChoices,
            selectedKey = currentKey,
            onSelect = { key ->
                categoryPickerTarget = null
                if (pickerTarget < 0) {
                    updateSingleCategory(key)
                } else if (pickerTarget < parts.size) {
                    parts[pickerTarget] = parts[pickerTarget].copy(categoryId = key)
                    clearErrors()
                }
            },
            onDismiss = { categoryPickerTarget = null },
        )
    }

    val titleRes = when {
        income && editing -> R.string.operation_edit_income
        income -> R.string.operation_new_income
        editing -> R.string.operation_edit_expense
        else -> R.string.operation_new_expense
    }
    val canSave = !busy && activeAccounts.isNotEmpty() && selectableCategories.isNotEmpty()
    val amountError = localError == R.string.operation_error_amount ||
        localError == R.string.operation_error_number ||
        localError == R.string.operation_error_precision
    val singleCategoryVisible = income || !splitMode
    val categoryError = localError == R.string.operation_error_category && singleCategoryVisible

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(titleRes), style = MaterialTheme.typography.titleLarge) },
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
                enabled = canSave,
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
            }
            if (selectableCategories.isEmpty()) {
                Text(
                    text = stringResource(R.string.operation_need_category),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            FieldButton(
                label = stringResource(R.string.common_account),
                value = selectedAccount?.name ?: stringResource(R.string.common_select),
                onClick = { showAccountPicker = true },
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.add_amount_label, selectedAccount?.currency.orEmpty())) },
                isError = amountError,
                supportingText = {
                    if (localError == R.string.operation_error_amount) {
                        Text(stringResource(R.string.operation_error_amount))
                    } else if (localError == R.string.operation_error_number) {
                        Text(stringResource(R.string.operation_error_number))
                    } else if (localError == R.string.operation_error_precision) {
                        Text(stringResource(R.string.operation_error_precision))
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )
            if (income || !splitMode) {
                FieldButton(
                    label = stringResource(R.string.add_category),
                    value = selectableCategories.firstOrNull { it.id.toString() == singleCategoryId }?.name
                        ?: stringResource(R.string.common_select),
                    onClick = { categoryPickerTarget = -1 },
                    isError = categoryError,
                )
                if (categoryError) {
                    Text(
                        text = stringResource(R.string.operation_error_category),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (!income) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { toggleSplit(!splitMode) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = splitMode, onCheckedChange = ::toggleSplit)
                    Text(
                        text = stringResource(R.string.operation_split_categories),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                if (splitMode) {
                    Text(
                        text = stringResource(R.string.operation_split_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    parts.forEachIndexed { index, part ->
                        val partCategory = selectableCategories.firstOrNull { it.id.toString() == part.categoryId }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { categoryPickerTarget = index },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = partCategory?.name ?: stringResource(R.string.operation_pick_category),
                                        maxLines = 1,
                                    )
                                }
                                if (parts.size > 1) {
                                    IconButton(
                                        onClick = {
                                            parts.removeAt(index)
                                            clearErrors()
                                        },
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.operation_remove_category_cd),
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = part.amountText,
                                onValueChange = { value ->
                                    if (index < parts.size) {
                                        parts[index] = parts[index].copy(amountText = value)
                                    }
                                    clearErrors()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.add_amount_label,
                                            selectedAccount?.currency.orEmpty(),
                                        ),
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next,
                                ),
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            val unused = selectableCategories.firstOrNull { category ->
                                parts.none { it.categoryId == category.id.toString() }
                            } ?: selectableCategories.firstOrNull()
                            if (unused != null) {
                                parts.add(ExpensePart(unused.id.toString(), ""))
                            }
                            clearErrors()
                        },
                    ) {
                        Text(stringResource(R.string.operation_add_category))
                    }
                }
            }
            if (localError != null && !amountError && !categoryError) {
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

@Composable
internal fun FieldButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    isError: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text(
                text = value,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
