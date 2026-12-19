package com.expeysi.app.ui.debts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryRow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtUnallocatedResidual
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.debtKindLabelRes
import kotlin.math.abs

/**
 * Карточка нераспределённого излишка одного погашения или списания
 * ([DebtUnallocatedResidual]): сама запись уже видна внутри карточек своих
 * долей — здесь печатается только её излишек сверх всех долгов пары
 * «контрагент × валюта», ровно один раз и точной суммой ([unallocatedMinor]).
 *
 * Ровная тональная карточка без рамки, к существующему экранному отступу:
 * название вида записи и компактная дата, под ними короткое пояснение, в
 * хвосте — точный излишек с символом валюты. Финансовой окраски нет: как и
 * суммы записей, излишек нейтрален. Тап по карточке открывает существующую
 * шторку деталей записи ([onOpenEntryClick]) — там полная дата, доля записи
 * в долгах и нейтральные правки; сумма и все детали платежа не меняются.
 *
 * Акцентное действие «Применить к долгу» ([onApplyClick]): шторка выбора
 * подходящего долга затем подтверждение — сам излишек остаётся видимым,
 * пока выбор не подтверждён. Действие выключено, пока показан снекбар
 * отмены ([applyEnabled]) — двойного пути к одной правке быть не должно.
 */
@Composable
internal fun UnallocatedDebtCard(
    residual: DebtUnallocatedResidual,
    currencySymbols: Map<String, String>,
    applyEnabled: Boolean,
    onApplyClick: () -> Unit,
    onOpenEntryClick: () -> Unit,
) {
    val op = residual.row.op
    val symbol = debtCurrencyMarker(op.currencyCode, currencySymbols)
    Card(
        onClick = onOpenEntryClick,
        modifier = Modifier.fillMaxWidth().horizontalDragGuard(),
        shape = DebtStyle.cardShape,
        // Тональная карточка без рамки — как карточки долгов: глубина цветом.
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(DebtStyle.inset),
            verticalArrangement = Arrangement.spacedBy(DebtStyle.gap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f).padding(end = DebtStyle.gap)) {
                    Text(
                        text = stringResource(debtKindLabelRes(op.kind)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = debtCompactDateTime(op.date),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Точный излишек сверх всех долгов пары: нейтральный, как
                // суммы записей; финансовой окраски у карточки нет.
                Text(
                    text = debtAmount(abs(residual.unallocatedMinor), symbol),
                    style = DebtStyle.amount,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.debts_apply_card_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onApplyClick,
                enabled = applyEnabled,
                // Акцентное действие экрана долгов: пара secondaryContainer.
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
                Text(stringResource(R.string.debts_apply_action))
            }
        }
    }
}

/**
 * Шторка применения излишка к долгу: выбор среди подходящих долгов
 * ([eligibleDebtTargets] — парный «контрагент × валюта» API, строки уже
 * отфильтрованы вызывающим), затем подтверждение — вызов проходит ровно
 * с парой «запись излишка → выбранный долг». Излишек и сумма записи
 * не меняются: выбор не редактирует платёж. Среди кандидатов бывают долги,
 * стоящие ПОЗЖЕ платежа в порядке аллокации: дата позже или та же дата,
 * но большее updatedAt или id — к ним применяется нераспределённый излишек
 * при их открытии, поэтому они помечаются строкой «открыт позже платежа»
 * ([R.string.debts_apply_target_later]). Подходящих долгов нет —
 * шторка объясняет и предлагает нейтральную правку записи ([onEditClick]):
 * детали платежа остаются прежними, финансовых правок шторка не делает. Выключена
 * вместе с карточкой, пока показан снекбар отмены ([applyEnabled]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ApplyToDebtSheet(
    residual: DebtUnallocatedResidual,
    rows: List<DebtHistoryRow>,
    currencySymbols: Map<String, String>,
    applyEnabled: Boolean,
    onDismissRequest: () -> Unit,
    onConfirm: (repaymentId: String, loanId: String) -> Unit,
    onEditClick: () -> Unit,
) {
    val repaymentId = residual.row.op.id
    // Подходящие долги: пары «контрагент × валюта» не трогаются —
    // выбор среди долгов той же валюты, что излишек.
    val targets = remember(rows, repaymentId) { eligibleDebtTargets(rows, repaymentId) }
    // Выбор шторки: переживает поворот, исчезнувший из подходящих целевой
    // долг выбор молча снимает — подтверждение валидно только по списку.
    var selectedLoanId by rememberSaveable { mutableStateOf<String?>(null) }
    val selection = targets.firstOrNull { it.op.id == selectedLoanId }
    val symbol = debtCurrencyMarker(residual.row.op.currencyCode, currencySymbols)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DebtStyle.inset)
                .padding(bottom = DebtStyle.inset),
            verticalArrangement = Arrangement.spacedBy(DebtStyle.gap),
        ) {
            Text(
                text = stringResource(R.string.debts_apply_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    R.string.debts_apply_sheet_hint,
                    debtAmount(abs(residual.unallocatedMinor), symbol),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (targets.isEmpty()) {
                Text(
                    text = stringResource(R.string.debts_apply_no_targets),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = onEditClick,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text(stringResource(R.string.common_edit))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    targets.forEach { target ->
                        val targetSymbol =
                            debtCurrencyMarker(target.op.currencyCode, currencySymbols)
                        val remaining = target.remainingMinor ?: abs(target.op.deltaMinor)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable(onClick = { selectedLoanId = target.op.id })
                                .padding(vertical = 4.dp),
                        ) {
                            RadioButton(
                                selected = target.op.id == selection?.op?.id,
                                onClick = null,
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = DebtStyle.gap, end = DebtStyle.gap),
                            ) {
                                Text(
                                    text = stringResource(debtKindLabelRes(target.op.kind)),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = debtCompactDateTime(target.op.date),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                // Долг, открывшийся позже платежа по порядку
                                // аллокации: излишек отложится до его
                                // открытия, стоит пометки.
                                if (target.op.opensLater(residual.row.op)) {
                                    Text(
                                        text = stringResource(R.string.debts_apply_target_later),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = debtAmount(remaining, targetSymbol),
                                style = DebtStyle.amount,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = {
                            val loanId = selection?.op?.id ?: return@Button
                            onConfirm(repaymentId, loanId)
                        },
                        enabled = applyEnabled && selection != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Text(stringResource(R.string.debts_apply_confirm))
                    }
                }
            }
        }
    }
}

/**
 * Цель открывается позже платежа по порядку аллокации — дата, затем
 * updatedAt, затем id, как в свёртке истории и очереди FIFO. Цель, стоящая
 * в очереди после платежа, при его обработке ещё не «видна» аллокации:
 * излишек платежа сверх старых долгов стороны откладывается до её
 * открытия, ровно как у цели с датой строго позже. Цель той же даты,
 * стоящая раньше платежа, гасится первой без отложения и пометки не
 * требует.
 */
private fun CounterpartyDebtHistory.DebtOp.opensLater(payment: CounterpartyDebtHistory.DebtOp): Boolean =
    date > payment.date ||
        (date == payment.date && (updatedAt > payment.updatedAt ||
            (updatedAt == payment.updatedAt && id > payment.id)))
