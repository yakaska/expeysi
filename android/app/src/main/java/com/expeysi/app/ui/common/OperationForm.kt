package com.expeysi.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import java.time.LocalDate
import java.time.LocalTime

// Повышенный контраст полей в тёмной теме вместо стандартных 0xFF949496/0xFF8E8E93.
private val DarkFieldBorder = Color(0xFFB5B5BA)
private val DarkFieldLabel = Color(0xFFA6A6AB)

/** Карточка формы: общая рамка и внутренний отступ 16dp; карточки между собой разносит внешний Column. */
@Composable
internal fun FormCard(
    verticalSpacing: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        ) {
            content()
        }
    }
}

/**
 * Дата и время операции: два центральных кликабельных столбца, общий для всех вкладок.
 * [timeText] — готовая подпись времени: погашение долгов показывает время как
 * часы телефона (настройка «24-часовой формат» главнее локали, fallback —
 * шаблон локали; тот же fallback, что у подписей записей в ui/debts).
 * null — подпись по локали, как раньше.
 */
@Composable
internal fun DateTimeRow(
    date: LocalDate,
    time: LocalTime,
    onDateClick: () -> Unit,
    onTimeClick: () -> Unit,
    timeText: String? = null,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .clickable { onDateClick() }
                .padding(vertical = 10.dp),
        ) {
            Text(
                stringResource(R.string.add_date),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                LocalizedDates.inputDate(date),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .clickable { onTimeClick() }
                .padding(vertical = 10.dp),
        ) {
            Text(
                stringResource(R.string.add_time),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                timeText ?: LocalizedDates.time(time),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** Выбранная вкладка — залитая и контрастная вместо тёмно-синего контейнера на почти чёрном фоне. */
@Composable
internal fun selectedTabColors(): SegmentedButtonColors = SegmentedButtonDefaults.colors(
    activeContainerColor = MaterialTheme.colorScheme.secondary,
    activeContentColor = MaterialTheme.colorScheme.onSecondary,
    activeBorderColor = MaterialTheme.colorScheme.secondary,
)

/** Рамка и подпись-плейсхолдер полей: в тёмной теме заметнее стандартных. */
@Composable
internal fun fieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    unfocusedBorderColor = if (isSystemInDarkTheme()) DarkFieldBorder else MaterialTheme.colorScheme.outline,
    unfocusedLabelColor = if (isSystemInDarkTheme()) DarkFieldLabel else MaterialTheme.colorScheme.onSurfaceVariant,
)
