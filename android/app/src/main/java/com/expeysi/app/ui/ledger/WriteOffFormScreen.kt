package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.LedgerMoney
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WriteOffFormScreen(
    event: com.expeysi.app.data.ledger.DebtEventSummary? = null,
    lastCategory: UUID? = null,
    debt: DebtSummary,
    categories: List<CategorySummary>,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onSave: (amount: LedgerMoney, categoryId: UUID, date: java.time.LocalDateTime, note: String) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val balance = debt.balanceMinor
    val expense = balance > 0L
    val direction = if (expense) Direction.EXPENSE else Direction.INCOME
    val systemRole = if (expense) CategoryRole.DEBT_WRITE_OFF_EXPENSE else CategoryRole.DEBT_WRITE_OFF_INCOME
    val eligibleCategories = remember(categories, direction) {
        categories.filter { !it.archived && it.direction == direction }
    }
    var amountText by rememberSaveable(debt.id) {
        mutableStateOf(formatExactMoney(kotlin.math.abs(event?.debtMovements?.single()?.amountMinor ?: balance)))
    }
    var note by rememberSaveable(debt.id) { mutableStateOf(event?.note.orEmpty()) }
    var dateEpochDay by rememberSaveable(debt.id) { mutableLongStateOf((event?.date?.let(::millisToLocalDate) ?: LocalDate.now()).toEpochDay()) }
    var categoryId by rememberSaveable(debt.id) {
        mutableStateOf(
            eligibleCategories.firstOrNull { it.id == lastCategory }?.id?.toString()
                ?: eligibleCategories.firstOrNull { it.role == systemRole }?.id?.toString()
                ?: eligibleCategories.firstOrNull()?.id?.toString().orEmpty(),
        )
    }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<Int?>(null) }
    val errorText = error?.asString()
    val date = LocalDate.ofEpochDay(dateEpochDay)
    var clock by rememberSaveable { mutableStateOf(initialTime(event?.date)) }
    val selectedCategory = eligibleCategories.firstOrNull { it.id.toString() == categoryId }
    val amountMinor = (parseOperationMoney(amountText, debt.currency) as? OperationParseResult.Value)?.minor
    val after = if (amountMinor != null && amountMinor > 0L) {
        balance - (if (balance > 0L) amountMinor else -amountMinor)
    } else {
        null
    }

    fun clearErrors() {
        localError = null
        if (error != null) onClearError()
    }

    fun save() {
        localError = null
        val value = amountMinor
        if (value == null || value <= 0L) {
            localError = when ((parseOperationMoney(amountText, debt.currency) as? OperationParseResult.Invalid)?.error?.error) {
                com.expeysi.core.ledger.LedgerError.EXCESS_PRECISION -> R.string.operation_error_precision
                com.expeysi.core.ledger.LedgerError.INVALID_NUMBER -> R.string.operation_error_number
                else -> R.string.operation_error_amount
            }
            return
        }
        if (value > kotlin.math.abs(balance)) {
            localError = R.string.writeoff_error_too_large
            return
        }
        val category = selectedCategory ?: run {
            localError = R.string.operation_error_category
            return
        }
        if (note.codePointCount(0, note.length) > 500) {
            localError = R.string.operation_error_comment
            return
        }
        onSave(LedgerMoney(value, debt.currency), category.id, date.atTime(clock), note)
    }

    if (showCategoryPicker) {
        val choices = ArrayList<LedgerChoice>()
        for (category in eligibleCategories) {
            choices.add(
                LedgerChoice(
                    key = category.id.toString(),
                    title = category.name,
                    supporting = if (category.isSystem) stringResource(R.string.categories_system_badge) else null,
                    iconKey = category.iconKey,
                    colorKey = category.colorKey,
                ),
            )
        }
        LedgerChoiceDialog(
            title = stringResource(R.string.operation_pick_category),
            choices = choices,
            selectedKey = categoryId,
            onSelect = {
                categoryId = it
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
                title = { Text(stringResource(R.string.writeoff_title), style = MaterialTheme.typography.titleLarge) },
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
                busy = busy,
                enabled = !busy && eligibleCategories.isNotEmpty(),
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
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.writeoff_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = MoneyText.money(balance, debt.currency, locale),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.add_amount_label, CurrencyLabels.symbolOrCode(debt.currency))) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )
            if (after != null) {
                Text(
                    text = stringResource(R.string.writeoff_after, MoneyText.money(after, debt.currency, locale)),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            FieldButton(
                label = stringResource(R.string.add_category),
                value = selectedCategory?.name ?: stringResource(R.string.common_select),
                onClick = { showCategoryPicker = true },
            )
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
