package com.expeysi.app.ui.ledger

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.expeysi.app.R
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun initialTime(millis: Long?) = millis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime() } ?: LocalTime.now().withSecond(0).withNano(0)
internal fun formatMoment(millis: Long): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClockField(time: LocalTime, change: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FieldButton(label = stringResource(R.string.add_time), value = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(time), onClick = { open = true })
    if (open) {
        val state = rememberTimePickerState(time.hour, time.minute, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.add_time)) },
            text = { TimeInput(state) },
            confirmButton = {
                TextButton(onClick = {
                    change(LocalTime.of(state.hour, state.minute))
                    open = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}
