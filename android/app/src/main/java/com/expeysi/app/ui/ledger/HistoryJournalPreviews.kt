package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.OperationAllocation
import com.expeysi.app.data.ledger.OperationMovement
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val pHistoryCash = UUID(0x48535459L, 1)
private val pHistoryCard = UUID(0x48535459L, 2)
private val pHistoryEntertainment = UUID(0x48535459L, 11)
private val pHistorySalary = UUID(0x48535459L, 12)
private val pHistoryFood = UUID(0x48535459L, 13)
private val pHistoryFee = UUID(0x48535459L, 14)

private fun pHistoryTime(hour: Int, minute: Int): Long =
    LocalDate.now().minusDays(1).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun pHistoryRub(units: Long): Long = units * 10_000L

private fun pHistoryCatalog(): BookCatalog = BookCatalog(
    accounts = listOf(
        AccountSummary(pHistoryCash, "Cash", "RUB", "payments", "amber", false, 410_000L, true),
        AccountSummary(pHistoryCard, "Card", "RUB", "credit_card", "orange", false, 1_500_000L, true),
    ),
    categories = listOf(
        CategorySummary(pHistoryEntertainment, "Entertainment", Direction.EXPENSE, CategoryRole.NONE, "sports_esports", "deep_purple", false, true),
        CategorySummary(pHistorySalary, "Salary", Direction.INCOME, CategoryRole.NONE, "payments", "green", false, true),
        CategorySummary(pHistoryFood, "Food", Direction.EXPENSE, CategoryRole.NONE, "restaurant", "amber", false, true),
        CategorySummary(pHistoryFee, "Transfer fees", Direction.EXPENSE, CategoryRole.NONE, "swap_horiz", "blue", false, true),
    ),
)

private fun pHistoryOperations(): List<DebtEventSummary> {
    val transferDate = pHistoryTime(15, 32)
    val transfer = DebtEventSummary(
        id = UUID(0x48535459L, 101),
        type = EventType.TRANSFER,
        date = transferDate,
        note = "",
        accountMovements = listOf(
            OperationMovement(pHistoryCash, -pHistoryRub(110), "RUB"),
            OperationMovement(pHistoryCard, pHistoryRub(90), "RUB"),
        ),
        categoryAllocations = listOf(
            OperationAllocation(pHistoryFee, pHistoryRub(20), "RUB", Direction.EXPENSE, AllocationRole.SOURCE_FEE),
        ),
        debtMovements = emptyList(),
        updatedAt = transferDate,
    )
    val spendDate = pHistoryTime(14, 5)
    val spend = DebtEventSummary(
        id = UUID(0x48535459L, 102),
        type = EventType.EXPENSE,
        date = spendDate,
        note = "Оплата билетов на вечерний сеанс ".repeat(4),
        accountMovements = listOf(OperationMovement(pHistoryCard, -pHistoryRub(400), "RUB")),
        categoryAllocations = listOf(
            OperationAllocation(pHistoryEntertainment, pHistoryRub(400), "RUB", Direction.EXPENSE, AllocationRole.REGULAR),
        ),
        debtMovements = emptyList(),
        updatedAt = spendDate,
    )
    val incomeDate = pHistoryTime(10, 15)
    val income = DebtEventSummary(
        id = UUID(0x48535459L, 103),
        type = EventType.INCOME,
        date = incomeDate,
        note = "",
        accountMovements = listOf(OperationMovement(pHistoryCash, pHistoryRub(100), "RUB")),
        categoryAllocations = listOf(
            OperationAllocation(pHistorySalary, pHistoryRub(100), "RUB", Direction.INCOME, AllocationRole.REGULAR),
        ),
        debtMovements = emptyList(),
        updatedAt = incomeDate,
    )
    return listOf(transfer, spend, income)
}

@Composable
private fun HistoryPreviewFrame(
    selectedMode: Int,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize()) {
                HistoryPreviewBar(if (selectedMode == 1) HistoryView.CATEGORIES else HistoryView.ACCOUNTS, false)
                Box(Modifier.weight(1f)) { content() }
            }
        }
    }
}

@Composable
private fun HistoryPreviewBar(mode: HistoryView, search: Boolean, query: String = "") {
    BookTopBar(
        title = stringResource(mode.title),
        home = false,
        titleEmphasis = true,
        onMenu = {},
        onBack = {},
        onBooks = {},
        onHistory = {},
        onMore = {},
        searchActive = search,
        onSearchOpen = {},
        onSearchClose = {},
        searchQuery = query,
        onSearchQueryChange = {},
        onTune = {},
    )
}

private fun pHistoryCategories(): List<HistoryCategoryItem> = listOf(
    HistoryCategoryItem(UUID(0x48535459L, 201), "Clothing", "checkroom", "pink", pHistoryRub(100), 1),
    HistoryCategoryItem(UUID(0x48535459L, 202), "Communication", "phone_android", "teal", pHistoryRub(100), 1),
    HistoryCategoryItem(UUID(0x48535459L, 203), "Entertainment", "sports_esports", "deep_purple", pHistoryRub(100), 1),
    HistoryCategoryItem(UUID(0x48535459L, 204), "Food", "restaurant", "amber", pHistoryRub(100), 1),
    HistoryCategoryItem(UUID(0x48535459L, 205), "Transfer fees", "swap_horiz", "blue", pHistoryRub(20), 1),
)

@Composable
private fun HistoryPreviewCategories(dark: Boolean) {
    HistoryPreviewFrame(selectedMode = 1, dark = dark) {
        HistoryCategoriesContent(
            rows = pHistoryCategories(),
            totalMinor = pHistoryRub(420),
            currency = "RUB",
            direction = Direction.EXPENSE,
            onSelect = {},
            resetAction = null,
        )
    }
}

@Preview(name = "History · categories · light", showBackground = true, widthDp = 393, heightDp = 920, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HistoryCategoriesLightPreview() {
    HistoryPreviewCategories(dark = false)
}

@Preview(name = "History · categories · dark", showBackground = true, widthDp = 393, heightDp = 920, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HistoryCategoriesDarkPreview() {
    HistoryPreviewCategories(dark = true)
}

@Preview(name = "History · categories · 320dp · large font", showBackground = true, widthDp = 320, heightDp = 1100, fontScale = 1.3f, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HistoryCategoriesNarrowPreview() {
    HistoryPreviewCategories(dark = false)
}

@Preview(name = "History · categories · 360dp", showBackground = true, widthDp = 360, heightDp = 920, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HistoryCategories360Preview() {
    HistoryPreviewCategories(dark = false)
}

@Preview(name = "History · categories · 600dp", showBackground = true, widthDp = 600, heightDp = 900, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HistoryCategoriesWidePreview() {
    HistoryPreviewCategories(dark = false)
}

@Preview(name = "History · categories · English", showBackground = true, widthDp = 393, heightDp = 920, locale = "en", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HistoryCategoriesEnglishPreview() {
    HistoryPreviewCategories(dark = false)
}

private fun pHistoryAccounts(): List<HistoryAccountItem> = listOf(
    HistoryAccountItem(pHistoryEntertainment, "test-mky-ass", "sports_esports", "pink", pHistoryRub(510), "RUB"),
    HistoryAccountItem(pHistorySalary, "sperma", "wifi", "deep_purple", pHistoryRub(500), "RUB"),
    HistoryAccountItem(pHistoryCard, "Card", "credit_card", "orange", pHistoryRub(490), "RUB"),
    HistoryAccountItem(pHistoryFood, "smegma", "credit_card", "pink", -pHistoryRub(1_010), "RUB"),
    HistoryAccountItem(pHistoryCash, "Cash", "payments", "amber", -pHistoryRub(9_910), "RUB"),
)

@Composable
private fun HistoryPreviewAccounts(dark: Boolean, rows: List<HistoryAccountItem> = pHistoryAccounts()) {
    HistoryPreviewFrame(selectedMode = 2, dark = dark) {
        HistoryAccountsContent(
            rows = rows,
            currency = "RUB",
            onSelect = {},
            resetAction = null,
        )
    }
}

@Preview(name = "History · accounts · light", showBackground = true, widthDp = 393, heightDp = 920, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HistoryAccountsLightPreview() {
    HistoryPreviewAccounts(dark = false)
}

@Preview(name = "History · accounts · zero values · dark", showBackground = true, widthDp = 393, heightDp = 920, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HistoryAccountsZeroDarkPreview() {
    HistoryPreviewAccounts(
        dark = true,
        rows = listOf(
            HistoryAccountItem(pHistoryCash, "Cash", "payments", "amber", 0L, "RUB"),
            HistoryAccountItem(pHistoryCard, "Card", "credit_card", "orange", 0L, "RUB"),
        ),
    )
}

@Preview(name = "History · operations · light", showBackground = true, widthDp = 393, heightDp = 900, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HistoryOperationsLightPreview() {
    HistoryPreviewOperations(dark = false)
}

@Preview(name = "History · operations · dark", showBackground = true, widthDp = 393, heightDp = 900, locale = "ru", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HistoryOperationsDarkPreview() {
    HistoryPreviewOperations(dark = true)
}

@Preview(name = "History search", widthDp = 393, heightDp = 900, locale = "ru")
@Preview(name = "History small", widthDp = 320, heightDp = 700, locale = "ru", fontScale = 1.5f)
@Preview(name = "History medium", widthDp = 360, heightDp = 800, locale = "en", fontScale = 1.3f)
@Preview(name = "History large text", widthDp = 412, heightDp = 915, locale = "ru", fontScale = 2f)
@Composable
internal fun HistorySearchPreview() {
    HistoryPreviewOperations(dark = true, search = true)
}

@Preview(name = "History filtered", widthDp = 320, heightDp = 820, locale = "ru")
@Composable
internal fun HistoryFilteredPreview() {
    HistoryPreviewOperations(dark = false, search = true, filtered = true)
}

@Composable
private fun HistoryPreviewOperations(dark: Boolean, search: Boolean = false, filtered: Boolean = false) {
    val catalog = pHistoryCatalog()
    val entries = pHistoryOperations()
    ExpeysiTheme(darkTheme = dark) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                HistoryPreviewBar(HistoryView.OPERATIONS, search, if (filtered) "Поиск по длинному комментарию ".repeat(6) else "")
                if (search) {
                    HistoryFilters(
                        mode = HistoryView.OPERATIONS,
                        directionIndex = 0,
                        onDirection = {},
                        choices = listOf(
                            HistoryChoice(if (filtered) "01.01.25–31.12.26" else stringResource(R.string.period_all), false) {},
                            HistoryChoice("RUB", false) {},
                            HistoryChoice(if (filtered) "Дополнительная банковская карта" else stringResource(R.string.home_accounts), false) {},
                            HistoryChoice(if (filtered) "Развлечения и путешествия" else stringResource(R.string.history_mode_categories), false) {},
                        ),
                        reset = if (filtered) ({}) else null,
                    )
                }
                HistoryDayHeader(
                    date = LocalDate.now().minusDays(1),
                    totalText = if (filtered) "−123 456 789,45 ₽" else "−320 ₽",
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                )
                HistoryDayCard(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    entries = entries,
                    catalog = catalog,
                    currency = "RUB",
                    categoryOnly = false,
                    categoryDrilldown = false,
                    onOpen = {},
                )
            }
        }
    }
}
