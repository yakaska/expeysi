package com.expeysi.app.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.expeysi.app.ui.theme.ExpeysiTheme

private val previewCashFlowCategories = listOf(
    HomeExpense("food", "Продукты", "restaurant", "amber", 2_500_000L, null),
    HomeExpense("transport", "Транспорт", "commute", "blue", 1_100_000L, null),
    HomeExpense("home", "Жильё", "home", "teal", 750_000L, null),
    HomeExpense("health", "Здоровье", "medical_services", "pink", 450_000L, null),
    HomeExpense("other", "Разное", "more_horiz", "deep_purple", 300_000L, null),
)

private fun scaledCashFlowCategories(expenseMinor: Long): List<HomeExpense> {
    val total = previewCashFlowCategories.sumOf { it.amountMinor }
    var remaining = expenseMinor
    return previewCashFlowCategories.mapIndexed { index, category ->
        val amount = if (index == previewCashFlowCategories.lastIndex) {
            remaining
        } else {
            (category.amountMinor.toDouble() / total.toDouble() * expenseMinor.toDouble()).toLong()
        }
        remaining -= amount
        category.copy(amountMinor = amount)
    }
}

@Composable
private fun HomeCashFlowPreview(
    incomeMinor: Long,
    expenseMinor: Long,
    categories: List<HomeExpense>,
    dark: Boolean,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                HomeSummaryCard(
                    incomeMinor = incomeMinor,
                    expenseMinor = expenseMinor,
                    periodDays = 30,
                    onSelectPeriod = {},
                    currency = "RUB",
                    onSummary = {},
                    categories = categories,
                    onCategory = {},
                    onAnalysisClick = {},
                )
            }
        }
    }
}

@Preview(
    name = "Cash flow · light",
    showBackground = true,
    widthDp = 393,
    heightDp = 760,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeCashFlowLightPreview() {
    HomeCashFlowPreview(101_000_00L, 51_000_00L, previewCashFlowCategories, dark = false)
}

@Preview(
    name = "Cash flow · dark",
    showBackground = true,
    widthDp = 393,
    heightDp = 760,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeCashFlowDarkPreview() {
    HomeCashFlowPreview(101_000_00L, 51_000_00L, previewCashFlowCategories, dark = true)
}

@Preview(
    name = "Cash flow · empty period · light",
    showBackground = true,
    widthDp = 393,
    heightDp = 520,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeCashFlowEmptyPreview() {
    HomeCashFlowPreview(0L, 0L, emptyList(), dark = false)
}

@Preview(
    name = "Cash flow · 320dp · large font",
    showBackground = true,
    widthDp = 320,
    heightDp = 920,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeCashFlowNarrowLargePreview() {
    val expense = 987_654_321L
    HomeCashFlowPreview(1_234_567_890L, expense, scaledCashFlowCategories(expense), dark = false)
}
