package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.PartySummary
import java.util.UUID

/**
 * Выбор контрагента для долга: аватары как в списках, первая строка — создание нового.
 * Поиск появляется только в длинном списке; высота диалога подстраивается под содержимое.
 */
@Composable
internal fun PartyPickerDialog(
    title: String,
    parties: List<PartySummary>,
    selectedId: UUID?,
    onSelect: (UUID) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val activeParties = remember(parties) { parties.filterNot { it.archived } }
    val showSearch = activeParties.size > 7
    var query by remember { mutableStateOf("") }
    val visibleParties = remember(activeParties, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            activeParties
        } else {
            activeParties.filter { it.name.contains(needle, ignoreCase = true) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showSearch) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.common_search)) },
                        singleLine = true,
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (showSearch) 8.dp else 0.dp)
                        .heightIn(max = if (showSearch) 300.dp else 400.dp),
                ) {
                    item(key = "add-party") {
                        ListItem(
                            leadingContent = {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                            headlineContent = { Text(stringResource(R.string.parties_add)) },
                            modifier = Modifier.clickable { onAdd() },
                        )
                    }
                    items(visibleParties, key = { it.id }) { party ->
                        ListItem(
                            leadingContent = { PartyAvatar(party, size = 40.dp) },
                            headlineContent = {
                                Text(
                                    text = party.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = if (party.id == selectedId) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.clickable { onSelect(party.id) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
