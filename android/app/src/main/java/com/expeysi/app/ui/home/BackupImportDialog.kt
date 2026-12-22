package com.expeysi.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.expeysi.app.R

@Composable
fun BackupImportDialog(
    state: BackupImportState,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val message = when (state) {
        BackupImportState.Idle -> return
        BackupImportState.Confirm -> R.string.import_backup_confirm
        BackupImportState.Password -> R.string.import_backup_password
        BackupImportState.InvalidPassword -> R.string.import_backup_invalid_password
        BackupImportState.Importing -> R.string.import_backup_progress
        BackupImportState.Done -> R.string.import_backup_done
        BackupImportState.TooLarge -> R.string.import_backup_too_large
        BackupImportState.InvalidFile -> R.string.import_backup_invalid
        BackupImportState.Failed -> R.string.import_error_generic
    }
    val retry = state == BackupImportState.InvalidPassword
    val needsPassword = retry || state == BackupImportState.Password
    val actionable = needsPassword || state == BackupImportState.Confirm
    val busy = state == BackupImportState.Importing
    var password by remember(state) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.drawer_backup_import)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(message))
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (needsPassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.export_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        isError = retry && password.isEmpty(),
                    )
                }
            }
        },
        confirmButton = {
            if (actionable) {
                TextButton(
                    enabled = !needsPassword || password.isNotBlank(),
                    onClick = {
                        onConfirm(if (needsPassword) password else null)
                        password = ""
                    },
                ) {
                    Text(stringResource(if (retry) R.string.common_retry else R.string.import_balances_import))
                }
            } else if (!busy) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_ok)) }
            }
        },
        dismissButton = {
            if (actionable) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
            }
        },
    )
}
