package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString

internal const val PARTY_TYPE_PERSON = "PERSON"
internal const val PARTY_TYPE_ORGANIZATION = "ORGANIZATION"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyFormScreen(
    parties: List<PartySummary>,
    party: PartySummary?,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onSave: (name: String, type: String, note: String) -> Unit,
) {
    val editing = party != null
    var name by rememberSaveable(party?.id) { mutableStateOf(party?.name.orEmpty()) }
    var type by rememberSaveable(party?.id) { mutableStateOf(party?.type?.ifBlank { PARTY_TYPE_PERSON } ?: PARTY_TYPE_PERSON) }
    var note by rememberSaveable(party?.id) { mutableStateOf(party?.note.orEmpty()) }
    var nameError by remember { mutableStateOf(false) }
    val errorText = error?.asString()
    val existingNames = remember(parties) { parties.map { it.name }.toSet() }
    val suggestion: String? = if (!editing && name.isNotBlank() && name.trim() in existingNames) {
        val base = name.trim()
        var candidate = stringResource(R.string.party_name_suggestion, base, 2)
        var number = 2
        while (candidate in existingNames && number < 1000) {
            number += 1
            candidate = stringResource(R.string.party_name_suggestion, base, number)
        }
        if (candidate !in existingNames) candidate else null
    } else {
        null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(if (editing) R.string.party_edit_title else R.string.party_new_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            SaveButton(
                enabled = name.isNotBlank() && !busy,
                onClick = {
                    if (name.isBlank()) {
                        nameError = true
                    } else {
                        onSave(name.trim(), type, note)
                    }
                },
                onDisabledClick = { if (name.isBlank()) nameError = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(16.dp),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) nameError = false
                    if (error != null) onClearError()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.common_name)) },
                isError = nameError,
                supportingText = { if (nameError) Text(stringResource(R.string.common_name_error)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            suggestion?.let { value ->
                TextButton(
                    onClick = {
                        name = value
                        nameError = false
                        if (error != null) onClearError()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.party_use_suggestion, value))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.party_type_label), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == PARTY_TYPE_PERSON,
                        onClick = {
                            type = PARTY_TYPE_PERSON
                            if (error != null) onClearError()
                        },
                        enabled = !busy,
                        label = { Text(stringResource(R.string.party_type_person)) },
                    )
                    FilterChip(
                        selected = type == PARTY_TYPE_ORGANIZATION,
                        onClick = {
                            type = PARTY_TYPE_ORGANIZATION
                            if (error != null) onClearError()
                        },
                        enabled = !busy,
                        label = { Text(stringResource(R.string.party_type_org)) },
                    )
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = {
                    note = it
                    if (error != null) onClearError()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.add_note_label)) },
                minLines = 2,
                maxLines = 5,
            )
            if (errorText != null) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
