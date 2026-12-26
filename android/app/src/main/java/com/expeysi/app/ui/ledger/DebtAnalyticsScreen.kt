package com.expeysi.app.ui.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.domain.DateRangeFilter
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.domain.PeriodBounds
import com.expeysi.app.ui.analysis.AnalysisDonut
import com.expeysi.app.ui.common.RuDates
import com.expeysi.app.ui.history.PeriodSelector
import com.expeysi.app.ui.history.rangeLabel
import com.expeysi.app.ui.motion.AnimatedFinancialAmount
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.fadeThrough
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.core.ledger.DebtSide
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

/** Два представления аналитики: остатки по сторонам и динамика во времени. */
internal enum class DebtAnalyticsMode { STRUCTURE, DYNAMICS }

/**
 * Самостоятельная аналитика долгов книги. Только чтение и только реальные
 * события книги: остатки восстанавливаются моделью на конец выбранного
 * периода, динамика — накопительные остатки на границах бакетов. Валюты
 * никогда не складываются и не конвертируются.
 */
@Composable
internal fun DebtAnalyticsScreen(
    catalog: BookCatalog,
    initialCurrency: String?,
    onBack: () -> Unit,
    onOpenCounterparty: (UUID) -> Unit,
) {
    DebtAnalyticsScreenContent(
        catalog = catalog,
        initialCurrency = initialCurrency,
        onBack = onBack,
        onOpenCounterparty = onOpenCounterparty,
    )
}

/**
 * Содержимое аналитики с параметрами начального состояния. Начальные значения
 * периода, режима и выбранной точки нужны только предпросмотрам; боевой экран
 * открывает структуру за текущий месяц.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtAnalyticsScreenContent(
    catalog: BookCatalog,
    initialCurrency: String?,
    onBack: () -> Unit,
    onOpenCounterparty: (UUID) -> Unit,
    initialMode: DebtAnalyticsMode = DebtAnalyticsMode.STRUCTURE,
    initialPeriod: HistoryPeriod = HistoryPeriod.MONTH,
    initialAnchorEpochDay: Long? = null,
    initialSelectedPointIndex: Int? = null,
) {
    val zone = remember { ZoneId.systemDefault() }
    val nowMillis = remember { System.currentTimeMillis() }
    val nowEpochDay = remember(nowMillis, zone) {
        Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toEpochDay()
    }
    val nowYear = remember(nowMillis, zone) { Instant.ofEpochMilli(nowMillis).atZone(zone).year }
    // Валюты с текущими открытыми долгами или с любыми долговыми движениями.
    val currencies = remember(catalog.debts, catalog.debtEvents, initialCurrency) {
        val available = linkedSetOf<String>()
        catalog.debts.filter { it.isActiveDebt() }.forEach { available.add(it.currency) }
        catalog.debtEvents.forEach { event ->
            event.debtMovements.forEach { movement -> available.add(movement.currency) }
        }
        available.filter { it.isNotBlank() }.sortedWith(
            compareBy<String> { if (it == initialCurrency) 0 else 1 }.thenBy { it },
        )
    }
    val earliestEventMillis = remember(catalog.debtEvents) { catalog.debtEvents.minOfOrNull { it.date } }
    val latestEventMillis = remember(catalog.debtEvents) { catalog.debtEvents.maxOfOrNull { it.date } }
    var currency by rememberSaveable {
        mutableStateOf(initialCurrency?.takeIf { it in currencies } ?: currencies.firstOrNull().orEmpty())
    }
    val activeCurrency = currency.takeIf { it in currencies } ?: currencies.firstOrNull().orEmpty()
    var modeName by rememberSaveable { mutableStateOf(initialMode.name) }
    val mode = DebtAnalyticsMode.entries.firstOrNull { it.name == modeName } ?: DebtAnalyticsMode.STRUCTURE
    var periodName by rememberSaveable { mutableStateOf(initialPeriod.name) }
    val period = HistoryPeriod.entries.firstOrNull { it.name == periodName } ?: HistoryPeriod.MONTH
    var anchorEpochDay by rememberSaveable { mutableLongStateOf(initialAnchorEpochDay ?: nowEpochDay) }
    var customStartMillis by rememberSaveable { mutableLongStateOf(0L) }
    var customEndMillis by rememberSaveable { mutableLongStateOf(0L) }
    val customRange = if (customStartMillis > 0L && customEndMillis > customStartMillis) {
        DateRangeFilter(customStartMillis, customEndMillis)
    } else {
        null
    }
    val bounds: PeriodBounds = remember(
        period.name,
        anchorEpochDay,
        customStartMillis,
        customEndMillis,
        earliestEventMillis,
        latestEventMillis,
        nowMillis,
    ) {
        if (customRange != null) {
            PeriodBounds(customRange.startMillis, customRange.endMillisExclusive)
        } else {
            debtAnalyticsPeriodBounds(
                unit = period,
                anchorEpochDay = anchorEpochDay,
                zone = zone,
                nowMillis = nowMillis,
                earliestEventMillis = earliestEventMillis,
                latestEventMillis = latestEventMillis,
            )
        }
    }
    // В текущем периоде показываем именно текущий остаток книги, а он, по
    // правилам учёта, включает все неудалённые события, в том числе будущие.
    // Для закрытого исторического периода берём границу на его конец.
    val isCurrent = bounds.startMillis <= nowMillis && bounds.endMillisExclusive >= nowMillis
    val asOfExclusiveMillis: Long? = if (isCurrent) null else bounds.endMillisExclusive
    val snapshot = remember(catalog.debtEvents, catalog.debts, catalog.parties, activeCurrency, asOfExclusiveMillis) {
        buildDebtAnalyticsSnapshot(
            events = catalog.debtEvents,
            debts = catalog.debts,
            parties = catalog.parties,
            currency = activeCurrency,
            asOfExclusiveMillis = asOfExclusiveMillis,
        )
    }
    val series = remember(catalog.debtEvents, catalog.debts, activeCurrency, bounds.startMillis, bounds.endMillisExclusive, modeName, zone) {
        if (mode == DebtAnalyticsMode.DYNAMICS) {
            buildDebtDynamics(
                events = catalog.debtEvents,
                debts = catalog.debts,
                currency = activeCurrency,
                startMillis = bounds.startMillis,
                endExclusiveMillis = bounds.endMillisExclusive,
                zone = zone,
            )
        } else {
            DebtDynamicsSeries(emptyList())
        }
    }
    var selectedDirection by remember(snapshot) {
        mutableStateOf(
            if (snapshot.receivableMinor >= snapshot.payableMinor) {
                DebtSide.RECEIVABLE
            } else {
                DebtSide.PAYABLE
            },
        )
    }
    var selectedPointIndex by remember(activeCurrency, bounds.startMillis, bounds.endMillisExclusive, modeName) {
        mutableStateOf(if (mode == DebtAnalyticsMode.DYNAMICS) initialSelectedPointIndex else null)
    }
    val selectedPoint = selectedPointIndex?.let { index ->
        if (index in series.points.indices) series.points[index] else null
    }
    val navigable = customRange == null && period != HistoryPeriod.ALL
    val canGoNext = remember(period.name, anchorEpochDay, customStartMillis, customEndMillis, nowEpochDay, nowMillis) {
        if (!navigable) {
            false
        } else {
            val currentPeriodStart = debtAnalyticsPeriodBounds(period, nowEpochDay, zone, nowMillis).startMillis
            val nextAnchor = shiftDebtAnalyticsAnchor(period, anchorEpochDay, 1)
            val nextPeriodStart = debtAnalyticsPeriodBounds(period, nextAnchor, zone, nowMillis).startMillis
            nextPeriodStart <= currentPeriodStart
        }
    }
    val canGoPrevious = remember(period.name, anchorEpochDay, customStartMillis, customEndMillis, earliestEventMillis, nowMillis) {
        if (!navigable || earliestEventMillis == null) {
            false
        } else {
            val previousAnchor = shiftDebtAnalyticsAnchor(period, anchorEpochDay, -1)
            val previousEnd = debtAnalyticsPeriodBounds(period, previousAnchor, zone, nowMillis).endMillisExclusive
            previousEnd > earliestEventMillis
        }
    }
    val periodLabel = when {
        customRange != null -> RuDates.shortRangeLabel(customRange, zone)
        period == HistoryPeriod.ALL -> stringResource(R.string.period_all)
        period == HistoryPeriod.MONTH -> RuDates.monthLabel(
            YearMonth.from(LocalDate.ofEpochDay(anchorEpochDay)),
            nowYear,
        )
        else -> RuDates.shortRangeLabel(
            DateRangeFilter(bounds.startMillis, bounds.endMillisExclusive),
            zone,
        )
    }
    val caption = stringResource(
        if (isCurrent) R.string.debt_analytics_current_caption else R.string.debt_analytics_as_of_caption,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.debt_analytics_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (currencies.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                DebtAnalyticsFullEmptyState()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "debt_analytics_filters") {
                    val periodControl: @Composable (Modifier) -> Unit = { selectorModifier ->
                        PeriodSelector(
                            period = period,
                            customRange = customRange,
                            onPeriodSelected = { value ->
                                periodName = value.name
                                customStartMillis = 0L
                                customEndMillis = 0L
                                anchorEpochDay = nowEpochDay
                            },
                            onRangeSelected = { start, end ->
                                val range = DateRangeFilter.ofDays(start, end, zone)
                                customStartMillis = range.startMillis
                                customEndMillis = range.endMillisExclusive
                            },
                            label = periodLabel,
                            onPrevious = if (navigable) {
                                {
                                    anchorEpochDay = shiftDebtAnalyticsAnchor(period, anchorEpochDay, -1)
                                }
                            } else {
                                null
                            },
                            onNext = if (navigable) {
                                {
                                    anchorEpochDay = shiftDebtAnalyticsAnchor(period, anchorEpochDay, 1)
                                }
                            } else {
                                null
                            },
                            previousEnabled = canGoPrevious,
                            nextEnabled = canGoNext,
                            modifier = selectorModifier,
                        )
                    }
                    val currencyControl: @Composable () -> Unit = {
                        ReportCurrencyChip(
                            currency = activeCurrency,
                            currencies = currencies,
                            onCurrency = { code -> currency = code },
                        )
                    }
                    val windowWidth = with(LocalDensity.current) {
                        LocalWindowInfo.current.containerSize.width.toDp()
                    }
                    val narrowFilters = windowWidth < 360.dp ||
                        LocalDensity.current.fontScale > 1.15f
                    if (narrowFilters) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            periodControl(Modifier.fillMaxWidth())
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                currencyControl()
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            periodControl(Modifier.weight(1f))
                            currencyControl()
                        }
                    }
                }
                item(key = "debt_analytics_mode") {
                    DebtAnalyticsModeControl(
                        mode = mode,
                        onMode = { value -> modeName = value.name },
                    )
                }
                when (mode) {
                    DebtAnalyticsMode.STRUCTURE -> {
                        item(key = "debt_analytics_balance") {
                            DebtAnalyticsBalanceCard(
                                snapshot = snapshot,
                                currency = activeCurrency,
                                caption = caption,
                            )
                        }
                        if (snapshot.grossMinor > 0L) {
                            item(key = "debt_analytics_donut") {
                                DebtAnalyticsDonutCard(
                                    snapshot = snapshot,
                                    currency = activeCurrency,
                                    selectedDirection = selectedDirection,
                                    onSelectDirection = { direction -> selectedDirection = direction },
                                )
                            }
                            item(key = "debt_analytics_distribution_header") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.debt_analytics_by_counterparties),
                                        fontSize = 20.sp,
                                        lineHeight = 26.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(start = 4.dp),
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        FinancialFilterChip(
                                            label = stringResource(R.string.debt_direction_receivable),
                                            selected = selectedDirection == DebtSide.RECEIVABLE,
                                            onClick = { selectedDirection = DebtSide.RECEIVABLE },
                                        )
                                        FinancialFilterChip(
                                            label = stringResource(R.string.debt_direction_payable),
                                            selected = selectedDirection == DebtSide.PAYABLE,
                                            onClick = { selectedDirection = DebtSide.PAYABLE },
                                        )
                                    }
                                }
                            }
                            val shares = snapshot.shares(selectedDirection)
                            if (shares.isEmpty()) {
                                item(key = "debt_analytics_shares_empty") {
                                    DebtAnalyticsInlineEmpty(
                                        message = stringResource(R.string.debt_analytics_no_direction_shares),
                                    )
                                }
                            } else {
                                val total = shares.sumOf { it.amountMinor }
                                itemsIndexed(
                                    items = shares,
                                    key = { _, share -> "debt_analytics_share_${selectedDirection.name}_${share.partyId}" },
                                    contentType = { _, _ -> "debt_analytics_share" },
                                ) { _, share ->
                                    DebtAnalyticsShareRow(
                                        share = share,
                                        currency = activeCurrency,
                                        totalMinor = total,
                                        direction = selectedDirection,
                                        onClick = { onOpenCounterparty(share.partyId) },
                                    )
                                }
                            }
                        }
                    }
                    DebtAnalyticsMode.DYNAMICS -> {
                        item(key = "debt_analytics_dynamics") {
                            if (series.hasData && series.points.isNotEmpty()) {
                                DebtDynamicsSection(
                                    series = series,
                                    currency = activeCurrency,
                                    selectedIndex = selectedPoint?.let { selectedPointIndex },
                                    onSelectIndex = { index -> selectedPointIndex = index },
                                )
                            } else {
                                DebtAnalyticsInlineEmpty(
                                    message = stringResource(R.string.debt_analytics_dynamics_empty),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Сегментированный переключатель «Структура / Динамика». */
@Composable
private fun DebtAnalyticsModeControl(
    mode: DebtAnalyticsMode,
    onMode: (DebtAnalyticsMode) -> Unit,
) {
    val modes = DebtAnalyticsMode.entries
    AnalysisTypePillGroup(
        labels = modes.map { value ->
            stringResource(
                when (value) {
                    DebtAnalyticsMode.STRUCTURE -> R.string.debt_analytics_mode_structure
                    DebtAnalyticsMode.DYNAMICS -> R.string.debt_analytics_mode_dynamics
                },
            )
        },
        selectedIndex = modes.indexOf(mode),
        onSelect = { index -> onMode(modes[index]) },
        modifier = Modifier.fillMaxWidth(),
        ensureTouchTarget = true,
        fillHeight = true,
    )
}

@Composable
private fun DebtAnalyticsFullEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.debt_analytics_empty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.debt_analytics_empty_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DebtAnalyticsInlineEmpty(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Карточка баланса за выбранный период: чистый остаток, пояснение, полоса
 * сторон и обе суммы отдельно. При нулевом обороте сторон — только нейтральный
 * текст, без цветных сегментов и нулевых диаграмм.
 */
@Composable
private fun DebtAnalyticsBalanceCard(
    snapshot: DebtAnalyticsSnapshot,
    currency: String,
    caption: String,
) {
    val financeColors = LocalFinanceColors.current
    val incomeAccent = financeColors.income.copy(alpha = 0.82f)
    val expenseAccent = financeColors.expense.copy(alpha = 0.82f)
    val explanation = stringResource(
        when {
            snapshot.netMinor > 0L -> R.string.debts_summary_positive
            snapshot.netMinor < 0L -> R.string.debts_summary_negative
            else -> R.string.debts_summary_balanced
        },
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
    ) {
        Text(
            text = stringResource(R.string.debt_analytics_structure_title),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        Text(
            text = caption,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (snapshot.grossMinor == 0L) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.debt_analytics_no_outstanding),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
            AnimatedFinancialAmount(text = signedHomeMoney(snapshot.netMinor, currency)) { value ->
                FinanceAutoSizeMoneyText(
                    text = value,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 34.sp,
                    minFontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeightRatio = 40f / 34f,
                )
            }
            Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
            Text(
                text = explanation,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
            val gross = snapshot.grossMinor.toDouble()
            SegmentedAmountIndicator(
                leadingFraction = (snapshot.receivableMinor.toDouble() / gross).toFloat(),
                trailingFraction = (snapshot.payableMinor.toDouble() / gross).toFloat(),
                leadingColor = incomeAccent,
                trailingColor = expenseAccent,
                height = 6.dp,
                minTrailingWidth = 0.dp,
                gap = 0.dp,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentDescription = stringResource(
                    R.string.debts_balance_bar_cd,
                    homeMoney(snapshot.receivableMinor, currency),
                    homeMoney(snapshot.payableMinor, currency),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DebtAnalyticsSideTotal(
                    label = stringResource(R.string.debt_direction_receivable),
                    amountText = homeMoney(snapshot.receivableMinor, currency),
                    modifier = Modifier.weight(1f),
                )
                DebtAnalyticsSideTotal(
                    label = stringResource(R.string.debt_direction_payable),
                    amountText = homeMoney(snapshot.payableMinor, currency),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DebtAnalyticsSideTotal(
    label: String,
    amountText: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        AnimatedFinancialAmount(text = amountText) { value ->
            FinanceAutoSizeMoneyText(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 21.sp,
                minFontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                lineHeightRatio = 28f / 21f,
            )
        }
    }
}

/**
 * Кольцевая структура долгов. В центре — чистый баланс (не сумма сегментов),
 * это поясняют подпись под диаграммой и легенда с обеими суммами. Нажатие на
 * сегмент или строку легенды выбирает направление распределения ниже.
 */
@Composable
private fun DebtAnalyticsDonutCard(
    snapshot: DebtAnalyticsSnapshot,
    currency: String,
    selectedDirection: DebtSide,
    onSelectDirection: (DebtSide) -> Unit,
) {
    val financeColors = LocalFinanceColors.current
    val description = stringResource(
        R.string.debt_analytics_donut_cd,
        homeMoney(snapshot.receivableMinor, currency),
        homeMoney(snapshot.payableMinor, currency),
        signedHomeMoney(snapshot.netMinor, currency),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnalysisDonut(
            shares = listOf(snapshot.receivableMinor.toFloat(), snapshot.payableMinor.toFloat()),
            colors = listOf(financeColors.income, financeColors.expense),
            centerLabel = signedHomeMoney(snapshot.netMinor, currency),
            description = description,
            previousVisible = false,
            nextVisible = false,
            swipeEnabled = false,
            onSegmentClick = { index ->
                onSelectDirection(if (index == 0) DebtSide.RECEIVABLE else DebtSide.PAYABLE)
            },
            onPrevious = {},
            onNext = {},
            onCenterClick = {},
            modifier = Modifier.fillMaxWidth(),
            showNavigation = false,
            ids = listOf("receivable", "payable"),
        )
        Text(
            text = stringResource(R.string.debt_analytics_net_balance),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
        ) {
            DebtAnalyticsLegendRow(
                label = stringResource(R.string.debt_direction_receivable),
                amountText = homeMoney(snapshot.receivableMinor, currency),
                color = financeColors.income,
                selected = selectedDirection == DebtSide.RECEIVABLE,
                onClick = { onSelectDirection(DebtSide.RECEIVABLE) },
            )
            DebtAnalyticsLegendRow(
                label = stringResource(R.string.debt_direction_payable),
                amountText = homeMoney(snapshot.payableMinor, currency),
                color = financeColors.expense,
                selected = selectedDirection == DebtSide.PAYABLE,
                onClick = { onSelectDirection(DebtSide.PAYABLE) },
            )
        }
    }
}

@Composable
private fun DebtAnalyticsLegendRow(
    label: String,
    amountText: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.inverseOnSurface
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.inverseSurface else Color.Transparent,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 13.5.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = contentColor,
            maxFontSize = 14.sp,
            minFontSize = 8.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.85f),
        )
    }
}

/** Строка распределения по контрагенту: доля показывается полосой от общего итога направления. */
@Composable
private fun DebtAnalyticsShareRow(
    share: DebtCounterpartyShare,
    currency: String,
    totalMinor: Long,
    direction: DebtSide,
    onClick: () -> Unit,
) {
    val financeColors = LocalFinanceColors.current
    val color = if (direction == DebtSide.RECEIVABLE) financeColors.income else financeColors.expense
    val shape = RoundedCornerShape(24.dp)
    val fraction = if (totalMinor > 0L) {
        (share.amountMinor.toDouble() / totalMinor.toDouble()).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CounterpartyAvatar(
                name = share.name.orEmpty(),
                type = share.type,
                size = 40.dp,
                seed = share.partyId,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = share.name ?: stringResource(R.string.party_unavailable_title),
                    fontSize = 15.5.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = pluralStringResource(R.plurals.debts_debt_count, share.debtCount, share.debtCount),
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            FinanceAutoSizeMoneyText(
                text = homeMoney(share.amountMinor, currency),
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 15.5.sp,
                minFontSize = 8.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.75f),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 60.dp, end = 14.dp, bottom = 10.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(color),
            )
        }
    }
}

/**
 * Динамика: карточка с линейным графиком и отдельная карточка деталей под ней.
 * Детали никогда не рисуются поверх графика; при выборе точки появляются с
 * анимацией 200 мс. Обе серии используют одну шкалу — максимум всех точек.
 */
@Composable
internal fun DebtDynamicsSection(
    series: DebtDynamicsSeries,
    currency: String,
    selectedIndex: Int?,
    onSelectIndex: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val points = series.points
    if (points.isEmpty()) return
    val selectedPoint = selectedIndex?.let { points.getOrNull(it) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.debt_analytics_dynamics_caption),
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
        DebtDynamicsChartCard(
            series = series,
            currency = currency,
            selectedIndex = selectedPoint?.let { selectedIndex },
            onSelectIndex = onSelectIndex,
        )
        MotionExpandable(visible = selectedPoint != null) {
            selectedPoint?.let { point ->
                DebtChartSelectionDetails(point = point, currency = currency)
            }
        }
        if (selectedPoint == null) {
            Text(
                text = stringResource(R.string.debt_analytics_chart_hint),
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DebtDynamicsChartCard(
    series: DebtDynamicsSeries,
    currency: String,
    selectedIndex: Int?,
    onSelectIndex: (Int?) -> Unit,
) {
    val points = series.points
    if (points.isEmpty()) return
    val financeColors = LocalFinanceColors.current
    val outline = MaterialTheme.colorScheme.outlineVariant
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val cardColor = MaterialTheme.colorScheme.surfaceContainer
    val maxValue = remember(points) {
        points.maxOfOrNull { point -> maxOf(point.receivableMinor, point.payableMinor) } ?: 0L
    }
    val chartMax = maxOf(maxValue, 1L)
    val chartDescription = pluralStringResource(
        R.plurals.debt_analytics_chart_cd,
        points.size,
        points.size,
        homeMoney(maxValue, currency),
    )
    // Жест живёт дольше одной композиции: всегда вызываем актуальный обработчик
    // выбора, даже если состояние периода пересоздано при том же числе точек.
    val currentOnSelectIndex by rememberUpdatedState(onSelectIndex)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val locale = Locale.getDefault()
    val labelIndices = remember(points) {
        when {
            points.isEmpty() -> emptyList()
            points.size == 1 -> listOf(0)
            points.size == 2 -> listOf(0, 1)
            else -> listOf(0, points.size / 2, points.size - 1)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardColor)
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DebtChartLegendItem(
                color = financeColors.income,
                label = stringResource(R.string.debt_direction_receivable),
            )
            DebtChartLegendItem(
                color = financeColors.expense,
                label = stringResource(R.string.debt_direction_payable),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = homeMoney(maxValue, currency),
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = onSurfaceVariant,
            style = tnumTextStyle(),
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        AnimatedContent(
            targetState = points,
            contentKey = { snapshot -> snapshot.map { it.date } to currency },
            transitionSpec = { fadeThrough() },
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .semantics { contentDescription = chartDescription },
            label = "debtDynamicsChart",
        ) { chartPoints ->
            val snapshotMax = remember(chartPoints) {
                maxOf(
                    chartPoints.maxOfOrNull { maxOf(it.receivableMinor, it.payableMinor) } ?: 0L,
                    1L,
                )
            }
            // Во время Fade Through старый набор ещё виден, но уже не принимает жесты.
            val interactive = chartPoints == points
            val gestureModifier = if (interactive) {
                Modifier
                    .pointerInput(chartPoints.size) {
                        detectTapGestures { offset ->
                            currentOnSelectIndex(
                                nearestDynamicsIndex(offset.x, size.width.toFloat(), chartPoints.size),
                            )
                        }
                    }
                    .pointerInput(chartPoints.size) {
                        detectDragGestures { change, _ ->
                            currentOnSelectIndex(
                                nearestDynamicsIndex(change.position.x, size.width.toFloat(), chartPoints.size),
                            )
                            change.consume()
                        }
                    }
            } else {
                Modifier
            }
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .then(gestureModifier)
                    .drawWithCache {
                        val count = chartPoints.size
                        val width = size.width
                        val height = size.height
                        val gridColor = outline.copy(alpha = 0.45f)
                        val gridYs = List(4) { line -> height * line / 3f }
                        val xFor: (Int) -> Float = { index ->
                            if (count == 1) width / 2f else width * index.toFloat() / (count - 1).toFloat()
                        }
                        val yFor: (Long) -> Float = { value ->
                            val share = (value.toDouble() / snapshotMax.toDouble()).toFloat().coerceIn(0f, 1f)
                            height * (1f - share)
                        }
                        val incomePath = Path()
                        val expensePath = Path()
                        val incomeFill = Path()
                        chartPoints.forEachIndexed { index, point ->
                            val x = xFor(index)
                            val incomeY = yFor(point.receivableMinor)
                            val expenseY = yFor(point.payableMinor)
                            if (index == 0) {
                                incomePath.moveTo(x, incomeY)
                                expensePath.moveTo(x, expenseY)
                                incomeFill.moveTo(x, height)
                                incomeFill.lineTo(x, incomeY)
                            } else {
                                incomePath.lineTo(x, incomeY)
                                expensePath.lineTo(x, expenseY)
                                incomeFill.lineTo(x, incomeY)
                            }
                        }
                        incomeFill.lineTo(xFor(count - 1), height)
                        incomeFill.close()
                        val centers = chartPoints.mapIndexed { index, point ->
                            val x = xFor(index)
                            Offset(x, yFor(point.receivableMinor)) to Offset(x, yFor(point.payableMinor))
                        }
                        val chartStroke = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        )
                        onDrawBehind {
                            gridYs.forEach { y ->
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(width, y),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }
                            drawPath(path = incomeFill, color = financeColors.income.copy(alpha = 0.10f))
                            if (count > 1) {
                                drawPath(path = incomePath, color = financeColors.income, style = chartStroke)
                                drawPath(path = expensePath, color = financeColors.expense, style = chartStroke)
                            } else {
                                val center = centers[0]
                                drawCircle(
                                    color = financeColors.income,
                                    radius = 4.dp.toPx(),
                                    center = center.first,
                                )
                                drawCircle(
                                    color = financeColors.expense,
                                    radius = 4.dp.toPx(),
                                    center = center.second,
                                )
                            }
                            val selected = currentSelectedIndex
                            if (interactive && selected != null && selected in centers.indices) {
                                val center = centers[selected]
                                drawLine(
                                    color = onSurfaceVariant.copy(alpha = 0.6f),
                                    start = Offset(center.first.x, 0f),
                                    end = Offset(center.first.x, height),
                                    strokeWidth = 1.dp.toPx(),
                                )
                                listOf(
                                    center.first to financeColors.income,
                                    center.second to financeColors.expense,
                                ).forEach { (pointCenter, color) ->
                                    drawCircle(color = cardColor, radius = 6.dp.toPx(), center = pointCenter)
                                    drawCircle(color = color, radius = 4.dp.toPx(), center = pointCenter)
                                }
                            }
                        }
                    },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = if (labelIndices.size == 1) {
                Arrangement.Center
            } else {
                Arrangement.SpaceBetween
            },
        ) {
            labelIndices.forEach { index ->
                Text(
                    text = RuDates.dayMonthShort(points[index].date, locale),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DebtChartLegendItem(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Детали выбранной точки: отдельная карточка под графиком. */
@Composable
private fun DebtChartSelectionDetails(
    point: DebtDynamicsPoint,
    currency: String,
) {
    val currentYear = remember { LocalDate.now().year }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = RuDates.dayMonthYearShort(point.date, currentYear),
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DebtChartDetailRow(
            label = stringResource(R.string.debt_direction_receivable),
            amountText = homeMoney(point.receivableMinor, currency),
        )
        DebtChartDetailRow(
            label = stringResource(R.string.debt_direction_payable),
            amountText = homeMoney(point.payableMinor, currency),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.debt_analytics_net_balance),
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            FinanceAutoSizeMoneyText(
                text = signedHomeMoney(point.netMinor, currency),
                color = MaterialTheme.colorScheme.onSurface,
                maxFontSize = 16.sp,
                minFontSize = 8.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.9f),
            )
        }
    }
}

@Composable
private fun DebtChartDetailRow(
    label: String,
    amountText: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        FinanceAutoSizeMoneyText(
            text = amountText,
            color = MaterialTheme.colorScheme.onSurface,
            maxFontSize = 14.sp,
            minFontSize = 8.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.9f),
        )
    }
}

private fun nearestDynamicsIndex(x: Float, width: Float, count: Int): Int {
    if (count <= 1 || width <= 0f) return 0
    val ratio = (x / width).coerceIn(0f, 1f)
    return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
}
