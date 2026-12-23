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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.domain.CategoryShares
import com.expeysi.app.ui.common.categoriesLabel
import com.expeysi.app.ui.common.operationsLabel
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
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
private const val VISIBLE_ACCOUNT_CHIPS = 3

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
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                    ),
                    shape = TopCardShape,
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_balance),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (name != null) {
                    SwitcherChip(
                        chipText = name,
                        description = switchLabel,
                        onBalanceSwitcherClick = onBalanceSwitcherClick,
                    )
                }
            }
            totals.forEach { total ->
                Text(
                    text = total.text,
                    style = MaterialTheme.typography.displaySmall,
                    color = if (total.negative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
            SingleAccountRow(
                account = accounts.singleOrNull(),
                onAccountClick = onAccountClick,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (accounts.size > 1) {
                AccountChipsRow(
                    accounts = accounts,
                    onAccountClick = onAccountClick,
                    onAddAccountClick = onAddAccountClick,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else if (onAddAccountClick != null) {
                // Нет единственного счёта (0) или он уже показан строкой выше (1) —
                // отдельно держим чип быстрого добавления счёта.
                AddAccountChip(
                    onClick = onAddAccountClick,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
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
private fun SingleAccountRow(
    account: HomeAccount?,
    onAccountClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (account == null) return
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable { onAccountClick(account.id) }
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(account.iconKey, account.colorKey, size = 24.dp)
        Text(
            text = account.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccountChipsRow(
    accounts: List<HomeAccount>,
    onAccountClick: (String) -> Unit,
    onAddAccountClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val visibleAccounts = if (expanded || accounts.size <= VISIBLE_ACCOUNT_CHIPS) {
        accounts
    } else {
        accounts.take(VISIBLE_ACCOUNT_CHIPS)
    }
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(visibleAccounts, key = { it.id }) { balance ->
            AccountChip(balance = balance, onAccountClick = onAccountClick)
        }
        if (!expanded && accounts.size > VISIBLE_ACCOUNT_CHIPS) {
            item(key = "more-accounts") {
                AssistChip(
                    onClick = { expanded = true },
                    label = {
                        Text(stringResource(R.string.home_more_accounts, accounts.size - VISIBLE_ACCOUNT_CHIPS))
                    },
                )
            }
        }
        if (onAddAccountClick != null) item(key = "add-account") {
            AddAccountChip(onClick = onAddAccountClick)
        }
    }
}

/** Чип быстрого добавления счёта: ведёт на экран создания в выбранном балансе. */
@Composable
private fun AddAccountChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AssistChip(
        onClick = onClick,
        leadingIcon = {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        label = {
            Text(
                text = stringResource(R.string.home_add_account),
                style = MaterialTheme.typography.labelLarge,
            )
        },
        modifier = modifier,
    )
}

@Composable
private fun AccountChip(
    balance: HomeAccount,
    onAccountClick: (String) -> Unit,
) {
    AssistChip(
        modifier = Modifier.widthIn(max = 200.dp),
        onClick = { onAccountClick(balance.id) },
        leadingIcon = {
            CategoryIcon(
                balance.iconKey,
                balance.colorKey,
                size = 20.dp,
            )
        },
        label = {
            Text(
                text = stringResource(R.string.accounts_balance_row, balance.name, balance.amount),
                style = MaterialTheme.typography.labelLarge,
                color = if (balance.negative) {
                    MaterialTheme.colorScheme.error
                } else {
                    Color.Unspecified
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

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
    val financeColors = LocalFinanceColors.current
    val periodIndex = homePeriodDays.indexOf(periodDays)
    val totalMinor = incomeMinor - expenseMinor
    val totalColor = when {
        totalMinor == 0L -> MaterialTheme.colorScheme.onSurface
        totalMinor > 0L -> financeColors.income
        else -> financeColors.expense
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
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
            HorizontalDivider()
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
    val shares = CategoryShares.of(categories.map { it.amountMinor })
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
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
