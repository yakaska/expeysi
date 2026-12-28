package com.expeysi.app.ui.ledger

import androidx.compose.runtime.saveable.listSaver
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.domain.ComparisonPeriods
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.core.ledger.Direction
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/** Режимы одного экрана отчёта: сравнение, выбор набора и детализация выбора. */
internal enum class CategoryReportMode { REPORT, SELECTION, RESULT }

/** Переключатель видимости списка выбора; на выбранный набор и расчёт не влияет. */
internal enum class CategoryReportListFilter { ALL, EXPENSE, INCOME }

internal enum class CategoryReportPreviousMode { PREVIOUS, YEAR_AGO, CUSTOM }

/**
 * Единое состояние отчёта по категориям и его продолжений (выбор и результат).
 * Хранится в rememberSaveable родительского экрана книги, поэтому переживает
 * переходы к правке операции и пересоздание Activity.
 */
internal data class CategoryReportFlowState(
    val bookId: UUID? = null,
    val mode: CategoryReportMode = CategoryReportMode.REPORT,
    val selectedCategoryIds: Set<UUID> = emptySet(),
    val listFilter: CategoryReportListFilter = CategoryReportListFilter.ALL,
    val query: String = "",
    val currentPreset: String = HistoryPeriod.MONTH.name,
    val currentFirst: LocalDate? = null,
    val currentLast: LocalDate? = null,
    val previousMode: CategoryReportPreviousMode = CategoryReportPreviousMode.PREVIOUS,
    val compareFirst: LocalDate? = null,
    val compareLast: LocalDate? = null,
    val selectionEpoch: Int = 0,
) {
    val presetOrNull: HistoryPeriod?
        get() = currentPreset.takeIf { it.isNotBlank() }?.let { name ->
            runCatching { HistoryPeriod.valueOf(name) }.getOrNull()
        }
}

internal fun initialCategoryReportFlow(bookId: UUID, today: LocalDate): CategoryReportFlowState {
    val current = ComparisonPeriods.periodFor(HistoryPeriod.MONTH, today, today)
        ?: error("Месячный период не рассчитан")
    val previous = ComparisonPeriods.previous(current.first, current.last, HistoryPeriod.MONTH) ?: current
    return CategoryReportFlowState(
        bookId = bookId,
        currentFirst = current.first,
        currentLast = current.last,
        compareFirst = previous.first,
        compareLast = previous.last,
    )
}

internal fun CategoryReportFlowState.enterSelection(initialCategoryId: UUID? = null): CategoryReportFlowState = copy(
    mode = CategoryReportMode.SELECTION,
    selectedCategoryIds = setOfNotNull(initialCategoryId),
    listFilter = CategoryReportListFilter.ALL,
    query = "",
    selectionEpoch = selectionEpoch + 1,
)

/** Закрытие режима выбора возвращает обычный отчёт и очищает набор. */
internal fun CategoryReportFlowState.exitSelection(): CategoryReportFlowState = copy(
    mode = CategoryReportMode.REPORT,
    selectedCategoryIds = emptySet(),
    listFilter = CategoryReportListFilter.ALL,
    query = "",
)

/** Повторное открытие списка категорий из результата сохраняет выбор и фильтры. */
internal fun CategoryReportFlowState.editSelection(): CategoryReportFlowState = copy(mode = CategoryReportMode.SELECTION)

internal fun CategoryReportFlowState.backFromResult(): CategoryReportFlowState = copy(mode = CategoryReportMode.SELECTION)

internal fun CategoryReportFlowState.showResult(): CategoryReportFlowState = if (selectedCategoryIds.isEmpty()) this else copy(mode = CategoryReportMode.RESULT)

internal fun CategoryReportFlowState.toggleCategory(id: UUID): CategoryReportFlowState = copy(
    selectedCategoryIds = if (id in selectedCategoryIds) selectedCategoryIds - id else selectedCategoryIds + id,
)

internal fun CategoryReportFlowState.clearSelection(): CategoryReportFlowState = copy(selectedCategoryIds = emptySet())

/**
 * Удаление категории с экрана результата. Удаление последней категории
 * возвращает в интерфейс выбора с пустым набором.
 */
internal fun CategoryReportFlowState.removeSelectedCategory(id: UUID): CategoryReportFlowState {
    val remaining = selectedCategoryIds - id
    return if (remaining.isEmpty()) {
        copy(mode = CategoryReportMode.SELECTION, selectedCategoryIds = remaining)
    } else {
        copy(selectedCategoryIds = remaining)
    }
}

/** Переключатель «Все / Расходы / Доходы» меняет только видимость списка. */
internal fun CategoryReportFlowState.setListFilter(filter: CategoryReportListFilter): CategoryReportFlowState = copy(listFilter = filter)

internal fun CategoryReportFlowState.setCategoryQuery(query: String): CategoryReportFlowState = copy(query = query)

internal fun CategoryReportFlowState.selectReportPreset(
    preset: HistoryPeriod,
    today: LocalDate,
): CategoryReportFlowState {
    val period = ComparisonPeriods.periodFor(preset, today, today)
    return copy(
        currentPreset = preset.name,
        currentFirst = period?.first,
        currentLast = period?.last,
    ).recalculatePreviousFor(preset)
}

internal fun CategoryReportFlowState.selectReportRange(
    start: LocalDate,
    endInclusive: LocalDate,
): CategoryReportFlowState = copy(
    currentPreset = "",
    currentFirst = start,
    currentLast = endInclusive,
).recalculatePreviousFor(null)

internal fun CategoryReportFlowState.shiftReportPeriod(
    step: Int,
    today: LocalDate,
): CategoryReportFlowState {
    val preset = presetOrNull ?: return this
    val first = currentFirst ?: return this
    val period = ComparisonPeriods.shiftPeriod(preset, first, step, today) ?: return this
    return copy(currentFirst = period.first, currentLast = period.last).recalculatePreviousFor(preset)
}

internal fun CategoryReportFlowState.chooseReportPreviousMode(
    mode: CategoryReportPreviousMode,
): CategoryReportFlowState = copy(previousMode = mode).recalculatedForMode()

private fun CategoryReportFlowState.recalculatePreviousFor(preset: HistoryPeriod?): CategoryReportFlowState = when (previousMode) {
    CategoryReportPreviousMode.PREVIOUS -> ComparisonPeriods.previous(currentFirst, currentLast, preset)
    CategoryReportPreviousMode.YEAR_AGO -> ComparisonPeriods.yearAgo(currentFirst, currentLast)
    CategoryReportPreviousMode.CUSTOM -> null
}.let { period ->
    if (previousMode == CategoryReportPreviousMode.CUSTOM) {
        this
    } else {
        copy(compareFirst = period?.first, compareLast = period?.last)
    }
}

private fun CategoryReportFlowState.recalculatedForMode(): CategoryReportFlowState = when (previousMode) {
    CategoryReportPreviousMode.PREVIOUS -> recalculatePreviousFor(presetOrNull)
    CategoryReportPreviousMode.YEAR_AGO -> recalculatePreviousFor(presetOrNull)
    CategoryReportPreviousMode.CUSTOM -> this
}

internal data class CategorySelectionSection(
    val direction: Direction,
    val categories: List<CategorySummary>,
)

/**
 * Секции списка выбора: сначала расходы, затем доходы. Фильтр типа и поиск
 * влияют только на видимые строки; архивные категории остаются доступны.
 */
internal fun categorySelectionSections(
    categories: List<CategorySummary>,
    filter: CategoryReportListFilter,
    query: String,
): List<CategorySelectionSection> {
    val needle = query.trim()
    val matching = categories.asSequence()
        .filter { category ->
            when (filter) {
                CategoryReportListFilter.ALL -> true
                CategoryReportListFilter.EXPENSE -> category.direction == Direction.EXPENSE
                CategoryReportListFilter.INCOME -> category.direction == Direction.INCOME
            }
        }
        .filter { category ->
            needle.isEmpty() || category.name.contains(needle, ignoreCase = true)
        }
        .toList()
    return listOf(Direction.EXPENSE, Direction.INCOME).mapNotNull { direction ->
        matching.filter { it.direction == direction }
            .sortedWith(
                compareBy<CategorySummary>(
                    { it.name.lowercase(Locale.getDefault()) },
                    { it.id },
                ),
            )
            .takeIf { it.isNotEmpty() }
            ?.let { CategorySelectionSection(direction, it) }
    }
}

/**
 * Устойчивый к пересозданию Activity saver единого состояния отчёта.
 * Все поля кодируются строками, чтобы не зависеть от Parcelable-типов.
 */
internal val CategoryReportFlowSaver = listSaver<CategoryReportFlowState, String>(
    save = { state ->
        listOf(
            "v1",
            state.bookId?.toString().orEmpty(),
            state.mode.name,
            state.selectedCategoryIds.joinToString(",") { it.toString() },
            state.listFilter.name,
            state.query,
            state.currentPreset,
            state.currentFirst?.toString().orEmpty(),
            state.currentLast?.toString().orEmpty(),
            state.previousMode.name,
            state.compareFirst?.toString().orEmpty(),
            state.compareLast?.toString().orEmpty(),
            state.selectionEpoch.toString(),
        )
    },
    restore = { values ->
        if (values.size != 13 || values[0] != "v1") return@listSaver null
        CategoryReportFlowState(
            bookId = values[1].takeIf { it.isNotEmpty() }?.let { runCatching { UUID.fromString(it) }.getOrNull() },
            mode = runCatching { CategoryReportMode.valueOf(values[2]) }
                .getOrDefault(CategoryReportMode.REPORT),
            selectedCategoryIds = values[3]
                .split(',')
                .filter { it.isNotEmpty() }
                .mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }
                .toSet(),
            listFilter = runCatching { CategoryReportListFilter.valueOf(values[4]) }
                .getOrDefault(CategoryReportListFilter.ALL),
            query = values[5],
            currentPreset = values[6],
            currentFirst = values[7].takeIf { it.isNotEmpty() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            currentLast = values[8].takeIf { it.isNotEmpty() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            previousMode = runCatching { CategoryReportPreviousMode.valueOf(values[9]) }
                .getOrDefault(CategoryReportPreviousMode.PREVIOUS),
            compareFirst = values[10].takeIf { it.isNotEmpty() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            compareLast = values[11].takeIf { it.isNotEmpty() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            selectionEpoch = values[12].toIntOrNull() ?: 0,
        )
    },
)
