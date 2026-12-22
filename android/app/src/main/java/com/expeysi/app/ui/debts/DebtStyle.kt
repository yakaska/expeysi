package com.expeysi.app.ui.debts

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Общие визуальные токены экранов долгов: отступы, формы и стиль сумм.
 * Единственный источник этих значений — не дублировать их в других файлах
 * `ui/debts`, а брать отсюда.
 *
 * Цветовые правила экранов долгов (сами цвета нигде не дублируются):
 *
 *  - [com.expeysi.app.ui.theme.LocalFinanceColors] (`income` / `expense`)
 *    используется ТОЛЬКО для баланса и остатка по долгу: `income` — когда
 *    остаток положительный (в нашу пользу), `expense` — когда отрицательный
 *    (мы должны). Для иконок, метаданных, ссылок и прочего нейтрального
 *    контента финансовые тона не применяются — там `LocalContentColor`,
 *    `onSurfaceVariant` и т.п.
 *
 *  - Выделение выбранного элемента и акцентные действия (главный «плюс»
 *    speed dial, тонированная кнопка погашения, выделенный сегмент
 *    переключателя и таблетка фильтра) —
 *    `MaterialTheme.colorScheme.secondaryContainer` как фон и
 *    `onSecondaryContainer` как цвет содержимого (текст, иконки) на нём.
 *    Пара primary/onPrimaryContainer для акцентов не применяется:
 *    тёмная тема красит primaryContainer в плотный яркий синий,
 *    выбивающийся из приглушённой палитры экрана.
 */
internal object DebtStyle {

    /** Внешний отступ контента (экран, карточка). */
    val inset = 16.dp

    /** Промежуток между внутренними элементами. */
    val gap = 8.dp

    /** Форма карточек долгов. */
    val cardShape = RoundedCornerShape(16.dp)

    /** Форма «таблеток»: чипов, тегов и мелких плоских меток. */
    val pill = CircleShape

    /**
     * Стиль денежных сумм на экранах долгов: tabular numbers (`tnum`),
     * чтобы цифры не «прыгали» при обновлении значений.
     */
    val amount: TextStyle
        @Composable
        get() = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )

    /**
     * Суммы во вторичных подстроках: те же табличные цифры (`tnum`) в мелком
     * стиле — цифры выравниваются между строками и не дёргаются.
     */
    val amountSecondary: TextStyle
        @Composable
        get() = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
}
