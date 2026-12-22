package com.expeysi.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.expeysi.app.ui.common.CashFlow

/**
 * Смысловые цвета: движение денег — доходы зелёные, расходы красные; роли
 * долга — «мне должны» синие, «я должен» янтарные: своя ось, не по оттенку.
 * [warning] — приближается срок возврата (сегодня/завтра), не путать с
 * ошибкой просрочки.
 */
@Immutable
data class FinanceColors(
    val income: Color,
    val expense: Color,
    val cashIn: Color = income,
    val cashOut: Color = expense,
    /** Роль долга «мне должны»: знак остатка, не движение денег. */
    val debtOwedToMe: Color,
    /** Роль долга «я должен». */
    val debtOwedByMe: Color,
    /** Срок возврата приближается: предупреждение, а не ошибка. */
    val warning: Color,
) {
    val cashInContainer = cashIn.copy(alpha = 0.10f)
    val cashOutContainer = cashOut.copy(alpha = 0.10f)
    val debtOwedToMeContainer = debtOwedToMe.copy(alpha = 0.10f)
    val debtOwedByMeContainer = debtOwedByMe.copy(alpha = 0.10f)
}

/*
 * Светлая тема: тёмные тона, контраст с surface (#FAFAFB)
 * и surfaceContainer (#EFEFF1) — 7.5:1 / 6.9:1 для доходов,
 * 6.3:1 / 5.7:1 для расходов, 5.5:1 / 5.0:1 для «мне должны»,
 * 5.7:1 / 5.1:1 для «я должен», 6.1:1 / 5.5:1 для предупреждения.
 */
val LightFinanceColors = FinanceColors(
    income = Color(0xFF1B5E20),
    expense = Color(0xFFB3261E),
    debtOwedToMe = Color(0xFF1565C0),
    debtOwedByMe = Color(0xFFA04D00),
    warning = Color(0xFF8A5300),
)

/*
 * Тёмная тема: светлые тона, контраст с surface (#111111)
 * и surfaceContainer (#1E1E1E) — 8.0:1 / 7.1:1 для доходов,
 * 7.9:1 / 7.0:1 для расходов, 10.8:1 / 9.8:1 для «мне должны»,
 * 10.6:1 / 9.6:1 для «я должен», 10.9:1 / 9.6:1 для предупреждения.
 */
val DarkFinanceColors = FinanceColors(
    income = Color(0xFF66BB6A),
    expense = Color(0xFFF28B82),
    debtOwedToMe = Color(0xFFA6C8FF),
    debtOwedByMe = Color(0xFFFFB74D),
    warning = Color(0xFFFFB74D),
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }

@Immutable
data class RowColors(
    val amount: Color,
    val icon: Color,
    val container: Color,
)

/**
 * Цвета строки по потоку наличных; [neutral] — строка приглушена (закрытый
 * долг, архив, пустая сторона) и знак потока не подсвечивается.
 */
@Composable
fun CashFlow.toColors(neutral: Boolean = false): RowColors {
    if (neutral) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        return RowColors(muted, muted, muted.copy(alpha = 0.08f))
    }
    val colors = LocalFinanceColors.current
    return when (this) {
        CashFlow.IN -> RowColors(amount = colors.cashIn, icon = colors.cashIn, container = colors.cashInContainer)
        CashFlow.OUT -> RowColors(amount = colors.cashOut, icon = colors.cashOut, container = colors.cashOutContainer)
    }
}

/**
 * Цвета строки по роли долга: «мне должны» — синие, «я должен» — янтарные.
 * Ось здесь — знак остатка долга («кто кому должен»), а не движение денег.
 * [neutral] — ячейка приглушена (архив, закрытый долг, пустая сторона) и роль не подсвечивается.
 */
@Composable
fun debtRoleColors(owedToMe: Boolean, neutral: Boolean = false): RowColors {
    if (neutral) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        return RowColors(muted, muted, muted.copy(alpha = 0.08f))
    }
    val colors = LocalFinanceColors.current
    return if (owedToMe) {
        RowColors(
            amount = colors.debtOwedToMe,
            icon = colors.debtOwedToMe,
            container = colors.debtOwedToMeContainer,
        )
    } else {
        RowColors(
            amount = colors.debtOwedByMe,
            icon = colors.debtOwedByMe,
            container = colors.debtOwedByMeContainer,
        )
    }
}
