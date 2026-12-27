package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.OperationAllocation
import com.expeysi.app.data.ledger.OperationMovement
import com.expeysi.app.data.ledger.OperationSummary
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.util.UUID

private val txBook = UUID.fromString("00000000-0000-0000-0000-000000000701")
private val txCard = UUID.fromString("00000000-0000-0000-0000-000000000702")
private val txCash = UUID.fromString("00000000-0000-0000-0000-000000000703")
private val txExpense = UUID.fromString("00000000-0000-0000-0000-000000000704")
private val txIncome = UUID.fromString("00000000-0000-0000-0000-000000000705")
private val txAccounts = listOf(
    AccountSummary(txCard, "Карта", "RUB", "credit_card", "blue", false, 12_500_000L, true),
    AccountSummary(txCash, "Наличные", "RUB", "payments", "green", false, 3_500_000L, true),
)
private val txCategories = listOf(
    CategorySummary(txExpense, "Продукты", Direction.EXPENSE, CategoryRole.NONE, "shopping_cart", "orange", false, true),
    CategorySummary(txIncome, "Зарплата", Direction.INCOME, CategoryRole.NONE, "work", "green", false, true),
)

@Composable
private fun TxPreview(
    initialType: EventType,
    event: OperationSummary?,
    dark: Boolean,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            TransactionEditorScreen(
                bookId = txBook,
                initialType = initialType,
                event = event,
                accounts = txAccounts,
                categories = txCategories,
                preferredCurrency = "RUB",
                noteSuggestions = listOf("Продукты", "Такси"),
                busy = false,
                error = null,
                onBack = {},
                onClearError = {},
                onCreateAccount = {},
                onCreateCategory = {},
                onSaveIncome = { _, _, _, _, _, _ -> },
                onSaveExpense = { _, _, _, _, _, _ -> },
                onSaveTransfer = { _, _, _, _, _, _, _, _ -> },
                onDelete = {},
            )
        }
    }
}

@Preview(
    name = "New expense · amount first · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun TransactionNewExpenseLightPreview() {
    TxPreview(initialType = EventType.EXPENSE, event = null, dark = false)
}

@Preview(
    name = "New income · amount first · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TransactionNewIncomeDarkPreview() {
    TxPreview(initialType = EventType.INCOME, event = null, dark = true)
}

@Preview(
    name = "Edit expense · amount first, not focused · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TransactionEditExpenseDarkPreview() {
    val event = OperationSummary(
        id = UUID.fromString("00000000-0000-0000-0000-000000000706"),
        type = EventType.EXPENSE,
        date = System.currentTimeMillis(),
        note = "Продукты на неделю",
        accountMovements = listOf(OperationMovement(txCard, -150_0000L, "RUB")),
        categoryAllocations = listOf(
            OperationAllocation(txExpense, 150_0000L, "RUB", Direction.EXPENSE, AllocationRole.REGULAR),
        ),
        updatedAt = 1L,
    )
    TxPreview(initialType = EventType.EXPENSE, event = event, dark = true)
}

@Preview(
    name = "Edit split expense · unchanged order · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1100,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun TransactionEditSplitExpenseLightPreview() {
    val event = OperationSummary(
        id = UUID.fromString("00000000-0000-0000-0000-000000000707"),
        type = EventType.EXPENSE,
        date = System.currentTimeMillis(),
        note = "Покупки в выходные",
        accountMovements = listOf(OperationMovement(txCard, -250_0000L, "RUB")),
        categoryAllocations = listOf(
            OperationAllocation(txExpense, 150_0000L, "RUB", Direction.EXPENSE, AllocationRole.REGULAR),
            OperationAllocation(txExpense, 100_0000L, "RUB", Direction.EXPENSE, AllocationRole.REGULAR),
        ),
        updatedAt = 1L,
    )
    TxPreview(initialType = EventType.EXPENSE, event = event, dark = false)
}

@Preview(
    name = "New transfer · unchanged order · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1100,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun TransactionNewTransferLightPreview() {
    TxPreview(initialType = EventType.TRANSFER, event = null, dark = false)
}
