package com.expeysi.app.ui.analysis

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.SelectedBalanceStore
import com.expeysi.app.data.analysis.AnalysisAccount
import com.expeysi.app.data.analysis.AnalysisRepository
import com.expeysi.app.data.analysis.CategorySummary
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.domain.TxType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * Готовое состояние экрана «Анализ финансов»; отображение от него зависит,
 * а не от бэкенда. Отчёт всегда в рамках одного выбранного баланса.
 */
data class AnalysisUiState(
    val balanceId: String? = null,
    val type: TxType = TxType.EXPENSE,
    /** Третий выбор шапки «Долги»: вместо сводки категорий — отчёт по контрагентам. */
    val isDebts: Boolean = false,
    val period: AnalysisPeriod = AnalysisPeriod(month = YearMonth.now()),
    val accounts: List<AnalysisAccount> = emptyList(),
    /** Применённая фильтрация счетов; null — все счета баланса. */
    val selectedAccountIds: Set<String>? = null,
    /** Черновик фильтрации в открытой шторке. */
    val filterDraft: Set<String>? = null,
    val filtersOpen: Boolean = false,
    val periodPickerOpen: Boolean = false,
    val summary: CategorySummary? = null,
    /** Самая ранняя операция баланса: управляет стрелкой «предыдущий период». */
    val earliestMillis: Long? = null,
    val isRefreshing: Boolean = false,
    val isError: Boolean = false,
    val expanded: Boolean = false,
) {
    /** Баланса нет: вместо отчёта — статусный экран. */
    val isBalanceMissing: Boolean
        get() = balanceId == null

    /** Первое открытие без данных: вместо контента — скелетоны. */
    val isFirstLoad: Boolean
        get() = summary == null && !isError && !isBalanceMissing

    /** Фильтр реально ограничивает счета: выбрано подмножество, а не все. */
    val isFilterActive: Boolean
        get() {
            val selected = selectedAccountIds ?: return false
            return accounts.any { it.id !in selected }
        }
}

/** Семантика выбора счетов: null означает «все счета». */
object AccountSelection {

    /**
     * Переключение одного счёта. Со «всех счетов» первый тап выбирает его;
     * дальше набор меняется как есть — схлопывания в «все счета» и обратно нет,
     * чтобы выбор не менялся без действий пользователя.
     */
    fun toggle(current: Set<String>?, id: String): Set<String> {
        if (current == null) return setOf(id)
        return if (id in current) current - id else current + id
    }
}

@HiltViewModel
class AnalysisViewModel @Inject constructor(
    private val repository: AnalysisRepository,
    private val selectedBalanceStore: SelectedBalanceStore,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val zone: ZoneId = ZoneId.systemDefault()
    private val currentMonth: YearMonth = YearMonth.now(zone)

    /** Скользящее окно из nav-аргумента: переход с карточки «Расходы по категориям» на главном экране. */
    private val navSlidingDays: Int? = savedStateHandle
        .get<Int>(KEY_NAV_DAYS)
        ?.takeIf { it in SLIDING_DAYS }

    private val _uiState = MutableStateFlow(
        AnalysisUiState(
            period = restorePeriod()
                ?: navSlidingDays?.let(::slidingDaysPeriod)
                ?: AnalysisPeriod(month = currentMonth),
            type = restoreType(),
            isDebts = savedStateHandle.get<Boolean>(KEY_DEBTS) ?: false,
            selectedAccountIds = parseAccountIds(savedStateHandle.get<String>(KEY_ACCOUNTS)),
            expanded = savedStateHandle.get<Boolean>(KEY_EXPANDED) ?: false,
        ),
    )
    val uiState: StateFlow<AnalysisUiState> = _uiState.asStateFlow()

    private var job: Job? = null

    init {
        selectedBalanceStore.selectedId
            .onEach { balanceId -> onBalanceChanged(balanceId) }
            .launchIn(viewModelScope)
    }

    fun selectType(type: TxType) {
        val current = _uiState.value
        if (!current.isDebts && current.type == type) return
        _uiState.update { it.copy(isDebts = false, type = type) }
        persistPeriod()
        reload(showScrim = false)
    }

    /** Выбор третьей карточки шапки «Долги»: отчёт по контрагентам вместо сводки;
     * тип расход/доход сохраняется для возврата.
     */
    fun selectDebts() {
        if (_uiState.value.isDebts) return
        _uiState.update { it.copy(isDebts = true) }
        persistPeriod()
        reload(showScrim = false)
    }

    fun shiftPeriod(delta: Int) {
        val period = _uiState.value.period
        val next = period.shiftedBy(delta) ?: return
        val now = ZonedDateTime.now(zone)
        // Свайп дублирует клики по стрелкам, поэтому ограничение «вперёд» то же.
        if (delta > 0 && !period.hasNext(now, zone)) return
        _uiState.update { it.copy(period = next) }
        persistPeriod()
        reload(showScrim = false)
    }

    fun openPeriodPicker() {
        _uiState.update { it.copy(periodPickerOpen = true) }
    }

    fun closePeriodPicker() {
        _uiState.update { it.copy(periodPickerOpen = false) }
    }

    fun selectPeriod(value: HistoryPeriod) {
        val next = when (value) {
            HistoryPeriod.MONTH -> AnalysisPeriod(month = currentMonth)
            HistoryPeriod.ALL -> AnalysisPeriod(kind = AnalysisPeriodKind.SLIDING, sliding = value)
            else -> AnalysisPeriod(
                kind = AnalysisPeriodKind.CALENDAR,
                unit = value,
                anchor = LocalDate.now(zone),
            )
        }
        _uiState.update { it.copy(period = next, periodPickerOpen = false) }
        persistPeriod()
        reload()
    }

    fun selectRange(start: LocalDate, endInclusive: LocalDate) {
        val range = DateRangeFilter.ofDays(start, endInclusive, zone)
        _uiState.update {
            it.copy(
                period = AnalysisPeriod(kind = AnalysisPeriodKind.RANGE, range = range),
                periodPickerOpen = false,
            )
        }
        persistPeriod()
        reload()
    }

    fun toggleExpanded() {
        _uiState.update { it.copy(expanded = !it.expanded) }
        persistPeriod()
    }

    fun openFilters() {
        _uiState.update { it.copy(filtersOpen = true, filterDraft = it.selectedAccountIds) }
    }

    fun closeFilters() {
        _uiState.update { it.copy(filtersOpen = false, filterDraft = null) }
    }

    fun toggleDraftAccount(accountId: String) {
        if (_uiState.value.accounts.isEmpty()) return
        val updated = AccountSelection.toggle(_uiState.value.filterDraft, accountId)
        _uiState.update { it.copy(filterDraft = updated) }
    }

    fun selectAllDraftAccounts() {
        _uiState.update { it.copy(filterDraft = null) }
    }

    fun resetDraft() {
        _uiState.update { it.copy(filterDraft = it.selectedAccountIds) }
    }

    fun applyFilters() {
        val current = _uiState.value
        val draft = current.filterDraft
        _uiState.update {
            it.copy(filtersOpen = false, filterDraft = null, selectedAccountIds = draft)
        }
        persistPeriod()
        if (draft != current.selectedAccountIds) reload()
    }

    fun retry() {
        reload()
    }

    /** Смена баланса на главном экране: перезагрузка и сброс выбора счетов. */
    private fun onBalanceChanged(balanceId: String?) {
        if (_uiState.value.balanceId == balanceId) return
        _uiState.update {
            it.copy(
                balanceId = balanceId,
                accounts = emptyList(),
                selectedAccountIds = null,
                filterDraft = null,
                filtersOpen = false,
            )
        }
        savedStateHandle[KEY_ACCOUNTS] = ""
        reload()
    }

    /**
     * Перезагрузка отчёта; скрим затемняет контент только при смене периода,
     * фильтров или баланса — листание периодов и смена типа идут без него,
     * диаграмма сама анимирует старые данные в новые.
     */
    private fun reload(showScrim: Boolean = true) {
        job?.cancel()
        val snapshot = _uiState.value
        if (snapshot.balanceId == null) {
            _uiState.update { it.copy(summary = null, isRefreshing = false, isError = false) }
            return
        }
        val initial = snapshot.summary == null
        if (initial) {
            _uiState.update { it.copy(isError = false) }
        } else {
            // Скрим не накрывает режим долгов: его загрузку показывает сам отчёт.
            _uiState.update { it.copy(isRefreshing = showScrim && !snapshot.isDebts, isError = false) }
        }
        val params = _uiState.value
        val (startMillis, endMillisExclusive) = params.period.bounds(ZonedDateTime.now(zone), zone)
        job = viewModelScope.launch {
            val result = runCatching {
                val accounts = params.accounts.ifEmpty {
                    try {
                        repository.accounts(params.balanceId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        emptyList()
                    }
                }
                // В режиме долгов категорийную сводку не считаем: отчёт по
                // контрагентам строит DebtReportViewModel, здесь нужны лишь
                // счета для шторки фильтров и ранняя операция для стрелки.
                val summary = if (params.isDebts) {
                    null
                } else {
                    repository.categorySummary(
                        balanceId = params.balanceId,
                        type = params.type,
                        startMillis = startMillis,
                        endMillisExclusive = endMillisExclusive,
                        accountIds = params.selectedAccountIds,
                    )
                }
                val earliest = repository.earliestOperationMillis(params.balanceId)
                Triple(accounts, summary, earliest)
            }
            ensureActive()
            result.fold(
                onSuccess = { (accounts, summary, earliest) ->
                    _uiState.update {
                        it.copy(
                            accounts = accounts,
                            summary = summary,
                            earliestMillis = earliest,
                            isRefreshing = false,
                            isError = false,
                        )
                    }
                },
                onFailure = { failure ->
                    if (failure is CancellationException) throw failure
                    _uiState.update { it.copy(isRefreshing = false, isError = true) }
                },
            )
        }
    }

    private fun persistPeriod() {
        val snapshot = _uiState.value
        savedStateHandle[KEY_TYPE] = snapshot.type.wire
        // Отдельный сохранённый выбор «Долги»: тип остаётся честным TxType.
        savedStateHandle[KEY_DEBTS] = snapshot.isDebts
        savedStateHandle[KEY_KIND] = when (snapshot.period.kind) {
            AnalysisPeriodKind.MONTHS -> "months"
            AnalysisPeriodKind.CALENDAR -> "calendar"
            AnalysisPeriodKind.SLIDING -> "sliding"
            AnalysisPeriodKind.RANGE -> "range"
        }
        savedStateHandle[KEY_SLIDING] = snapshot.period.sliding.name
        savedStateHandle[KEY_SLIDING_DAYS] = snapshot.period.slidingDays ?: 0
        savedStateHandle[KEY_MONTH] = snapshot.period.month.toString()
        savedStateHandle[KEY_UNIT] = snapshot.period.unit.name
        savedStateHandle[KEY_ANCHOR] = snapshot.period.anchor.toString()
        val range = snapshot.period.range
        savedStateHandle[KEY_RANGE] = range?.let { "${it.startMillis}:${it.endMillisExclusive}" } ?: ""
        // Пустой выбор (ни одного счёта) кодируется маркером, чтобы после
        // восстановления не слиться с пустой строкой «все счета» (null).
        savedStateHandle[KEY_ACCOUNTS] = snapshot.selectedAccountIds
            ?.let { ids -> if (ids.isEmpty()) ACCOUNTS_NONE else ids.joinToString(",") }
            ?: ""
        savedStateHandle[KEY_EXPANDED] = snapshot.expanded
    }

    /** Восстановление выбранного типа отчёта после смерти процесса; нет или битое значение — расход. */
    private fun restoreType(): TxType = savedStateHandle.get<String>(KEY_TYPE)?.let { TxType.fromWire(it) } ?: TxType.EXPENSE

    private fun restorePeriod(): AnalysisPeriod? {
        val month = savedStateHandle.get<String>(KEY_MONTH)
            ?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
            ?: return null
        return when (savedStateHandle.get<String>(KEY_KIND)) {
            "months" -> AnalysisPeriod(month = month)
            "calendar" -> {
                val unit = savedStateHandle.get<String>(KEY_UNIT)
                    ?.let { name -> HistoryPeriod.entries.firstOrNull { it.name == name } }
                    ?: return null
                val anchor = savedStateHandle.get<String>(KEY_ANCHOR)
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: return null
                AnalysisPeriod(kind = AnalysisPeriodKind.CALENDAR, unit = unit, anchor = anchor)
            }
            "sliding" -> {
                val sliding = savedStateHandle.get<String>(KEY_SLIDING)
                    ?.let { name -> HistoryPeriod.entries.firstOrNull { it.name == name } }
                    ?: return null
                val slidingDays = savedStateHandle.get<Int>(KEY_SLIDING_DAYS)
                    ?.takeIf { it in SLIDING_DAYS }
                AnalysisPeriod(kind = AnalysisPeriodKind.SLIDING, sliding = sliding, slidingDays = slidingDays)
            }
            "range" -> {
                val raw = savedStateHandle.get<String>(KEY_RANGE) ?: return null
                val parts = raw.split(':')
                if (parts.size != 2) return null
                val start = parts[0].toLongOrNull() ?: return null
                val end = parts[1].toLongOrNull() ?: return null
                AnalysisPeriod(kind = AnalysisPeriodKind.RANGE, range = DateRangeFilter(start, end))
            }
            else -> null
        }
    }

    private fun parseAccountIds(value: String?): Set<String>? = when {
        value == null -> null
        value == ACCOUNTS_NONE -> emptySet()
        else -> value.split(',').filter { it.isNotBlank() }.toSet().takeIf { it.isNotEmpty() }
    }

    private companion object {
        const val KEY_TYPE = "analysis_type"
        const val KEY_DEBTS = "analysis_debts"
        const val KEY_KIND = "analysis_period_kind"
        const val KEY_SLIDING = "analysis_period_sliding"
        const val KEY_SLIDING_DAYS = "analysis_period_sliding_days"
        const val KEY_NAV_DAYS = "days"
        const val KEY_MONTH = "analysis_period_month"
        const val KEY_UNIT = "analysis_period_unit"
        const val KEY_ANCHOR = "analysis_period_anchor"
        const val KEY_RANGE = "analysis_period_range"
        const val KEY_ACCOUNTS = "analysis_accounts"
        /** Пустой явный выбор счетов: отличает «ни одного счёта» от «всех счетов» (пустая строка). */
        const val ACCOUNTS_NONE = "none"
        const val KEY_EXPANDED = "analysis_expanded"
    }
}
