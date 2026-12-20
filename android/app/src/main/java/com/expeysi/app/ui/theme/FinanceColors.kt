package com.expeysi.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.expeysi.app.ui.common.CashFlow

/** Смысловые цвета денег: доходы — зелёные, расходы — красные. */
@Immutable
data class FinanceColors(
    val income: Color,
    val expense: Color,
    val cashIn: Color = income,
    val cashOut: Color = expense,
) {
    val cashInContainer = cashIn.copy(alpha = 0.10f)
    val cashOutContainer = cashOut.copy(alpha = 0.10f)
}

/*
 * Светлая тема: тёмные тона, контраст с surface (#FAFAFB)
 * и surfaceContainer (#EFEFF1) — 7.5:1 / 6.9:1 для доходов,
 * 6.3:1 / 5.7:1 для расходов.
 */
val LightFinanceColors = FinanceColors(
    income = Color(0xFF1B5E20),
    expense = Color(0xFFB3261E),
)

/*
 * Тёмная тема: светлые тона, контраст с surface (#111111)
 * и surfaceContainer (#1E1E1E) — 8.0:1 / 7.1:1 для доходов,
 * 7.9:1 / 7.0:1 для расходов.
 */
val DarkFinanceColors = FinanceColors(
    income = Color(0xFF66BB6A),
    expense = Color(0xFFF28B82),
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
