package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookTopBar(
    title: String,
    home: Boolean,
    onMenu: () -> Unit,
    onBack: () -> Unit,
    onBooks: () -> Unit,
    onHistory: () -> Unit,
    onMore: (() -> Unit)? = null,
    moreContent: (@Composable () -> Unit)? = null,
) {
    TopAppBar(
        title = {
            Row(
                modifier = if (home) Modifier.clickable(onClick = onBooks) else Modifier,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (home) Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.books_title))
            }
        },
        navigationIcon = {
            IconButton(onClick = if (home) onMenu else onBack) {
                if (home) Icon(Icons.Filled.Menu, stringResource(R.string.home_open_menu))
                else Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
            }
        },
        actions = {
            if (home) IconButton(onClick = onHistory) {
                Icon(Icons.Filled.History, stringResource(R.string.home_transaction_history))
            }
            // Семейные действия (приглашение, выход из семьи и аккаунта) — под тремя точками главного экрана.
            if (home && onMore != null) {
                Box {
                    IconButton(onClick = onMore) {
                        Icon(Icons.Filled.MoreVert, stringResource(R.string.references_more_cd))
                    }
                    moreContent?.invoke()
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddEntrySheet(
    onDismiss: () -> Unit,
    expense: () -> Unit,
    income: () -> Unit,
    transfer: () -> Unit,
    debt: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.home_add_transaction), Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        listOf(
            Triple(R.string.operation_type_expense, Icons.Filled.ReceiptLong, expense),
            Triple(R.string.operation_type_income, Icons.Filled.Payments, income),
            Triple(R.string.add_mode_transfer, Icons.Filled.SwapHoriz, transfer),
            Triple(R.string.debt_new_title, Icons.Filled.Handshake, debt),
        ).forEach { (label, icon, action) ->
            ListItem(
                headlineContent = { Text(stringResource(label)) },
                leadingContent = { Icon(icon, null) },
                modifier = Modifier.clickable {
                    onDismiss()
                    action()
                },
            )
        }
    }
}
