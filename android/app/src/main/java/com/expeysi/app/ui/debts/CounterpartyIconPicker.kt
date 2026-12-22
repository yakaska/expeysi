package com.expeysi.app.ui.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.ColorGrid
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.icons.IconGrid

/** Названия цветов CategoryPalette для индивидуальных подписей ячеек сетки цветов. */
private val paletteColorLabelRes: Map<String, Int> = mapOf(
    "orange" to R.string.palette_color_orange,
    "deep_orange" to R.string.palette_color_deep_orange,
    "red" to R.string.palette_color_red,
    "wine" to R.string.palette_color_wine,
    "pink" to R.string.palette_color_pink,
    "berry" to R.string.palette_color_berry,
    "pink_light" to R.string.palette_color_pink_light,
    "purple" to R.string.palette_color_purple,
    "deep_purple" to R.string.palette_color_deep_purple,
    "lavender" to R.string.palette_color_lavender,
    "indigo" to R.string.palette_color_indigo,
    "navy" to R.string.palette_color_navy,
    "blue" to R.string.palette_color_blue,
    "ocean" to R.string.palette_color_ocean,
    "cyan" to R.string.palette_color_cyan,
    "teal" to R.string.palette_color_teal,
    "mint" to R.string.palette_color_mint,
    "green" to R.string.palette_color_green,
    "light_green" to R.string.palette_color_light_green,
    "lime" to R.string.palette_color_lime,
    "brown" to R.string.palette_color_brown,
    "amber" to R.string.palette_color_amber,
    "graphite" to R.string.palette_color_graphite,
)

/**
 * Раздел выбора иконки и цвета контрагента в редакторе: живой предпросмотр
 * аватара, сетки общих иконок и цветов приложения и сброс к виду по умолчанию
 * (инициалы на детерминированном тоне). Выбор локальный для устройства —
 * подпись под названием раздела об этом говорит явно. Ячейкам сетки цветов
 * раздаются индивидуальные подписи для скринридера.
 */
@Composable
internal fun CounterpartyIconPicker(
    id: String,
    name: String,
    pref: CounterpartyIconPref,
    onPrefChange: (CounterpartyIconPref) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.common_icon), style = MaterialTheme.typography.titleSmall)
        Text(
            text = stringResource(R.string.counterparty_icon_local_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CounterpartyAvatar(id = id, name = name, pref = pref)
            FilterChip(
                selected = pref == CounterpartyIconPref(),
                onClick = { onPrefChange(CounterpartyIconPref()) },
                label = { Text(stringResource(R.string.counterparty_icon_default)) },
            )
        }
        IconGrid(
            iconKeys = IconCatalog.availableKeys,
            selectedColor = pref.colorKey?.let(CategoryPalette::color) ?: defaultAvatarColor(id),
            selectedKey = pref.iconKey.orEmpty(),
            onSelect = { key -> onPrefChange(pref.copy(iconKey = key)) },
        )
        Text(stringResource(R.string.common_color), style = MaterialTheme.typography.titleSmall)
        val labels = counterpartyColorLabels()
        ColorGrid(
            colorKeys = CategoryPalette.availableKeys,
            selectedKey = pref.colorKey.orEmpty(),
            onSelect = { key -> onPrefChange(pref.copy(colorKey = key)) },
            swatchLabel = { key -> labels[key].orEmpty() },
        )
    }
}

/**
 * Подписи цветов сетки: имя цвета палитры, тон по умолчанию — «По умолчанию»
 * (тот же ресурс, что у сброса иконки и цвета), цвет без собственного
 * названия — локализованный порядковый номер.
 */
@Composable
private fun counterpartyColorLabels(): Map<String, String> = CategoryPalette.availableKeys
    .mapIndexed { index, key ->
        key to when {
            key == CategoryPalette.DEFAULT_KEY -> stringResource(R.string.counterparty_icon_default)
            else -> paletteColorLabelRes[key]?.let { stringResource(it) }
                ?: stringResource(R.string.palette_color_ordinal, index + 1)
        }
    }
    .toMap()
