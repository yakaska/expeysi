package com.expeysi.app.ui.ledger

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.expeysi.app.R
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun initialTime(millis: Long?) = millis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime() } ?: LocalTime.now().withSecond(0).withNano(0)
internal fun formatMoment(millis: Long): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@Composable
internal fun ClockField(time: LocalTime, change: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FieldButton(
        label = stringResource(R.string.add_time),
        value = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(time),
        onClick = { open = true },
    )
    if (open) {
        LedgerTimePickerDialog(
            initial = time,
            onSelect = change,
            onDismiss = { open = false },
        )
    }
}
