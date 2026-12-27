package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.RuDates
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.motion.AnimatedFinancialAmount
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.motionAnimateItem
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.motion.rememberMotionItemsReady
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.LedgerMoney
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Знак суммы: плюс для положительной, минус даёт сам форматтер. */
private fun signedMoneyText(amountMinor: Long, currency: String, locale: Locale): String = if (amountMinor > 0L) {
    "+" + MoneyText.money(amountMinor, currency, locale)
} else {
    MoneyText.money(amountMinor, currency, locale)
}

/** Ключи раскрытых агрегатов храним строкой: Set не переживает сохранение состояния. */
private fun parseExpandedAggregates(text: String): Set<String> = if (text.isEmpty()) emptySet() else text.split('\u001F').toSet()

private fun toggleExpandedAggregate(text: String, key: String): String {
    val keys = parseExpandedAggregates(text).toMutableSet()
    if (!keys.add(key)) keys.remove(key)
    return keys.joinToString("\u001F")
}

/**
 * Экран одного контрагента: компактный профиль, баланс по каждой валюте,
 * быстрые действия, обязательства по направлениям, закрытые долги и последние
 * реальные события. Всё содержимое — один вертикальный LazyColumn.
 *
 * Суммы, доступность действий и варианты зачёта считают чистые модели
 * [buildDebtPartySummary], [debtPartyActionAvailability] и
 * [buildDebtOffsetOptions]. [onConfirmOffset] сохраняет зачёт через родителя;
 * ошибка приходит в [error] и показывается snackbar этой же панели.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CounterpartyDebtsScreen(
    party: PartySummary,
    debts: List<DebtSummary>,
    debtEvents: List<DebtEventSummary>,
    accounts: List<AccountSummary>,
    currency: String?,
    readOnly: Boolean,
    onBack: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onAddDebt: () -> Unit,
    onOffsetForParty: (UUID, UUID, UUID) -> Unit,
    initiallyClosedExpanded: Boolean = false,
    locale: Locale = Locale.getDefault(),
    busy: Boolean = false,
    onRepayDebt: (UUID) -> Unit = {},
    onArchive: () -> Unit = {},
    onOpenDebtHistory: (UUID) -> Unit = {},
    onConfirmOffset: (
        firstDebtId: UUID,
        firstAmount: LedgerMoney,
        secondDebtId: UUID,
        secondAmount: LedgerMoney,
        onSuccess: () -> Unit,
    ) -> Unit = { _, _, _, _, _ -> },
    error: UiText? = null,
    onClearError: () -> Unit = {},
    onOffsetSaved: () -> Unit = {},
) {
    val zone = remember { ZoneId.systemDefault() }
    val summary = remember(debts, party.id, currency) {
        buildDebtPartySummary(party.id, debts, preferredCurrency = currency)
    }
    val availability = remember(party, debts) { debtPartyActionAvailability(party, debts) }
    val overview = remember(debts, debtEvents, accounts, party.id, currency) {
        CounterpartyDebtsBuilder.build(
            partyId = party.id,
            debts = debts,
            events = debtEvents,
            accounts = accounts,
            currency = currency,
            zone = zone,
        )
    }
    val options = remember(debts, party, currency) {
        buildDebtOffsetOptions(
            debts = debts,
            parties = listOf(party),
            preferredCurrency = currency,
            partyId = party.id,
        )
    }
    val historyItems = remember(party.id, party.name, debtEvents, debts, zone) {
        buildDebtHistoryForParty(
            partyId = party.id,
            events = debtEvents,
            debts = debts,
            parties = listOf(party),
            limit = 5,
            zone = zone,
        )
    }
    val historyGroups = remember(historyItems, zone) { groupDebtHistoryByDate(historyItems, zone) }
    val currencyItemsReady = rememberMotionItemsReady(
        contextKey = listOf(party.id, currency, summary.balances.isEmpty()),
        ready = summary.balances.isNotEmpty(),
    )
    val historyItemsReady = rememberMotionItemsReady(
        contextKey = listOf(party.id, currency, historyGroups.isEmpty()),
        ready = historyGroups.isNotEmpty(),
    )
    val partyDebts = remember(debts, party.id) { debts.filter { it.partyId == party.id } }
    val hasDebts = partyDebts.isNotEmpty()
    // Архив, как и раньше в списке контрагентов, — только без открытых обязательств.
    val hasOpenObligations = partyDebts.any { !it.closed }
    val canEdit = !party.archived && !readOnly
    val canDelete = !party.archived && !hasDebts && !readOnly
    val canArchive = !party.archived && !hasOpenObligations && !readOnly
    val canRestore = party.archived && !readOnly
    val hasOverflow = canRestore || canArchive || canDelete

    var menuOpen by remember { mutableStateOf(false) }
    var deleteAsk by remember { mutableStateOf(false) }
    var archiveAsk by remember { mutableStateOf(false) }
    var closedExpanded by rememberSaveable(party.id, currency) { mutableStateOf(initiallyClosedExpanded) }
    var expandedAggregatesText by rememberSaveable(party.id) { mutableStateOf("") }
    var repaySheetOpen by remember { mutableStateOf(false) }
    var offsetOptionsOpen by remember { mutableStateOf(false) }
    var activeOffsetOption by remember { mutableStateOf<DebtOffsetOption?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val errorText = error?.asString()
    val offsetSavedText = stringResource(R.string.debts_offset_saved)
    LaunchedEffect(errorText) {
        if (errorText != null) {
            // Лист зачёта — отдельное окно: закрываем его, чтобы snackbar с
            // ошибкой не оказался под ним и повторная отправка не зависла.
            activeOffsetOption = null
            offsetOptionsOpen = false
            onClearError()
            snackbarScope.launch { snackbarHostState.showSnackbar(errorText) }
        }
    }

    if (deleteAsk) {
        ConfirmDialog(
            title = stringResource(R.string.party_delete_title),
            text = stringResource(R.string.party_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteAsk = false
                onDelete()
            },
            onDismiss = { deleteAsk = false },
        )
    }
    if (archiveAsk) {
        ConfirmDialog(
            title = stringResource(R.string.counterparty_archive_title),
            text = stringResource(R.string.party_archive_body),
            confirm = stringResource(R.string.common_archive),
            onConfirm = {
                archiveAsk = false
                onArchive()
            },
            onDismiss = { archiveAsk = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    if (canEdit) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.common_edit),
                            )
                        }
                    }
                    if (hasOverflow) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.references_more_cd),
                                )
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                if (canRestore) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.common_restore)) },
                                        onClick = {
                                            menuOpen = false
                                            onRestore()
                                        },
                                    )
                                }
                                if (canArchive) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.common_archive)) },
                                        onClick = {
                                            menuOpen = false
                                            archiveAsk = true
                                        },
                                    )
                                }
                                if (canDelete) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.common_delete)) },
                                        onClick = {
                                            menuOpen = false
                                            deleteAsk = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "counterparty_profile") {
                CounterpartyProfileHeader(party = party, summary = summary, locale = locale)
            }
            item(key = "counterparty_balance") {
                CounterpartyBalanceCard(balances = summary.balances, locale = locale)
            }
            item(key = "counterparty_actions") {
                QuickActionRow {
                    QuickActionItem(
                        label = stringResource(R.string.debts_add),
                        icon = Icons.Filled.Add,
                        enabled = availability.canAddDebt && !readOnly && !busy,
                        onClick = onAddDebt,
                    )
                    QuickActionItem(
                        label = stringResource(R.string.debt_repay_action),
                        icon = Icons.Filled.Payments,
                        enabled = availability.canRepay && !readOnly && !busy,
                        onClick = {
                            val openDebts = summary.openDebts
                            when {
                                openDebts.size == 1 -> onRepayDebt(openDebts.first().id)
                                openDebts.isNotEmpty() -> repaySheetOpen = true
                            }
                        },
                    )
                    QuickActionItem(
                        label = stringResource(R.string.debts_offset_apply),
                        icon = Icons.Filled.SwapHoriz,
                        enabled = availability.canOffset && !readOnly && !busy,
                        onClick = { offsetOptionsOpen = true },
                    )
                }
            }
            item(key = "counterparty_obligations_title") {
                Text(
                    text = stringResource(R.string.counterparty_obligations_title),
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp, top = ExpeysiSpacing.InnerGap),
                )
            }
            if (summary.balances.isEmpty()) {
                item(key = "counterparty_obligations_empty") {
                    Text(
                        text = stringResource(R.string.counterparty_obligations_empty),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    )
                }
            } else {
                val expandedKeys = parseExpandedAggregates(expandedAggregatesText)
                items(
                    items = summary.balances,
                    key = { balance -> "counterparty_obligations_${balance.currency}" },
                    contentType = { "counterparty_obligations_block" },
                ) { balance ->
                    CounterpartyCurrencyObligationsBlock(
                        currency = balance.currency,
                        items = overview.open.filter { it.debt.currency == balance.currency },
                        option = options.firstOrNull { it.currency == balance.currency },
                        expandedKeys = expandedKeys,
                        readOnly = readOnly,
                        busy = busy,
                        locale = locale,
                        onToggleAggregate = { key ->
                            expandedAggregatesText = toggleExpandedAggregate(expandedAggregatesText, key)
                        },
                        onOpenDebt = onOpenDebt,
                        onOpenOffset = { option -> activeOffsetOption = option },
                        modifier = motionAnimateItem(currencyItemsReady),
                    )
                }
            }
            if (overview.closed.isNotEmpty()) {
                item(key = "counterparty_closed") {
                    CounterpartyClosedSection(
                        items = overview.closed,
                        expanded = closedExpanded,
                        readOnly = readOnly,
                        locale = locale,
                        onToggle = { closedExpanded = !closedExpanded },
                        onOpenDebt = onOpenDebt,
                    )
                }
            }
            item(key = "counterparty_history_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, top = ExpeysiSpacing.InnerGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.counterparty_history_title),
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onOpenDebtHistory(party.id) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.counterparty_history_all),
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (historyGroups.isEmpty()) {
                item(key = "counterparty_history_empty") {
                    Text(
                        text = stringResource(R.string.debt_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                    )
                }
            } else {
                itemsIndexed(
                    items = historyGroups,
                    key = { _, group -> "counterparty_history_day_${group.date.toEpochDay()}" },
                    contentType = { _, _ -> "counterparty_history_day" },
                ) { _, group ->
                    DebtHistoryDateGroupCard(
                        date = group.date,
                        items = group.items,
                        locale = locale,
                        modifier = motionAnimateItem(historyItemsReady),
                    )
                }
            }
        }
    }

    if (repaySheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { repaySheetOpen = false },
            sheetState = sheetState,
        ) {
            CounterpartyRepaySheetContent(
                debts = summary.openDebts,
                locale = locale,
                onSelect = { debtId ->
                    repaySheetOpen = false
                    onRepayDebt(debtId)
                },
            )
        }
    }
    if (offsetOptionsOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { offsetOptionsOpen = false },
            sheetState = sheetState,
        ) {
            DebtOffsetOptionsSheetContent(
                options = options,
                onSelect = { option ->
                    offsetOptionsOpen = false
                    activeOffsetOption = option
                },
                onOpenGeneralOffset = {
                    offsetOptionsOpen = false
                    val receivable = summary.openDebts
                        .filter { it.currentSide == DebtSide.RECEIVABLE }
                        .let { rows -> if (rows.isEmpty()) null else oldestDebt(rows) }
                    val payable = summary.openDebts
                        .filter { it.currentSide == DebtSide.PAYABLE }
                        .let { rows -> if (rows.isEmpty()) null else oldestDebt(rows) }
                    if (receivable != null && payable != null) {
                        onOffsetForParty(party.id, receivable.id, payable.id)
                    }
                },
            )
        }
    }
    activeOffsetOption?.let { option ->
        DebtOffsetSheet(
            option = option,
            busy = busy,
            onConfirmOffset = { firstDebtId, firstAmount, secondDebtId, secondAmount, onSuccess ->
                onConfirmOffset(firstDebtId, firstAmount, secondDebtId, secondAmount) {
                    onSuccess()
                    onOffsetSaved()
                    snackbarScope.launch { snackbarHostState.showSnackbar(offsetSavedText) }
                }
            },
            onDismiss = { activeOffsetOption = null },
        )
    }
}

/** Компактная шапка-профиль: аватар 68dp, имя, строка валют и статуса, заметка. */
@Composable
private fun CounterpartyProfileHeader(
    party: PartySummary,
    summary: DebtPartySummary,
    locale: Locale,
) {
    val statusText = when {
        party.archived -> stringResource(R.string.counterparties_archived_badge)
        summary.hasActiveDebts -> stringResource(R.string.debts_active_title)
        else -> stringResource(R.string.counterparties_status_none)
    }
    val secondary = if (summary.balances.isNotEmpty()) {
        val currencies = summary.balances.size
        stringResource(
            R.string.common_day_header_total,
            pluralStringResource(R.plurals.debts_currency_count, currencies, currencies),
            statusText,
        )
    } else {
        statusText
    }
    val name = party.name.trim().ifEmpty { stringResource(R.string.party_unavailable_title) }
    val note = party.note.trim()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CounterpartyAvatar(name = party.name, type = party.type, seed = party.id, size = 68.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            text = name,
            fontSize = 22.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = secondary,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        if (note.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = note,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

/** Баланс по контрагенту: каждая валюта отдельно, взаимные стороны не сворачиваются. */
@Composable
private fun CounterpartyBalanceCard(
    balances: List<DebtCurrencyBalance>,
    locale: Locale,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(ExpeysiSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.counterparty_balance_title),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (balances.isEmpty()) {
            Text(
                text = stringResource(R.string.debts_summary_no_debts),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            balances.forEachIndexed { index, balance ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                }
                CounterpartyBalanceRow(balance = balance, locale = locale)
            }
        }
    }
}

@Composable
private fun CounterpartyBalanceRow(
    balance: DebtCurrencyBalance,
    locale: Locale,
) {
    val financeColors = LocalFinanceColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CompactGap),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = balance.currency,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            AnimatedFinancialAmount(
                text = signedMoneyText(balance.netMinor, balance.currency, locale),
                modifier = Modifier.weight(0.9f),
            ) { value ->
                FinanceAutoSizeMoneyText(
                    text = value,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 18.sp,
                    minFontSize = 10.sp,
                    textAlign = TextAlign.End,
                    lineHeightRatio = 22f / 18f,
                )
            }
        }
        if (balance.hasReceivable && balance.hasPayable) {
            CounterpartyDirectionAmount(
                label = stringResource(R.string.debt_direction_receivable),
                amountText = MoneyText.money(balance.receivableMinor, balance.currency, locale),
                icon = Icons.Filled.SouthWest,
                accent = financeColors.income.copy(alpha = 0.82f),
            )
            CounterpartyDirectionAmount(
                label = stringResource(R.string.debt_direction_payable),
                amountText = MoneyText.money(balance.payableMinor, balance.currency, locale),
                icon = Icons.Filled.NorthEast,
                accent = financeColors.expense.copy(alpha = 0.82f),
            )
        }
    }
}

/** Строка разбивки взаимного баланса: подпись слева, сумма по общей правой линии. */
@Composable
private fun CounterpartyDirectionAmount(
    label: String,
    amountText: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        AnimatedFinancialAmount(text = amountText, modifier = Modifier.weight(0.8f)) { value ->
            FinanceAutoSizeMoneyText(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 16.sp,
                minFontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                lineHeightRatio = 22f / 16f,
            )
        }
    }
}

/**
 * Обязательства одной валюты: агрегированные строки по направлениям,
 * раскрывающиеся в конкретные долги, и компактный взаимозачёт, если обе
 * стороны открыты в этой валюте.
 */
@Composable
private fun CounterpartyCurrencyObligationsBlock(
    currency: String,
    items: List<CounterpartyDebtItem>,
    option: DebtOffsetOption?,
    expandedKeys: Set<String>,
    readOnly: Boolean,
    busy: Boolean,
    locale: Locale,
    onToggleAggregate: (String) -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onOpenOffset: (DebtOffsetOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val overdue = remember(items) { debtOverdueSummary(items.map { it.debt }) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
    ) {
        Text(
            text = CurrencyLabels.title(currency, locale),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        listOf(DebtSide.RECEIVABLE, DebtSide.PAYABLE).forEach { side ->
            val sideItems = items.filter { it.side == side }
            if (sideItems.isEmpty()) return@forEach
            val key = "$currency:${side.name}"
            val expanded = key in expandedKeys
            CounterpartyAggregateRow(
                side = side,
                items = sideItems,
                expanded = expanded,
                enabled = sideItems.size > 1 || !readOnly,
                onClick = {
                    if (sideItems.size == 1) {
                        if (!readOnly) onOpenDebt(sideItems.first().debt.id)
                    } else {
                        onToggleAggregate(key)
                    }
                },
            )
            MotionExpandable(visible = expanded && sideItems.size > 1) {
                Column(Modifier.fillMaxWidth()) {
                    sideItems.forEach { item ->
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                        CounterpartyObligationRow(
                            item = item,
                            locale = locale,
                            enabled = !readOnly,
                            onClick = { onOpenDebt(item.debt.id) },
                        )
                    }
                }
            }
        }
        if (overdue.count > 0) {
            DebtOverdueIndicator(
                summary = overdue,
                locale = locale,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        if (option != null && !readOnly) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                DebtOffsetButton(
                    text = stringResource(
                        R.string.debts_offset_action_amount,
                        MoneyText.money(option.maxOffsetMinor, option.currency, locale),
                    ),
                    enabled = !busy,
                    onClick = { onOpenOffset(option) },
                )
            }
        }
    }
}

/** Агрегат одного направления: сумма, число долгов и шеврон раскрытия. */
@Composable
private fun CounterpartyAggregateRow(
    side: DebtSide,
    items: List<CounterpartyDebtItem>,
    expanded: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val financeColors = LocalFinanceColors.current
    val accent = if (side == DebtSide.RECEIVABLE) {
        financeColors.income.copy(alpha = 0.82f)
    } else {
        financeColors.expense.copy(alpha = 0.82f)
    }
    val totalMinor = items.sumOf { abs(it.debt.balanceMinor) }
    val currency = items.first().debt.currency
    val locale = Locale.getDefault()
    val countLabel = if (items.size > 1) {
        pluralStringResource(R.plurals.debts_debt_count, items.size, items.size)
    } else {
        null
    }
    val windowWidth = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }
    val stacked = windowWidth < 360.dp || LocalDensity.current.fontScale > 1.15f
    val directionText = stringResource(
        if (side == DebtSide.RECEIVABLE) {
            R.string.debt_direction_receivable
        } else {
            R.string.debt_direction_payable
        },
    )
    val arrow = if (side == DebtSide.RECEIVABLE) Icons.Filled.SouthWest else Icons.Filled.NorthEast
    val amountText = MoneyText.money(totalMinor, currency, locale)
    val chevronIcon = if (items.size == 1) Icons.Filled.ChevronRight else Icons.Filled.ExpandMore
    val chevronModifier = Modifier
        .size(18.dp)
        .then(if (items.size > 1) Modifier.motionChevron(expanded) else Modifier)
    if (stacked) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = arrow,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = directionText,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = chevronIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = chevronModifier,
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (countLabel != null) {
                    Text(
                        text = countLabel,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.width(8.dp))
                FinanceAutoSizeMoneyText(
                    text = amountText,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 16.sp,
                    minFontSize = 8.sp,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.8f),
                    lineHeightRatio = 22f / 16f,
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = arrow,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = directionText,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (countLabel != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = countLabel,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            FinanceAutoSizeMoneyText(
                text = amountText,
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 16.sp,
                minFontSize = 9.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.85f),
                lineHeightRatio = 22f / 16f,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = chevronIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = chevronModifier,
            )
        }
    }
}

/** Конкретное открытое обязательство: название, дата, бейджи, остаток. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CounterpartyObligationRow(
    item: CounterpartyDebtItem,
    locale: Locale,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val debt = item.debt
    val title = debt.title.ifBlank { stringResource(R.string.debt_card_title) }
    val currentYear = remember { LocalDate.now().year }
    val dateLabel = item.date?.let { RuDates.dayMonthYearShort(it, currentYear, locale) }
    val dueLabel = debtDueDate(debt)?.let { RuDates.dayMonthShort(it, locale) }
    val dueText = if (!debt.overdue && dueLabel != null) {
        stringResource(R.string.counterparty_debt_until, dueLabel)
    } else {
        null
    }
    val partialText = if (debt.partial) stringResource(R.string.debt_partial_badge) else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (dateLabel != null) {
                    Text(
                        text = dateLabel,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (dueText != null) {
                    Text(
                        text = dueText,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (partialText != null) {
                    CounterpartyObligationBadge(
                        text = partialText,
                        container = MaterialTheme.colorScheme.surfaceContainerHigh,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (debt.overdue) {
                    DebtOverdueIndicator(
                        summary = DebtOverdueSummary(
                            count = 1,
                            earliestDueDate = debtDueDate(debt),
                        ),
                        locale = locale,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(
            modifier = Modifier.weight(0.7f),
            horizontalAlignment = Alignment.End,
        ) {
            FinanceAutoSizeMoneyText(
                text = MoneyText.money(abs(debt.balanceMinor), debt.currency, locale),
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 16.sp,
                minFontSize = 8.sp,
                textAlign = TextAlign.End,
                lineHeightRatio = 22f / 16f,
            )
            if (item.showOriginal && item.originalAmountMinor != null) {
                Text(
                    text = stringResource(
                        R.string.debt_original_remaining,
                        MoneyText.money(item.originalAmountMinor, debt.currency, locale),
                    ),
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Небольшой бейдж состояния обязательства (частичное погашение, просрочка). */
@Composable
private fun CounterpartyObligationBadge(
    text: String,
    container: Color,
    content: Color,
) {
    Text(
        text = text,
        color = content,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(container)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Свёрнутый блок закрытых обязательств: не занимает много места, но доступен. */
@Composable
private fun CounterpartyClosedSection(
    items: List<CounterpartyDebtItem>,
    expanded: Boolean,
    readOnly: Boolean,
    locale: Locale,
    onToggle: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(
                        if (expanded) R.string.analysis_collapse else R.string.history_expand_cd,
                    ),
                    onClick = onToggle,
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.debts_closed_summary, items.size),
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .motionChevron(expanded),
            )
        }
        MotionExpandable(visible = expanded) {
            Column(Modifier.fillMaxWidth()) {
                items.forEach { item ->
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                    CounterpartyClosedDebtRow(
                        item = item,
                        locale = locale,
                        enabled = !readOnly,
                        onClick = { onOpenDebt(item.debt.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CounterpartyClosedDebtRow(
    item: CounterpartyDebtItem,
    locale: Locale,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val currentYear = remember { LocalDate.now().year }
    val dateLabel = item.date?.let { RuDates.dayMonthYearShort(it, currentYear, locale) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.debt.title.ifBlank { stringResource(R.string.debt_card_title) },
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (dateLabel != null) {
                Text(
                    text = dateLabel,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.debt_closed_badge),
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * Содержимое листа «Погасить»: только открытые долги этого контрагента,
 * выбранная валюта первой и старые раньше новых. Каждая строка показывает
 * название, дату, направление и остаток.
 */
@Composable
internal fun CounterpartyRepaySheetContent(
    debts: List<DebtSummary>,
    locale: Locale,
    onSelect: (UUID) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dotSeparator = stringResource(R.string.common_dot_separator)
    val currentYear = remember { LocalDate.now().year }
    val fallbackTitle = stringResource(R.string.debt_card_title)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.debts_select_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.counterparty_repay_sheet_hint),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            debts.forEach { debt ->
                val side = debt.currentSide
                val direction = stringResource(
                    if (side == DebtSide.RECEIVABLE) {
                        R.string.debt_direction_receivable
                    } else {
                        R.string.debt_direction_payable
                    },
                )
                val date = debtOpeningDate(debt)?.let { RuDates.dayMonthYearShort(it, currentYear, locale) }
                val subtitle = listOfNotNull(date, direction).joinToString(dotSeparator)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(role = Role.Button) { onSelect(debt.id) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = debt.title.ifBlank { fallbackTitle },
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FinanceAutoSizeMoneyText(
                        text = MoneyText.money(abs(debt.balanceMinor), debt.currency, locale),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxFontSize = 15.sp,
                        minFontSize = 8.sp,
                        fillWidth = false,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.75f, fill = false),
                    )
                }
            }
        }
    }
}
