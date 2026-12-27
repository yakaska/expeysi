package com.expeysi.app.ui.ledger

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
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.EntityPreview
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.ColorGrid
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.icons.IconGrid
import com.expeysi.core.ledger.LedgerMoney
import java.math.BigDecimal
import java.util.Currency

private const val DEFAULT_ACCOUNT_ICON = "wallet"
private const val DEFAULT_ACCOUNT_COLOR = "orange"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountFormScreen(
    account: AccountSummary?,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onCreate: (name: String, currency: String, iconKey: String, colorKey: String, openingMinor: Long) -> Unit,
    onUpdate: (name: String, iconKey: String, colorKey: String) -> Unit,
    preferredCurrency: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    val editing = account != null
    var name by rememberSaveable(account?.id) { mutableStateOf(account?.name.orEmpty()) }
    var iconKey by rememberSaveable(account?.id) {
        mutableStateOf(account?.iconKey?.ifBlank { DEFAULT_ACCOUNT_ICON } ?: DEFAULT_ACCOUNT_ICON)
    }
    var colorKey by rememberSaveable(account?.id) {
        mutableStateOf(account?.colorKey?.ifBlank { DEFAULT_ACCOUNT_COLOR } ?: DEFAULT_ACCOUNT_COLOR)
    }
    // Пустая строка — валюта ещё не выбрана (создание без предпочтительной валюты).
    var currency by rememberSaveable { mutableStateOf(account?.currency ?: preferredCurrency.orEmpty()) }
    var opening by rememberSaveable { mutableStateOf("") }
    var showNameError by remember { mutableStateOf(false) }
    var openingError by remember { mutableStateOf(false) }
    var showCurrency by remember { mutableStateOf(false) }
    // Подтверждение удаления счёта из шапки формы.
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val nameError = showNameError && name.isBlank()
    val errorText = error?.asString()

    if (showCurrency) {
        LedgerCurrencyDialog(
            selectedCode = currency,
            onSelect = {
                currency = it
                openingError = false
                showCurrency = false
            },
            onDismiss = { showCurrency = false },
        )
    }

    if (showDeleteConfirm && account != null) {
        ConfirmDialog(
            title = stringResource(R.string.account_delete_title),
            text = stringResource(R.string.account_delete_body, account.name),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                showDeleteConfirm = false
                onDelete?.invoke()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    fun clearErrors() {
        if (error != null) onClearError()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(if (editing) R.string.account_title_edit else R.string.account_title_new),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    // Удаление доступно только неиспользуемым счетам с нулевым остатком.
                    if (account != null && onDelete != null && account.canDelete) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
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
            SaveButton(
                enabled = name.isNotBlank() && (editing || currency.isNotBlank()) && !busy,
                onClick = {
                    if (name.isBlank()) {
                        showNameError = true
                    } else if (editing) {
                        onUpdate(name.trim(), iconKey, colorKey)
                    } else if (currency.isNotBlank()) {
                        val minor = if (opening.isBlank()) {
                            0L
                        } else {
                            parseOpeningBalance(opening, currency)
                        }
                        if (minor == null) {
                            openingError = true
                        } else {
                            onCreate(name.trim(), currency, iconKey, colorKey, minor)
                        }
                    }
                },
                onDisabledClick = { if (name.isBlank()) showNameError = true },
                textRes = if (editing) R.string.common_save else R.string.account_create_action,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(16.dp),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            EntityPreview(name = name) {
                CategoryIcon(iconKey = iconKey, colorKey = colorKey, size = 48.dp)
            }
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) showNameError = false
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.common_name)) },
                isError = nameError,
                supportingText = { if (nameError) Text(stringResource(R.string.common_name_error)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            if (errorText != null) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (editing) {
                OutlinedTextField(
                    value = CurrencyLabels.title(currency),
                    onValueChange = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.book_currency_title)) },
                    supportingText = { Text(stringResource(R.string.account_currency_fixed_hint)) },
                    singleLine = true,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.book_currency_title), style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        onClick = { showCurrency = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (currency.isBlank()) {
                                stringResource(R.string.common_select)
                            } else {
                                CurrencyLabels.title(currency)
                            },
                        )
                    }
                }
                LedgerMoneyTextField(
                    value = opening,
                    onValueChange = {
                        opening = it
                        openingError = false
                        clearErrors()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.account_opening_balance)) },
                    isError = openingError,
                    supportingText = {
                        Text(
                            stringResource(
                                if (openingError) R.string.account_opening_error else R.string.account_opening_hint,
                            ),
                        )
                    },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.common_icon), style = MaterialTheme.typography.titleSmall)
                IconGrid(
                    iconKeys = IconCatalog.availableKeys,
                    selectedColor = CategoryPalette.color(colorKey),
                    selectedKey = iconKey,
                    onSelect = {
                        iconKey = it
                        clearErrors()
                    },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.common_color), style = MaterialTheme.typography.titleSmall)
                ColorGrid(
                    colorKeys = CategoryPalette.availableKeys,
                    selectedKey = colorKey,
                    onSelect = {
                        colorKey = it
                        clearErrors()
                    },
                )
            }
        }
    }
}

/** Начальный остаток вводится по точности валюты; пустое поле означает ноль. */
private fun parseOpeningBalance(text: String, currency: String): Long? = runCatching {
    val money = LedgerMoney.parse(text.filterNot(Char::isWhitespace), currency)
    val digits = Currency.getInstance(currency).defaultFractionDigits
    val scale = BigDecimal.valueOf(money.amountMinor, LedgerMoney.DIGITS).stripTrailingZeros().scale().coerceAtLeast(0)
    require(scale <= digits)
    money.amountMinor
}.getOrNull()
