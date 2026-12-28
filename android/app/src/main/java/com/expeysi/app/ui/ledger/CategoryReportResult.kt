package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.domain.CategoryShares
import com.expeysi.core.ledger.Direction
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Сценарий карточки финансового результата зависит от типов выбранных категорий. */
internal enum class SelectedCategoriesScenario { INCOME_ONLY, EXPENSE_ONLY, BOTH, NONE }

/**
 * Точные суммы выборки в одной валюте. Доходы и расходы — положительные
 * величины; знак итога получается только вычитанием, не повторным минусом.
 */
internal data class SelectedCategoriesResult(
    val incomeMinor: Long,
    val expenseMinor: Long,
    val incomeSelected: Boolean,
    val expenseSelected: Boolean,
) {
    val netMinor: Long get() = incomeMinor - expenseMinor

    val scenario: SelectedCategoriesScenario
        get() = when {
            incomeSelected && expenseSelected -> SelectedCategoriesScenario.BOTH
            incomeSelected -> SelectedCategoriesScenario.INCOME_ONLY
            expenseSelected -> SelectedCategoriesScenario.EXPENSE_ONLY
            else -> SelectedCategoriesScenario.NONE
        }
}

/**
 * Суммирует итоги выбранных категорий в одной валюте. Каждый итог — уже
 * агрегат AllocationRow по категории, направлению и валюте, поэтому событие
 * с несколькими категориями не учитывается дважды. Направление для карточки
 * берётся из выбранных типов, даже если операций за период нет.
 */
internal fun selectedCategoriesResult(
    totals: List<CategoryTotal>,
    selectedCategoryIds: Set<UUID>,
    categories: List<CategorySummary>,
    currency: String,
): SelectedCategoriesResult {
    var income = 0L
    var expense = 0L
    var incomeFound = false
    var expenseFound = false
    for (row in totals) {
        if (row.categoryId !in selectedCategoryIds || row.currency != currency) continue
        when (row.direction) {
            Direction.INCOME -> {
                income += abs(row.total)
                incomeFound = true
            }
            Direction.EXPENSE -> {
                expense += abs(row.total)
                expenseFound = true
            }
        }
    }
    val selectedCategories = categories.filter { it.id in selectedCategoryIds }
    return SelectedCategoriesResult(
        incomeMinor = income,
        expenseMinor = expense,
        incomeSelected = incomeFound || selectedCategories.any { it.direction == Direction.INCOME },
        expenseSelected = expenseFound || selectedCategories.any { it.direction == Direction.EXPENSE },
    )
}

/** Одна строка распределения выбранных категорий внутри одного направления. */
internal data class CategoryBreakdownItem(
    val categoryId: UUID,
    val amountMinor: Long,
    val percentHundredths: Int?,
    val fraction: Float?,
)

/**
 * Распределение внутри направления: доли считаются только от суммы этого
 * направления, никогда от чистого итога. Нулевые категории не создают
 * сегментов. При отрицательных суммах пропорции недостоверны — показываем
 * только фактические суммы без полосы и процентов.
 */
internal data class CategoryBreakdown(
    val items: List<CategoryBreakdownItem>,
    val totalMinor: Long,
    val sharesValid: Boolean,
)

internal fun categoryBreakdown(
    totals: List<CategoryTotal>,
    direction: Direction,
    selectedCategoryIds: Set<UUID>,
    currency: String,
): CategoryBreakdown {
    val amounts = linkedMapOf<UUID, Long>()
    for (row in totals) {
        if (row.categoryId !in selectedCategoryIds || row.currency != currency || row.direction != direction) continue
        amounts[row.categoryId] = (amounts[row.categoryId] ?: 0L) + row.total
    }
    val nonzero = amounts.entries
        .filter { it.value != 0L }
        .sortedWith(
            compareByDescending<Map.Entry<UUID, Long>> { it.value }
                .thenBy { it.key.toString() },
        )
    val total = nonzero.sumOf { it.value }
    val sharesValid = nonzero.isNotEmpty() && nonzero.none { it.value < 0L } && total > 0L
    val percents = if (sharesValid) {
        CategoryShares.percentHundredths(nonzero.map { it.value })
    } else {
        emptyList()
    }
    return CategoryBreakdown(
        items = nonzero.mapIndexed { index, entry ->
            CategoryBreakdownItem(
                categoryId = entry.key,
                amountMinor = entry.value,
                percentHundredths = percents.getOrNull(index),
                fraction = percents.getOrNull(index)?.let { it / 10_000f },
            )
        },
        totalMinor = total,
        sharesValid = sharesValid,
    )
}

internal fun formatCategorySharePercent(percentHundredths: Int): String = NumberFormat.getPercentInstance(Locale.getDefault()).apply {
    minimumFractionDigits = 0
    maximumFractionDigits = 2
    roundingMode = RoundingMode.HALF_UP
}.format(BigDecimal.valueOf(percentHundredths.toLong(), 4))
