package com.expeysi.app.ui.ledger

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.balances.PickerSection
import com.expeysi.app.ui.balances.SectionKind
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog

private enum class AccountPicker { ICON, COLOR, CALCULATOR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountCreationFields(
    name: String,
    nameError: Boolean,
    onName: (String) -> Unit,
    currency: String,
    onCurrency: () -> Unit,
    opening: String,
    openingMinor: Long?,
    openingError: Boolean,
    onOpening: (String) -> Unit,
    icon: String,
    color: String,
    onIcon: (String) -> Unit,
    onColor: (String) -> Unit,
) {
    var picker by remember { mutableStateOf<AccountPicker?>(null) }
    val focus = LocalFocusManager.current
    fun open(target: AccountPicker) {
        focus.clearFocus()
        picker = target
    }
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val accent by animateColorAsState(CategoryPalette.color(color))
    val symbol = CurrencyLabels.symbolOrCode(currency)
    val shape = RoundedCornerShape(20.dp)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(scheme.surfaceContainer).background(accent.copy(alpha = 0.08f)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val iconLabel = stringResource(R.string.common_icon)
            CategoryIcon(
                iconKey = icon,
                colorKey = color,
                size = 56.dp,
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { open(AccountPicker.ICON) }
                    .semantics { contentDescription = iconLabel },
            )
            Column(Modifier.weight(1f)) {
                Text(
                    name.trim().ifEmpty { stringResource(R.string.account_title_new) },
                    style = typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (openingMinor != null) {
                    Text(MoneyText.money(openingMinor, currency), style = typography.headlineSmall)
                } else if (currency.isNotBlank()) {
                    Text(currency, style = typography.titleMedium, color = scheme.onSurfaceVariant)
                }
            }
        }
        TextField(
            value = name,
            onValueChange = onName,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.common_name)) },
            placeholder = { Text(stringResource(R.string.account_name_example)) },
            isError = nameError,
            supportingText = if (nameError) ({ Text(stringResource(R.string.common_name_error)) }) else null,
            shape = RoundedCornerShape(16.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = scheme.surfaceContainer,
                unfocusedContainerColor = scheme.surfaceContainer,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainer)) {
            Row(
                Modifier.fillMaxWidth().clickable {
                    focus.clearFocus()
                    onCurrency()
                }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.book_currency_title), style = typography.titleSmall)
                    Text(
                        stringResource(R.string.account_currency_fixed_hint),
                        style = typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    when {
                        currency.isBlank() -> stringResource(R.string.common_select)
                        currency == symbol -> currency
                        else -> stringResource(R.string.account_currency_label, currency, symbol)
                    },
                    style = typography.titleMedium,
                )
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.outlineVariant)
            LedgerMoneyTextField(
                value = opening,
                onValueChange = onOpening,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                label = { Text(stringResource(R.string.account_opening_balance)) },
                textStyle = typography.titleLarge.copy(textAlign = TextAlign.End),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                ),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (opening.isBlank()) {
                            Text(
                                0.toString(),
                                Modifier.padding(end = 4.dp),
                                style = typography.titleMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Text(symbol, style = typography.titleMedium)
                        IconButton(onClick = { open(AccountPicker.CALCULATOR) }) {
                            Icon(Icons.Filled.Calculate, stringResource(R.string.calc_title))
                        }
                    }
                },
                isError = openingError,
                supportingText = if (openingError) ({ Text(stringResource(R.string.account_opening_error)) }) else null,
            )
        }
        Column(Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainer).padding(horizontal = 12.dp)) {
            PickerHeader(R.string.common_icon) { open(AccountPicker.ICON) }
            AccountChoices(IconCatalog.availableKeys.take(6), icon, color, false, quick = true, onSelect = onIcon)
            PickerHeader(R.string.common_color) { open(AccountPicker.COLOR) }
            AccountChoices(listOf("orange", "red", "purple", "blue", "teal", "green"), color, color, true, quick = true, onSelect = onColor)
            Spacer(Modifier.height(10.dp))
        }
    }
    when (picker) {
        AccountPicker.CALCULATOR -> LedgerCalculatorDialog(
            initialValue = opening,
            onDismiss = { picker = null },
            onApply = {
                onOpening(formatMoneyInput(it))
                picker = null
            },
        )
        AccountPicker.ICON, AccountPicker.COLOR -> {
            val colors = picker == AccountPicker.COLOR
            ModalBottomSheet(
                onDismissRequest = { picker = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(if (colors) R.string.common_color else R.string.common_icon), style = typography.titleLarge)
                    if (colors) {
                        AccountChoices(CategoryPalette.availableKeys, color, color, true) {
                            onColor(it)
                            picker = null
                        }
                    } else {
                        IconCatalog.availableKeys.groupBy(::iconGroup).forEach { (group, keys) ->
                            Text(stringResource(group), style = typography.titleSmall, color = scheme.onSurfaceVariant)
                            AccountChoices(keys, icon, color, false) {
                                onIcon(it)
                                picker = null
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        null -> Unit
    }
}

@Composable
private fun PickerHeader(title: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.history_filter_all), color = MaterialTheme.colorScheme.primary)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
    }
}

private fun iconGroup(key: String): Int = when (key) {
    "wallet", "payments", "credit_card", "savings", "account_balance", "trending_up",
    "attach_money", "receipt", "swap_horiz",
    -> R.string.account_icons_finance
    "directions_bus", "directions_car", "local_taxi", "flight" -> R.string.book_seed_transport
    "home", "bolt", "wifi", "subscriptions", "cleaning_services", "handyman" -> R.string.account_icons_household
    "restaurant", "fastfood", "local_cafe", "shopping_bag", "shopping_cart", "checkroom" -> R.string.account_icons_shopping
    else -> R.string.account_icons_other
}

@Composable
private fun AccountChoices(
    keys: List<String>,
    selected: String,
    color: String,
    colors: Boolean,
    quick: Boolean = false,
    onSelect: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / 48.dp).toInt().coerceIn(1, 6)
        val visible = if (quick) {
            val first = keys.take(columns)
            if (selected in first) first else first.dropLast(1) + selected
        } else {
            keys
        }
        Column {
            visible.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { key ->
                        val active = key == selected
                        val tint = CategoryPalette.color(if (colors) key else color)
                        val label = stringResource(choiceLabels[key] ?: R.string.account_icons_other)
                        Box(
                            Modifier.weight(1f).height(48.dp).clip(CircleShape)
                                .selectable(active, role = Role.RadioButton) { onSelect(key) }
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (colors) {
                                Box(
                                    Modifier.size(42.dp)
                                        .then(if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                        .padding(5.dp).background(tint, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (active) {
                                        Icon(Icons.Filled.Check, null, Modifier.size(20.dp), tint = if (tint.luminance() > 0.18f) Color.Black else Color.White)
                                    }
                                }
                            } else {
                                Box(
                                    Modifier.size(42.dp).background(if (active) tint.copy(alpha = 0.22f) else Color.Transparent, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        IconCatalog.icon(key),
                                        null,
                                        tint = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountCurrencySheet(
    selected: String,
    sections: List<PickerSection>,
    query: String,
    onQuery: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.book_currency_title), style = MaterialTheme.typography.titleLarge)
            FinancialSearchField(query, onQuery, stringResource(R.string.account_currency_search))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                if (sections.all { it.items.isEmpty() }) {
                    item { AppEmptyState(R.drawable.empty_search, stringResource(R.string.currency_picker_no_results), compact = true) }
                }
                sections.forEach { section ->
                    if (section.kind != SectionKind.SEARCH) {
                        item {
                            Text(
                                stringResource(sectionTitle(section.kind)),
                                Modifier.padding(8.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(section.items, key = { "${section.kind}-${it.code}" }) { item ->
                        val active = item.code == selected
                        val scheme = MaterialTheme.colorScheme
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (active) scheme.secondaryContainer else Color.Transparent)
                                .selectable(active, role = Role.RadioButton) { onSelect(item.code) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(40.dp).background(scheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
                                Text(CurrencyLabels.symbolOrCode(item.code), style = MaterialTheme.typography.labelLarge)
                            }
                            Text(CurrencyLabels.title(item.code), Modifier.weight(1f))
                            Text(item.code, style = MaterialTheme.typography.labelLarge)
                            if (active) Icon(Icons.Filled.Check, null) else Spacer(Modifier.width(24.dp))
                        }
                    }
                }
            }
        }
    }
}

private val choiceLabels = mapOf(
    "wallet" to R.string.account_choice_wallet,
    "payments" to R.string.book_account_cash,
    "credit_card" to R.string.account_choice_credit_card,
    "savings" to R.string.account_choice_savings,
    "account_balance" to R.string.account_choice_account_balance,
    "trending_up" to R.string.account_choice_trending_up,
    "attach_money" to R.string.account_choice_attach_money,
    "receipt" to R.string.account_choice_receipt,
    "swap_horiz" to R.string.add_mode_transfer,
    "directions_bus" to R.string.account_choice_directions_bus,
    "directions_car" to R.string.account_choice_directions_car,
    "local_taxi" to R.string.account_choice_local_taxi,
    "flight" to R.string.account_choice_flight,
    "home" to R.string.account_choice_home,
    "bolt" to R.string.account_choice_bolt,
    "wifi" to R.string.account_choice_wifi,
    "subscriptions" to R.string.account_choice_subscriptions,
    "cleaning_services" to R.string.account_choice_cleaning_services,
    "restaurant" to R.string.account_choice_restaurant,
    "fastfood" to R.string.account_choice_fastfood,
    "local_cafe" to R.string.account_choice_local_cafe,
    "shopping_bag" to R.string.account_choice_shopping_bag,
    "shopping_cart" to R.string.account_choice_shopping_cart,
    "checkroom" to R.string.account_choice_checkroom,
    "content_cut" to R.string.account_choice_content_cut,
    "medical_services" to R.string.account_choice_medical_services,
    "medication" to R.string.account_choice_medication,
    "fitness_center" to R.string.account_choice_fitness_center,
    "sports_esports" to R.string.account_choice_sports_esports,
    "movie" to R.string.account_choice_movie,
    "celebration" to R.string.account_choice_celebration,
    "card_giftcard" to R.string.account_choice_card_giftcard,
    "volunteer_activism" to R.string.account_choice_volunteer_activism,
    "work" to R.string.account_choice_work,
    "school" to R.string.account_choice_school,
    "child_care" to R.string.account_choice_child_care,
    "pets" to R.string.account_choice_pets,
    "face" to R.string.account_choice_face,
    "smartphone" to R.string.account_choice_smartphone,
    "handyman" to R.string.account_choice_handyman,
    "star" to R.string.account_choice_star,
    "category" to R.string.account_choice_category,
    "more_horiz" to R.string.account_choice_more_horiz,
    "orange" to R.string.account_choice_orange,
    "deep_orange" to R.string.account_choice_deep_orange,
    "red" to R.string.account_choice_red,
    "wine" to R.string.account_choice_wine,
    "pink" to R.string.account_choice_pink,
    "berry" to R.string.account_choice_berry,
    "pink_light" to R.string.account_choice_pink_light,
    "purple" to R.string.account_choice_purple,
    "deep_purple" to R.string.account_choice_deep_purple,
    "lavender" to R.string.account_choice_lavender,
    "indigo" to R.string.account_choice_indigo,
    "navy" to R.string.account_choice_navy,
    "blue" to R.string.account_choice_blue,
    "ocean" to R.string.account_choice_ocean,
    "cyan" to R.string.account_choice_cyan,
    "teal" to R.string.account_choice_teal,
    "mint" to R.string.account_choice_mint,
    "green" to R.string.account_choice_green,
    "light_green" to R.string.account_choice_light_green,
    "lime" to R.string.account_choice_lime,
    "brown" to R.string.account_choice_brown,
    "amber" to R.string.account_choice_amber,
    "graphite" to R.string.account_choice_graphite,
    "default" to R.string.account_choice_default,
)
