package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.HomeVisibility
import com.expeysi.app.ui.theme.ExpeysiSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeCustomizationSheet(
    visibility: HomeVisibility,
    onChange: (HomeVisibility) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ExpeysiSpacing.ScreenHorizontal)
                .padding(bottom = ExpeysiSpacing.BlockGap),
            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.BlockGap),
        ) {
            Text(stringResource(R.string.home_cards_title), style = MaterialTheme.typography.titleLarge)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column {
                    CardToggle(Icons.Filled.AccountBalanceWallet, R.string.home_balance, visibility.balance) {
                        onChange(visibility.copy(balance = it))
                    }
                    CardToggle(Icons.Filled.SwapHoriz, R.string.debts_section_debts, visibility.debts) {
                        onChange(visibility.copy(debts = it))
                    }
                    CardToggle(Icons.Filled.BarChart, R.string.home_cash_flow_title, visibility.summary) {
                        onChange(visibility.copy(summary = it))
                    }
                    CardToggle(Icons.Filled.History, R.string.home_cards_recent, visibility.transactions, last = true) {
                        onChange(visibility.copy(transactions = it))
                    }
                }
            }
            TextButton(
                onClick = { onChange(HomeVisibility()) },
                enabled = visibility != HomeVisibility(),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(R.string.home_cards_reset))
            }
        }
    }
}

@Composable
private fun CardToggle(
    icon: ImageVector,
    label: Int,
    checked: Boolean,
    last: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 60.dp)
            .padding(horizontal = ExpeysiSpacing.CardPadding, vertical = ExpeysiSpacing.InnerGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.TextGap),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null)
    }
    if (!last) HorizontalDivider(Modifier.padding(start = 52.dp, end = ExpeysiSpacing.CardPadding))
}
