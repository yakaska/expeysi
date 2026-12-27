package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.rememberTextMeasurer
import com.expeysi.app.R
import com.expeysi.app.ui.motion.MotionChipLabel
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.theme.ExpeysiSpacing

internal enum class HistoryView(val title: Int, val label: Int, val icon: ImageVector) {
    OPERATIONS(R.string.home_transaction_history, R.string.history_mode_transactions, Icons.Outlined.Receipt),
    CATEGORIES(R.string.history_by_category, R.string.history_mode_categories, Icons.Outlined.Category),
    ACCOUNTS(R.string.history_by_account, R.string.history_mode_accounts, Icons.Outlined.AccountBalanceWallet),
}

@Composable
internal fun HistoryViewMenu(current: HistoryView, onDismiss: () -> Unit, onSelect: (HistoryView) -> Unit) {
    DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
        HistoryView.entries.forEach { mode ->
            DropdownMenuItem(
                text = { Text(stringResource(mode.label)) },
                leadingIcon = { Icon(mode.icon, null) },
                trailingIcon = { if (current == mode) Icon(Icons.Filled.Check, stringResource(R.string.period_selected_cd)) },
                onClick = { onSelect(mode) },
            )
        }
    }
}

internal data class HistoryChoice(val label: String, val open: Boolean, val select: () -> Unit)

@Composable
internal fun HistoryFilters(
    mode: HistoryView,
    directionIndex: Int,
    onDirection: (Int) -> Unit,
    choices: List<HistoryChoice>,
    reset: (() -> Unit)?,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ExpeysiSpacing.ScreenHorizontal)) {
        if (mode != HistoryView.ACCOUNTS) {
            val labels = buildList {
                if (mode == HistoryView.OPERATIONS) add(stringResource(R.string.history_filter_all))
                add(stringResource(R.string.home_expenses))
                add(stringResource(R.string.home_income))
            }
            val measurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, letterSpacing = 0.sp)
            val widest = remember(labels, labelStyle, measurer) {
                labels.maxOf { measurer.measure(it, labelStyle, softWrap = false).size.width }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                val required = with(LocalDensity.current) { widest.toDp() } + 5.dp
                if (required * labels.size + ExpeysiSpacing.InnerGap * (labels.size - 1) <= maxWidth) {
                    AnalysisTypePillGroup(
                        labels = labels,
                        selectedIndex = directionIndex,
                        onSelect = onDirection,
                        dense = true,
                        fillHeight = true,
                        compactLabel = true,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap)) {
                        labels.forEachIndexed { index, label ->
                            AnalysisTypePill(
                                label = label,
                                selected = index == directionIndex,
                                modifier = Modifier.fillMaxWidth(),
                                dense = true,
                                onClick = { onDirection(index) },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        val scale = LocalDensity.current.fontScale
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 256.dp * scale) 1 else 2
            Column {
                choices.chunked(columns).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
                    ) {
                        row.forEach { choice ->
                            Row(
                                Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp)
                                    .heightIn(min = 40.dp).clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable(role = Role.Button, onClick = choice.select)
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MotionChipLabel(choice.label, Modifier.weight(1f)) { label ->
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Filled.ExpandMore, null, Modifier.size(18.dp).motionChevron(choice.open))
                            }
                        }
                    }
                }
            }
        }
        if (reset != null) {
            TextButton(onClick = reset, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.history_filter_reset))
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }
}

/** Учитываем только прокрутку, которую действительно потребил список, без инерции и программных переходов. */
@Composable
internal fun Modifier.collapseHistoryFilters(open: Boolean, collapse: () -> Unit): Modifier {
    if (!open) return this
    val action = rememberUpdatedState(collapse)
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    val connection = remember(threshold) {
        object : NestedScrollConnection {
            var distance = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    distance = (distance - consumed.y).coerceAtLeast(0f)
                    if (distance >= threshold) action.value()
                }
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}
