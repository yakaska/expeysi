package com.expeysi.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.domain.CategoryShares
import com.expeysi.app.ui.common.CompactDropdownSelector
import com.expeysi.app.ui.common.categoriesLabel
import com.expeysi.app.ui.common.operationsLabel
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.ledger.AnalysisTypePillGroup
import com.expeysi.app.ui.ledger.FinanceAutoSizeMoneyText
import com.expeysi.app.ui.ledger.ReportCurrencyChip
import com.expeysi.app.ui.ledger.homeMoney
import com.expeysi.app.ui.ledger.signedHomeMoney
import com.expeysi.app.ui.motion.AnimatedFinancialAmount
import com.expeysi.app.ui.motion.AnimatedFinancialAmountState
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.app.ui.theme.TopCardShape
import kotlin.math.abs

internal data class HomeAccount(val id: String, val name: String, val iconKey: String, val colorKey: String, val amount: String, val negative: Boolean)
internal data class HomeExpense(val id: String, val name: String, val iconKey: String, val colorKey: String, val amountMinor: Long, val count: Int?)
internal data class HomeTotal(val text: String, val negative: Boolean)
private data class HomeAnimatedAmount(val text: String, val style: TextStyle, val color: Color)

private const val MINUS_SIGN = "\u2212"

private val homePeriodLabels = listOf(R.string.home_today, R.string.home_seven_days, R.string.home_thirty_days)
private val homePeriodDays = listOf(1, 7, 30)

internal const val TOP_CATEGORIES_VISIBLE = 3

/** Радиус основных карточек финансового дашборда. */
internal val DashboardCardShape = RoundedCornerShape(24.dp)

/** Общая оболочка карточек главной. Новый дашборд передаёт радиус 24dp и padding 16dp. */
@Composable
internal fun HomeCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 4.dp),
    shape: Shape = RoundedCornerShape(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

@Composable
internal fun BalanceHero(
    name: String?,
    totals: List<HomeTotal>,
    accounts: List<HomeAccount>,
    onAccountClick: (String) -> Unit,
    onAddAccountClick: (() -> Unit)?,
    onBalanceSwitcherClick: () -> Unit,
    modifier: Modifier = Modifier,
    switchLabel: String? = null,
    currencyCode: String? = null,
    currencies: List<String> = emptyList(),
    onCurrencySelect: ((String) -> Unit)? = null,
    initiallyExpanded: Boolean = false,
    expanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    var accountsExpanded by rememberSaveable(currencyCode.orEmpty()) { mutableStateOf(initiallyExpanded) }
    val showCurrency = currencyCode != null && onCurrencySelect != null && currencies.size > 1
    val titleStyle = MaterialTheme.typography.labelLarge.copy(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    )
    HomeExpandableCard(
        title = stringResource(R.string.home_balance),
        titleStyle = titleStyle,
        titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
        headerActions = {
            if (showCurrency) {
                ReportCurrencyChip(
                    currency = requireNotNull(currencyCode),
                    currencies = currencies,
                    onCurrency = requireNotNull(onCurrencySelect),
                )
            } else if (name != null) {
                SwitcherChip(
                    chipText = name,
                    description = switchLabel,
                    onBalanceSwitcherClick = onBalanceSwitcherClick,
                )
            }
        },
        stableContent = {
            totals.forEach { total ->
                AnimatedFinancialAmount(text = total.text) { value ->
                    FinanceAutoSizeMoneyText(
                        text = value,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxFontSize = 36.sp,
                        minFontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeightRatio = 44f / 36f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        collapsedContent = {
            Spacer(Modifier.height(ExpeysiSpacing.CardPadding))
        },
        expandedContent = {
            if (accounts.isNotEmpty() || onAddAccountClick != null) {
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                    AccountsList(
                        accounts = accounts,
                        expanded = accountsExpanded,
                        onExpandedChange = { accountsExpanded = it },
                        onAccountClick = onAccountClick,
                        onAddAccountClick = onAddAccountClick,
                    )
                    if (accounts.size <= BalanceCard.COLLAPSED_LIMIT) {
                        Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                    }
                }
            } else {
                Spacer(Modifier.height(ExpeysiSpacing.CardPadding))
            }
        },
    )
}

/** Чип переключателя баланса: имя и код валюты, если его нет в имени. */
@Composable
private fun SwitcherChip(
    chipText: String,
    description: String?,
    onBalanceSwitcherClick: () -> Unit,
) {
    val chipCd = description ?: stringResource(R.string.home_select_balance_current, chipText)
    AssistChip(
        onClick = onBalanceSwitcherClick,
        label = {
            Text(
                text = chipText,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingIcon = {
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        // Без подложки и обводки: чип растворяется в карточке, подсветка рамки не выбивается.
        colors = AssistChipDefaults.assistChipColors(containerColor = Color.Transparent),
        border = null,
        modifier = Modifier
            .widthIn(max = 200.dp)
            .semantics { contentDescription = chipCd },
    )
}

/** Текст чипа: «Название» или «Название · КОД», если кода нет в названии. */
internal fun balanceChipText(name: String, currencyCode: String): String {
    val suffix = chipCurrencyCode(name, currencyCode)
    return if (suffix.isBlank()) name else "$name · $suffix"
}

@Composable
private fun AccountsList(
    accounts: List<HomeAccount>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAccountClick: (String) -> Unit,
    onAddAccountClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val alwaysVisibleCount = BalanceCard.visibleCount(accounts.size, expanded = false)
    Column(modifier = modifier.fillMaxWidth()) {
        accounts.take(alwaysVisibleCount).forEach { account ->
            HomeCardDivider()
            AccountRow(account = account, onClick = { onAccountClick(account.id) })
        }
        val moreCount = BalanceCard.moreCount(accounts.size, expanded = false)
        if (moreCount != null) {
            MotionExpandable(visible = expanded) {
                Column(Modifier.fillMaxWidth()) {
                    accounts.drop(alwaysVisibleCount).forEach { account ->
                        HomeCardDivider()
                        AccountRow(account = account, onClick = { onAccountClick(account.id) })
                    }
                    if (onAddAccountClick != null) {
                        HomeCardDivider()
                        HomeAddRow(
                            label = stringResource(R.string.home_add_account),
                            onClick = onAddAccountClick,
                        )
                    }
                }
            }
            HomeCardDivider()
            ListControlRow(
                label = if (expanded) {
                    stringResource(R.string.home_accounts_show_less)
                } else {
                    pluralStringResource(R.plurals.home_accounts_more, moreCount, moreCount)
                },
                icon = Icons.Filled.ExpandMore,
                onClick = { onExpandedChange(!expanded) },
                expanded = expanded,
            )
        } else if (onAddAccountClick != null) {
            HomeCardDivider()
            HomeAddRow(
                label = stringResource(R.string.home_add_account),
                onClick = onAddAccountClick,
            )
        }
    }
}

@Composable
internal fun HomeCardDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    )
}

/** Общая строка списка главной: 52dp, опционально кликабельная; содержимое — слоты. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun HomeListRow(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = when {
        onLongClick != null -> Modifier.combinedClickable(
            onClick = onClick ?: {},
            onLongClick = onLongClick,
            onLongClickLabel = onLongClickLabel,
        )
        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .then(interaction),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * Компактное текстовое действие в заголовке карточки или под списком.
 * Визуальная строка 20dp живёт внутри 48dp области нажатия.
 */
@Composable
internal fun HomeCardAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showChevron: Boolean = true,
    alignTop: Boolean = false,
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp),
        verticalAlignment = if (alignTop) Alignment.Top else Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showChevron) {
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun AccountRow(
    account: HomeAccount,
    onClick: () -> Unit,
) {
    HomeListRow(onClick = onClick, height = 48.dp) {
        HeroAccountIcon(iconKey = heroAccountIconKey(account), colorKey = account.colorKey)
        Text(
            text = account.name,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        )
        Spacer(Modifier.width(8.dp))
        FinanceAutoSizeMoneyText(
            text = account.amount,
            color = if (account.negative) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.82f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxFontSize = 16.sp,
            minFontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            fillWidth = false,
            lineHeightRatio = 22f / 16f,
        )
    }
}

@Composable
private fun HeroAccountIcon(
    iconKey: String,
    colorKey: String,
) {
    val color = CategoryPalette.color(colorKey)
    Box(
        modifier = Modifier
            .size(34.dp)
            .background(color.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            IconCatalog.icon(iconKey),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Выбранный пользователем значок сохраняется. Для старых счетов с пустым
 * iconKey подставляем карту для Card и банкноты для Cash.
 */
@Composable
private fun heroAccountIconKey(account: HomeAccount): String {
    if (account.iconKey.isNotBlank()) return account.iconKey
    val card = stringResource(R.string.book_account_card)
    val cash = stringResource(R.string.book_account_cash)
    return when {
        account.name.contains(card, ignoreCase = true) -> "credit_card"
        account.name.contains(cash, ignoreCase = true) -> "payments"
        else -> IconCatalog.DEFAULT_KEY
    }
}

@Composable
private fun ListControlRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    expanded: Boolean = false,
) {
    HomeListRow(onClick = onClick, height = 48.dp) {
        Spacer(Modifier.weight(1f))
        Text(
            text = label,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(16.dp)
                .motionChevron(expanded),
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
internal fun HomeAddRow(
    label: String,
    onClick: () -> Unit,
) {
    HomeListRow(onClick = onClick, height = 48.dp) {
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/** Карточка сводки за период: оболочка над общим содержимым. */
@Composable
internal fun PeriodSummary(
    incomeMinor: Long,
    expenseMinor: Long,
    periodDays: Int,
    onSelectPeriod: (Int) -> Unit,
    currencySymbol: String,
    onClick: (Boolean) -> Unit,
    format: (Long) -> String,
    modifier: Modifier = Modifier,
    showSelector: Boolean = true,
    updating: Boolean = false,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        PeriodSummaryContent(
            incomeMinor = incomeMinor,
            expenseMinor = expenseMinor,
            periodDays = periodDays,
            onSelectPeriod = onSelectPeriod,
            currencySymbol = currencySymbol,
            onClick = onClick,
            format = format,
            showSelector = showSelector,
        )
    }
}

/** Содержимое сводки периода: селектор, доходы и расходы, итог. */
@Composable
private fun PeriodSummaryContent(
    incomeMinor: Long,
    expenseMinor: Long,
    periodDays: Int,
    onSelectPeriod: (Int) -> Unit,
    currencySymbol: String,
    onClick: (Boolean) -> Unit,
    format: (Long) -> String,
    showSelector: Boolean = true,
    updating: Boolean = false,
    showTotalDivider: Boolean = true,
) {
    val financeColors = LocalFinanceColors.current
    val periodIndex = homePeriodDays.indexOf(periodDays)
    val totalMinor = incomeMinor - expenseMinor
    val totalColor = when {
        totalMinor == 0L -> MaterialTheme.colorScheme.onSurface
        totalMinor > 0L -> financeColors.income
        else -> financeColors.expense
    }

    Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showSelector) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                homePeriodLabels.forEachIndexed { index, labelRes ->
                    SegmentedButton(
                        selected = periodIndex == index,
                        onClick = { onSelectPeriod(homePeriodDays[index]) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = homePeriodLabels.size),
                        icon = {},
                    ) {
                        Text(stringResource(labelRes))
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SummaryColumn(
                title = stringResource(R.string.home_income),
                amountMinor = incomeMinor,
                text = { amount -> "+${format(amount)}" },
                amountColor = financeColors.income,
                onPeriodClick = { onClick(true) },
                modifier = Modifier.weight(1f),
            )
            SummaryColumn(
                title = stringResource(R.string.home_expenses),
                amountMinor = expenseMinor,
                text = { amount -> "$MINUS_SIGN${format(amount)}" },
                amountColor = financeColors.expense,
                onPeriodClick = { onClick(false) },
                modifier = Modifier.weight(1f),
            )
        }
        if (showTotalDivider) HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (currencySymbol.isEmpty()) stringResource(R.string.home_total) else stringResource(R.string.home_title_with_currency, stringResource(R.string.home_total), currencySymbol),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.weight(1f))
            val amountText = amountSignOf(totalMinor) + format(abs(totalMinor))
            AnimatedFinancialAmountState(
                state = HomeAnimatedAmount(
                    text = amountText,
                    style = MaterialTheme.typography.titleMedium,
                    color = totalColor,
                ),
            ) { snapshot ->
                Text(
                    text = snapshot.text,
                    style = snapshot.style,
                    color = snapshot.color,
                )
            }
        }
    }
}

@Composable
private fun SummaryColumn(
    title: String,
    amountMinor: Long,
    text: (Long) -> String,
    amountColor: Color,
    onPeriodClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onPeriodClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AnimatedFinancialAmountState(
            state = HomeAnimatedAmount(
                text = text(amountMinor),
                style = MaterialTheme.typography.titleLarge,
                color = amountColor,
            ),
        ) { snapshot ->
            Text(
                text = snapshot.text,
                style = snapshot.style,
                color = snapshot.color,
            )
        }
    }
}

@Composable
internal fun ExpenseRanking(
    categories: List<HomeExpense>,
    format: (Long) -> String,
    onCategory: ((String) -> Unit)? = null,
    onAnalysisClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        ExpenseRankingContent(
            categories = categories,
            format = format,
            onCategory = onCategory,
            onAnalysisClick = onAnalysisClick,
        )
    }
}

/** Содержимое блока расходов по категориям: заголовок, топ-3 и остаток. */
@Composable
private fun ExpenseRankingContent(
    categories: List<HomeExpense>,
    format: (Long) -> String,
    onCategory: ((String) -> Unit)?,
    onAnalysisClick: () -> Unit,
) {
    val shares = CategoryShares.of(categories.map { it.amountMinor })
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onAnalysisClick)
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_top_categories),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            categories.take(TOP_CATEGORIES_VISIBLE).forEachIndexed { index, category ->
                TopCategoryRow(
                    category = category,
                    share = shares.getOrElse(index) { 0f },
                    format = format,
                    onCategory = onCategory,
                )
            }
        }
        val rest = categories.drop(TOP_CATEGORIES_VISIBLE)
        if (rest.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onAnalysisClick)
                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.analysis_more_categories,
                        categoriesLabel(rest.size),
                        format(rest.sumOf { it.amountMinor }),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * Компактный Cash Flow widget главной: период, чистый поток, сравнение
 * доходов и расходов на общей шкале и топ категорий расходов.
 */
@Composable
internal fun HomeSummaryCard(
    incomeMinor: Long,
    expenseMinor: Long,
    periodDays: Int,
    onSelectPeriod: (Int) -> Unit,
    currency: String,
    onSummary: (Boolean) -> Unit,
    categories: List<HomeExpense>,
    onCategory: ((String) -> Unit)?,
    onAnalysisClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSelector: Boolean = true,
    updating: Boolean = false,
    expanded: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val financeColors = LocalFinanceColors.current
    val incomeAccent = financeColors.income.copy(alpha = 0.82f)
    val expenseAccent = financeColors.expense.copy(alpha = 0.82f)
    val netMinor = incomeMinor - expenseMinor
    val maxFlow = maxOf(abs(incomeMinor), abs(expenseMinor))
    val incomeRatio = if (maxFlow > 0L) abs(incomeMinor).toFloat() / maxFlow.toFloat() else 0f
    val expenseRatio = if (maxFlow > 0L) abs(expenseMinor).toFloat() / maxFlow.toFloat() else 0f
    val periodIndex = homePeriodDays.indexOf(periodDays)
    var showAllCategories by rememberSaveable(currency) { mutableStateOf(false) }
    val isEmptyPeriod = incomeMinor == 0L && expenseMinor == 0L
    val titleStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    )
    HomeExpandableCard(
        title = stringResource(R.string.home_cash_flow_title),
        titleStyle = titleStyle,
        titleColor = MaterialTheme.colorScheme.onSurface,
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        modifier = modifier,
        contentPadding = PaddingValues(
            start = ExpeysiSpacing.CardPadding,
            top = ExpeysiSpacing.InnerGap,
            end = ExpeysiSpacing.CardPadding,
        ),
        headerActions = {
            HomeCardAction(
                text = stringResource(R.string.home_analysis_action),
                onClick = onAnalysisClick,
            )
        },
        collapsedContent = {
            HomeSummaryCollapsedContent(
                incomeMinor = incomeMinor,
                expenseMinor = expenseMinor,
                netMinor = netMinor,
                periodDays = periodDays,
                onSelectPeriod = onSelectPeriod,
                currency = currency,
            )
        },
        expandedContent = {
            if (showSelector) {
                AnalysisTypePillGroup(
                    labels = homePeriodLabels.map { stringResource(it) },
                    selectedIndex = periodIndex,
                    onSelect = { index -> onSelectPeriod(homePeriodDays[index]) },
                    modifier = Modifier.fillMaxWidth(),
                    ensureTouchTarget = true,
                    dense = true,
                    fillHeight = true,
                )
            }
            Spacer(Modifier.height(if (showSelector) ExpeysiSpacing.CardGroupGap else ExpeysiSpacing.CompactGap))
            HomeSummaryNetAmount(
                text = signedHomeMoney(netMinor, currency),
                modifier = Modifier.heightIn(min = with(LocalDensity.current) { 32.sp.toDp() }),
            )
            Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
            HomeCashFlowGroup(
                label = stringResource(R.string.home_income),
                amountText = homeMoney(incomeMinor, currency),
                icon = Icons.Filled.SouthWest,
                accent = incomeAccent,
                ratio = incomeRatio,
                onClick = if (updating) null else ({ onSummary(true) }),
            )
            Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
            HomeCashFlowGroup(
                label = stringResource(R.string.home_expenses),
                amountText = homeMoney(expenseMinor, currency),
                icon = Icons.Filled.NorthEast,
                accent = expenseAccent,
                ratio = expenseRatio,
                onClick = if (updating) null else ({ onSummary(false) }),
            )
            // При выходе сохраняем прежние строки до завершения анимации высоты.
            AnimatedContent(
                targetState = if (isEmptyPeriod) null else CashFlowExpenses(categories, expenseMinor),
                contentKey = { it != null },
                contentAlignment = Alignment.TopStart,
                transitionSpec = {
                    val duration = if (targetState == null) ExpeysiMotion.COLLAPSE_MS else ExpeysiMotion.EXPAND_MS
                    (
                        fadeIn(ExpeysiMotion.enter(duration)) togetherWith
                            fadeOut(ExpeysiMotion.exit(ExpeysiMotion.COLOR_MS))
                        )
                        .using(SizeTransform { _, _ -> ExpeysiMotion.standard(duration) })
                },
                label = "CashFlowTopExpenses",
            ) { snapshot ->
                if (snapshot == null) {
                    Spacer(Modifier.fillMaxWidth().height(ExpeysiSpacing.CardPadding))
                } else {
                    val hasMoreCategories = snapshot.rows.size > TOP_CATEGORIES_VISIBLE
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                        HomeCardDivider()
                        Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                        Text(
                            text = stringResource(R.string.home_top_expenses),
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                        // Высота трёх строк не зависит от количества операций в выбранном периоде.
                        val rowHeight = maxOf(48.dp, with(LocalDensity.current) { 20.sp.toDp() } + 10.dp)
                        Crossfade(
                            targetState = snapshot,
                            animationSpec = ExpeysiMotion.standard(ExpeysiMotion.TAB_MS),
                            label = "CashFlowExpenses",
                        ) { shown ->
                            Box(
                                modifier = Modifier.fillMaxWidth().heightIn(min = rowHeight * TOP_CATEGORIES_VISIBLE),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (shown.rows.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.analysis_empty_expense),
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        letterSpacing = 0.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    Column(Modifier.fillMaxWidth()) {
                                        shown.rows.take(TOP_CATEGORIES_VISIBLE).forEach { category ->
                                            HomeExpenseRow(
                                                category = category,
                                                currency = currency,
                                                share = shown.share(category),
                                                onCategory = if (updating || isEmptyPeriod || shown != snapshot) null else onCategory,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        MotionExpandable(visible = showAllCategories && hasMoreCategories) {
                            Column(Modifier.fillMaxWidth()) {
                                snapshot.rows.drop(TOP_CATEGORIES_VISIBLE).forEach { category ->
                                    HomeExpenseRow(
                                        category = category,
                                        currency = currency,
                                        share = snapshot.share(category),
                                        onCategory = if (updating || isEmptyPeriod) null else onCategory,
                                    )
                                }
                            }
                        }
                        if (hasMoreCategories) {
                            Box(
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = maxOf(48.dp, with(LocalDensity.current) { 20.sp.toDp() })),
                                contentAlignment = Alignment.Center,
                            ) {
                                HomeCardAction(
                                    text = stringResource(
                                        if (showAllCategories) R.string.home_accounts_show_less else R.string.home_view_all_categories,
                                    ),
                                    onClick = { showAllCategories = !showAllCategories },
                                    showChevron = false,
                                )
                            }
                        } else {
                            Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun HomeSummaryCollapsedContent(
    incomeMinor: Long,
    expenseMinor: Long,
    netMinor: Long,
    periodDays: Int,
    onSelectPeriod: (Int) -> Unit,
    currency: String,
) {
    val financeColors = LocalFinanceColors.current
    val netText = signedHomeMoney(netMinor, currency)
    val periodIndex = homePeriodDays.indexOf(periodDays).takeIf { it >= 0 } ?: homePeriodDays.lastIndex
    val periodLabel = stringResource(homePeriodLabels[periodIndex])
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val chipLabelStyle = MaterialTheme.typography.labelLarge
    val netProbeStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 10.sp,
        lineHeight = (10f * 32f / 26f).sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gapPx = with(density) { ExpeysiSpacing.InnerGap.toPx() }
        val chipTextWidthPx = measurer.measure(
            text = periodLabel,
            style = chipLabelStyle,
            maxLines = 1,
            softWrap = false,
        ).size.width
        val chipWidthPx = chipTextWidthPx + with(density) { (12.dp + 12.dp + 6.dp + 16.dp).toPx() }
        val netMinWidthPx = measurer.measure(
            text = netText,
            style = netProbeStyle,
            maxLines = 1,
            softWrap = false,
        ).size.width
        val chipBesideAmount = netMinWidthPx + gapPx + chipWidthPx <= constraints.maxWidth
        Column(Modifier.fillMaxWidth()) {
            if (chipBesideAmount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeSummaryNetAmount(text = netText, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                    HomePeriodChip(
                        periodIndex = periodIndex,
                        onSelectPeriod = onSelectPeriod,
                    )
                }
            } else {
                HomeSummaryNetAmount(text = netText, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    HomePeriodChip(
                        periodIndex = periodIndex,
                        onSelectPeriod = onSelectPeriod,
                    )
                }
            }
            Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
            HomeTwoColumnMetrics(
                left = HomeMetric(
                    label = stringResource(R.string.home_income),
                    amountText = homeMoney(incomeMinor, currency),
                    amountColor = financeColors.income,
                ),
                right = HomeMetric(
                    label = stringResource(R.string.home_expenses),
                    amountText = homeMoney(expenseMinor, currency),
                    amountColor = financeColors.expense,
                ),
            )
            Spacer(Modifier.height(ExpeysiSpacing.CardPadding))
        }
    }
}

@Composable
private fun HomeSummaryNetAmount(
    text: String,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.home_net_cash_flow)
    val description = stringResource(R.string.home_net_cash_flow_cd, label, text)
    AnimatedFinancialAmount(
        text = text,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) { value ->
        FinanceAutoSizeMoneyText(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            maxFontSize = 26.sp,
            minFontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            lineHeightRatio = 32f / 26f,
        )
    }
}

@Composable
private fun HomePeriodChip(
    periodIndex: Int,
    onSelectPeriod: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = homePeriodLabels.map { stringResource(it) }
    CompactDropdownSelector(
        options = homePeriodDays,
        selectedOption = homePeriodDays.getOrNull(periodIndex) ?: homePeriodDays.last(),
        onOptionSelected = onSelectPeriod,
        optionLabel = { days -> labels[homePeriodDays.indexOf(days)] },
        optionKey = { it },
        contentDescription = stringResource(R.string.period_pick_cd),
        modifier = modifier,
    )
}

private data class CashFlowExpenses(
    val rows: List<HomeExpense>,
    val total: Long,
) {
    fun share(row: HomeExpense): Float = if (total > 0L) (row.amountMinor.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
}

@Composable
private fun HomeCashFlowGroup(
    label: String,
    amountText: String,
    icon: ImageVector,
    accent: Color,
    ratio: Float,
    onClick: (() -> Unit)?,
) {
    val stacked = LocalDensity.current.fontScale > 1.35f
    val description = stringResource(R.string.common_day_header_total, label, amountText)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            if (stacked) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = label,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
                AnimatedFinancialAmount(text = amountText) { value ->
                    FinanceAutoSizeMoneyText(
                        text = value,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxFontSize = 20.sp,
                        minFontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        fillWidth = true,
                        lineHeightRatio = 26f / 20f,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = label,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        letterSpacing = 0.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    AnimatedFinancialAmount(text = amountText) { value ->
                        FinanceAutoSizeMoneyText(
                            text = value,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxFontSize = 20.sp,
                            minFontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End,
                            fillWidth = false,
                            lineHeightRatio = 26f / 20f,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            HomeRatioBar(
                ratio = ratio,
                modifier = Modifier
                    .fillMaxWidth(),
                color = accent,
                trackColor = accent.copy(alpha = 0.14f),
                height = 6.dp,
            )
        }
        if (onClick != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .requiredHeight(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onClick)
                    .semantics { contentDescription = description },
            )
        }
    }
}

@Composable
private fun HomeExpenseRow(
    category: HomeExpense,
    currency: String,
    share: Float,
    onCategory: ((String) -> Unit)?,
) {
    val color = CategoryPalette.color(category.colorKey)
    val clickModifier = if (onCategory == null) {
        Modifier
    } else {
        Modifier.clickable(role = Role.Button) { onCategory(category.id) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(clickModifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(
            iconKey = category.iconKey,
            colorKey = category.colorKey,
            size = 36.dp,
        )
        Spacer(Modifier.width(ExpeysiSpacing.TextGap))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = category.name,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                FinanceAutoSizeMoneyText(
                    text = homeMoney(category.amountMinor, currency),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxFontSize = 15.sp,
                    minFontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    fillWidth = false,
                    lineHeightRatio = 20f / 15f,
                )
            }
            Spacer(Modifier.height(6.dp))
            HomeRatioBar(
                ratio = share,
                modifier = Modifier
                    .fillMaxWidth(),
                color = color,
                trackColor = color.copy(alpha = 0.18f),
                height = 4.dp,
            )
        }
    }
}

/** Лёгкий индикатор доли: только track и скруглённая заливка, без stop-indicator. */
@Composable
private fun HomeRatioBar(
    ratio: Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
) {
    val animated by animateFloatAsState(
        targetValue = ratio.coerceIn(0f, 1f),
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHART_MS),
        label = "home-ratio-bar",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(trackColor),
    ) {
        if (animated > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animated)
                    .clip(RoundedCornerShape(height / 2))
                    .background(color),
            )
        }
    }
}

@Composable
private fun TopCategoryRow(
    category: HomeExpense,
    format: (Long) -> String,
    onCategory: ((String) -> Unit)?,
    share: Float,
) {
    val color = CategoryPalette.color(category.colorKey)
    Row(modifier = if (onCategory == null) Modifier else Modifier.clickable { onCategory(category.id) }, verticalAlignment = Alignment.CenterVertically) {
        CategoryIcon(category.iconKey, category.colorKey)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (category.count != null) {
                Text(
                    text = operationsLabel(requireNotNull(category.count)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                progress = { share.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .height(4.dp),
                color = color,
                trackColor = color.copy(alpha = 0.18f),
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
            )
        }
        Text(
            text = format(category.amountMinor),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

private fun amountSignOf(value: Long): String = when {
    value > 0L -> "+"
    value < 0L -> MINUS_SIGN
    else -> ""
}
