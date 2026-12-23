package com.expeysi.app.ui.ledger

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expeysi.app.R
import com.expeysi.app.data.ledger.Template
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction

/** Стабильный шаблон посева: ключ не зависит от языка и локали. */
data class SeedCategory(
    val key: String,
    @param:StringRes val nameRes: Int,
    val iconKey: String,
    val colorKey: String,
    val direction: Direction,
    val role: CategoryRole = CategoryRole.NONE,
)

/**
 * Шаблоны одной книги. ID записей детерминированно выводятся в LedgerStore из
 * ID книги и ключа шаблона, поэтому одинаковы на всех устройствах и не
 * пересекаются между книгами.
 */
object BookSeeds {
    val categories: List<SeedCategory> = listOf(
        SeedCategory("food", R.string.book_seed_food, "restaurant", "orange", Direction.EXPENSE),
        SeedCategory("transport", R.string.book_seed_transport, "directions_bus", "blue", Direction.EXPENSE),
        SeedCategory("housing", R.string.book_seed_housing, "home", "brown", Direction.EXPENSE),
        SeedCategory("clothing", R.string.book_seed_clothing, "checkroom", "purple", Direction.EXPENSE),
        SeedCategory("communication", R.string.book_seed_communication, "smartphone", "teal", Direction.EXPENSE),
        SeedCategory("health", R.string.book_seed_health, "medical_services", "red", Direction.EXPENSE),
        SeedCategory("gifts", R.string.book_seed_gifts, "card_giftcard", "pink", Direction.EXPENSE),
        SeedCategory("entertainment", R.string.book_seed_entertainment, "sports_esports", "deep_purple", Direction.EXPENSE),
        SeedCategory("salary", R.string.book_seed_salary, "work", "green", Direction.INCOME),
        SeedCategory("bonus", R.string.book_seed_bonus, "star", "amber", Direction.INCOME),
        SeedCategory(
            "transfer_fee",
            R.string.book_seed_transfer_fee,
            "swap_horiz",
            "default",
            Direction.EXPENSE,
            CategoryRole.TRANSFER_FEE,
        ),
        SeedCategory(
            "debt_write_off_expense",
            R.string.book_seed_debt_write_off_expense,
            "receipt",
            "wine",
            Direction.EXPENSE,
            CategoryRole.DEBT_WRITE_OFF_EXPENSE,
        ),
        SeedCategory(
            "debt_write_off_income",
            R.string.book_seed_debt_write_off_income,
            "volunteer_activism",
            "green",
            Direction.INCOME,
            CategoryRole.DEBT_WRITE_OFF_INCOME,
        ),
    )

    @Composable
    fun templates(): List<Template> = categories.map { item ->
        Template(
            key = item.key,
            name = stringResource(item.nameRes),
            icon = item.iconKey,
            color = item.colorKey,
            direction = item.direction,
            role = item.role,
        )
    }

    @Composable
    fun accountNames(): List<String> = listOf(
        stringResource(R.string.book_account_cash),
        stringResource(R.string.book_account_card),
    )
}
