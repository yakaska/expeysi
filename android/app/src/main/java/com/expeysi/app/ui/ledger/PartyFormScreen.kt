package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.theme.ExpeysiSpacing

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
    var type by rememberSaveable(party?.id) {
        mutableStateOf(party?.type?.ifBlank { PARTY_TYPE_PERSON } ?: PARTY_TYPE_PERSON)
    }
    var note by rememberSaveable(party?.id) { mutableStateOf(party?.note.orEmpty()) }
    var nameError by remember { mutableStateOf(false) }
    val errorText = error?.asString()
    val trimmedName = name.trim()
    val duplicateName = trimmedName.isNotEmpty() &&
        parties.any { candidate ->
            candidate.id != party?.id &&
                !candidate.archived &&
                candidate.name.trim().equals(trimmedName, ignoreCase = true)
        }

    val nameFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }
    val noteBringIntoView = remember { BringIntoViewRequester() }

    LaunchedEffect(Unit) {
        if (!editing) {
            runCatching { nameFocus.requestFocus() }
        }
    }

    fun save() {
        if (name.isBlank()) {
            nameError = true
            return
        }
        onSave(name.trim(), type, note)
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
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            FormSaveBar(
                enabled = name.isNotBlank() && !busy,
                busy = busy,
                onClick = ::save,
                onDisabledClick = ::save,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.FieldGap),
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(PARTY_TYPE_PERSON, PARTY_TYPE_ORGANIZATION).forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = type == option,
                        onClick = {
                            type = option
                            if (error != null) onClearError()
                        },
                        enabled = !busy,
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                        colors = operationTabColors(),
                    ) {
                        Text(
                            stringResource(
                                if (option == PARTY_TYPE_PERSON) {
                                    R.string.party_type_person
                                } else {
                                    R.string.party_type_org
                                },
                            ),
                        )
                    }
                }
            }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (errorText != null) {
                Text(
                    text = errorText,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            FormCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (it.isNotBlank()) nameError = false
                        if (error != null) onClearError()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameFocus),
                    label = {
                        Text(
                            stringResource(
                                if (type == PARTY_TYPE_ORGANIZATION) {
                                    R.string.common_name
                                } else {
                                    R.string.party_name_person
                                },
                            ),
                        )
                    },
                    isError = nameError,
                    supportingText = when {
                        nameError -> {
                            {
                                Text(
                                    stringResource(
                                        if (type == PARTY_TYPE_ORGANIZATION) {
                                            R.string.common_name_error
                                        } else {
                                            R.string.party_person_name_error
                                        },
                                    ),
                                )
                            }
                        }
                        duplicateName -> {
                            {
                                Text(
                                    text = stringResource(R.string.party_duplicate_name_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        else -> null
                    },
                    singleLine = true,
                    colors = ledgerFieldColors(),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { noteFocus.requestFocus() }),
                )
                LedgerNoteField(
                    value = note,
                    onValueChange = {
                        note = it
                        if (error != null) onClearError()
                    },
                    suggestions = emptyList(),
                    showSuggestions = false,
                    onSuggestionClick = {},
                    onDismissSuggestions = {},
                    bringIntoViewRequester = noteBringIntoView,
                    focusRequester = noteFocus,
                )
            }
        }
    }
}
