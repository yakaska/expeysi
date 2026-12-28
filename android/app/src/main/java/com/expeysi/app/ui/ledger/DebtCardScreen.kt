package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.common.RuDates
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.home.DebtInitialsCircle
import com.expeysi.app.ui.home.DebtRowAmount
import com.expeysi.app.ui.home.HomeCard
import com.expeysi.app.ui.home.HomeCardDivider
import com.expeysi.app.ui.home.HomeListRow
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.DebtSide
import com.expeysi.app.ui.theme.ExpeysiSpacing
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtCardScreen(
    debt: DebtSummary,
    party: PartySummary?,
    events: List<DebtEventSummary>,
    accounts: List<AccountSummary>,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onEdit: () -> Unit,
    onOpenCounterparty: () -> Unit,
    onRepay: () -> Unit,
    onWriteOff: () -> Unit,
    onDeleteDebt: () -> Unit,
    onDeleteEvent: (UUID) -> Unit,
    initiallyNoteExpanded: Boolean = false,
    locale: Locale = Locale.getDefault(),
) {
    var deleteDebtAsk by remember { mutableStateOf(false) }
    var deleteEventTarget by remember { mutableStateOf<DebtEventSummary?>(null) }
    var actionsOpen by remember { mutableStateOf(false) }
    val errorText = error?.asString()
    val partyArchived = party?.archived == true
    val currentYear = LocalDate.now().year
    val model = remember(debt, events, accounts) {
        DebtDetailBuilder.build(debt = debt, events = events, accounts = accounts)
    }

    deleteDebtAsk.takeIf { it }?.let {
        ConfirmDialog(
            title = stringResource(R.string.debt_delete_title),
            text = stringResource(R.string.debt_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteDebtAsk = false
                onDeleteDebt()
            },
            onDismiss = { deleteDebtAsk = false },
        )
    }
    deleteEventTarget?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.debt_event_delete_title),
            text = stringResource(R.string.debt_event_delete_body),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                deleteEventTarget = null
                onDeleteEvent(target.id)
            },
            onDismiss = { deleteEventTarget = null },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.debt_card_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    if (!partyArchived) {
                        Box {
                            IconButton(onClick = { actionsOpen = true }, enabled = !busy) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.references_more_cd),
                                )
                            }
                            DropdownMenu(expanded = actionsOpen, onDismissRequest = { actionsOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_edit)) },
                                    enabled = !busy,
                                    onClick = {
                                        actionsOpen = false
                                        onEdit()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.common_delete)) },
                                    enabled = !busy,
                                    onClick = {
                                        actionsOpen = false
                                        deleteDebtAsk = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        BackHandler(enabled = busy) { }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = ledgerListPadding(),
            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CardGap),
        ) {
            if (busy) {
                item(key = "busy") {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            if (errorText != null) {
                item(key = "error") {
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            item(key = "summary") {
                DebtSummaryCard(
                    debt = debt,
                    party = party,
                    model = model,
                    partyArchived = partyArchived,
                    currentYear = currentYear,
                    onOpenCounterparty = onOpenCounterparty,
                    initiallyNoteExpanded = initiallyNoteExpanded,
                    locale = locale,
                )
            }
            if (!partyArchived && !debt.closed) {
                item(key = "actions") {
                    DebtActionButtons(
                        busy = busy,
                        onRepay = onRepay,
                        onWriteOff = onWriteOff,
                    )
                }
            }
            item(key = "history") {
                DebtHistoryCard(
                    entries = model.history,
                    repaymentSide = model.repaymentSide,
                    partyArchived = partyArchived,
                    currentYear = currentYear,
                    onDeleteRequest = { deleteEventTarget = it },
                    locale = locale,
                )
            }
        }
    }
}

@Composable
private fun DebtSummaryCard(
    debt: DebtSummary,
    party: PartySummary?,
    model: DebtDetailModel,
    partyArchived: Boolean,
    currentYear: Int,
    onOpenCounterparty: () -> Unit,
    initiallyNoteExpanded: Boolean,
    locale: Locale,
) {
    var noteExpanded by rememberSaveable(debt.id, initiallyNoteExpanded) { mutableStateOf(initiallyNoteExpanded) }
    var noteOverflows by remember(debt.id, debt.note) { mutableStateOf(false) }
    val directionColor = if (model.currentSide == DebtSide.PAYABLE) {
        MaterialTheme.colorScheme.error
    } else {
        LocalFinanceColors.current.income
    }
    val amountColor = if (model.closed) MaterialTheme.colorScheme.onSurfaceVariant else directionColor
    val progressColor = if (model.closed) MaterialTheme.colorScheme.onSurfaceVariant else directionColor

    val openingDate = model.openingDate?.let { RuDates.dayMonthYearShort(it, currentYear, locale) }
    val openingAccount = model.openingAccountName?.takeIf { it.isNotBlank() }
    val openingMovement = model.history.lastOrNull { it.primary }?.event?.accountMovements?.firstOrNull()?.amountMinor
    val openingLine = when {
        openingAccount != null && openingMovement != null && openingMovement < 0L ->
            if (openingDate != null) {
                stringResource(R.string.debt_history_stamp_from_account, openingDate, openingAccount)
            } else {
                stringResource(R.string.debt_money_from_account, openingAccount)
            }
        openingAccount != null && openingMovement != null && openingMovement > 0L ->
            if (openingDate != null) {
                stringResource(R.string.debt_history_stamp_to_account, openingDate, openingAccount)
            } else {
                stringResource(R.string.debt_money_to_account, openingAccount)
            }
        (openingMovement == null || openingMovement == 0L) && openingDate != null ->
            stringResource(R.string.debt_history_stamp_no_movement, openingDate)
        openingDate != null -> openingDate
        openingAccount != null -> openingAccount
        else -> null
    }
    val dueLine = debt.dueDate?.let { epochDay ->
        stringResource(
            R.string.common_day_header_total,
            stringResource(R.string.debt_due_date),
            RuDates.dayMonthYearShort(LocalDate.ofEpochDay(epochDay), currentYear, locale),
        )
    }
    val note = debt.note.takeIf { it.isNotBlank() }
    val hasMeta = openingLine != null || dueLine != null || note != null || model.originalDirectionDiffers

    HomeCard(
        contentPadding = PaddingValues(ExpeysiSpacing.CardPadding),
    ) {
        HomeListRow(
            onClick = if (party != null) onOpenCounterparty else null,
            height = 48.dp,
        ) {
            if (party != null) {
                PartyAvatar(party)
            } else {
                DebtInitialsCircle("?")
            }
            Text(
                text = party?.name ?: stringResource(R.string.debt_party_label),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            )
            if (party != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (debt.title.isNotBlank()) {
            Text(
                text = debt.title,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (partyArchived) {
            Text(
                text = stringResource(R.string.party_archive_body),
                fontSize = 13.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = debtSideLabel(if (model.closed) null else model.currentSide),
                fontSize = 13.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (model.showOverdue) {
                OverdueBadge()
            }
        }
        Spacer(Modifier.height(4.dp))
        DebtHeroAmount(
            amountMinor = model.remainingMinor,
            currency = debt.currency,
            color = amountColor,
            locale = locale,
        )
        model.progress?.let { progress ->
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(progressColor.copy(alpha = 0.18f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.fraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(progressColor),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (progress.kind == DebtProgressKind.Closed) {
                        R.string.debt_progress_closed
                    } else {
                        R.string.debt_progress_paid
                    },
                    MoneyText.number(progress.settledMinor, debt.currency, locale),
                    MoneyText.money(progress.originalMinor, debt.currency, locale),
                ),
                fontSize = 13.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (hasMeta) {
            Spacer(Modifier.height(12.dp))
        }
        if (openingLine != null) {
            SecondaryLine(openingLine)
        }
        if (dueLine != null) {
            if (openingLine != null) Spacer(Modifier.height(4.dp))
            SecondaryLine(dueLine)
        }
        if (note != null) {
            if (openingLine != null || dueLine != null) Spacer(Modifier.height(4.dp))
            DebtNote(
                note = note,
                expanded = noteExpanded,
                showToggle = noteExpanded || noteOverflows,
                onExpandedChange = { noteExpanded = it },
                onOverflowChange = { noteOverflows = it },
            )
        }
        if (model.originalDirectionDiffers) {
            if (openingLine != null || dueLine != null || note != null) Spacer(Modifier.height(4.dp))
            SecondaryLine(
                stringResource(
                    R.string.debt_original_label,
                    debtSideLabel(model.originalSide),
                ),
            )
        }
    }
}

@Composable
private fun SecondaryLine(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun OverdueBadge() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = stringResource(R.string.debt_overdue_badge),
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun DebtNote(
    note: String,
    expanded: Boolean,
    showToggle: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOverflowChange: (Boolean) -> Unit,
) {
    Text(
        text = note,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = if (expanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout ->
            if (!expanded) onOverflowChange(layout.hasVisualOverflow)
        },
    )
    if (showToggle) {
        TextButton(
            onClick = { onExpandedChange(!expanded) },
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
        ) {
            Text(
                text = stringResource(
                    if (expanded) R.string.debt_note_collapse else R.string.debt_note_expand,
                ),
                fontSize = 13.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun DebtHeroAmount(
    amountMinor: Long,
    currency: String,
    color: Color,
    locale: Locale,
) {
    val text = MoneyText.money(amountMinor, currency, locale)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = MaterialTheme.typography.headlineLarge.copy(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Medium,
    )
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val availablePx = with(density) { maxWidth.toPx() }
        val fontSize = remember(text, availablePx, baseStyle) {
            var probeSize = 34f
            while (probeSize > 18f) {
                val probe = baseStyle.copy(
                    fontSize = probeSize.sp,
                    lineHeight = (probeSize + 6f).sp,
                )
                val width = measurer.measure(
                    text = text,
                    style = probe,
                    maxLines = 1,
                    softWrap = false,
                ).size.width
                if (width <= availablePx) break
                probeSize -= 1f
            }
            probeSize.sp
        }
        Text(
            text = text,
            fontSize = fontSize,
            lineHeight = (fontSize.value + 6f).sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DebtActionButtons(
    busy: Boolean,
    onRepay: () -> Unit,
    onWriteOff: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DebtActionButton(
            text = stringResource(R.string.debt_repay_action),
            onClick = onRepay,
            enabled = !busy,
            filled = true,
            modifier = Modifier.weight(2f),
        )
        DebtActionButton(
            text = stringResource(R.string.debt_write_off_action),
            onClick = onWriteOff,
            enabled = !busy,
            filled = false,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Визуальная кнопка 44dp внутри области нажатия 48dp. */
@Composable
private fun DebtActionButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    filled: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = ButtonDefaults.shape
    val container = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        filled -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        filled -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.primary
    }
    val border = if (filled) {
        null
    } else {
        BorderStroke(
            width = 1.dp,
            color = if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
        )
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            shape = shape,
            color = container,
            contentColor = content,
            border = border,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = content,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun DebtHistoryCard(
    entries: List<DebtHistoryEntry>,
    repaymentSide: DebtSide,
    partyArchived: Boolean,
    currentYear: Int,
    onDeleteRequest: (DebtEventSummary) -> Unit,
    locale: Locale,
) {
    if (entries.isEmpty()) {
        HomeCard(contentPadding = PaddingValues(16.dp)) {
            Text(
                text = stringResource(R.string.debt_history_empty),
                fontSize = 13.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    HomeCard(
        contentPadding = PaddingValues(start = ExpeysiSpacing.CardPadding, end = ExpeysiSpacing.CardPadding, top = 2.dp, bottom = 2.dp),
    ) {
        entries.forEachIndexed { index, entry ->
            if (index > 0) HomeCardDivider()
            key(entry.event.id) {
                DebtHistoryRow(
                    entry = entry,
                    repaymentSide = repaymentSide,
                    partyArchived = partyArchived,
                    currentYear = currentYear,
                    onDeleteRequest = { onDeleteRequest(entry.event) },
                    locale = locale,
                )
            }
        }
    }
}

@Composable
private fun DebtHistoryRow(
    entry: DebtHistoryEntry,
    repaymentSide: DebtSide,
    partyArchived: Boolean,
    currentYear: Int,
    onDeleteRequest: () -> Unit,
    locale: Locale,
) {
    val canDelete = !entry.primary && !partyArchived
    val deleteLabel = stringResource(R.string.common_delete)
    var menuOpen by remember { mutableStateOf(false) }
    val stamp = RuDates.operationStamp(entry.event.date, currentYear, locale = locale)
    val account = entry.accountName?.takeIf { it.isNotBlank() }
    val movement = entry.event.accountMovements.firstOrNull()?.amountMinor
    val subtitle = when {
        account != null && movement != null && movement < 0L ->
            stringResource(R.string.debt_history_stamp_from_account, stamp, account)
        account != null && movement != null && movement > 0L ->
            stringResource(R.string.debt_history_stamp_to_account, stamp, account)
        movement == null || movement == 0L ->
            stringResource(R.string.debt_history_stamp_no_movement, stamp)
        else -> stamp
    }
    val amountColor = if (entry.kind == DebtHistoryKind.Repayment) {
        if (repaymentSide == DebtSide.RECEIVABLE) {
            LocalFinanceColors.current.income
        } else {
            MaterialTheme.colorScheme.error
        }
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val rowModifier = if (canDelete) {
        Modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(deleteLabel) {
                    onDeleteRequest()
                    true
                },
            )
        }
    } else {
        Modifier
    }
    Box {
        HomeListRow(
            onClick = null,
            modifier = rowModifier,
            height = 56.dp,
            onLongClick = if (canDelete) ({ menuOpen = true }) else null,
            onLongClickLabel = if (canDelete) stringResource(R.string.debt_event_delete_cd) else null,
        ) {
            DebtHistoryIcon(entry.kind)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = debtEventTypeLabel(entry.event.type),
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    DebtRowAmount(
                        text = MoneyText.money(entry.amountMinor, entry.currency, locale),
                        color = amountColor,
                        maxWidth = 100.dp,
                    )
                }
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (canDelete) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(deleteLabel) },
                    onClick = {
                        menuOpen = false
                        onDeleteRequest()
                    },
                )
            }
        }
    }
}

@Composable
private fun DebtHistoryIcon(kind: DebtHistoryKind) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when (kind) {
                DebtHistoryKind.Issue -> Icons.Filled.ArrowUpward
                DebtHistoryKind.Repayment -> Icons.Filled.ArrowDownward
                DebtHistoryKind.Offset -> Icons.Filled.SwapHoriz
                DebtHistoryKind.WriteOff -> Icons.Filled.Block
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(17.dp),
        )
    }
}
