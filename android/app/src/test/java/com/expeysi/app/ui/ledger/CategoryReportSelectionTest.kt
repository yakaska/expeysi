package com.expeysi.app.ui.ledger

import androidx.compose.runtime.saveable.SaverScope
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.CategoryTotal
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class CategoryReportSelectionTest {

    private val salary = UUID.randomUUID()
    private val rent = UUID.randomUUID()
    private val groceries = UUID.randomUUID()
    private val entertainment = UUID.randomUUID()
    private val today = LocalDate.of(2026, 12, 27)

    private fun summary(
        id: UUID,
        name: String,
        direction: Direction,
        archived: Boolean = false,
    ) = CategorySummary(
        id = id,
        name = name,
        direction = direction,
        role = CategoryRole.NONE,
        iconKey = "restaurant",
        colorKey = "orange",
        archived = archived,
        used = true,
    )

    private fun total(id: UUID, direction: Direction, currency: String, major: Long) = CategoryTotal(id, direction, currency, major * LEDGER_SCALE)

    private fun categories() = listOf(
        summary(salary, "Зарплата", Direction.INCOME),
        summary(rent, "Аренда", Direction.EXPENSE),
        summary(groceries, "Продукты", Direction.EXPENSE),
        summary(entertainment, "Развлечения", Direction.EXPENSE),
    )

    private fun controlTotals() = listOf(
        total(salary, Direction.INCOME, "VND", 30_000_000),
        total(rent, Direction.EXPENSE, "VND", 12_000_000),
        total(groceries, Direction.EXPENSE, "VND", 5_500_000),
        total(entertainment, Direction.EXPENSE, "VND", 2_000_000),
        total(groceries, Direction.EXPENSE, "USD", 100),
    )

    @Test
    fun `control example vnd and usd keep selected categories and ignore unselected entertainment`() {
        val selected = setOf(salary, rent, groceries)
        val vnd = selectedCategoriesResult(controlTotals(), selected, categories(), "VND")
        assertEquals(30_000_000L * LEDGER_SCALE, vnd.incomeMinor)
        assertEquals(17_500_000L * LEDGER_SCALE, vnd.expenseMinor)
        assertEquals(12_500_000L * LEDGER_SCALE, vnd.netMinor)
        assertEquals(SelectedCategoriesScenario.BOTH, vnd.scenario)

        val usd = selectedCategoriesResult(controlTotals(), selected, categories(), "USD")
        assertEquals(0L, usd.incomeMinor)
        assertEquals(100L * LEDGER_SCALE, usd.expenseMinor)
        assertEquals(-100L * LEDGER_SCALE, usd.netMinor)
        assertEquals(SelectedCategoriesScenario.BOTH, usd.scenario)
        assertFalse(entertainment in selected)
    }

    @Test
    fun `scenario follows selected category types even without operations`() {
        val expenseOnly = selectedCategoriesResult(
            totals = emptyList(),
            selectedCategoryIds = setOf(rent),
            categories = categories(),
            currency = "VND",
        )
        assertEquals(SelectedCategoriesScenario.EXPENSE_ONLY, expenseOnly.scenario)
        assertEquals(0L, expenseOnly.netMinor)

        val incomeOnly = selectedCategoriesResult(
            totals = listOf(total(salary, Direction.INCOME, "VND", 10)),
            selectedCategoryIds = setOf(salary),
            categories = categories(),
            currency = "VND",
        )
        assertEquals(SelectedCategoriesScenario.INCOME_ONLY, incomeOnly.scenario)
        assertEquals(10L * LEDGER_SCALE, incomeOnly.netMinor)

        val bothButIncomeEmpty = selectedCategoriesResult(
            totals = listOf(total(rent, Direction.EXPENSE, "VND", 10)),
            selectedCategoryIds = setOf(salary, rent),
            categories = categories(),
            currency = "VND",
        )
        assertEquals(SelectedCategoriesScenario.BOTH, bothButIncomeEmpty.scenario)
        assertEquals(0L, bothButIncomeEmpty.incomeMinor)
        assertEquals(-10L * LEDGER_SCALE, bothButIncomeEmpty.netMinor)
    }

    @Test
    fun `expense magnitude is not double negated and zero has no sign`() {
        val result = selectedCategoriesResult(
            totals = listOf(
                CategoryTotal(rent, Direction.EXPENSE, "VND", -(17_500_000L * LEDGER_SCALE)),
            ),
            selectedCategoryIds = setOf(rent),
            categories = categories(),
            currency = "VND",
        )
        assertEquals(17_500_000L * LEDGER_SCALE, result.expenseMinor)
        assertEquals(-17_500_000L * LEDGER_SCALE, result.netMinor)
        assertTrue(signedMoney(result.netMinor, "VND").startsWith("−"))
        assertFalse(signedMoney(result.netMinor, "VND").startsWith("−−"))

        val zeroText = signedMoney(0L, "VND")
        assertEquals(MoneyText.money(0L, "VND"), zeroText)
        assertFalse(zeroText.startsWith("+"))
        assertFalse(zeroText.startsWith("−"))
    }

    @Test
    fun `large amounts stay exact long arithmetic`() {
        val large = 9_000_000_000_000_000L
        val result = selectedCategoriesResult(
            totals = listOf(
                CategoryTotal(salary, Direction.INCOME, "VND", large),
                CategoryTotal(rent, Direction.EXPENSE, "VND", 250_000_000_000_000L),
            ),
            selectedCategoryIds = setOf(salary, rent),
            categories = categories(),
            currency = "VND",
        )
        assertEquals(large, result.incomeMinor)
        assertEquals(250_000_000_000_000L, result.expenseMinor)
        assertEquals(large - 250_000_000_000_000L, result.netMinor)
    }

    @Test
    fun `breakdown is sorted by amount and never uses net total as denominator`() {
        val selected = setOf(salary, rent, groceries, entertainment)
        val totals = controlTotals() + CategoryTotal(entertainment, Direction.EXPENSE, "VND", 0L)

        val income = categoryBreakdown(totals, Direction.INCOME, selected, "VND")
        assertEquals(listOf(salary), income.items.map { it.categoryId })
        assertEquals(10_000, income.items.single().percentHundredths)
        assertEquals(1f, income.items.single().fraction)
        assertTrue(income.sharesValid)

        val expense = categoryBreakdown(totals, Direction.EXPENSE, selected, "VND")
        assertEquals(listOf(rent, groceries, entertainment), expense.items.map { it.categoryId })
        assertEquals(listOf(12_000_000L, 5_500_000L, 2_000_000L), expense.items.map { it.amountMinor / LEDGER_SCALE })
        assertEquals(10_000, expense.items.sumOf { it.percentHundredths ?: 0 })
        assertEquals(1f, expense.items.sumOf { it.fraction?.toDouble() ?: 0.0 }.toFloat(), 0.0001f)
        assertTrue(expense.items.first().percentHundredths!! > expense.items.last().percentHundredths!!)
        assertTrue(expense.items.none { it.categoryId == salary })
        assertTrue(expense.items.none { it.amountMinor == 100L * LEDGER_SCALE })
    }

    @Test
    fun `breakdown excludes zero categories and keeps income and expense blocks separate`() {
        val zero = summary(entertainment, "Развлечения", Direction.EXPENSE)
        val selected = setOf(salary, rent, groceries, entertainment)
        val totals = listOf(
            total(salary, Direction.INCOME, "VND", 100),
            total(rent, Direction.EXPENSE, "VND", 100),
            CategoryTotal(groceries, Direction.EXPENSE, "VND", 0L),
        )
        val result = selectedCategoriesResult(totals, selected, categories() + zero, "VND")
        assertEquals(0L, result.netMinor)
        assertEquals(SelectedCategoriesScenario.BOTH, result.scenario)

        val income = categoryBreakdown(totals, Direction.INCOME, selected, "VND")
        val expense = categoryBreakdown(totals, Direction.EXPENSE, selected, "VND")
        assertEquals(listOf(salary), income.items.map { it.categoryId })
        assertEquals(listOf(rent), expense.items.map { it.categoryId })
        assertEquals(10_000, income.items.single().percentHundredths)
        assertEquals(10_000, expense.items.single().percentHundredths)
        assertTrue(expense.items.none { it.categoryId == groceries })
    }

    @Test
    fun `negative amounts inside distribution hide proportions but keep actual amounts`() {
        val totals = listOf(
            CategoryTotal(rent, Direction.EXPENSE, "VND", 100L * LEDGER_SCALE),
            CategoryTotal(groceries, Direction.EXPENSE, "VND", -20L * LEDGER_SCALE),
        )
        val breakdown = categoryBreakdown(totals, Direction.EXPENSE, setOf(rent, groceries), "VND")
        assertFalse(breakdown.sharesValid)
        assertEquals(listOf(rent, groceries), breakdown.items.map { it.categoryId })
        assertEquals(listOf(100L * LEDGER_SCALE, -20L * LEDGER_SCALE), breakdown.items.map { it.amountMinor })
        assertTrue(breakdown.items.all { it.percentHundredths == null && it.fraction == null })
    }

    @Test
    fun `more than three categories keep all items in breakdown for the bar`() {
        val extra = List(4) { UUID.randomUUID() }
        val ids = listOf(rent, groceries, entertainment) + extra
        val totals = ids.mapIndexed { index, id ->
            CategoryTotal(id, Direction.EXPENSE, "VND", (index + 1) * LEDGER_SCALE)
        }
        val breakdown = categoryBreakdown(totals, Direction.EXPENSE, ids.toSet(), "VND")
        assertEquals(7, breakdown.items.size)
        assertEquals(ids.reversed().take(4), breakdown.items.map { it.categoryId }.take(4))
        assertEquals(7 * 8 / 2 * LEDGER_SCALE, breakdown.totalMinor)
        assertEquals(10_000, breakdown.items.sumOf { it.percentHundredths ?: 0 })
        assertTrue(breakdown.sharesValid)
    }

    @Test
    fun `visibility filter and search never change selection or totals`() {
        val state = initialCategoryReportFlow(UUID.randomUUID(), today)
            .enterSelection()
            .toggleCategory(salary)
            .toggleCategory(rent)
            .setListFilter(CategoryReportListFilter.EXPENSE)
            .setCategoryQuery("арен")

        assertEquals(setOf(salary, rent), state.selectedCategoryIds)
        val visible = categorySelectionSections(
            categories = categories(),
            filter = state.listFilter,
            query = state.query,
        )
        assertEquals(1, visible.size)
        assertEquals(listOf(rent), visible.single().categories.map { it.id })
        assertFalse(salary in visible.single().categories.map { it.id })
        assertEquals(setOf(salary, rent), state.selectedCategoryIds)

        val totals = selectedCategoriesResult(controlTotals(), state.selectedCategoryIds, categories(), "VND")
        assertEquals(18_000_000L * LEDGER_SCALE, totals.netMinor)

        val incomeState = state.setListFilter(CategoryReportListFilter.INCOME).setCategoryQuery("")
        assertEquals(setOf(salary, rent), incomeState.selectedCategoryIds)
        val incomeVisible = categorySelectionSections(categories(), incomeState.listFilter, incomeState.query)
        assertEquals(listOf(salary), incomeVisible.single().categories.map { it.id })
    }

    @Test
    fun `same category names are distinguished by stable id`() {
        val first = summary(UUID.randomUUID(), "Продукты", Direction.EXPENSE)
        val second = summary(UUID.randomUUID(), "Продукты", Direction.EXPENSE)
        val income = summary(UUID.randomUUID(), "Продукты", Direction.INCOME)
        val all = listOf(first, second, income)
        val state = initialCategoryReportFlow(UUID.randomUUID(), today)
            .enterSelection()
            .toggleCategory(first.id)

        assertEquals(setOf(first.id), state.selectedCategoryIds)
        val expenseSections = categorySelectionSections(all, CategoryReportListFilter.EXPENSE, "продукты")
        assertEquals(setOf(first.id, second.id), expenseSections.single().categories.map { it.id }.toSet())
        val incomeSections = categorySelectionSections(all, CategoryReportListFilter.INCOME, "продукты")
        assertEquals(listOf(income.id), incomeSections.single().categories.map { it.id })
        assertNotEquals(first.id, income.id)
    }

    @Test
    fun `selection flow preserves selection across period changes and result roundtrip`() {
        val initial = initialCategoryReportFlow(UUID.randomUUID(), today)
        assertEquals(HistoryPeriod.MONTH.name, initial.currentPreset)
        assertEquals(LocalDate.of(2026, 12, 1), initial.currentFirst)
        assertEquals(today, initial.currentLast)

        val entered = initial.enterSelection()
        assertEquals(CategoryReportMode.SELECTION, entered.mode)
        assertEquals(CategoryReportListFilter.ALL, entered.listFilter)

        val selected = entered.toggleCategory(salary).toggleCategory(rent).toggleCategory(groceries)
        assertEquals(3, selected.selectedCategoryIds.size)
        assertEquals(CategoryReportMode.SELECTION, selected.mode)

        val year = selected.selectReportPreset(HistoryPeriod.YEAR, today)
        assertEquals(setOf(salary, rent, groceries), year.selectedCategoryIds)
        assertEquals(CategoryReportListFilter.ALL, year.listFilter)

        val custom = year.selectReportRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
        assertEquals("", custom.currentPreset)
        assertEquals(setOf(salary, rent, groceries), custom.selectedCategoryIds)
        assertEquals(LocalDate.of(2025, 12, 1), custom.compareFirst)

        val result = custom.showResult()
        assertEquals(CategoryReportMode.RESULT, result.mode)
        val back = result.backFromResult()
        assertEquals(CategoryReportMode.SELECTION, back.mode)
        assertEquals(setOf(salary, rent, groceries), back.selectedCategoryIds)
        assertEquals(custom.listFilter, back.listFilter)
        assertEquals(custom.query, back.query)
        assertEquals(custom.currentFirst, back.currentFirst)
        assertEquals(custom.currentLast, back.currentLast)
    }

    @Test
    fun `removing last selected category reopens selection and reset stays in selection`() {
        val initial = initialCategoryReportFlow(UUID.randomUUID(), today)
        val one = initial.enterSelection().toggleCategory(salary)
        assertEquals(initial.enterSelection().mode, one.mode)
        assertEquals(CategoryReportMode.SELECTION, initial.enterSelection().showResult().mode)

        val result = one.showResult()
        assertEquals(CategoryReportMode.RESULT, result.mode)
        val empty = result.removeSelectedCategory(salary)
        assertEquals(CategoryReportMode.SELECTION, empty.mode)
        assertTrue(empty.selectedCategoryIds.isEmpty())

        val two = initial.enterSelection().toggleCategory(salary).toggleCategory(rent).showResult()
        val remaining = two.removeSelectedCategory(salary)
        assertEquals(CategoryReportMode.RESULT, remaining.mode)
        assertEquals(setOf(rent), remaining.selectedCategoryIds)

        val reset = two.clearSelection()
        assertEquals(CategoryReportMode.RESULT, reset.mode)
        assertTrue(reset.selectedCategoryIds.isEmpty())
        assertEquals(CategoryReportMode.REPORT, two.exitSelection().mode)
        assertTrue(two.exitSelection().selectedCategoryIds.isEmpty())
        assertEquals(CategoryReportListFilter.ALL, two.exitSelection().listFilter)
        assertEquals("", two.exitSelection().query)
    }

    @Test
    fun `reset clears selection while edit from result keeps it`() {
        val selected = initialCategoryReportFlow(UUID.randomUUID(), today)
            .enterSelection()
            .toggleCategory(salary)
            .toggleCategory(rent)
            .setListFilter(CategoryReportListFilter.INCOME)
            .setCategoryQuery("зар")
            .showResult()
        val editing = selected.editSelection()
        assertEquals(CategoryReportMode.SELECTION, editing.mode)
        assertEquals(setOf(salary, rent), editing.selectedCategoryIds)
        assertEquals(CategoryReportListFilter.INCOME, editing.listFilter)
        assertEquals("зар", editing.query)
        val cleared = editing.clearSelection()
        assertEquals(CategoryReportMode.SELECTION, cleared.mode)
        assertTrue(cleared.selectedCategoryIds.isEmpty())
    }

    @Test
    fun `any number of categories can be selected including all`() {
        val ids = List(120) { UUID.randomUUID() }
        val all = ids.fold(initialCategoryReportFlow(UUID.randomUUID(), today).enterSelection()) { state, id ->
            state.toggleCategory(id)
        }
        assertEquals(ids.toSet(), all.selectedCategoryIds)
        assertEquals(CategoryReportMode.SELECTION, all.mode)
        val toggledBack = all.toggleCategory(ids.first())
        assertEquals(ids.size - 1, toggledBack.selectedCategoryIds.size)
        assertEquals(CategoryReportMode.RESULT, toggledBack.showResult().mode)
    }

    @Test
    fun `flow saver round trips selection list filter period and mode`() {
        val original = initialCategoryReportFlow(UUID.randomUUID(), today)
            .enterSelection(rent)
            .toggleCategory(salary)
            .setListFilter(CategoryReportListFilter.INCOME)
            .setCategoryQuery("зар, плата")
            .selectReportRange(LocalDate.of(2025, 3, 1), LocalDate.of(2026, 1, 31))
            .chooseReportPreviousMode(CategoryReportPreviousMode.YEAR_AGO)
            .showResult()
        val scope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }
        val saved = with(CategoryReportFlowSaver) { with(scope) { save(original) } }
        val restored = saved?.let { CategoryReportFlowSaver.restore(it) }
        assertEquals(original, restored)
    }

    private companion object {
        const val LEDGER_SCALE = 10_000L
    }
}
