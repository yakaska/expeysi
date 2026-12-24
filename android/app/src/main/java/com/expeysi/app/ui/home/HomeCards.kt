package com.expeysi.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.domain.CategoryShares
import com.expeysi.app.ui.common.categoriesLabel
import com.expeysi.app.ui.common.operationsLabel
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.app.ui.theme.TopCardShape
import kotlin.math.abs

internal data class HomeAccount(val id: String, val name: String, val iconKey: String, val colorKey: String, val amount: String, val negative: Boolean)
internal data class HomeExpense(val id: String, val name: String, val iconKey: String, val colorKey: String, val amountMinor: Long, val count: Int?)
internal data class HomeTotal(val text: String, val negative: Boolean)

private const val MINUS_SIGN = "\u2212"


private val homePeriodLabels = listOf(R.string.home_today, R.string.home_seven_days, R.string.home_thirty_days)
private val homePeriodDays = listOf(1, 7, 30)

internal const val TOP_CATEGORIES_VISIBLE = 3

/** Общая оболочка карточек главной: фон, радиус 20dp и отступы 16/18/4. */
@Composable
internal fun HomeCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 18.dp, top = 16.dp, end = 18.dp, bottom = 4.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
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
) {
    var expanded by rememberSaveable(currencyCode.orEmpty()) { mutableStateOf(initiallyExpanded) }
    HomeCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_balance),
                fontSize = 13.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (currencyCode != null && onCurrencySelect != null && currencies.size > 1) {
                HeroCurrencyButton(
                    currency = currencyCode,
                    currencies = currencies,
                    onCurrency = onCurrencySelect,
                )
            } else if (name != null) {
                SwitcherChip(
                    chipText = name,
                    description = switchLabel,
                    onBalanceSwitcherClick = onBalanceSwitcherClick,
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        totals.forEach { total ->
            val fontScale = LocalDensity.current.fontScale
            val totalFontSize = heroTotalFontSize(total.text, fontScale)
            Text(
                text = total.text,
                fontSize = totalFontSize,
                lineHeight = totalFontSize,
                fontWeight = FontWeight.Medium,
                color = if (total.negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        if (accounts.isNotEmpty() || onAddAccountClick != null) {
            AccountsList(
                accounts = accounts,
                expanded = expanded,
                onExpandedChange = { expanded = it },
                onAccountClick = onAccountClick,
                onAddAccountClick = onAddAccountClick,
            )
        }
    }
}

private fun heroTotalFontSize(text: String, fontScale: Float): TextUnit = when {
    text.length * fontScale <= 20f -> 36.sp
    text.length * fontScale <= 22f -> 32.sp
    text.length * fontScale <= 25f -> 28.sp
    text.length * fontScale <= 29f -> 24.sp
    else -> 20.sp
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
    Column(modifier = modifier.fillMaxWidth()) {
        accounts.take(BalanceCard.visibleCount(accounts.size, expanded)).forEach { account ->
            HomeCardDivider()
            AccountRow(account = account, onClick = { onAccountClick(account.id) })
        }
        BalanceCard.moreCount(accounts.size, expanded)?.let { count ->
            HomeCardDivider()
            ListControlRow(
                label = stringResource(R.string.home_accounts_more, count),
                icon = Icons.Filled.ExpandMore,
                onClick = { onExpandedChange(true) },
            )
        }
        if (BalanceCard.showAdd(accounts.size, expanded, onAddAccountClick != null)) {
            HomeCardDivider()
            HomeAddRow(
                label = stringResource(R.string.home_add_account),
                onClick = onAddAccountClick!!,
            )
        }
        if (BalanceCard.showLess(accounts.size, expanded)) {
            HomeCardDivider()
            ListControlRow(
                label = stringResource(R.string.home_accounts_show_less),
                icon = Icons.Filled.ExpandLess,
                onClick = { onExpandedChange(false) },
            )
        }
    }
}

@Composable
internal fun HomeCardDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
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
            .height(height)
            .then(interaction),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun AccountRow(
    account: HomeAccount,
    onClick: () -> Unit,
) {
    HomeListRow(onClick = onClick) {
        HeroAccountIcon(iconKey = heroAccountIconKey(account), colorKey = account.colorKey)
        Text(
            text = account.name,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = account.amount,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            color = if (account.negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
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
            .size(32.dp)
            .background(color.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            IconCatalog.icon(iconKey),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(17.dp),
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
) {
    HomeListRow(onClick = onClick) {
        Spacer(Modifier.weight(1f))
        Text(
            text = label,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
internal fun HomeAddRow(
    label: String,
    onClick: () -> Unit,
) {
    HomeListRow(onClick = onClick) {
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
        if (showSelector) SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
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
            AnimatedAmountText(
                amountMinor = totalMinor,
                style = MaterialTheme.typography.titleMedium,
                color = totalColor,
            ) { amount ->
                amountSignOf(amount) + format(abs(amount))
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
        AnimatedAmountText(
            amountMinor = amountMinor,
            style = MaterialTheme.typography.titleLarge,
            color = amountColor,
        ) { amount -> text(amount) }
    }
}

@Composable
private fun AnimatedAmountText(
    amountMinor: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    text: (Long) -> String,
) {
    AnimatedContent(
        targetState = amountMinor,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 4 }) togetherWith
                (fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 4 })
        },
        label = "amount-text",
    ) { amount ->
        Text(
            text = text(amount),
            style = style,
            color = color,
        )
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
 * Единая карточка главной: сводка периода и расходы по категориям.
 * Период и валюта приходят с экрана, собственного состояния у карточки нет.
 */
@Composable
internal fun HomeSummaryCard(
    incomeMinor: Long,
    expenseMinor: Long,
    periodDays: Int,
    onSelectPeriod: (Int) -> Unit,
    currencySymbol: String,
    onSummary: (Boolean) -> Unit,
    format: (Long) -> String,
    categoryFormat: (Long) -> String,
    categories: List<HomeExpense>,
    onCategory: ((String) -> Unit)?,
    onAnalysisClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSelector: Boolean = true,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PeriodSummaryContent(
                incomeMinor = incomeMinor,
                expenseMinor = expenseMinor,
                periodDays = periodDays,
                onSelectPeriod = onSelectPeriod,
                currencySymbol = currencySymbol,
                onClick = onSummary,
                format = format,
                showSelector = showSelector,
                showTotalDivider = false,
            )
            // Без расходов за период блок категорий скрывается целиком вместе с разделителем.
            if (categories.isNotEmpty()) {
                Box(Modifier.padding(horizontal = 20.dp)) {
                    HomeCardDivider()
                }
                ExpenseRankingContent(
                    categories = categories,
                    format = categoryFormat,
                    onCategory = onCategory,
                    onAnalysisClick = onAnalysisClick,
                )
            }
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
            if (category.count != null) Text(
                text = operationsLabel(requireNotNull(category.count)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
