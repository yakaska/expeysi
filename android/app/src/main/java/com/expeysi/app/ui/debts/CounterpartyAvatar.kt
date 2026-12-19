package com.expeysi.app.ui.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import kotlinx.coroutines.flow.MutableStateFlow

/** Базовый размер аватара в списках: как у тональных кругов категорий. */
private val DefaultAvatarSize = 40.dp

/** Доля глифа или иконки от размера аватара — как в тональном круге категории. */
private const val AvatarGlyphRatio = 0.5f

/** Размер шрифта инициалов в базовом аватаре. */
private val AvatarBaseFontSize = 14.sp

/** Тональная подложка: той же прозрачности, что у тонального круга категории. */
private const val AvatarTonalAlpha = 0.18f

/**
 * Яркие ключи палитры для аватара по умолчанию: все общие цвета приложения,
 * кроме нейтрального ключа «default» — фон по умолчанию насыщенный.
 */
private val DefaultAvatarPaletteKeys =
    CategoryPalette.availableKeys.filterNot { it == CategoryPalette.DEFAULT_KEY }

/**
 * Детерминированный яркий тон аватара по id контрагента: остаток хеша строки,
 * как в прочих выборах по id — повторяемый между показами и устройствами.
 * Выбор с пустым id стабилен (оранжевый) — превью ещё не созданного
 * контрагента не прыгает при вводе.
 */
internal fun defaultAvatarColor(id: String): Color {
    val keys = DefaultAvatarPaletteKeys
    return CategoryPalette.color(keys[id.hashCode().mod(keys.size)])
}

/**
 * Круглый аватар контрагента: выбранные иконка и цвет из локальных
 * предпочтений устройства ([LocalCounterpartyIconStore]), иначе
 * детерминированный яркий тон по id и инициалы имени. Реагирует на правку
 * предпочтений сразу — источник общий и реактивный. Декоративен: имя рядом,
 * семантика очищена. Явный квадратный размер вызывает вызывающий через
 * modifier (например, Modifier.size(56.dp)); без ограничения — базовый 40dp.
 */
@Composable
internal fun CounterpartyAvatar(
    id: String,
    name: String,
    modifier: Modifier = Modifier,
) {
    val store = LocalCounterpartyIconStore.current
    val prefs by remember(store) {
        store?.prefs ?: MutableStateFlow<Map<String, CounterpartyIconPref>>(emptyMap())
    }.collectAsStateWithLifecycle()
    CounterpartyAvatarLayout(id = id, name = name, pref = prefs[id] ?: CounterpartyIconPref(), modifier = modifier)
}

/**
 * Вариант аватара с явным выбором [pref]: живой предпросмотр в редакторе
 * до сохранения выбора. Тон по умолчанию — тот же детерминированный по id.
 */
@Composable
internal fun CounterpartyAvatar(
    id: String,
    name: String,
    pref: CounterpartyIconPref,
    modifier: Modifier = Modifier,
) {
    CounterpartyAvatarLayout(id = id, name = name, pref = pref, modifier = modifier)
}

@Composable
private fun CounterpartyAvatarLayout(
    id: String,
    name: String,
    pref: CounterpartyIconPref,
    modifier: Modifier,
) {
    val color = pref.colorKey?.let(CategoryPalette::color) ?: defaultAvatarColor(id)
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        // Квадратный размер задан вызывающим (tight-ограничения по обеим
        // осям) — подстраиваемся под него; иначе базовый размер списка.
        val avatarSize: Dp = if (
            constraints.hasFixedWidth &&
            constraints.hasFixedHeight &&
            constraints.maxWidth == constraints.maxHeight
        ) {
            maxWidth
        } else {
            DefaultAvatarSize
        }
        Box(
            modifier = Modifier
                .size(avatarSize)
                .clearAndSetSemantics { }
                .background(color.copy(alpha = AvatarTonalAlpha), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val glyph = pref.iconKey?.let(IconCatalog::icon) ?: initialsFallbackGlyph(name)
            if (glyph != null) {
                Icon(
                    imageVector = glyph,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(avatarSize * AvatarGlyphRatio),
                )
            } else {
                Text(
                    text = counterpartyInitials(name),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = AvatarBaseFontSize * (avatarSize.value / DefaultAvatarSize.value),
                    ),
                    color = color,
                )
            }
        }
    }
}

/**
 * Глиф вместо инициалов: иконка выбрана пользователем — рисуем её; иначе
 * если инициалов нет (имя без букв), то заглушка-человечек на детерминированном
 * тоне.
 */
private fun initialsFallbackGlyph(name: String): ImageVector? =
    if (counterpartyInitials(name).isEmpty()) {
        Icons.Filled.Face
    } else {
        null
    }
