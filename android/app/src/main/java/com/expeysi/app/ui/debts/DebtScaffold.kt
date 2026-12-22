package com.expeysi.app.ui.debts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.common.CashFlow
import com.expeysi.app.ui.common.cashFlow
import com.expeysi.app.ui.theme.toColors

@Composable
internal fun DebtScaffold(
    topBar: @Composable () -> Unit,
    onLendClick: (lend: Boolean) -> Unit,
    snackbarHost: @Composable () -> Unit = {},
    showActions: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    var expanded by rememberSaveable(showActions) { mutableStateOf(false) }
    val visibility = remember(showActions) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val menuActive = expanded || visibility.currentState || !visibility.isIdle
    val rotation by animateFloatAsState(if (expanded) 45f else 0f, label = "fabRotation")
    BackHandler(enabled = menuActive) { expanded = false }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = if (menuActive) Modifier.clearAndSetSemantics {} else Modifier,
            topBar = topBar,
            // Резервируем место над кнопкой для Snackbar.
            floatingActionButton = { Spacer(Modifier.size(56.dp)) },
            snackbarHost = snackbarHost,
            content = content,
        )
        if (!showActions) return@Box
        if (menuActive) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clearAndSetSemantics {}
                    .clickable(interactionSource = null, indication = null) { expanded = false },
            )
        }
        Box(
            modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(16.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            AnimatedVisibility(
                visibleState = visibility,
                modifier = Modifier.padding(bottom = 68.dp),
                enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
            ) {
                DebtActions { lend ->
                    if (expanded) {
                        expanded = false
                        onLendClick(lend)
                    }
                }
            }
            FloatingActionButton(
                onClick = { if (expanded || visibility.isIdle) expanded = !expanded },
                shape = CircleShape,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = stringResource(if (expanded) R.string.debts_close_actions else R.string.debts_add_cd),
                    modifier = Modifier.rotate(rotation),
                )
            }
        }
    }
}

@Composable
private fun DebtActionButton(
    flow: CashFlow,
    label: String,
    onClick: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val colors = flow.toColors()
    Row(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = colors.amount,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .weight(1f, fill = false)
                .background(surface, CircleShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        Icon(
            if (flow == CashFlow.IN) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
            contentDescription = null,
            tint = colors.icon,
            modifier = Modifier
                .size(40.dp)
                .background(surface, CircleShape)
                .padding(8.dp),
        )
    }
}

@Composable
private fun DebtActions(onLendClick: (Boolean) -> Unit) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState(), reverseScrolling = true),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DebtActionButton(TxType.DEBT_BORROW.cashFlow(), stringResource(R.string.debts_action_borrow)) {
            onLendClick(false)
        }
        DebtActionButton(TxType.DEBT_LEND.cashFlow(), stringResource(R.string.debts_action_lend)) {
            onLendClick(true)
        }
    }
}
