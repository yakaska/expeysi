package com.expeysi.app.ui.analysis

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.ui.common.AmountFormat
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.LocalizedDates
import com.expeysi.app.ui.debts.counterpartyInitials
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.FinanceColors
import com.expeysi.app.ui.theme.LocalFinanceColors
import com.expeysi.app.ui.theme.TopCardShape
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlin.math.abs

private const val VISIBLE_PEOPLE = 4

/**
 * Готовое состояние отчёта по долгам: загрузка, ошибка или данные.
 * Контракт с данными — [DebtReportViewModel.reports]; ошибки потока
 * переводятся в [Error] здесь, у UI нет доступа к их причинам.
 */
internal sealed interface DebtReportUiState {

    /** Данные ещё не дошли: скелетоны вместо карточек. */
    data object Loading : DebtReportUiState

    /** Поток упал: сообщение и «Повторить» вместо контента. */
    data object Error : DebtReportUiState

    /** Отчёт за период: открытые остатки, движение за период, контрагенты. */
    data class Ready(val report: DebtReport) : DebtReportUiState
}

/**
 * Отчёт по долгам на экране анализа: открытые остатки на конец периода
 * со шкалой «должны мне / должен я», движение денег за период по выбранным
 * счетам и список контрагентов с знаковыми остатками и просрочкой.
 *
 * ViewModel получает сам, поток собирает сам и владеет состояниями загрузки,
 * ошибки и повтора. Поток пересобирается по ключам (баланс, границы периода,
 * счета, повтор): при смене любого ключа коллекция подписывается заново и
 * первым значением сбрасывает прошлые данные — устаревшие суммы не видны.
 * Без вертикальной прокрутки: список контрагентов ограничен первыми
 * [VISIBLE_PEOPLE] строками и строкой раскрытия.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtReportContent(
    balanceId: String,
    start: Long?,
    endExclusive: Long?,
    accountIds: Set<String>?,
    onPersonClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DebtReportViewModel = hiltViewModel(),
) {
    var retryKey by remember { mutableStateOf(0) }
    val state by remember(balanceId, start, endExclusive, accountIds, retryKey) {
        viewModel.reports(balanceId, start, endExclusive, accountIds)
            .map<DebtReport, DebtReportUiState> { DebtReportUiState.Ready(it) }
            .onStart { emit(DebtReportUiState.Loading) }
            .catch { emit(DebtReportUiState.Error) }
    }.collectAsStateWithLifecycle(initialValue = DebtReportUiState.Loading)
    DebtReportView(
        state = state,
        start = start,
        endExclusive = endExclusive,
        accountIds = accountIds,
        onPersonClick = onPersonClick,
        onRetry = { retryKey++ },
        modifier = modifier,
    )
}

@Composable
private fun DebtReportView(
    state: DebtReportUiState,
    start: Long?,
    endExclusive: Long?,
    accountIds: Set<String>?,
    onPersonClick: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state) {
            DebtReportUiState.Loading -> DebtReportSkeleton()
            DebtReportUiState.Error -> ErrorState(onRetry = onRetry)
            is DebtReportUiState.Ready -> DebtReportBody(
                report = state.report,
                start = start,
                endExclusive = endExclusive,
                accountIds = accountIds,
                onPersonClick = onPersonClick,
            )
        }
    }
}

/** Полностью пустой отчёт: нулевые остатки и ни одной долговой записи за период. */
private fun DebtReport.isAllEmpty(): Boolean =
    people.isEmpty() && owedToMe == 0L && iOwe == 0L && !hasPeriodFlows()

/** Есть ли в периоде движение денег или списания: иначе карточка движения не нужна. */
private fun DebtReport.hasPeriodFlows(): Boolean =
    lent != 0L || borrowed != 0L || returnedToMe != 0L || returnedByMe != 0L ||
        writtenOffTheirs != 0L || writtenOffMine != 0L

/**
 * Суммарная просрочка по сторонам: просрочка строки относится к стороне её
 * знакового остатка — положительный остаток к «должны мне», отрицательный
 * к «должен я»; нулевые остатки в обе суммы не попадают.
 */
private fun overdueSplit(people: List<DebtPerson>): Pair<Long, Long> {
    var owedToMe = 0L
    var owedByMe = 0L
    people.forEach { person ->
        when {
            person.balance > 0L -> owedToMe += person.overdue
            person.balance < 0L -> owedByMe += person.overdue
        }
    }
    return owedToMe to owedByMe
}

@Composable
private fun DebtReportBody(
    report: DebtReport,
    start: Long?,
    endExclusive: Long?,
    accountIds: Set<String>?,
    onPersonClick: (String) -> Unit,
) {
    if (report.isAllEmpty()) {
        Text(
            text = stringResource(R.string.debt_report_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 40.dp),
        )
        return
    }
    val zone = remember { ZoneId.systemDefault() }
    BalancesCard(report = report, endExclusive = endExclusive, zone = zone)
    if (report.hasPeriodFlows()) {
        FlowCard(
            report = report,
            start = start,
            endExclusive = endExclusive,
            accountIds = accountIds,
            zone = zone,
        )
    }
    if (report.people.isNotEmpty()) {
        PeopleCard(report = report, onPersonClick = onPersonClick)
    }
}

/**
 * Первая поверхность: открытые остатки «на конец периода» — парные итоги со
 * шкалой пропорций, нетто и разбивка просрочки по сторонам. Остатки долга
 * считаются по всему объёму валюты: у корректировок нет счёта, фильтр счетов
 * остатки не отсекает — подпись области это сообщает явно.
 */
@Composable
private fun BalancesCard(
    report: DebtReport,
    endExclusive: Long?,
    zone: ZoneId,
) {
    val financeColors = LocalFinanceColors.current
    val symbol = report.symbol
    val scopeLabel = if (endExclusive == null) {
        stringResource(R.string.debt_report_as_of_scoped_now, CurrencyLabels.title(report.code))
    } else {
        stringResource(
            R.string.debt_report_as_of_scoped,
            CurrencyLabels.title(report.code),
            asOfDate(endExclusive, zone),
        )
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.debt_report_balances_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = scopeLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                ReportCell(
                    labelRes = R.string.debts_total_owed_to_me,
                    minor = report.owedToMe,
                    symbol = symbol,
                    color = financeColors.income,
                    icon = Icons.Filled.ArrowDownward,
                    modifier = Modifier.weight(1f),
                )
                ReportCell(
                    labelRes = R.string.debts_total_owed_by_me,
                    minor = report.iOwe,
                    symbol = symbol,
                    color = financeColors.expense,
                    icon = Icons.Filled.ArrowUpward,
                    modifier = Modifier.weight(1f),
                )
            }
            BalanceBar(report = report)
            NetRow(net = report.owedToMe - report.iOwe, symbol = symbol)
            HorizontalDivider()
            val (overdueToMe, overdueByMe) = overdueSplit(report.people)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                ReportCell(
                    labelRes = R.string.debt_report_overdue_to_me,
                    minor = overdueToMe,
                    symbol = symbol,
                    color = financeColors.income,
                    modifier = Modifier.weight(1f),
                )
                ReportCell(
                    labelRes = R.string.debt_report_overdue_by_me,
                    minor = overdueByMe,
                    symbol = symbol,
                    color = financeColors.expense,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Шкала пропорций парных итогов: зелёная часть — должны мне, красная —
 * должен я, ширина — доля стороны в сумме обеих. Озвучивается полным
 * предложением из ресурса с двумя суммами.
 */
@Composable
private fun BalanceBar(report: DebtReport) {
    val total = report.owedToMe + report.iOwe
    if (total <= 0L) return
    val financeColors = LocalFinanceColors.current
    val owedShare = report.owedToMe.toFloat() / total
    val description = stringResource(
        R.string.debt_report_balance_cd,
        AmountFormat.withCurrency(report.owedToMe, report.symbol),
        AmountFormat.withCurrency(report.iOwe, report.symbol),
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .semantics { contentDescription = description },
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(owedShare)
                    .fillMaxHeight()
                    .background(financeColors.income),
            )
            Box(
                modifier = Modifier
                    .weight(1f - owedShare)
                    .fillMaxHeight()
                    .background(financeColors.expense),
            )
        }
    }
}

/**
 * Нетто «должны мне минус должен я»: положительный — зелёным со знаком
 * прихода, отрицательный — красным со знаком ухода, ноль — прочерк.
 */
@Composable
private fun NetRow(net: Long, symbol: String) {
    val financeColors = LocalFinanceColors.current
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.debts_list_net),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = when {
                    net > 0L -> stringResource(
                        R.string.debts_amount_in,
                        AmountFormat.withCurrency(net, symbol),
                    )
                    net < 0L -> stringResource(
                        R.string.debts_amount_out,
                        AmountFormat.withCurrency(abs(net), symbol),
                    )
                    else -> stringResource(R.string.debts_total_none)
                },
                style = MaterialTheme.typography.titleSmall,
                color = when {
                    net > 0L -> financeColors.income
                    net < 0L -> financeColors.expense
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

/**
 * Движение денег за период по выбранным счетам: выдача и займы, полученные
 * и отправленные погашения — по две стороны в два ряда; цвета повторяют
 * историю движения денег: уход денег — красный, приход — зелёный. Списания
 * идут отдельным рядом: у корректировки нет счёта, они охватывают всю валюту,
 * поэтому рядом с ними стоит подпись про полноту охвата.
 */
@Composable
private fun FlowCard(
    report: DebtReport,
    start: Long?,
    endExclusive: Long?,
    accountIds: Set<String>?,
    zone: ZoneId,
) {
    val financeColors = LocalFinanceColors.current
    val symbol = report.symbol
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = TopCardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.debt_report_flow_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = flowRangeLabel(start, endExclusive, zone),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    if (accountIds == null) {
                        R.string.analysis_all_accounts
                    } else {
                        R.string.debt_report_scope_accounts
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    ReportCell(
                        labelRes = R.string.debt_report_issued,
                        minor = report.lent,
                        symbol = symbol,
                        color = financeColors.expense,
                        modifier = Modifier.weight(1f),
                    )
                    ReportCell(
                        labelRes = R.string.debt_report_borrowed,
                        minor = report.borrowed,
                        symbol = symbol,
                        color = financeColors.income,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    ReportCell(
                        labelRes = R.string.debt_report_returned_to_me,
                        minor = report.returnedToMe,
                        symbol = symbol,
                        color = financeColors.income,
                        modifier = Modifier.weight(1f),
                    )
                    ReportCell(
                        labelRes = R.string.debt_report_returned_by_me,
                        minor = report.returnedByMe,
                        symbol = symbol,
                        color = financeColors.expense,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (report.writtenOffTheirs > 0L || report.writtenOffMine > 0L) {
                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth()) {
                    ReportCell(
                        labelRes = R.string.debt_report_write_off_theirs,
                        minor = report.writtenOffTheirs,
                        symbol = symbol,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    ReportCell(
                        labelRes = R.string.debt_report_write_off_mine,
                        minor = report.writtenOffMine,
                        symbol = symbol,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = stringResource(R.string.debt_report_write_off_scope),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Парная ячейка отчёта: подпись и сумма в цвете стороны (у парных итогов —
 * со стрелкой направления); долга в эту сторону нет — серый прочерк.
 */
@Composable
private fun ReportCell(
    labelRes: Int,
    minor: Long,
    symbol: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelLarge,
                color = color,
            )
        }
        Text(
            text = if (minor > 0L) {
                AmountFormat.withCurrency(minor, symbol)
            } else {
                stringResource(R.string.debts_total_none)
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (minor > 0L) color else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Контрагенты периода: карточка с первыми [VISIBLE_PEOPLE] строками,
 * дальше строка раскрытия; у каждой строки аватар с тонировкой стороны,
 * знаковый остаток и просрочка. Тап по строке открывает карточку контрагента.
 */
@Composable
private fun PeopleCard(
    report: DebtReport,
    onPersonClick: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val financeColors = LocalFinanceColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.debt_report_people_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = TopCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            val visible = if (expanded) report.people else report.people.take(VISIBLE_PEOPLE)
            val rest = report.people.drop(VISIBLE_PEOPLE)
            visible.forEachIndexed { index, person ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 72.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                PersonRow(
                    person = person,
                    symbol = report.symbol,
                    financeColors = financeColors,
                    onClick = { onPersonClick(person.id) },
                )
            }
            if (rest.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(onClick = { expanded = !expanded }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.analysis_collapse)
                        } else {
                            pluralStringResource(R.plurals.debt_report_more_people, rest.size, rest.size)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/**
 * Строка контрагента: аватар с инициалами в цвете стороны долга, имя с
 * пометкой просрочки (или «Расчёты закрыты» при нулевом остатке) и знаковый
 * остаток справа. Направление озвучивается полным предложением из ресурса
 * стороны долга, а не склейкой строк.
 */
@Composable
private fun PersonRow(
    person: DebtPerson,
    symbol: String,
    financeColors: FinanceColors,
    onClick: () -> Unit,
) {
    val toneColor = when {
        person.balance > 0L -> financeColors.income
        person.balance < 0L -> financeColors.expense
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonAvatar(name = person.name, color = toneColor)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            when {
                person.overdue > 0L -> Text(
                    text = stringResource(
                        R.string.debt_report_overdue_amount,
                        AmountFormat.withCurrency(person.overdue, symbol),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                person.balance == 0L -> Text(
                    text = stringResource(R.string.debts_row_settled),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        PersonAmount(person = person, symbol = symbol, color = toneColor)
    }
}

/**
 * Знаковый остаток строки: плюс — должны мне (зелёный), минус — должен я
 * (красный), ноль — прочерк. Направление дублируется описанием доступности,
 * чтобы озвучка не теряла его рядом с именем.
 */
@Composable
private fun PersonAmount(
    person: DebtPerson,
    symbol: String,
    color: Color,
) {
    if (person.balance == 0L) {
        Text(
            text = stringResource(R.string.debts_total_none),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            softWrap = false,
            modifier = Modifier.padding(start = 8.dp),
        )
        return
    }
    val owedToMe = person.balance > 0L
    val amount = AmountFormat.withCurrency(abs(person.balance), symbol)
    val description = stringResource(
        if (owedToMe) R.string.debts_row_owed_to_me else R.string.debts_row_owed_by_me,
        amount,
    )
    Text(
        text = stringResource(
            if (owedToMe) R.string.debts_amount_in else R.string.debts_amount_out,
            amount,
        ),
        style = MaterialTheme.typography.titleMedium,
        color = color,
        softWrap = false,
        modifier = Modifier
            .padding(start = 8.dp)
            .semantics { contentDescription = description },
    )
}

/** Круглый аватар с инициалами; тон фона повторяет цвет суммы строки. */
@Composable
private fun PersonAvatar(name: String, color: Color) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(color.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = counterpartyInitials(name),
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

/** Скелетоны первой загрузки: шапка со шкалой и строки контрагентов. */
@Composable
private fun DebtReportSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = TopCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SkeletonBar(width = 170.dp, height = 16.dp)
                SkeletonBar(width = 230.dp, height = 12.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SkeletonBar(width = 96.dp, height = 36.dp)
                    SkeletonBar(width = 96.dp, height = 36.dp)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            RoundedCornerShape(4.dp),
                        ),
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = TopCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            ) {
                repeat(3) { index ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 72.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                    SkeletonPersonRow()
                }
            }
        }
    }
}

@Composable
private fun SkeletonPersonRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SkeletonBar(width = 140.dp, height = 14.dp)
            SkeletonBar(width = 96.dp, height = 12.dp)
        }
        SkeletonBar(width = 72.dp, height = 16.dp)
    }
}

/**
 * Дата «на которую» показаны остатки: последний включённый день периода,
 * но не позже сегодня — у остатков нет будущих значений.
 */
private fun asOfDate(millis: Long, zone: ZoneId): String {
    val lastIncluded = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().minusDays(1)
    return LocalizedDates.mediumDate(minOf(lastIncluded, LocalDate.now(zone)))
}

/**
 * Подпись диапазона движения за период: компактный диапазон дат, при
 * отсутствии верхней границы — до сегодняшнего дня, без нижней — «Всё время».
 */
@Composable
private fun flowRangeLabel(start: Long?, endExclusive: Long?, zone: ZoneId): String {
    if (start == null) return stringResource(R.string.period_all)
    val startDate = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
    val endDate = if (endExclusive != null) {
        Instant.ofEpochMilli(endExclusive).atZone(zone).toLocalDate().minusDays(1)
    } else {
        LocalDate.now(zone)
    }
    return LocalizedDates.dateRange(startDate, endDate)
}

/* ----------------------------------- Previews ----------------------------------- */

private val previewReport = DebtReport(
    symbol = "₽",
    code = "RUB",
    owedToMe = 120_000_00,
    iOwe = 45_000_00,
    lent = 80_000_00,
    borrowed = 30_000_00,
    returnedToMe = 25_000_00,
    returnedByMe = 10_000_00,
    writtenOffTheirs = 15_000_00,
    writtenOffMine = 0L,
    people = listOf(
        DebtPerson(id = "1", name = "Анна Петрова", balance = 60_000_00, overdue = 20_000_00),
        DebtPerson(id = "2", name = "ООО Ромашка", balance = 45_000_00, overdue = 0L),
        DebtPerson(id = "3", name = "Мария Соколова", balance = -30_000_00, overdue = 0L),
        DebtPerson(id = "4", name = "Борис Смирнов", balance = 15_000_00, overdue = 0L),
        DebtPerson(id = "5", name = "ИП Ковалёв", balance = 0L, overdue = 0L),
        DebtPerson(id = "6", name = "Вадим Ершов", balance = -5_000_00, overdue = 0L),
    ),
)

private val previewStart = 1_774_000_000_000L
private val previewEndExclusive = 1_796_000_000_000L

@Composable
private fun DebtReportPreview(dark: Boolean) {
    ExpeysiTheme(darkTheme = dark) {
        DebtReportView(
            state = DebtReportUiState.Ready(previewReport),
            start = previewStart,
            endExclusive = previewEndExclusive,
            accountIds = null,
            onPersonClick = {},
            onRetry = {},
        )
    }
}

@Preview(name = "Отчёт · Light", showBackground = true)
@Composable
private fun DebtReportLightPreview() {
    DebtReportPreview(dark = false)
}

@Preview(
    name = "Отчёт · Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtReportDarkPreview() {
    DebtReportPreview(dark = true)
}

@Preview(name = "Пусто · Light", showBackground = true)
@Composable
private fun DebtReportEmptyPreview() {
    ExpeysiTheme {
        DebtReportView(
            state = DebtReportUiState.Ready(
                DebtReport(
                    symbol = "₽",
                    code = "RUB",
                    owedToMe = 0L,
                    iOwe = 0L,
                    lent = 0L,
                    borrowed = 0L,
                    returnedToMe = 0L,
                    returnedByMe = 0L,
                    writtenOffTheirs = 0L,
                    writtenOffMine = 0L,
                    people = emptyList(),
                ),
            ),
            start = previewStart,
            endExclusive = previewEndExclusive,
            accountIds = null,
            onPersonClick = {},
            onRetry = {},
        )
    }
}

@Preview(name = "Загрузка · Light", showBackground = true)
@Composable
private fun DebtReportLoadingPreview() {
    ExpeysiTheme {
        DebtReportView(
            state = DebtReportUiState.Loading,
            start = previewStart,
            endExclusive = previewEndExclusive,
            accountIds = null,
            onPersonClick = {},
            onRetry = {},
        )
    }
}

@Preview(name = "Ошибка · Light", showBackground = true)
@Composable
private fun DebtReportErrorPreview() {
    ExpeysiTheme {
        DebtReportView(
            state = DebtReportUiState.Error,
            start = previewStart,
            endExclusive = previewEndExclusive,
            accountIds = null,
            onPersonClick = {},
            onRetry = {},
        )
    }
}
