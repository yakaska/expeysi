package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.data.ledger.OperationAllocation
import com.expeysi.app.data.ledger.OperationMovement
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val previewBookId: UUID = UUID.fromString("00000000-0000-0000-0000-000000000001")
private val previewCash: UUID = UUID.fromString("00000000-0000-0000-0000-000000000011")
private val previewCard: UUID = UUID.fromString("00000000-0000-0000-0000-000000000012")
private val previewSavings: UUID = UUID.fromString("00000000-0000-0000-0000-000000000013")
private val previewBank: UUID = UUID.fromString("00000000-0000-0000-0000-000000000014")
private val previewWallet: UUID = UUID.fromString("00000000-0000-0000-0000-000000000015")
private val previewFeeCategory: UUID = UUID.fromString("00000000-0000-0000-0000-000000000099")

private fun rub(value: Long): Long = value * 10_000L

private fun previewAccount(id: UUID, name: String, color: String, currency: String = "RUB") = AccountSummary(
    id = id,
    name = name,
    currency = currency,
    iconKey = "account_balance_wallet",
    colorKey = color,
    archived = false,
    balanceMinor = 0L,
    used = true,
)

private fun previewTransfer(
    source: UUID,
    target: UUID,
    debit: Long,
    credit: Long,
    sourceFee: Long = 0L,
    targetFee: Long = 0L,
    date: LocalDate = LocalDate.now(),
): DebtEventSummary {
    val fees = buildList {
        if (sourceFee > 0L) {
            add(OperationAllocation(previewFeeCategory, sourceFee, "RUB", Direction.EXPENSE, AllocationRole.SOURCE_FEE))
        }
        if (targetFee > 0L) {
            add(OperationAllocation(previewFeeCategory, targetFee, "RUB", Direction.EXPENSE, AllocationRole.TARGET_FEE))
        }
    }
    return DebtEventSummary(
        id = UUID.randomUUID(),
        type = EventType.TRANSFER,
        date = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        note = "",
        accountMovements = listOf(
            OperationMovement(source, -debit, "RUB"),
            OperationMovement(target, credit, "RUB"),
        ),
        categoryAllocations = fees,
        debtMovements = emptyList(),
        updatedAt = 0L,
    )
}

private fun previewCatalog(accounts: List<AccountSummary>) = BookCatalog(
    localReady = true,
    dataBook = previewBookId,
    currencies = listOf("RUB"),
    currency = "RUB",
    accounts = accounts,
    bookLoaded = true,
)

private fun previewLoad(entries: List<DebtEventSummary>): JournalLoader = { _, _ ->
    flowOf(
        JournalPage(
            filter = JournalFilter(book = previewBookId, transfers = true, currency = "RUB"),
            totals = emptyList(),
            previous = emptyList(),
            transfers = emptyList(),
            daily = emptyMap(),
            entries = entries,
            next = null,
        ),
    )
}

@Composable
private fun PreviewTransferReport(
    accounts: List<AccountSummary>,
    entries: List<DebtEventSummary>,
    darkTheme: Boolean,
) {
    ExpeysiTheme(darkTheme = darkTheme) {
        TransfersReportScreen(
            bookId = previewBookId,
            catalog = previewCatalog(accounts),
            load = previewLoad(entries),
            periodDays = 0,
            accountId = null,
            currency = "RUB",
            onOpen = {},
            onEdit = {},
            onOpenDebt = {},
            onRetry = {},
        )
    }
}

@Preview(name = "Transfers · light · two accounts", showBackground = true, widthDp = 400, heightDp = 1200)
@Composable
private fun TransfersReportTwoAccountsLightPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "Cash", "green"),
            previewAccount(previewCard, "Card", "blue"),
        ),
        entries = listOf(
            previewTransfer(previewCash, previewCard, debit = rub(210), credit = rub(190), sourceFee = rub(10), targetFee = rub(10)),
            previewTransfer(previewCard, previewCash, debit = rub(110), credit = rub(100), sourceFee = rub(10)),
            previewTransfer(previewCash, previewCard, debit = rub(100), credit = rub(100)),
        ),
        darkTheme = false,
    )
}

@Preview(
    name = "Transfers · dark · two accounts",
    showBackground = true,
    widthDp = 400,
    heightDp = 1200,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TransfersReportTwoAccountsDarkPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "Cash", "green"),
            previewAccount(previewCard, "Card", "blue"),
        ),
        entries = listOf(
            previewTransfer(previewCash, previewCard, debit = rub(210), credit = rub(190), sourceFee = rub(10), targetFee = rub(10)),
            previewTransfer(previewCard, previewCash, debit = rub(110), credit = rub(100), sourceFee = rub(10)),
            previewTransfer(previewCash, previewCard, debit = rub(100), credit = rub(100)),
        ),
        darkTheme = true,
    )
}

@Preview(
    name = "Transfers · light · five accounts",
    showBackground = true,
    widthDp = 400,
    heightDp = 1500,
)
@Composable
private fun TransfersReportFiveAccountsLightPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "Cash", "green"),
            previewAccount(previewCard, "Card", "blue"),
            previewAccount(previewSavings, "Savings account", "teal"),
            previewAccount(previewBank, "Bank", "orange"),
            previewAccount(previewWallet, "Wallet", "purple"),
        ),
        entries = listOf(
            previewTransfer(previewCash, previewCard, rub(310), rub(290), rub(10), rub(10)),
            previewTransfer(previewCash, previewSavings, rub(150), rub(150)),
            previewTransfer(previewCash, previewBank, rub(80), rub(80)),
            previewTransfer(previewCard, previewSavings, rub(120), rub(115), rub(5)),
            previewTransfer(previewBank, previewCash, rub(70), rub(70)),
            previewTransfer(previewWallet, previewCard, rub(45), rub(45)),
            previewTransfer(previewCard, previewCash, rub(60), rub(60)),
            previewTransfer(previewSavings, previewBank, rub(40), rub(40)),
        ),
        darkTheme = false,
    )
}

@Preview(
    name = "Transfers · light · no fees",
    showBackground = true,
    widthDp = 400,
    heightDp = 1000,
)
@Composable
private fun TransfersReportNoFeesPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "Cash", "green"),
            previewAccount(previewCard, "Card", "blue"),
        ),
        entries = listOf(
            previewTransfer(previewCash, previewCard, rub(100), rub(100)),
            previewTransfer(previewCard, previewCash, rub(50), rub(50)),
        ),
        darkTheme = false,
    )
}

@Composable
private fun PreviewAnalyticsCard(
    mode: TransferAnalyticsMode,
    selection: TransferChartSelection?,
    selectionLabel: String?,
    selectedBucket: TransferDynamicsBucket?,
    darkTheme: Boolean,
) {
    val accounts = listOf(
        previewAccount(previewCash, "Cash", "green"),
        previewAccount(previewCard, "Card", "blue"),
    )
    val entries = listOf(
        previewTransfer(previewCash, previewCard, rub(310), rub(290), rub(10), rub(10)),
        previewTransfer(previewCard, previewCash, rub(110), rub(100), rub(10)),
        previewTransfer(previewCash, previewCard, rub(100), rub(100)),
    )
    val analytics = buildTransferAnalytics(entries.toTransferRecords(), "RUB")
    val dynamics = buildTransferDynamics(
        entries.toTransferRecords(),
        "RUB",
        TransferBucketSize.DAY,
        ZoneId.systemDefault(),
    )
    ExpeysiTheme(darkTheme = darkTheme) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        ) {
            TransferAnalyticsCard(
                mode = mode,
                analytics = analytics,
                chartFlows = analytics.flows,
                catalog = previewCatalog(accounts),
                selection = selection,
                selectionLabel = selectionLabel,
                onClearSelection = {},
                onFlow = {},
                onSourceNode = {},
                onTargetNode = {},
                expandedAccounts = false,
                hiddenNodeCount = 0,
                onToggleExpanded = {},
                dynamics = dynamics,
                bucketSize = TransferBucketSize.DAY,
                selectedBucket = selectedBucket,
                onBucket = {},
            )
        }
    }
}

@Preview(name = "Transfers · selected flow · light", showBackground = true, widthDp = 400, heightDp = 760)
@Composable
private fun TransfersSelectedFlowPreview() {
    val label = stringResource(R.string.transfers_route, "Cash", "Card")
    PreviewAnalyticsCard(
        mode = TransferAnalyticsMode.FLOW,
        selection = TransferChartSelection.Flow(previewCash, previewCard),
        selectionLabel = label,
        selectedBucket = null,
        darkTheme = false,
    )
}

@Preview(name = "Transfers · selected node · dark", showBackground = true, widthDp = 400, heightDp = 760, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TransfersSelectedNodeDarkPreview() {
    val label = stringResource(R.string.transfers_route, "Cash", stringResource(R.string.transfers_from))
    PreviewAnalyticsCard(
        mode = TransferAnalyticsMode.FLOW,
        selection = TransferChartSelection.SourceNode(previewCash),
        selectionLabel = label,
        selectedBucket = null,
        darkTheme = true,
    )
}

@Preview(name = "Transfers · dynamics selected · light", showBackground = true, widthDp = 400, heightDp = 760)
@Composable
private fun TransfersDynamicsSelectedPreview() {
    val today = LocalDate.now()
    val bucket = TransferDynamicsBucket(
        start = today,
        currency = "RUB",
        debitsMinor = rub(420),
        creditsMinor = rub(390),
        feesMinor = rub(30),
        count = 3,
    )
    PreviewAnalyticsCard(
        mode = TransferAnalyticsMode.DYNAMICS,
        selection = null,
        selectionLabel = null,
        selectedBucket = bucket,
        darkTheme = false,
    )
}

@Preview(name = "Transfers · dynamics with filter · light", showBackground = true, widthDp = 400, heightDp = 760)
@Composable
private fun TransfersDynamicsFilteredPreview() {
    val label = stringResource(R.string.transfers_route, "Cash", "Card")
    val today = LocalDate.now()
    val bucket = TransferDynamicsBucket(
        start = today,
        currency = "RUB",
        debitsMinor = rub(420),
        creditsMinor = rub(390),
        feesMinor = rub(30),
        count = 3,
    )
    PreviewAnalyticsCard(
        mode = TransferAnalyticsMode.DYNAMICS,
        selection = TransferChartSelection.Flow(previewCash, previewCard),
        selectionLabel = label,
        selectedBucket = bucket,
        darkTheme = false,
    )
}

@Preview(
    name = "Transfers · 320dp · long names · font scale",
    showBackground = true,
    widthDp = 320,
    heightDp = 1200,
    fontScale = 1.3f,
)
@Composable
private fun TransfersSmallLongNamesPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "test-mky-ass", "green"),
            previewAccount(previewCard, "Long savings account name", "blue"),
        ),
        entries = listOf(
            previewTransfer(previewCash, previewCard, rub(210), rub(190), rub(10), rub(10)),
            previewTransfer(previewCard, previewCash, rub(110), rub(100), rub(10)),
        ),
        darkTheme = false,
    )
}

@Preview(
    name = "Transfers · compact header · 360dp · font scale",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
)
@Composable
private fun TransfersCompactHeaderLargeFontPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "test-mky-ass", "green"),
            previewAccount(previewCard, "Long savings account name", "blue"),
        ),
        entries = listOf(
            previewTransfer(previewCash, previewCard, rub(210), rub(190), rub(10), rub(10)),
            previewTransfer(previewCard, previewCash, rub(110), rub(100), rub(10)),
        ),
        darkTheme = false,
    )
}

@Preview(name = "Transfers · empty month", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun TransfersEmptyMonthPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "Cash", "green"),
            previewAccount(previewCard, "Card", "blue"),
        ),
        entries = emptyList(),
        darkTheme = false,
    )
}

@Preview(name = "Transfers · one million transfer", showBackground = true, widthDp = 400, heightDp = 1050)
@Composable
private fun TransfersOneMillionPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "Cash", "green"),
            previewAccount(previewCard, "Card", "blue"),
        ),
        entries = listOf(
            previewTransfer(
                previewCash,
                previewCard,
                debit = rub(1_000_000),
                credit = rub(1_000_000),
            ),
        ),
        darkTheme = false,
    )
}

@Preview(name = "Transfers · many routes", showBackground = true, widthDp = 400, heightDp = 1800)
@Composable
private fun TransfersManyRoutesPreview() {
    PreviewTransferReport(
        accounts = listOf(
            previewAccount(previewCash, "Cash", "green"),
            previewAccount(previewCard, "Card", "blue"),
            previewAccount(previewSavings, "Savings", "teal"),
            previewAccount(previewBank, "Bank", "orange"),
            previewAccount(previewWallet, "Wallet", "purple"),
        ),
        entries = listOf(
            previewTransfer(previewCash, previewCard, rub(310), rub(290), rub(10), rub(10)),
            previewTransfer(previewCash, previewSavings, rub(150), rub(150)),
            previewTransfer(previewCash, previewBank, rub(80), rub(80)),
            previewTransfer(previewCash, previewWallet, rub(45), rub(45)),
            previewTransfer(previewCard, previewCash, rub(110), rub(100), rub(10)),
            previewTransfer(previewCard, previewSavings, rub(120), rub(115), rub(5)),
            previewTransfer(previewCard, previewBank, rub(60), rub(60)),
            previewTransfer(previewCard, previewWallet, rub(30), rub(30)),
            previewTransfer(previewBank, previewCash, rub(70), rub(70)),
            previewTransfer(previewBank, previewCard, rub(50), rub(50)),
            previewTransfer(previewBank, previewSavings, rub(40), rub(40)),
            previewTransfer(previewSavings, previewCard, rub(35), rub(35)),
            previewTransfer(previewWallet, previewCard, rub(25), rub(25)),
        ),
        darkTheme = false,
    )
}
