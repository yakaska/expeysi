package com.expeysi.app.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow

/**
 * Таб-ряд из равных сегментов, как на «Операциях»: галочка на выбранном;
 * подписи в одну строку. Длинным подписям галочка не оставляет места —
 * отключается через [showCheckmark], выбранный сегмент виден по заливке.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SegmentedTabsRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showCheckmark: Boolean = true,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        labels.forEachIndexed { index, label ->
            if (showCheckmark) {
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                ) {
                    TabLabel(label)
                }
            } else {
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                    icon = {},
                ) {
                    TabLabel(label)
                }
            }
        }
    }
}

/** Подпись сегмента: одна строка, длинные варианты сжимаются многоточием. */
@Composable
private fun TabLabel(label: String) {
    Text(
        text = label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
